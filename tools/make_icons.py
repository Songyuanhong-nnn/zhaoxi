"""Zhaoxi v1.0.1 icon — "Solar Loop / 日环".

One bold open ring sweeps from lime to amber to coral: a day's cycle.
Inside it, a warm ivory check: one promise kept. Deep pine field, no fine details.
The same geometry is emitted at every Android density and as the brand master.
"""
from PIL import Image, ImageDraw, ImageFilter, ImageChops
import math, os

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "app", "src", "main", "res")
DIST = os.path.join(os.path.dirname(ROOT), "dist")
S = 1024
SS = 3


def mix(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(len(a)))


def stops(seq, t):
    t = max(0.0, min(1.0, t))
    for i in range(len(seq) - 1):
        a, ca = seq[i]
        b, cb = seq[i + 1]
        if a <= t <= b:
            return mix(ca, cb, (t - a) / (b - a) if b > a else 0)
    return seq[-1][1]


def make_background():
    img = Image.new("RGB", (S, S))
    px = img.load()
    top, mid, bot = (25, 68, 56), (18, 52, 43), (8, 26, 22)
    for y in range(S):
        base = stops([(0, top), (0.55, mid), (1, bot)], y / (S - 1))
        for x in range(S):
            g = max(0.0, 1 - math.hypot((x - S * 0.26) / (S * 0.68), (y - S * 0.16) / (S * 0.68)))
            h = max(0.0, 1 - math.hypot((x - S * 0.68) / (S * 0.60), (y - S * 0.78) / (S * 0.54)))
            r = base[0] + (255 - base[0]) * (g ** 2.0 * 0.12) + (221 - base[0]) * (h ** 2.6 * 0.08)
            gg = base[1] + (170 - base[1]) * (g ** 2.0 * 0.10) + (242 - base[1]) * (h ** 2.6 * 0.12)
            b = base[2] + (94 - base[2]) * (g ** 2.0 * 0.07) + (107 - base[2]) * (h ** 2.6 * 0.06)
            px[x, y] = (min(255, int(r)), min(255, int(gg)), min(255, int(b)))
    noise = Image.effect_noise((S, S), 9).convert("RGB")
    return Image.blend(img, ImageChops.soft_light(img, noise), 0.32).convert("RGBA")


def draw_mark(scale=1.0):
    K = SS
    size = S * K
    layer = Image.new("RGBA", (size, size), (0, 0, 0, 0))

    def pt(x, y):
        return ((512 + (x - 512) * scale) * K, (512 + (y - 512) * scale) * K)

    cx, cy = 512, 524
    r = 286 * scale
    sw = 76 * scale
    a0, a1 = -58, 266
    glow = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    gd = ImageDraw.Draw(glow)
    gx, gy = pt(cx, cy)
    gr = (r + sw / 2) * K
    gd.ellipse([gx - gr, gy - gr, gx + gr, gy + gr], outline=(221, 242, 107, 90), width=max(1, int(sw * K * 1.5)))
    layer.alpha_composite(glow.filter(ImageFilter.GaussianBlur(32 * K)))

    d = ImageDraw.Draw(layer)
    n = 240
    ring_stops = [(0.0, (238, 255, 134)), (0.38, (221, 242, 107)), (0.70, (255, 220, 92)), (1.0, (255, 168, 94))]
    rad = sw / 2 * K
    for i in range(n):
        t = i / (n - 1)
        ang = math.radians(a0 + (a1 - a0) * t)
        x = cx + r * math.cos(ang)
        y = cy + r * math.sin(ang)
        px_, py_ = pt(x, y)
        d.ellipse([px_ - rad, py_ - rad, px_ + rad, py_ + rad], fill=stops(ring_stops, t) + (255,))

    rim = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    rd = ImageDraw.Draw(rim)
    for i in range(150):
        t = i / 149
        ang = math.radians(-48 + (298) * t)
        rr = r - 18 * scale
        x0, y0 = pt(cx + rr * math.cos(ang), cy + rr * math.sin(ang))
        q = max(2, int(3.2 * K))
        alpha = int(95 * max(0.0, math.sin(math.pi * t)) * (0.65 + 0.35 * math.sin(ang + 0.4) ** 2))
        rd.ellipse([x0 - q, y0 - q, x0 + q, y0 + q], fill=(255, 255, 244, alpha))
    layer.alpha_composite(rim.filter(ImageFilter.GaussianBlur(1.8 * K)))

    p0, p1, p2 = (366, 532), (466, 632), (672, 396)

    def check_point(t):
        if t < 0.36:
            u = t / 0.36
            return (p0[0] + (p1[0] - p0[0]) * u, p0[1] + (p1[1] - p0[1]) * u)
        u = (t - 0.36) / 0.64
        return (p1[0] + (p2[0] - p1[0]) * u, p1[1] + (p2[1] - p1[1]) * u)

    cw = 78 * scale * K
    shadow = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    sd = ImageDraw.Draw(shadow)
    for i in range(240):
        px_, py_ = pt(*check_point(i / 239))
        py_ += 10 * scale * K
        sd.ellipse([px_ - cw / 2, py_ - cw / 2, px_ + cw / 2, py_ + cw / 2], fill=(0, 12, 9, 125))
    layer.alpha_composite(shadow.filter(ImageFilter.GaussianBlur(12 * K)))

    chk = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    cd = ImageDraw.Draw(chk)
    for i in range(300):
        t = i / 299
        px_, py_ = pt(*check_point(t))
        col = stops([(0, (255, 251, 235)), (0.5, (248, 246, 216)), (1, (255, 242, 164))], t)
        cd.ellipse([px_ - cw / 2, py_ - cw / 2, px_ + cw / 2, py_ + cw / 2], fill=col + (255,))
    layer.alpha_composite(chk)
    return layer.resize((S, S), Image.LANCZOS)


