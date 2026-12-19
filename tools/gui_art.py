#!/usr/bin/env python3
"""
Detailed GUI + HUD art for the Underground Artists pack.

  * menu_image()/trust_image(): 176x222 themed inventory backgrounds (drawn on a 256x256 sheet)

Called by generate_pack.py. Needs Pillow.
"""
import math, os, random
from PIL import Image, ImageDraw, ImageFilter, ImageFont

FONT_FILE = os.path.join(os.path.dirname(os.path.abspath(__file__)), "fonts", "Silkscreen-Regular.ttf")
W, H = 176, 222


def font(size): return ImageFont.truetype(FONT_FILE, size)
def mix(a, b, t): return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3))
def dark(c, f): return tuple(int(v * f) for v in c)
def light(c, t): return mix(c, (255, 255, 255), t)
def clamp(v): return max(0, min(255, int(v)))


# ===================================================================== MENUS
def _base(accent, seed):
    img = Image.new("RGBA", (256, 256), (0, 0, 0, 0))
    px = img.load()
    rnd = random.Random(seed)
    for y in range(H):
        for x in range(W):
            c = mix((38, 31, 52), (15, 13, 22), y / H)
            dx, dy = (x - W / 2) / (W / 2), (y - H / 2) / (H / 2)
            c = mix(c, (7, 6, 11), min(1.0, (dx * dx + dy * dy) * 0.5) * 0.65)
            g = max(0.0, 1 - math.hypot(x - 88, y - 34) / 95)
            c = mix(c, accent, g * 0.13)
            n = rnd.randint(-3, 3)
            px[x, y] = (clamp(c[0] + n), clamp(c[1] + n), clamp(c[2] + n), 255)
    return img


def _layer():
    layer = Image.new("RGBA", (256, 256), (0, 0, 0, 0))
    return layer, ImageDraw.Draw(layer)


def _composite(img, layer):
    clip = layer.crop((0, 0, W, H))
    img.alpha_composite(clip, (0, 0))


def _glow(img, draw_fn, radius=2.2, region=None):
    layer, d = _layer()
    draw_fn(d)
    layer = layer.filter(ImageFilter.GaussianBlur(radius))
    _composite(img, layer)


