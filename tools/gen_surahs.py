"""Generate app/src/main/assets/surahs.json: the 114 surahs' names, English meanings, place and verse count.

Names, English meanings, place and verse counts come from quran.com's /chapters response saved in
tools/quran_chapters.json.

Run after editing:  python3 tools/gen_surahs.py
"""
import json
from pathlib import Path

HERE = Path(__file__).resolve().parent
OUT = HERE.parent / "app/src/main/assets/surahs.json"

chapters = json.loads((HERE / "quran_chapters.json").read_text())["chapters"]
assert len(chapters) == 114
out = [dict(n=c["id"], latin=c["name_simple"], ar=c["name_arabic"], en=c["translated_name"]["name"],
            place=c["revelation_place"], verses=c["verses_count"]) for c in chapters]
OUT.parent.mkdir(parents=True, exist_ok=True)
OUT.write_text(json.dumps(out, ensure_ascii=False, separators=(",", ":")))
print(OUT, len(out))
