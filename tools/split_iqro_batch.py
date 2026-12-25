"""Split a downloaded batch audio file (from Google AI Studio) into individual MP3s.

Decodes the input audio once to raw 24kHz mono PCM so splitting is sample-accurate
and immune to WAV header bitrate/seeking quirks, then detects pauses with ffmpeg
silencedetect (or trims edges for single-clip long prayers) and saves compact MP3s.

Usage:
  python3 tools/split_iqro_batch.py --list
  python3 tools/split_iqro_batch.py b1_all "/path/to/audio.wav"
  python3 tools/split_iqro_batch.py pray_iftitah ~/Downloads/pray_iftitah.wav
"""

import argparse
import array
import json
import re
import shutil
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
TOOLS_DIR = Path(__file__).resolve().parent
MANIFEST = TOOLS_DIR / "iqro_manifest.json"
PRAY_MANIFEST = TOOLS_DIR / "pray_manifest.json"
BATCH_FILES = [TOOLS_DIR / "iqro_batches.json", TOOLS_DIR / "pray_batches.json"]
DEFAULT_OUT = ROOT / "app/src/main/assets/iqro_audio"
PREVIEW_DIR = TOOLS_DIR / "iqro_preview"
SAMPLE_RATE = 24000


def decode_to_pcm(path: Path) -> bytes:
    """Decode any audio file once to raw s16le 24kHz mono PCM."""
    res = subprocess.run(
        ["ffmpeg", "-y", "-loglevel", "error", "-i", str(path), "-f", "s16le", "-ar", str(SAMPLE_RATE), "-ac", "1", "pipe:1"],
        capture_output=True, check=True,
    )
    return res.stdout


def detect_speech_segments(pcm: bytes, noise: str, min_silence: float, min_clip: float) -> list[tuple[float, float]]:
    """Return [(start, end), ...] of non-silent segments over raw PCM via ffmpeg silencedetect."""
    total = len(pcm) / (SAMPLE_RATE * 2)
    res = subprocess.run(
        ["ffmpeg", "-f", "s16le", "-ar", str(SAMPLE_RATE), "-ac", "1", "-i", "pipe:0",
         "-af", f"silencedetect=noise={noise}:d={min_silence}", "-f", "null", "-"],
        input=pcm, capture_output=True, check=True,
    )
    stderr = res.stderr.decode(errors="replace")
    silences: list[tuple[float, float]] = []
    cur_start: float | None = None
    for line in stderr.splitlines():
        m_start = re.search(r"silence_start:\s*([0-9.]+)", line)
        m_end = re.search(r"silence_end:\s*([0-9.]+)", line)
        if m_start:
            cur_start = float(m_start.group(1))
        elif m_end:
            end_t = float(m_end.group(1))
            silences.append((cur_start if cur_start is not None else 0.0, end_t))
            cur_start = None
    if cur_start is not None:
        silences.append((cur_start, total))

    segments: list[tuple[float, float]] = []
    pos = 0.0
    for s_start, s_end in silences:
        if s_start - pos >= min_clip:
            segments.append((pos, s_start))
        pos = max(pos, s_end)
    if total - pos >= min_clip:
        segments.append((pos, total))
    return segments


def peak_normalize_s16le(pcm: bytes, target_ratio: float = 0.7) -> bytes:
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
    return array.array("h", (max(-32768, min(32767, int(s * scale))) for s in samples)).tobytes()


def export_pcm_slice(pcm: bytes, start: float, end: float, out_path: Path) -> None:
    """Slice raw PCM [start, end], normalize peak, and encode mono 24kHz 48kbps MP3."""
    i0 = max(0, int(start * SAMPLE_RATE)) * 2
    i1 = min(len(pcm), int(end * SAMPLE_RATE) * 2)
    chunk = peak_normalize_s16le(pcm[i0:i1])
    out_path.parent.mkdir(parents=True, exist_ok=True)
    tmp = out_path.with_suffix(".tmp.mp3")
    subprocess.run(
        ["ffmpeg", "-y", "-loglevel", "error", "-f", "s16le", "-ar", str(SAMPLE_RATE), "-ac", "1", "-i", "pipe:0",
         "-ac", "1", "-ar", str(SAMPLE_RATE), "-b:a", "48k", str(tmp)],
        input=chunk, check=True,
    )
    tmp.replace(out_path)


def load_batches() -> dict[str, dict]:
    batches = {}
    for path in BATCH_FILES:
        if path.exists():
            for b in json.loads(path.read_text(encoding="utf-8")):
                batches[b["name"]] = b
    return batches