def _motif(img, key, accent):
    layer, d = _layer()
    rnd = random.Random(key)
    A = lambda a: accent + (a,)
    if key == "che":  # flames licking up from the bottom of the content area
        for x in range(4, W, 11):
            h = rnd.randint(16, 40)
            pts = [(x, 130), (x - 5, 130 - h * .45), (x - 2, 130 - h * .7), (x, 130 - h), (x + 2, 130 - h * .65), (x + 6, 130 - h * .4), (x + 5, 130)]
            d.polygon(pts, fill=A(40))
            d.polygon([(x, 130), (x - 2, 130 - h * .35), (x, 130 - h * .55), (x + 2, 130 - h * .3), (x + 2, 130)], fill=light(accent, .5) + (34,))
    elif key == "nine_vicious":  # crosshair rings + hatch bars
        cx, cy = 88, 74
        for r in (64, 48, 32, 16):
            d.ellipse([cx - r, cy - r, cx + r, cy + r], outline=A(36), width=2)
        d.line([(cx - 76, cy), (cx + 76, cy)], fill=A(34), width=1)
        d.line([(cx, cy - 76), (cx, cy + 76)], fill=A(34), width=1)
        for i in range(0, 150, 8):
            d.line([(6 + i, 126), (26 + i, 106)], fill=A(18), width=2)
    elif key == "pretti_fun":  # confetti
        cols = [(255, 105, 180), (120, 220, 255), (255, 235, 120), (190, 150, 255), (140, 255, 190)]
        for _ in range(70):
            x, y = rnd.randint(6, W - 8), rnd.randint(20, 130)
            c = rnd.choice(cols)
            if rnd.random() < .5:
                d.rectangle([x, y, x + rnd.randint(1, 3), y + rnd.randint(1, 3)], fill=c + (70,))
            else:
                d.ellipse([x, y, x + 2, y + 2], fill=c + (80,))
    elif key == "nettspend":  # soft clouds
        for (cx, cy, s) in ((30, 44, 1.0), (144, 38, 1.2), (56, 104, 1.3), (150, 98, .9), (98, 70, .8)):
            for (ox, oy, r) in ((-14, 4, 11), (0, -4, 15), (15, 3, 12), (0, 6, 12)):
                d.ellipse([cx + ox * s - r * s, cy + oy * s - r * s, cx + ox * s + r * s, cy + oy * s + r * s], fill=A(26))
    elif key == "osamason":  # lightning
        for (bx, by, s) in ((26, 30, 1.0), (118, 40, 1.2), (84, 86, .9)):
            pts = [(bx + 12 * s, by), (bx, by + 22 * s), (bx + 7 * s, by + 22 * s), (bx + 2 * s, by + 46 * s), (bx + 20 * s, by + 16 * s), (bx + 12 * s, by + 16 * s)]
            d.polygon(pts, fill=A(40))
    elif key == "xaviersobased":  # stars / sparkles
        for _ in range(42):
            x, y = rnd.randint(6, W - 8), rnd.randint(20, 130)
            r = rnd.choice((1, 1, 2, 2, 3))
            d.line([(x - r, y), (x + r, y)], fill=A(95)); d.line([(x, y - r), (x, y + r)], fill=A(95))
        for (x, y) in ((24, 40), (150, 56), (60, 112), (128, 118)):
            d.polygon([(x, y - 7), (x + 2, y - 2), (x + 7, y), (x + 2, y + 2), (x, y + 7), (x - 2, y + 2), (x - 7, y), (x - 2, y - 2)], fill=A(46))
    elif key == "glokk40":  # bullet trails + sparks
        for _ in range(16):
            x, y = rnd.randint(10, W - 30), rnd.randint(34, 130)
            L = rnd.randint(10, 24)
            d.line([(x, y), (x + L, y - L)], fill=A(46), width=1)
            d.ellipse([x + L - 1, y - L - 1, x + L + 1, y - L + 1], fill=A(110))
    elif key == "bleood":  # blood drips from the header
        for x in range(8, W - 6, 8):
            L = rnd.randint(8, 46)
            d.rectangle([x, 15, x + 1, 15 + L], fill=A(72))
            d.ellipse([x - 1, 15 + L - 1, x + 2, 15 + L + 3], fill=A(88))
    elif key == "trust":  # network of linked nodes
        nodes = [(rnd.randint(12, W - 12), rnd.randint(24, 128)) for _ in range(16)]
        for i, a in enumerate(nodes):
            for b in nodes[i + 1:]:
                if math.hypot(a[0] - b[0], a[1] - b[1]) < 46:
                    d.line([a, b], fill=A(30))
        for (x, y) in nodes:
            d.ellipse([x - 3, y - 3, x + 3, y + 3], outline=A(60))
            d.ellipse([x - 1, y - 1, x + 1, y + 1], fill=A(90))
    _composite(img, layer)


