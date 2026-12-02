"""Generate the preset backgrounds for the Quran widget (soft gradients with blurred colour glows).

Run after editing:  python3 tools/gen_backgrounds.py
"""
import random
from pathlib import Path
from PIL import Image, ImageDraw, ImageFilter

OUT = Path(__file__).resolve().parent.parent / "app/src/main/res/drawable-nodpi"
W, H = 900, 500  # landscape; widgets crop it to their own shape


def hexc(h):
    return tuple(int(h[i:i + 2], 16) for i in (1, 3, 5))


def make(name, stops, blobs, seed):
    base = Image.new("RGB", (W, H))
    d = ImageDraw.Draw(base)
    stops = [(p, hexc(c)) for p, c in stops]
    for x in range(W):  # diagonal-ish: blend along x with a little y in the blobs
        t = x / (W - 1)
        for (p0, c0), (p1, c1) in zip(stops, stops[1:]):
            if p0 <= t <= p1:
                k = (t - p0) / (p1 - p0)
                d.line([(x, 0), (x, H)], fill=tuple(int(c0[i] + (c1[i] - c0[i]) * k) for i in range(3)))
                break
    img = base.convert("RGBA")
    for x, y, r, c, a in blobs:
        layer = Image.new("RGBA", (W, H), hexc(c) + (0,))
        ImageDraw.Draw(layer).ellipse([x - r, y - r, x + r, y + r], fill=hexc(c) + (a,))
        img = Image.alpha_composite(img, layer.filter(ImageFilter.GaussianBlur(r * 0.6)))
    random.seed(seed)
    noise = Image.effect_noise((W, H), 20).convert("RGB")
    Image.blend(img.convert("RGB"), noise, 0.025).save(OUT / f"qbg_{name}.jpg", quality=88)


OUT.mkdir(parents=True, exist_ok=True)
make("aurora", [(0, "#1B1446"), (0.55, "#173A55"), (1, "#0D3A3E")],
     [(170, 120, 230, "#6A55E0", 170), (700, 380, 260, "#1AA3A8", 150), (480, 60, 180, "#3B63E8", 130)], 1)
make("dawn", [(0, "#9CB8E8"), (0.5, "#D9A9C6"), (1, "#E8B98C")],
     [(150, 120, 230, "#7FA6E0", 150), (650, 380, 260, "#D98AAE", 140), (780, 90, 180, "#E0A35F", 120)], 2)
make("sunset", [(0, "#3A1A4A"), (0.5, "#8A3355"), (1, "#C7623A")],
     [(160, 380, 240, "#5A2A80", 160), (620, 120, 240, "#E07A4A", 150), (820, 420, 200, "#F2B05A", 120)], 3)
make("ocean", [(0, "#0A1E3A"), (0.5, "#0E4570"), (1, "#0F6E8A")],
     [(200, 380, 250, "#1E5BB0", 150), (720, 120, 240, "#2AB3C9", 140), (450, 450, 200, "#0B2A55", 160)], 4)
make("forest", [(0, "#0F2A22"), (0.5, "#1D4A3A"), (1, "#355E3B")],
     [(180, 120, 230, "#2E7D5B", 150), (700, 400, 250, "#7AA35A", 120), (520, 60, 180, "#1A5F55", 130)], 5)
print("ok")
