"""Generate Iqro audio clips using Gemini TTS (gemini-2.5-flash-preview-tts).

Reads unique Iqro items from tools/iqro_manifest.json, asks Gemini TTS to recite each
Arabic syllable/word/phrase slowly and clearly, trims silence, normalizes peak level,
and saves compact mono MP3s.

Requires:
  - GEMINI_API_KEY in environment (e.g. ~/.zshrc)
  - ffmpeg installed on PATH
  - python3 requests (already present)

Usage:
  python3 tools/gen_iqro_audio.py --sample              # 8 test clips -> tools/iqro_samples/
  python3 tools/gen_iqro_audio.py --sample --voice Orus # try another voice
  python3 tools/gen_iqro_audio.py --book 1              # generate Book 1 only -> assets/
  python3 tools/gen_iqro_audio.py                       # generate all 415 items (resumable)
"""

import argparse
import array
import base64
import json
import os
import re
import shutil
import subprocess
import sys
import time
from pathlib import Path

import requests

ROOT = Path(__file__).resolve().parent.parent
MANIFEST = Path(__file__).resolve().parent / "iqro_manifest.json"
DEFAULT_OUT = ROOT / "app/src/main/assets/iqro_audio"
SAMPLE_OUT = Path(__file__).resolve().parent / "iqro_samples"

MODEL = "gemini-2.5-flash-preview-tts"
ENDPOINT = f"https://generativelanguage.googleapis.com/v1beta/models/{MODEL}:generateContent"

# Representative sample items across Books 1-6 for quick voice/prompt testing.
SAMPLE_KEYS = [
    (1, 1, "بَ"),
    (1, 3, "حَ"),
    (2, 1, None),   # first connected 2-letter word
    (2, 11, None),  # mad asli
    (4, 13, None),  # qalqalah
    (5, 7, "نَسْتَعِيْنُ"),  # waqf (drop last vowel)
    (6, 4, None),   # iqlab
    (6, 11, "الٓمٓ"),        # fawatihussuwar
]


def waqf_text(ar: str, note: str) -> str:
    """Convert an Arabic word to its written waqf (stopping) spelling for TTS."""
    if "ta marbuthah" in note:
        return re.sub(r"ة[ًٌٍَُِ]?$", "هْ", ar)
    if "fathatain" in note:
        return re.sub(r"ً(ا?)$", r"\1", ar)
    return re.sub(r"[ًٌٍَُِ]$", "ْ", ar)


def build_prompt(item: dict) -> str:
    """Build a clean Gemini TTS transcript prompt matching the item's Iqro/tajwid rule."""
    book, lesson = item["book"], item["lesson"]
    ar, note = item["ar"], item.get("note", "")

    if book == 1:
        return f"Say the Arabic syllable: {ar}."
    if (book == 5 and lesson in (7, 8)) or (book == 6 and lesson == 10):
        return f"Say slowly in Arabic stopping form: {waqf_text(ar, note)}."
    if book == 6 and lesson == 11:
        return f"Say slowly as Quranic opening letters: {ar}."
    return f"Say slowly in Arabic, pronouncing every harakat: {ar}."


def synthesize_pcm(api_key: str, prompt: str, fallback_ar: str, voice: str, max_attempts: int = 4) -> tuple[bytes, int]:
    """Call Gemini TTS REST API and return (raw_s16le_pcm_bytes, sample_rate)."""
    current_prompt = prompt
    rate_waits = 0
    prompt_attempt = 0

    while prompt_attempt < max_attempts:
        payload = {
            "contents": [{"role": "user", "parts": [{"text": current_prompt}]}],
            "generationConfig": {
                "responseModalities": ["AUDIO"],
                "speechConfig": {
                    "voiceConfig": {
                        "prebuiltVoiceConfig": {"voiceName": voice}
                    }
                },
            },
        }
        resp = requests.post(ENDPOINT, params={"key": api_key}, json=payload, timeout=60)
        if resp.status_code == 200:
            data = resp.json()
            candidates = data.get("candidates") or []
            for cand in candidates:
                for part in (cand.get("content") or {}).get("parts") or []:
                    inline = part.get("inlineData") or part.get("inline_data")
                    if inline and inline.get("data"):
                        mime = inline.get("mimeType") or inline.get("mime_type") or ""
                        m = re.search(r"rate=(\d+)", mime)
                        rate = int(m.group(1)) if m else 24000
                        return base64.b64decode(inline["data"]), rate
            prompt_attempt += 1
            if prompt_attempt < max_attempts:
                print(f"  [fallback {prompt_attempt}/{max_attempts}] empty audio, retrying...", file=sys.stderr)
                current_prompt = f"Say in Arabic: {fallback_ar}." if prompt_attempt == 1 else f"{fallback_ar}."
                time.sleep(2.0)
                continue
            raise RuntimeError(f"No audio payload in response: {json.dumps(data)[:300]}")

        if resp.status_code == 400 and "Model tried to generate text" in resp.text:
            prompt_attempt += 1
            if prompt_attempt < max_attempts:
                print(f"  [fallback {prompt_attempt}/{max_attempts}] switching to minimal transcript...", file=sys.stderr)
                current_prompt = f"Say in Arabic: {fallback_ar}." if prompt_attempt == 1 else f"{fallback_ar}."
                time.sleep(2.0)
                continue

        if resp.status_code in (429, 500, 502, 503, 504) and rate_waits < 6:
            rate_waits += 1
            m = re.search(r'"retryDelay"\s*:\s*"(\d+)', resp.text)
            wait = (int(m.group(1)) + 2) if m else min(15 * rate_waits, 65)
            if "generate_content_free_tier_requests" in resp.text and "PerDay" in resp.text:
                raise RuntimeError(f"Daily free-tier quota exceeded: {resp.text[:350]}")
            print(f"  [rate-limit {rate_waits}/6] HTTP {resp.status_code}, waiting {wait}s...", file=sys.stderr)
            time.sleep(wait)
            continue

        raise RuntimeError(f"HTTP {resp.status_code}: {resp.text[:400]}")

    raise RuntimeError("Exhausted prompt fallback attempts")


