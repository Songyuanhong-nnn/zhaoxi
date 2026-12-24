"""Zhaoxi v1.0.1 brand covers — warm editorial paper + pine gallery + real app UI.

16:9 (1920x1080) and 1:1 (1080x1080). The right-hand gallery uses the real
v1.0.1 Home screenshot, the new Solar Loop mark and the product's own palette.
"""
from PIL import Image, ImageDraw, ImageFilter, ImageFont, ImageChops, ImageOps
import math, os, random

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DIST = os.path.join(os.path.dirname(ROOT), "dist")
OUT = os.path.join(DIST, "cover")
FONTS = r"C:\Windows\Fonts"
SCREEN = os.path.join(os.path.dirname(ROOT), "dist", "_v101", "17-home-completed.png")
ICON = os.path.join(OUT, "app-icon-1024.png")

PAPER = (247, 244, 236)
INK = (20, 35, 29)
SOFT = (86, 101, 94)
FAINT = (143, 152, 146)
LIME = (221, 242, 107)
CORAL = (255, 107, 74)
PINE = (18, 52, 43)
WHITE = (255, 255, 255)


def font(name, size):
    return ImageFont.truetype(os.path.join(FONTS, name), size)

def cn_bold(size): return font("msyhbd.ttc", size)
def cn(size): return font("msyh.ttc", size)
def cn_light(size): return font("msyhl.ttc", size)
def en_serif(size, bold=False): return font("georgiab.ttf" if bold else "georgia.ttf", size)
def en(size, bold=False): return font("segoeuib.ttf" if bold else "segoeui.ttf", size)


def lerp(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(len(a)))


def paper_canvas(w, h, glow_a=(0.62, 0.10), glow_b=(0.05, 0.92)):
    base = Image.new("RGBA", (w, h), PAPER + (255,))
    px = base.load()
    # quiet ambient light: apricot upper-left, lime lower-right; still reads as paper
    for y in range(h):
        for x in range(w):
            r, g, b = PAPER
            d1 = math.hypot((x - w * glow_a[0]) / (w * 0.60), (y - h * glow_a[1]) / (h * 0.72))
            ga = max(0.0, 1 - d1) ** 2
            d2 = math.hypot((x - w * glow_b[0]) / (w * 0.52), (y - h * glow_b[1]) / (h * 0.64))
            gb = max(0.0, 1 - d2) ** 2.2
            r = r + (255 - r) * 0.55 * ga + (LIME[0] - r) * 0.22 * gb
            g = g + (160 - g) * 0.16 * ga + (LIME[1] - g) * 0.24 * gb
            b = b + (92 - b) * 0.07 * ga + (LIME[2] - b) * 0.18 * gb
            px[x, y] = (int(r), int(g), int(b), 255)
    return base


def grain(img, amount=0.045):
    rgb = img.convert("RGB")
    n = Image.effect_noise(rgb.size, 11).convert("RGB")
    return Image.blend(rgb, ImageChops.soft_light(rgb, n), amount).convert("RGBA")