def load_labels() -> dict[str, str]:
    labels = {}
    if MANIFEST.exists():
        for it in json.loads(MANIFEST.read_text(encoding="utf-8")):
            labels[it["id"]] = it["read"]
    if PRAY_MANIFEST.exists():
        for it in json.loads(PRAY_MANIFEST.read_text(encoding="utf-8")):
            labels[it["id"]] = it["title_id"]
    return labels


def main() -> None:
    parser = argparse.ArgumentParser(description="Split AI Studio batch audio into individual Iqro/Prayer MP3 clips.")
    parser.add_argument("batch", nargs="?", help="Batch name from tools/iqro_batches.json or tools/pray_batches.json")
    parser.add_argument("audio", nargs="?", type=Path, help="Path to downloaded audio file (.wav/.mp3/...)")
    parser.add_argument("--list", action="store_true", help="Show available batch names and prompts")
    parser.add_argument("--noise", default="-38dB", help="Silence threshold (default: -38dB)")
    parser.add_argument("--min-silence", type=float, default=0.25, help="Minimum pause duration in seconds (default: 0.25)")
    parser.add_argument("--min-clip", type=float, default=0.15, help="Ignore bursts shorter than this in seconds (default: 0.15)")
    parser.add_argument("--pad", type=float, default=0.04, help="Padding in seconds around each detected clip (default: 0.04)")
    args = parser.parse_args()

    batches = load_batches()
    if args.list:
        for name, b in batches.items():
            print(f"=== {name} ({len(b['ids'])} items) ===")
            print(b["prompt"])
            print()
        return

    if not args.batch or not args.audio:
        parser.error("Provide both <batch> and <audio>, or use --list")
    if args.batch not in batches:
        sys.exit(f"Unknown batch '{args.batch}'. Run with --list to see available batches.")
    if not args.audio.exists():
        sys.exit(f"Audio file not found: {args.audio}")
    if not shutil.which("ffmpeg"):
        sys.exit("Error: ffmpeg is required on PATH.")

    batch = batches[args.batch]
    labels = load_labels()
    out_dir = ROOT / batch["out_dir"] if batch.get("out_dir") else DEFAULT_OUT
    expected = len(batch["ids"])

    pcm = decode_to_pcm(args.audio)
    total_dur = len(pcm) / (SAMPLE_RATE * 2)

    if batch.get("single"):
        # For single multi-clause prayers, only trim outer edges and keep internal pauses intact.
        edges = detect_speech_segments(pcm, args.noise, 0.2, args.min_clip)
        s0 = edges[0][0] if edges else 0.0
        e0 = edges[-1][1] if edges else total_dur
        segments = [(s0, e0)]
        print(f"Batch {args.batch} (single clip): {s0:.2f}s - {e0:.2f}s ({e0 - s0:.2f}s)")
    else:
        segments = detect_speech_segments(pcm, args.noise, args.min_silence, args.min_clip)
        print(f"Batch {args.batch}: expected {expected} clips, detected {len(segments)} segments (total {total_dur:.2f}s)")
        for idx, (s, e) in enumerate(segments, 1):
            label = batch["ars"][idx - 1] if idx <= expected else "?"
            print(f"  [{idx:2d}] {s:6.2f}s - {e:6.2f}s ({e - s:.2f}s) -> {label}")
        if len(segments) != expected:
            sys.exit(
                f"\nCount mismatch ({len(segments)} != {expected}). No files written.\n"
                f"Try adjusting --min-silence (e.g. 0.18 or 0.35) or --noise (e.g. -32dB or -42dB)."
            )

    preview_dir = PREVIEW_DIR / args.batch
    preview_dir.mkdir(parents=True, exist_ok=True)
    for idx, (item_id, (s, e)) in enumerate(zip(batch["ids"], segments), 1):
        s_pad = max(0.0, s - args.pad)
        e_pad = min(total_dur, e + args.pad)
        dest = out_dir / f"{item_id}.mp3"
        export_pcm_slice(pcm, s_pad, e_pad, dest)
        slug = re.sub(r"[^a-z0-9]+", "_", labels.get(item_id, "item").lower()).strip("_") or "item"
        shutil.copy2(dest, preview_dir / f"{idx:02d}_{slug}.mp3")

    print(f"\nExported {expected} MP3(s) to {out_dir}")
    print(f"Readable previews saved to {preview_dir}")


if __name__ == "__main__":
    main()