def peak_normalize_s16le(pcm: bytes, target_ratio: float = 0.7) -> bytes:
    """Scale signed 16-bit PCM to target peak (~-3 dBFS) without distorting short clips."""
    samples = array.array("h")
    samples.frombytes(pcm[: len(pcm) - (len(pcm) % 2)])
    if not samples:
        return pcm
    peak = max(abs(min(samples)), abs(max(samples)))
    if peak == 0:
        return pcm
    scale = min((32767.0 * target_ratio) / peak, 8.0)
    if abs(scale - 1.0) < 0.05:
        return samples.tobytes()
    scaled = array.array("h", (max(-32768, min(32767, int(s * scale))) for s in samples))
    return scaled.tobytes()


def encode_mp3(pcm: bytes, rate: int, out_path: Path) -> None:
    """Trim leading/trailing silence and encode raw PCM to mono 48 kbps MP3 via ffmpeg."""
    out_path.parent.mkdir(parents=True, exist_ok=True)
    tmp_path = out_path.with_suffix(".tmp.mp3")
    pcm = peak_normalize_s16le(pcm)
    af = (
        "silenceremove=start_periods=1:start_threshold=-45dB:detection=peak,"
        "areverse,"
        "silenceremove=start_periods=1:start_threshold=-45dB:detection=peak,"
        "areverse"
    )
    cmd = [
        "ffmpeg", "-y", "-loglevel", "error",
        "-f", "s16le", "-ar", str(rate), "-ac", "1", "-i", "pipe:0",
        "-af", af,
        "-ac", "1", "-ar", str(rate), "-b:a", "48k",
        str(tmp_path),
    ]
    res = subprocess.run(cmd, input=pcm, capture_output=True)
    if res.returncode != 0:
        tmp_path.unlink(missing_ok=True)
        raise RuntimeError(f"ffmpeg failed: {res.stderr.decode(errors='replace')}")
    tmp_path.replace(out_path)


def select_samples(items: list[dict]) -> list[tuple[dict, str]]:
    """Pick representative test items and give them readable sample filenames."""
    out = []
    for idx, (book, lesson, ar) in enumerate(SAMPLE_KEYS, start=1):
        match = next(
            (it for it in items if it["book"] == book and it["lesson"] == lesson and (ar is None or it["ar"] == ar)),
            None,
        )
        if match:
            slug = re.sub(r"[^a-z0-9]+", "_", match["read"].lower()).strip("_")[:24]
            out.append((match, f"{idx:02d}_b{book}_l{lesson}_{slug}.mp3"))
    return out


def main() -> None:
    parser = argparse.ArgumentParser(description="Generate Iqro audio clips via Gemini TTS.")
    parser.add_argument("--sample", action="store_true", help="Generate 8 representative test clips to tools/iqro_samples/")
    parser.add_argument("--voice", default="Charon", help="Gemini prebuilt voice name (default: Charon; try Orus, Puck, Kore)")
    parser.add_argument("--book", type=int, choices=range(1, 7), help="Only generate items from book 1..6")
    parser.add_argument("--delay", type=float, default=6.5, help="Seconds to wait between API calls (default: 6.5)")
    parser.add_argument("--overwrite", action="store_true", help="Regenerate files that already exist")
    parser.add_argument("--out", type=Path, help="Output directory")
    args = parser.parse_args()

    api_key = os.environ.get("GEMINI_API_KEY", "").strip()
    if not api_key:
        sys.exit("Error: GEMINI_API_KEY is not set in environment.")
    if not shutil.which("ffmpeg"):
        sys.exit("Error: ffmpeg is not installed or not on PATH.")

    items = json.loads(MANIFEST.read_text(encoding="utf-8"))
    if args.sample:
        out_dir = args.out or SAMPLE_OUT
        jobs = select_samples(items)
    else:
        out_dir = args.out or DEFAULT_OUT
        filtered = [it for it in items if args.book is None or it["book"] == args.book]
        jobs = [(it, f"{it['id']}.mp3") for it in filtered]

    total = len(jobs)
    generated = 0
    skipped = 0
    print(f"Target: {total} clips | voice={args.voice} | out={out_dir}")

    for i, (item, filename) in enumerate(jobs, start=1):
        dest = out_dir / filename
        if dest.exists() and dest.stat().st_size > 0 and not args.overwrite:
            skipped += 1
            continue

        prompt = build_prompt(item)
        print(f"[{i}/{total}] B{item['book']}L{item['lesson']} {item['ar']} ({item['read']}) -> {filename}")
        pcm, rate = synthesize_pcm(api_key, prompt, item["ar"], args.voice)
        encode_mp3(pcm, rate, dest)
        generated += 1

        if i < total and args.delay > 0:
            time.sleep(args.delay)

    print(f"Done. Generated={generated}, Skipped={skipped}, Out={out_dir}")


if __name__ == "__main__":
    main()