def _frame(img, accent):
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, W - 1, H - 1], outline=(5, 4, 8))
    d.rectangle([1, 1, W - 2, H - 2], outline=accent)
    d.rectangle([2, 2, W - 3, H - 3], outline=dark(accent, .45))
    d.rectangle([3, 3, W - 4, H - 4], outline=dark(accent, .18))
    br = light(accent, .55)
    for (x0, y0, sx, sy) in ((2, 2, 1, 1), (W - 3, 2, -1, 1), (2, H - 3, 1, -1), (W - 3, H - 3, -1, -1)):
        d.line([(x0, y0), (x0 + sx * 9, y0)], fill=br)
        d.line([(x0, y0), (x0, y0 + sy * 9)], fill=br)
        xa, xb = sorted((x0 + sx * 3, x0 + sx * 4))
        ya, yb = sorted((y0 + sy * 3, y0 + sy * 4))
        d.rectangle([xa, ya, xb, yb], fill=accent)
    for (cx, cy) in ((0, 0), (W - 1, 0), (0, H - 1), (W - 1, H - 1)):
        d.point((cx, cy), fill=(0, 0, 0, 0))
    for y in (H // 2 - 22, H // 2 + 22):  # edge diamonds
        for x in (1, W - 2):
            d.polygon([(x, y - 3), (x + 2, y), (x, y + 3), (x - 2, y)], fill=accent)


def _header(img, accent, title):
    d = ImageDraw.Draw(img)
    for y in range(4, 13):
        d.line([(5, y), (W - 6, y)], fill=mix(dark(accent, .60), dark(accent, .20), (y - 4) / 9))
    d.line([(5, 4), (W - 6, 4)], fill=light(accent, .35))
    d.line([(5, 13), (W - 6, 13)], fill=accent)
    d.line([(5, 14), (W - 6, 14)], fill=dark(accent, .3))
    d.text((11, 2), title, font=font(8), fill=(0, 0, 0))
    d.text((10, 1), title, font=font(8), fill=light(accent, .6))
    for nx in (W - 24, W - 15):
        d.ellipse([nx, 8, nx + 4, 11], fill=light(accent, .3))
        d.line([(nx + 4, 5), (nx + 4, 10)], fill=light(accent, .3))
    d.polygon([(W - 33, 8), (W - 30, 5), (W - 27, 8), (W - 30, 11)], fill=accent)


def _slot(d, x, y, accent=None):
    X, Y = x - 1, y - 1
    d.rectangle([X, Y, X + 17, Y + 17], fill=(8, 7, 12))
    for yy in range(Y + 1, Y + 17):
        d.line([(X + 1, yy), (X + 16, yy)], fill=mix((52, 46, 66), (35, 31, 47), (yy - Y) / 17))
    d.line([(X + 1, Y + 1), (X + 16, Y + 1)], fill=(24, 21, 32))
    d.line([(X + 1, Y + 1), (X + 1, Y + 16)], fill=(24, 21, 32))
    d.line([(X + 2, Y + 16), (X + 16, Y + 16)], fill=(82, 74, 102))
    d.line([(X + 16, Y + 2), (X + 16, Y + 16)], fill=(82, 74, 102))
    if accent:
        d.rectangle([X, Y, X + 17, Y + 17], outline=accent)
        d.rectangle([X + 1, Y + 1, X + 16, Y + 16], outline=dark(accent, .4))


def _inventory(img, accent):
    d = ImageDraw.Draw(img)
    d.rectangle([4, 133, W - 5, 218], fill=(10, 9, 15), outline=dark(accent, .35))
    d.line([(8, 131), (W - 9, 131)], fill=dark(accent, .5))
    d.polygon([(88 - 3, 131), (88, 128), (88 + 3, 131), (88, 134)], fill=accent)
    for r in range(3):
        for c in range(9):
            _slot(d, 8 + 18 * c, 140 + 18 * r)
    for c in range(9):
        _slot(d, 8 + 18 * c, 198)


def _centered(d, cx, y, text, size, fill, shadow=True):
    f = font(size)
    w = d.textlength(text, font=f)
    if shadow:
        d.text((cx - w / 2 + 1, y + 1), text, font=f, fill=(0, 0, 0))
    d.text((cx - w / 2, y), text, font=f, fill=fill)


def menu_image(key, name, accent):
    img = _base(accent, key)
    _motif(img, key, accent)
    _frame(img, accent)
    _header(img, accent, name)
    d = ImageDraw.Draw(img)
    sx = lambda c: 8 + 18 * c
    sy = lambda r: 18 + 18 * r
    cx = [sx(2) + 8, sx(4) + 8, sx(6) + 8]
    mid = sy(1) + 8

    def lines(dd):
        dd.rectangle([cx[1] - 1, sy(0) + 19, cx[1] + 1, mid + 1], fill=accent + (210,))
        dd.rectangle([cx[0] - 1, mid - 1, cx[2] + 1, mid + 1], fill=accent + (210,))
        for x in cx:
            dd.rectangle([x - 1, mid, x + 1, sy(2) - 4], fill=accent + (210,))
    _glow(img, lines, 2.4)
    d = ImageDraw.Draw(img)
    lc = light(accent, .55)
    d.line([(cx[1], sy(0) + 19), (cx[1], mid)], fill=lc)
    d.line([(cx[0], mid), (cx[2], mid)], fill=lc)
    for x in cx:
        d.line([(x, mid), (x, sy(2) - 4)], fill=lc)
        d.ellipse([x - 3, mid - 3, x + 3, mid + 3], fill=dark(accent, .35), outline=accent)
    # artist card with wings
    wy = sy(0) + 8
    for (a, b) in ((14, sx(4) - 8), (sx(4) + 25, W - 15)):
        d.line([(a, wy), (b, wy)], fill=dark(accent, .6))
        d.line([(a, wy + 2), (b, wy + 2)], fill=dark(accent, .3))
    for x in (14, W - 15):
        d.polygon([(x, wy - 3), (x + 3, wy + 1), (x, wy + 5), (x - 3, wy + 1)], fill=accent)

    def cardglow(dd):
        dd.rectangle([sx(4) - 5, sy(0) - 5, sx(4) + 20, sy(0) + 20], outline=accent + (200,), width=2)
    _glow(img, cardglow, 3)
    d = ImageDraw.Draw(img)
    d.rectangle([sx(4) - 4, sy(0) - 4, sx(4) + 19, sy(0) + 19], fill=dark(accent, .25), outline=dark(accent, .6))
    _slot(d, sx(4), sy(0), accent)
    # ability cards (ability slot + status chip share one tall plate)
    for c in (2, 4, 6):
        x = sx(c)
        def plate_glow(dd, x=x):
            dd.rounded_rectangle([x - 5, sy(2) - 5, x + 20, sy(3) + 20], radius=4, outline=accent + (170,), width=2)
        _glow(img, plate_glow, 2.6)
        d = ImageDraw.Draw(img)
        for yy in range(sy(2) - 4, sy(3) + 19):
            d.line([(x - 4, yy), (x + 19, yy)], fill=mix(dark(accent, .42), dark(accent, .14), (yy - sy(2)) / 40))
        d.rounded_rectangle([x - 4, sy(2) - 4, x + 19, sy(3) + 18], radius=3, outline=accent)
        _slot(d, x, sy(2), accent)
        _slot(d, x, sy(3), dark(accent, .65))
    # control hints
    hint = light(accent, .35)
    _centered(d, sx(2) + 8, sy(4) + 1, "F", 8, hint)
    for c, word in ((4, "SNEAK"), (6, "SPRINT")):
        _centered(d, sx(c) + 8, sy(4) - 3, word, 8, hint)
        _centered(d, sx(c) + 8, sy(4) + 5, "+ F", 8, hint)
    # buttons
    for c in (2, 4, 6):
        x = sx(c)
        d.rounded_rectangle([x - 3, sy(5) - 3, x + 18, sy(5) + 18], radius=3, fill=dark(accent, .22), outline=accent)
        _slot(d, x, sy(5), light(accent, .25))
    _inventory(img, accent)
    return img


def trust_image():
    accent = (90, 210, 205)
    img = _base(accent, "trust")
    _motif(img, "trust", accent)
    _frame(img, accent)
    _header(img, accent, "TRUSTED PLAYERS")
    d = ImageDraw.Draw(img)
    for r in range(5):
        for c in range(9):
            _slot(d, 8 + 18 * c, 18 + 18 * r)
    d.line([(8, 18 + 5 * 18 + 1), (167, 18 + 5 * 18 + 1)], fill=dark(accent, .6))
    x, y = 8 + 18 * 4, 18 + 18 * 5
    d.rounded_rectangle([x - 3, y - 3, x + 18, y + 18], radius=3, fill=dark(accent, .22), outline=accent)
    _slot(d, x, y, accent)
    _inventory(img, accent)
    return img