def draw_phone(canvas, box_left, box_top, screen_w, radius=34, bezel=15, crop_top=74, crop_bottom=130):
    """Paste real v1.0.1 Home screenshot into a soft-black phone frame."""
    src = Image.open(SCREEN).convert("RGB")
    w, h = src.size
    src = src.crop((0, crop_top, w, h - crop_bottom))
    inner_h = round(screen_w * src.height / src.width)
    inner = src.resize((screen_w, inner_h), Image.LANCZOS)
    # Extend the app's own paper gradient into a clean top inset instead of clipping the status bar.
    pad_top = max(10, round(screen_w * 0.050))
    target_h = inner_h + pad_top
    screen = Image.new("RGB", (screen_w, target_h))
    bar = inner.crop((0, 0, screen_w, 1)).resize((screen_w, pad_top))
    screen.paste(bar, (0, 0))
    screen.paste(inner, (0, pad_top))
    screen = screen.convert("RGBA")
    mask = Image.new("L", screen.size, 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, screen.width - 1, screen.height - 1], radius=radius, fill=255)
    screen.putalpha(mask)
    fw, fh = screen_w + bezel * 2, target_h + bezel * 2
    left = box_left + bezel
    top = box_top + bezel

    # generous tinted shadow below the phone
    sh = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
    sd = ImageDraw.Draw(sh)
    sd.rounded_rectangle([box_left + 6, box_top + 28, box_left + fw - 6, box_top + fh + 28], radius=radius + bezel, fill=(0, 10, 7, 165))
    canvas.alpha_composite(sh.filter(ImageFilter.GaussianBlur(38)))

    # frame gradient, polished rim, inner shadow
    frame = Image.new("RGBA", (fw, fh), (0, 0, 0, 0))
    fp = frame.load()
    for y in range(fh):
        t = y / (fh - 1)
        c = lerp((25, 37, 33), (7, 16, 14), t)
        for x in range(fw):
            fp[x, y] = c + (255,)
    fm = Image.new("L", (fw, fh), 0)
    ImageDraw.Draw(fm).rounded_rectangle([0, 0, fw - 1, fh - 1], radius=radius + bezel, fill=255)
    frame.putalpha(fm)
    canvas.alpha_composite(frame, (box_left, box_top))
    rim = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
    rd = ImageDraw.Draw(rim)
    rd.rounded_rectangle([box_left + 1, box_top + 1, box_left + fw - 1, box_top + fh - 1], radius=radius + bezel - 1, outline=(255, 255, 255, 46), width=2)
    canvas.alpha_composite(rim)
    canvas.alpha_composite(screen, (left, top))
    # thin screen highlight
    gl = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
    gd = ImageDraw.Draw(gl)
    gd.rounded_rectangle([left + 1, top + 1, left + screen_w - 2, top + target_h - 2], radius=radius - 1, outline=(255, 255, 255, 28), width=2)
    canvas.alpha_composite(gl)
    return (box_left, box_top, fw, fh)


def pine_gallery(canvas, x, y, w, h, radius, screen_w):
    mask = Image.new("L", (w, h), 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, w - 1, h - 1], radius=radius, fill=255)
    grad = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    gp = grad.load()
    for yy in range(h):
        t = yy / (h - 1)
        col = lerp((27, 76, 63), (7, 29, 24), t)
        for xx in range(w):
            u = xx / (w - 1)
            # slight warm-bright shift at upper-left, deeper ink lower-right
            gp[xx, yy] = (int(col[0] + 7 * (1 - u) * (1 - t)), int(col[1] + 11 * (1 - u) * (1 - t)), int(col[2] + 6 * (1 - u) * (1 - t)), 255)
    # soft sunrise glow behind the phone
    glow = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    gd = ImageDraw.Draw(glow)
    gd.ellipse([int(w * 0.40), int(-h * 0.14), int(w * 1.22), int(h * 0.52)], fill=(255, 157, 94, 112))
    gd.ellipse([int(-w * 0.28), int(h * 0.50), int(w * 0.47), int(h * 1.16)], fill=(221, 242, 107, 56))
    glow = glow.filter(ImageFilter.GaussianBlur(100))
    grad.alpha_composite(glow)
    # keep glows inside the rounded gallery
    grad.putalpha(mask)

    # faint concentric rings behind phone (day cycles motif, very quiet)
    ring = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    rdraw = ImageDraw.Draw(ring)
    ccx, ccy = w // 2, int(h * 0.49)
    for rr in (min(w, h) * 0.35, min(w, h) * 0.43):
        rdraw.ellipse([ccx - rr, ccy - rr, ccx + rr, ccy + rr], outline=(247, 244, 236, 20), width=2)
    grad.alpha_composite(ring)
    # rounded gallery sits on paper with a soft shadow
    sh = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
    ImageDraw.Draw(sh).rounded_rectangle([x + 8, y + 22, x + w - 8, y + h + 22], radius=radius, fill=(20, 35, 29, 80))
    canvas.alpha_composite(sh.filter(ImageFilter.GaussianBlur(30)))
    canvas.alpha_composite(grad, (x, y))
    # crisp hairline rim
    rim = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
    ImageDraw.Draw(rim).rounded_rectangle([x + 1, y + 1, x + w - 2, y + h - 2], radius=radius - 1, outline=(255, 255, 255, 26), width=2)
    canvas.alpha_composite(rim)

    # gallery metadata (outside the phone footprint)
    d = ImageDraw.Draw(canvas)
    lab = en("segoeuib.ttf", 16) if False else en(16, True)
    # manually spaced micro caps
    def caps(text, fnt, tracking=2):
        cx = 0
        for ch in text:
            cx += d.textlength(ch, font=fnt) + tracking
        return cx - tracking
    title = "SOLAR LOOP"
    d.text((x + 45, y + 46), title, font=lab, fill=(247, 244, 236, 170))
    d.ellipse([x + 45 + caps(title, lab) + 14, y + 54, x + 45 + caps(title, lab) + 23, y + 63], fill=CORAL + (255,))
    ver = "v1.0.1"
    d.text((x + w - 45 - d.textlength(ver, font=en(22, True)), y + 43), ver, font=en(22, True), fill=LIME + (255,))
    # phone geometry (matches draw_phone: inner crop + paper top inset + bezel)
    fw = screen_w + 30
    inner_h = round(screen_w * (2400 - 74 - 130) / 1080)
    target_h = inner_h + max(10, round(screen_w * 0.050)) + 30
    box_left = x + (w - fw) // 2
    box_top = y + (h - target_h) // 2 + 4
    draw_phone(canvas, box_left, box_top, screen_w, radius=34, bezel=15)