def rounded_mask(size, radius):
    m = Image.new("L", (size, size), 0)
    ImageDraw.Draw(m).rounded_rectangle([0, 0, size - 1, size - 1], radius=radius, fill=255)
    return m


def main():
    bg = make_background()
    mark = draw_mark(1.0)
    full = bg.copy()
    full.alpha_composite(mark)
    fg = draw_mark(0.94)
    os.makedirs(os.path.join(RES, "drawable-nodpi"), exist_ok=True)
    bg.convert("RGB").save(os.path.join(RES, "drawable-nodpi", "ic_launcher_bg.png"))
    fg.save(os.path.join(RES, "drawable-nodpi", "ic_launcher_fg.png"))
    full.convert("RGB").save(os.path.join(RES, "drawable-nodpi", "ic_launcher_full.png"))

    sizes = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
    for dens, px in sizes.items():
        folder = os.path.join(RES, "mipmap-" + dens)
        os.makedirs(folder, exist_ok=True)
        big = full.resize((px * 4, px * 4), Image.LANCZOS)
        sq = big.copy(); sq.putalpha(rounded_mask(px * 4, int(px * 4 * 0.235)))
        sq.resize((px, px), Image.LANCZOS).save(os.path.join(folder, "ic_launcher.png"))
        rm = Image.new("L", (px * 4, px * 4), 0)
        ImageDraw.Draw(rm).ellipse([0, 0, px * 4 - 1, px * 4 - 1], fill=255)
        rnd = big.copy(); rnd.putalpha(rm)
        rnd.resize((px, px), Image.LANCZOS).save(os.path.join(folder, "ic_launcher_round.png"))

    ad = os.path.join(RES, "mipmap-anydpi-v26")
    os.makedirs(ad, exist_ok=True)
    xml = '<?xml version="1.0" encoding="utf-8"?>\n<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n    <background android:drawable="@drawable/ic_launcher_bg" />\n    <foreground android:drawable="@drawable/ic_launcher_fg" />\n</adaptive-icon>\n'
    for name in ("ic_launcher.xml", "ic_launcher_round.xml"):
        open(os.path.join(ad, name), "w", encoding="utf-8").write(xml)

    os.makedirs(os.path.join(DIST, "cover"), exist_ok=True)
    brand = full.resize((1024, 1024), Image.LANCZOS)
    brand.putalpha(rounded_mask(1024, 234))
    brand.save(os.path.join(DIST, "cover", "app-icon-1024.png"))
    brand.resize((512, 512), Image.LANCZOS).save(os.path.join(DIST, "app-icon-512.png"))
    docs_img = os.path.join(ROOT, "docs", "assets", "img")
    os.makedirs(docs_img, exist_ok=True)
    brand.resize((512, 512), Image.LANCZOS).save(os.path.join(docs_img, "icon-512.png"))
    print("Solar Loop icon written for v1.0.1")


if __name__ == "__main__":
    main()
