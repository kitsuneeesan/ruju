"""Generate app/src/main/assets/juzamma/{1,78..114}.json: Al-Fatihah and Juz Amma text in the same slim format as Quran.surah().

Fetched with curl from quran.com (Python's urllib is refused with 403). Same calls as Quran.kt:
Uthmani words + transliteration per verse, with both translations the app offers:
"id" = Indonesian, id 33 (Kementerian Agama); "en" = English, id 20 (Saheeh International).

Run:  python3 tools/gen_juzamma.py          (all of them)
      python3 tools/gen_juzamma.py 1 112    (just these surahs)
"""
import json
import re
import subprocess
import sys
from pathlib import Path

API = "https://api.quran.com/api/v4"
OUT = Path(__file__).resolve().parent.parent / "app/src/main/assets/juzamma"
COUNTS = {}  # filled from tools/quran_chapters.json
for c in json.loads((Path(__file__).resolve().parent / "quran_chapters.json").read_text())["chapters"]:
    COUNTS[c["id"]] = c["verses_count"]


def get(url):
    return json.loads(subprocess.run(["curl", "-sSf", url], capture_output=True, text=True, check=True).stdout)


def plain(html):
    return re.sub(r"<[^>]+>", "", re.sub(r"<sup[^>]*>.*?</sup>", "", html)).strip()


OUT.mkdir(parents=True, exist_ok=True)
for n in [int(a) for a in sys.argv[1:]] or [1, *range(78, 115)]:
    chapter = get(f"{API}/chapters/{n}?language=id")["chapter"]
    ayat, page = [], 1
    while page:
        res = get(f"{API}/verses/by_chapter/{n}?language=id&words=true&word_fields=text_uthmani&translations=33,20&per_page=50&page={page}")
        for v in res["verses"]:
            w = []
            for word in v["words"]:
                if word.get("char_type_name") != "word":
                    continue
                latin = (word.get("transliteration") or {}).get("text") or ""
                w.append([word["text_uthmani"], "" if latin == "null" else latin])
            tr = {t["resource_id"]: plain(t["text"]) for t in v["translations"]}
            ayat.append({"w": w, "id": tr[33], "en": tr[20]})
        page = res["pagination"].get("next_page")
    assert len(ayat) == COUNTS[n], (n, len(ayat))
    slim = {"nomor": n, "namaLatin": chapter["name_simple"], "arti": chapter["translated_name"]["name"], "ayat": ayat}
    (OUT / f"{n}.json").write_text(json.dumps(slim, ensure_ascii=False, separators=(",", ":")))
    print(n, chapter["name_simple"], len(ayat))