def brand_lockup(canvas, x, y, icon_px, name_px, sub_px, right_x=None):
    icon = Image.open(ICON).convert("RGBA").resize((icon_px, icon_px), Image.LANCZOS)
    canvas.alpha_composite(icon, (x, y))
    d = ImageDraw.Draw(canvas)
    nx = x + icon_px + int(icon_px * 0.28)
    d.text((nx, y + int(icon_px * 0.02)), "朝夕", font=cn_bold(name_px), fill=INK)
    d.text((nx + 3, y + int(icon_px * 0.72)), "ZHAOXI  ·  DAILY RITUAL", font=en(sub_px, True), fill=SOFT)


def pill(draw, text, x, y, fnt, dot, pad_x=22, h=58):
    tw = draw.textlength(text, font=fnt)
    w = int(tw + pad_x * 2 + 22)
    fill = lerp(PAPER, WHITE, 0.74)
    draw.rounded_rectangle([x, y, x + w, y + h], radius=h // 2, fill=fill[:3] + (255,), outline=(227, 221, 205, 255), width=2)
    r = 6
    cy = y + h // 2
    draw.ellipse([x + pad_x, cy - r, x + pad_x + 2 * r, cy + r], fill=dot + (255,))
    draw.text((x + pad_x + 20, y + (h - fnt.size) // 2 - 4), text, font=fnt, fill=INK)
    return w


def cover_wide():
    W, H = 1920, 1080
    canvas = paper_canvas(W, H)
    # gallery panel on the right
    pine_gallery(canvas, 1088, 60, 772, 960, 106, 404)
    d = ImageDraw.Draw(canvas)
    brand_lockup(canvas, 116, 86, 102, 50, 17)
    # version + release tag
    tagfont = cn_bold(25)
    tag = "v1.0.1  正式版"
    tw = d.textlength(tag, font=tagfont)
    d.rounded_rectangle([116, 238, 116 + int(tw) + 46, 286], radius=24, fill=CORAL + (255,))
    d.text((139, 248), tag, font=tagfont, fill=WHITE)
    d.text((116 + int(tw) + 70, 250), "全新日环标记  /  启动动画  /  应用内更新", font=cn(25), fill=SOFT)
    # headline
    hf = cn_bold(132)
    d.text((115, 315), "把今天，", font=hf, fill=INK)
    # lime highlighter behind second line
    hl = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    hd = ImageDraw.Draw(hl)
    hb = d.textbbox((115, 464), "安顿好。", font=hf)
    hd.rounded_rectangle([hb[0] - 10, hb[1] + int((hb[3] - hb[1]) * 0.56), hb[2] + 6, hb[3] + 2], radius=14, fill=LIME + (255,))
    hl = hl.rotate(-0.55, resample=Image.BICUBIC, center=(115, 500))
    canvas.alpha_composite(hl)
    d = ImageDraw.Draw(canvas)
    d.text((115, 464), "安顿好。", font=hf, fill=INK)
    # supporting copy
    d.text((116, 656), "给重要的事一个位置，给坚持的事一个日历。", font=cn(35), fill=(62, 78, 70))
    # feature chips
    ff = cn(25)
    xx = 116
    for label, col in [("一句话拆解", (108, 99, 255)), ("4×4 习惯日历", (14, 155, 130)), ("12 枚坚持徽章", (232, 148, 40)), ("GitHub 应用内更新", CORAL)]:
        w = pill(d, label, xx, 740, ff, col, pad_x=20, h=56)
        xx += w + 12
    # footer facts
    d.line([(116, 908), (1032, 908)], fill=(215, 208, 192), width=2)
    d.text((116, 936), "朝夕 Zhaoxi", font=cn_bold(29), fill=INK)
    d.text((336, 940), "Android 8.0+   ·   离线优先   ·   v1.0.1  /  3.5 MB", font=cn(24), fill=SOFT)
    d.text((116, 1000), "github.com/Songyuanhong-nnn/zhaoxi", font=en(21), fill=FAINT)
    out = grain(canvas).convert("RGB")
    out.save(os.path.join(OUT, "zhaoxi-cover-16x9.png"), optimize=True)
    out.save(os.path.join(OUT, "cover-16x9.jpg"), quality=92, optimize=True, progressive=True)
    return out


def cover_square():
    W = H = 1080
    canvas = paper_canvas(W, H, glow_a=(0.18, 0.03), glow_b=(0.97, 0.92))
    pine_gallery(canvas, 711, 188, 313, 650, 86, 224)
    d = ImageDraw.Draw(canvas)
    brand_lockup(canvas, 64, 58, 80, 38, 13)
    # small issue label top right above panel
    tagfont = cn_bold(22)
    tag = "v1.0.1"
    tw = d.textlength(tag, font=en(24, True))
    d.text((960 - tw, 80), tag, font=en(24, True), fill=CORAL)
    # headline
    hf = cn_bold(112)
    d.text((63, 206), "把今天，", font=hf, fill=INK)
    hl = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    hb = d.textbbox((63, 334), "安顿好。", font=hf)
    hd = ImageDraw.Draw(hl)
    hd.rounded_rectangle([hb[0] - 9, hb[1] + int((hb[3] - hb[1]) * 0.57), hb[2] + 5, hb[3] + 2], radius=12, fill=LIME + (255,))
    hl = hl.rotate(-0.55, resample=Image.BICUBIC, center=(64, 370))
    canvas.alpha_composite(hl)
    d = ImageDraw.Draw(canvas)
    d.text((63, 334), "安顿好。", font=hf, fill=INK)
    # supporting copy, constrained to left editorial column
    d.text((64, 517), "给重要的事一个位置，", font=cn(29), fill=(62, 78, 70))
    d.text((64, 562), "给坚持的事一个日历。", font=cn(29), fill=(62, 78, 70))
    # feature chips in two balanced rows, left of the gallery
    ff = cn(22)
    xx = 64
    for label, col in [("一句话拆解", (108, 99, 255)), ("4×4 习惯日历", (14, 155, 130))]:
        w = pill(d, label, xx, 654, ff, col, pad_x=18, h=52)
        xx += w + 11
    xx = 64
    for label, col in [("12 枚坚持徽章", (232, 148, 40)), ("GitHub 应用内更新", CORAL)]:
        w = pill(d, label, xx, 719, ff, col, pad_x=18, h=52)
        xx += w + 11
    # footer
    d.line([(64, 885), (1016, 885)], fill=(215, 208, 192), width=2)
    d.text((64, 915), "朝夕 Zhaoxi", font=cn_bold(28), fill=INK)
    d.text((314, 918), "Android 8.0+   ·   离线优先   ·   数据只在本机", font=cn(23), fill=SOFT)
    d.text((64, 984), "github.com/Songyuanhong-nnn/zhaoxi", font=en(20), fill=FAINT)
    out = grain(canvas).convert("RGB")
    out.save(os.path.join(OUT, "zhaoxi-cover-1x1.png"), optimize=True)
    out.save(os.path.join(OUT, "cover-1x1.jpg"), quality=92, optimize=True, progressive=True)
    return out


def main():
    os.makedirs(OUT, exist_ok=True)
    wide = cover_wide()
    square = cover_square()
    print("covers written", wide.size, square.size)


if __name__ == "__main__":
    main()
