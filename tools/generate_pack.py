#!/usr/bin/env python3
"""
Generates the whole Underground Artists resource pack (Minecraft 1.21.11, pack format 75)
into ../resourcepack. Needs: pip install pillow

    python tools/generate_pack.py

Every texture is drawn in code so you can tweak colors/shapes and regenerate.
"""
import json, math, os, random
from PIL import Image, ImageDraw, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.join(HERE, "..", "resourcepack")
NS = os.path.join(ROOT, "assets", "undergroundartists")
FONT_FILE = os.path.join(HERE, "fonts", "Silkscreen-Regular.ttf")

# key must equal Artist enum name lowercased; order must equal enum order (glyph = 0xE010 + index)
ARTISTS = [
    ("che",           "CHE",           (255, 140, 0)),
    ("nine_vicious",  "NINE VICIOUS",  (165, 170, 190)),
    ("pretti_fun",    "PRETTI FUN",    (255, 105, 180)),
    ("nettspend",     "NETTSPEND",     (120, 220, 255)),
    ("osamason",      "OSAMASON",      (165, 70, 255)),
    ("xaviersobased", "XAVIERSOBASED", (255, 230, 120)),
    ("glokk40",       "GLOKK40",       (60, 235, 85)),
    ("bleood",        "BLEOOD",        (205, 15, 45)),
]
# icon shape for each artist's three abilities
SHAPES = {
    "che": ["pulse", "dash", "slam"],
    "nine_vicious": ["target", "spiral", "skull"],
    "pretti_fun": ["confetti", "sparkle", "burst"],
    "nettspend": ["blink", "cloud", "portal"],
    "osamason": ["cone", "spiral", "eyes"],
    "xaviersobased": ["beam", "shield", "aura"],
    "glokk40": ["bullets", "spray", "bolt"],
    "bleood": ["droplet", "rain", "pact"],
}

def font(size): return ImageFont.truetype(FONT_FILE, size)
def mix(a, b, t): return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3))
def dark(c, f): return tuple(int(v * f) for v in c)
def light(c, t): return mix(c, (255, 255, 255), t)
def save(img, *parts):
    path = os.path.join(NS, *parts)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path)
def write_json(obj, *parts):
    path = os.path.join(*parts)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        json.dump(obj, f, indent=2)

# ------------------------------------------------------------------ GUI panels
def slot_box(d, x, y, accent=None):
    """x,y = top-left of the 16x16 item area. Draws the 18x18 slot frame around it."""
    X, Y = x - 1, y - 1
    d.rectangle([X, Y, X + 17, Y + 17], fill=(9, 8, 13))
    d.rectangle([X + 1, Y + 1, X + 16, Y + 16], fill=(43, 38, 56))
    d.line([(X + 1, Y + 1), (X + 16, Y + 1)], fill=(24, 21, 32))   # top shade
    d.line([(X + 1, Y + 1), (X + 1, Y + 16)], fill=(24, 21, 32))   # left shade
    d.line([(X + 2, Y + 16), (X + 16, Y + 16)], fill=(70, 63, 88)) # bottom light
    d.line([(X + 16, Y + 2), (X + 16, Y + 16)], fill=(70, 63, 88)) # right light
    if accent:
        d.rectangle([X, Y, X + 17, Y + 17], outline=accent)
        d.rectangle([X + 1, Y + 1, X + 16, Y + 16], outline=dark(accent, 0.45))

def panel(d, accent, header):
    W, H = 176, 222
    for y in range(H):
        t = y / H
        d.line([(0, y), (W - 1, y)], fill=mix((34, 28, 46), (17, 15, 24), t) + (255,))
    # soft diagonal sheen
    for i in range(0, W + H, 6):
        d.line([(i, 0), (0, i)], fill=(255, 255, 255, 5))
    # border
    d.rectangle([0, 0, W - 1, H - 1], outline=(6, 5, 9))
    d.rectangle([1, 1, W - 2, H - 2], outline=dark(accent, 0.55))
    d.rectangle([2, 2, W - 3, H - 3], outline=dark(accent, 0.28))
    for (cx, cy) in [(0, 0), (W - 1, 0), (0, H - 1), (W - 1, H - 1)]:
        d.point((cx, cy), fill=(0, 0, 0, 0))
    # header band
    d.rectangle([3, 3, W - 4, 14], fill=dark(accent, 0.30))
    d.line([(3, 15), (W - 4, 15)], fill=accent)
    d.text((8, 4), header, font=font(8), fill=light(accent, 0.55))
    # little music notes in the header
    for nx in (W - 22, W - 14):
        d.ellipse([nx, 9, nx + 4, 12], fill=accent)
        d.line([(nx + 4, 4), (nx + 4, 11)], fill=accent)
    # player inventory slots (standard 6-row chest layout)
    for r in range(3):
        for c in range(9):
            slot_box(d, 8 + 18 * c, 140 + 18 * r)
    for c in range(9):
        slot_box(d, 8 + 18 * c, 198)

def centered(d, cx, y, text, size, fill):
    f = font(size)
    w = d.textlength(text, font=f)
    d.text((cx - w / 2, y), text, font=f, fill=fill)

def menu_texture(key, name, accent):
    img = Image.new("RGBA", (256, 256), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    panel(d, accent, name + " MENU")
    sx = lambda c: 8 + 18 * c
    sy = lambda r: 18 + 18 * r
    # skill-tree connectors: card -> three abilities
    cx = [sx(2) + 8, sx(4) + 8, sx(6) + 8]
    line = dark(accent, 0.8)
    d.rectangle([cx[1] - 1, sy(0) + 18, cx[1], sy(1) + 8], fill=line)
    d.rectangle([cx[0] - 1, sy(1) + 8, cx[2], sy(1) + 9], fill=line)
    for x in cx:
        d.rectangle([x - 1, sy(1) + 8, x, sy(2) - 2], fill=line)
        d.ellipse([x - 3, sy(1) + 6, x + 2, sy(1) + 11], fill=accent)
    # artist card (extra glow)
    d.rectangle([sx(4) - 4, sy(0) - 3, sx(4) + 19, sy(0) + 19], outline=dark(accent, 0.5))
    slot_box(d, sx(4), sy(0), accent)
    # abilities + status chips
    for x in (2, 4, 6):
        slot_box(d, sx(x), sy(2), accent)
        slot_box(d, sx(x), sy(3), dark(accent, 0.6))
    # buttons row
    for x in (2, 4, 6):
        slot_box(d, sx(x), sy(5), light(accent, 0.2))
    # key hints under each ability (mic controls)
    for x, label in zip((2, 4, 6), ("CLICK", "SNEAK", "SWAP F")):
        centered(d, sx(x) + 8, sy(4) + 5, label, 8, dark(light(accent, 0.4), 0.8))
    save(img, "textures", "gui", f"menu_{key}.png")

def trust_texture():
    accent = (90, 210, 205)
    img = Image.new("RGBA", (256, 256), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    panel(d, accent, "TRUSTED PLAYERS")
    for r in range(5):
        for c in range(9):
            slot_box(d, 8 + 18 * c, 18 + 18 * r)
    d.line([(8, 18 + 5 * 18 + 1), (167, 18 + 5 * 18 + 1)], fill=dark(accent, 0.6))
    slot_box(d, 8 + 18 * 4, 18 + 18 * 5, accent)
    save(img, "textures", "gui", "trust.png")

# ---------------------------------------------------------------- icon drawing
S = 256  # supersampled canvas

def canvas():
    return Image.new("RGBA", (S, S), (0, 0, 0, 0))

def finish(img, size=64):
    return img.resize((size, size), Image.LANCZOS)

def icon_base(accent, locked=False):
    img = canvas()
    d = ImageDraw.Draw(img)
    base = (40, 40, 46) if locked else mix((14, 12, 20), accent, 0.20)
    edge = (95, 95, 105) if locked else accent
    d.rounded_rectangle([8, 8, S - 8, S - 8], radius=44, fill=base, outline=edge, width=10)
    d.rounded_rectangle([26, 26, S - 26, S - 26], radius=32, outline=mix(base, edge, 0.35), width=4)
    return img, d

def droplet(d, cx, cy, s, col, hl=True):
    d.ellipse([cx - s, cy - s * 0.2, cx + s, cy + s * 1.8], fill=col)
    d.polygon([(cx, cy - s * 1.7), (cx - s * 0.92, cy + s * 0.55), (cx + s * 0.92, cy + s * 0.55)], fill=col)
    if hl:
        d.ellipse([cx - s * 0.55, cy + s * 0.3, cx - s * 0.2, cy + s * 0.9], fill=light(col, 0.75))

def star_points(cx, cy, R, r, n=5, rot=-90):
    pts = []
    for i in range(n * 2):
        a = math.radians(rot + i * 180 / n)
        rad = R if i % 2 == 0 else r
        pts.append((cx + math.cos(a) * rad, cy + math.sin(a) * rad))
    return pts

def glyph(d, shape, A):
    W = light(A, 0.8)
    if shape == "pulse":
        for r, w in ((92, 8), (62, 10), (34, 12)):
            d.ellipse([128 - r, 128 - r, 128 + r, 128 + r], outline=A, width=w)
        d.ellipse([112, 112, 144, 144], fill=W)
    elif shape == "dash":
        d.line([(50, 128), (170, 128)], fill=A, width=22)
        d.polygon([(160, 70), (222, 128), (160, 186)], fill=W)
        d.line([(60, 84), (130, 84)], fill=dark(A, 0.7), width=12)
        d.line([(60, 172), (130, 172)], fill=dark(A, 0.7), width=12)
    elif shape == "slam":
        d.rectangle([116, 44, 140, 140], fill=A)
        d.polygon([(70, 130), (186, 130), (128, 196)], fill=W)
        d.arc([40, 170, 216, 230], 190, 350, fill=A, width=12)
        d.line([(50, 206), (22, 190)], fill=A, width=10)
        d.line([(206, 206), (234, 190)], fill=A, width=10)
    elif shape == "target":
        for r, w in ((86, 9), (54, 9)):
            d.ellipse([128 - r, 128 - r, 128 + r, 128 + r], outline=A, width=w)
        d.ellipse([112, 112, 144, 144], fill=(220, 40, 40))
        d.line([(128, 30), (128, 226)], fill=W, width=5)
        d.line([(30, 128), (226, 128)], fill=W, width=5)
    elif shape == "spiral":
        pts = []
        for i in range(0, 360 * 3, 12):
            a = math.radians(i)
            r = 10 + i * 0.075
            pts.append((128 + math.cos(a) * r, 128 + math.sin(a) * r))
        d.line(pts, fill=A, width=14, joint="curve")
        d.ellipse([pts[-1][0] - 10, pts[-1][1] - 10, pts[-1][0] + 10, pts[-1][1] + 10], fill=W)
    elif shape == "skull":
        d.ellipse([68, 44, 188, 164], fill=W)
        d.rounded_rectangle([92, 140, 164, 208], radius=14, fill=W)
        d.ellipse([88, 92, 122, 132], fill=(18, 14, 22))
        d.ellipse([134, 92, 168, 132], fill=(18, 14, 22))
        d.polygon([(128, 128), (118, 152), (138, 152)], fill=(18, 14, 22))
        for x in (108, 128, 148):
            d.line([(x, 168), (x, 206)], fill=(18, 14, 22), width=5)
    elif shape == "confetti":
        rnd = random.Random(7)
        cols = [(255, 90, 160), (90, 220, 255), (255, 230, 90), (150, 120, 255), (110, 255, 160)]
        for _ in range(26):
            x, y = rnd.randint(40, 216), rnd.randint(40, 216)
            c = rnd.choice(cols)
            if rnd.random() < 0.5:
                d.ellipse([x - 9, y - 9, x + 9, y + 9], fill=c)
            else:
                d.polygon([(x - 12, y - 4), (x + 12, y - 10), (x + 8, y + 8), (x - 14, y + 10)], fill=c)
    elif shape == "sparkle":
        d.polygon(star_points(128, 128, 96, 22, 4, -90), fill=W)
        d.polygon(star_points(70, 70, 30, 8, 4, -90), fill=A)
        d.polygon(star_points(190, 188, 34, 9, 4, -90), fill=A)
    elif shape == "burst":
        for i in range(12):
            a = math.radians(i * 30)
            d.line([(128 + math.cos(a) * 38, 128 + math.sin(a) * 38), (128 + math.cos(a) * 94, 128 + math.sin(a) * 94)], fill=A if i % 2 else W, width=11)
        d.ellipse([98, 98, 158, 158], fill=W)
    elif shape == "blink":
        d.ellipse([34, 94, 98, 158], outline=A, width=10)
        for x in (112, 138, 164):
            d.ellipse([x - 7, 121, x + 7, 135], fill=A)
        d.ellipse([172, 94, 224, 158], fill=W)
    elif shape == "cloud":
        for (x, y, r) in ((92, 140, 44), (136, 112, 56), (176, 146, 40), (128, 156, 46)):
            d.ellipse([x - r, y - r, x + r, y + r], fill=W)
        d.rounded_rectangle([60, 150, 206, 190], radius=20, fill=W)
        for x in (86, 128, 170):
            d.line([(x, 202), (x - 8, 226)], fill=A, width=8)
    elif shape == "portal":
        d.ellipse([78, 30, 178, 226], outline=A, width=14)
        d.ellipse([102, 62, 154, 194], outline=W, width=8)
        d.ellipse([118, 100, 138, 156], fill=dark(A, 0.4))
    elif shape == "cone":
        d.polygon([(40, 128), (212, 44), (212, 212)], fill=dark(A, 0.7))
        d.polygon([(40, 128), (212, 84), (212, 172)], fill=A)
        for x, r in ((100, 26), (132, 42), (164, 58)):
            d.arc([x - r, 128 - r, x + r, 128 + r], -50, 50, fill=W, width=8)
    elif shape == "eyes":
        for cx in (86, 170):
            d.ellipse([cx - 40, 58, cx + 40, 122], fill=W)
            d.ellipse([cx - 16, 70, cx + 16, 110], fill=(235, 30, 40))
            d.ellipse([cx - 6, 82, cx + 6, 98], fill=(20, 8, 12))
        d.line([(86, 118), (50, 226)], fill=(255, 60, 60), width=14)
        d.line([(170, 118), (206, 226)], fill=(255, 60, 60), width=14)
        d.line([(86, 118), (50, 226)], fill=(255, 220, 220), width=5)
        d.line([(170, 118), (206, 226)], fill=(255, 220, 220), width=5)
    elif shape == "beam":
        d.line([(36, 128), (220, 128)], fill=dark(A, 0.7), width=44)
        d.line([(36, 128), (220, 128)], fill=A, width=26)
        d.line([(36, 128), (220, 128)], fill=(255, 255, 255), width=10)
        d.polygon(star_points(54, 128, 30, 8, 4), fill=W)
        d.polygon(star_points(206, 128, 26, 7, 4), fill=W)
    elif shape == "shield":
        pts = [(128, 34), (206, 62), (198, 148), (128, 220), (58, 148), (50, 62)]
        d.polygon(pts, fill=dark(A, 0.7), outline=W)
        d.polygon([(128, 58), (182, 78), (176, 142), (128, 192), (80, 142), (74, 78)], fill=A)
        d.polygon(star_points(128, 124, 34, 14, 4), fill=(255, 255, 255))
    elif shape == "aura":
        for r, w in ((92, 6), (66, 8)):
            d.ellipse([128 - r, 128 - r, 128 + r, 128 + r], outline=A, width=w)
        d.rectangle([116, 76, 140, 180], fill=W)
        d.rectangle([76, 116, 180, 140], fill=W)
    elif shape == "bullets":
        for y in (76, 128, 180):
            d.rounded_rectangle([50, y - 15, 150, y + 15], radius=8, fill=A)
            d.polygon([(150, y - 15), (206, y), (150, y + 15)], fill=W)
            d.line([(56, y - 8), (140, y - 8)], fill=light(A, 0.5), width=4)
    elif shape == "spray":
        for ang in (-40, -20, 0, 20, 40):
            a = math.radians(ang)
            ex, ey = 70 + math.cos(a) * 150, 128 + math.sin(a) * 150
            d.line([(70, 128), (ex, ey)], fill=A, width=10)
            d.ellipse([ex - 12, ey - 12, ex + 12, ey + 12], fill=W)
        d.ellipse([44, 102, 96, 154], fill=W)
    elif shape == "bolt":
        d.polygon([(150, 24), (62, 140), (118, 140), (96, 232), (196, 100), (136, 100)], fill=A, outline=W)
    elif shape == "droplet":
        droplet(d, 128, 90, 56, A)
    elif shape == "rain":
        for (x, y, s) in ((84, 60, 24), (172, 76, 26), (124, 128, 28), (70, 160, 22), (180, 176, 24)):
            droplet(d, x, y, s, A)
    elif shape == "pact":
        d.ellipse([34, 34, 222, 222], outline=A, width=12)
        for i in range(8):
            a = math.radians(i * 45 + 22)
            d.polygon([(128 + math.cos(a) * 94, 128 + math.sin(a) * 94),
                       (128 + math.cos(a + 0.2) * 70, 128 + math.sin(a + 0.2) * 70),
                       (128 + math.cos(a - 0.2) * 70, 128 + math.sin(a - 0.2) * 70)], fill=A)
        droplet(d, 128, 100, 38, light(A, 0.15))

def ability_icon(key, n, accent):
    img, d = icon_base(accent)
    glyph(d, SHAPES[key][n], accent)
    save(finish(img), "textures", "item", f"ability_{key}_{n + 1}.png")

def artist_icon(key, name, accent):
    img = canvas()
    d = ImageDraw.Draw(img)
    d.ellipse([10, 10, S - 10, S - 10], fill=dark(accent, 0.25), outline=accent, width=12)
    d.ellipse([34, 34, S - 34, S - 34], fill=mix(dark(accent, 0.55), accent, 0.35))
    f = ImageFont.truetype(FONT_FILE, 120)
    ch = "9" if key == "nine_vicious" else name[0]
    w = d.textlength(ch, font=f)
    d.text((128 - w / 2 + 4, 66 + 4), ch, font=f, fill=dark(accent, 0.3))
    d.text((128 - w / 2, 66), ch, font=f, fill=(255, 255, 255))
    d.polygon(star_points(196, 56, 22, 8, 4), fill=light(accent, 0.8))
    save(finish(img), "textures", "item", f"artist_{key}.png")

def music_note(d, cx, cy, s, col, outline=None):
    # eighth note, cx,cy = centre of note head
    d.ellipse([cx - 34 * s, cy - 26 * s, cx + 34 * s, cy + 26 * s], fill=col, outline=outline)
    d.rectangle([cx + 20 * s, cy - 120 * s, cx + 36 * s, cy], fill=col, outline=outline)
    d.polygon([(cx + 36 * s, cy - 120 * s), (cx + 92 * s, cy - 76 * s), (cx + 36 * s, cy - 64 * s)], fill=col, outline=outline)

def make_items():
    # lock
    img, d = icon_base((140, 140, 150), locked=True)
    d.arc([84, 40, 172, 140], 180, 360, fill=(170, 170, 180), width=16)
    d.line([(88, 92), (88, 130)], fill=(170, 170, 180), width=16)
    d.line([(168, 92), (168, 130)], fill=(170, 170, 180), width=16)
    d.rounded_rectangle([60, 118, 196, 214], radius=16, fill=(200, 60, 60), outline=(255, 150, 150), width=6)
    d.ellipse([116, 148, 140, 172], fill=(30, 10, 10))
    d.rectangle([124, 164, 132, 192], fill=(30, 10, 10))
    save(finish(img), "textures", "item", "lock.png")
    # chips
    img, d = icon_base((70, 220, 110))
    d.line([(64, 132), (112, 182), (196, 78)], fill=(180, 255, 200), width=26, joint="curve")
    save(finish(img), "textures", "item", "chip_unlocked.png")
    img, d = icon_base((220, 70, 80))
    music_note(d, 108, 176, 1.0, (255, 170, 180))
    d.line([(150, 150), (214, 214)], fill=(255, 80, 80), width=14)
    d.line([(214, 150), (150, 214)], fill=(255, 80, 80), width=14)
    save(finish(img), "textures", "item", "chip_locked.png")
    # buttons
    acc = (90, 210, 205)
    img, d = icon_base(acc)
    for cx, s in ((88, 0.9), (172, 0.9)):
        d.ellipse([cx - 28, 62, cx + 28, 118], fill=light(acc, 0.7))
        d.pieslice([cx - 52, 118, cx + 52, 230], 180, 360, fill=light(acc, 0.7))
    d.line([(100, 196), (126, 218), (176, 160)], fill=(255, 255, 255), width=12, joint="curve")
    save(finish(img), "textures", "item", "btn_trust.png")
    img, d = icon_base((255, 180, 50))
    d.polygon([(128, 28), (176, 100), (196, 150), (176, 212), (128, 232), (80, 212), (60, 150), (84, 100), (104, 130)], fill=(255, 120, 30))
    d.polygon([(128, 92), (160, 152), (146, 206), (128, 218), (110, 206), (96, 152)], fill=(255, 220, 90))
    save(finish(img), "textures", "item", "btn_hype.png")
    img, d = icon_base((100, 200, 255))
    d.arc([44, 44, 212, 212], 200, 330, fill=(190, 235, 255), width=18)
    d.arc([44, 44, 212, 212], 20, 150, fill=(190, 235, 255), width=18)
    d.polygon([(190, 36), (236, 100), (150, 96)], fill=(190, 235, 255))
    d.polygon([(66, 220), (20, 156), (106, 160)], fill=(190, 235, 255))
    save(finish(img), "textures", "item", "btn_shuffle.png")
    img, d = icon_base((200, 200, 215))
    d.polygon([(40, 128), (120, 54), (120, 100), (216, 100), (216, 156), (120, 156), (120, 202)], fill=(230, 230, 245))
    save(finish(img), "textures", "item", "btn_back.png")
    # real items (transparent background, like vanilla items)
    img = canvas(); d = ImageDraw.Draw(img)
    d.ellipse([20, 20, 236, 236], fill=(170, 90, 255, 55))
    music_note(d, 104, 188, 1.15, (200, 130, 255), outline=(90, 30, 160))
    for (x, y, r) in ((200, 70, 26), (60, 80, 16), (210, 190, 14)):
        d.polygon(star_points(x, y, r, r * 0.3, 4), fill=(235, 205, 255))
    save(finish(img), "textures", "item", "music_note.png")
    img = canvas(); d = ImageDraw.Draw(img)
    d.ellipse([22, 22, 234, 234], fill=(18, 40, 58), outline=(110, 215, 255), width=12)
    d.arc([58, 58, 198, 198], 205, 335, fill=(170, 235, 255), width=16)
    d.arc([58, 58, 198, 198], 25, 155, fill=(170, 235, 255), width=16)
    d.polygon([(176, 52), (214, 100), (140, 98)], fill=(170, 235, 255))
    d.polygon([(80, 204), (42, 156), (116, 158)], fill=(170, 235, 255))
    save(finish(img), "textures", "item", "artist_shuffler.png")
    # mic (handheld: handle bottom-left, head top-right)
    img = canvas(); d = ImageDraw.Draw(img)
    d.line([(40, 216), (140, 116)], fill=(16, 16, 22), width=50)
    d.line([(40, 216), (140, 116)], fill=(58, 58, 68), width=38)
    d.line([(46, 206), (130, 122)], fill=(92, 92, 106), width=8)
    d.line([(96, 160), (116, 140)], fill=(240, 190, 60), width=46)
    d.ellipse([104, 22, 234, 152], fill=(196, 198, 210), outline=(24, 24, 32), width=9)
    for gx in range(120, 226, 16):
        for gy in range(38, 144, 16):
            if (gx - 169) ** 2 + (gy - 87) ** 2 < 50 ** 2:
                d.ellipse([gx - 3, gy - 3, gx + 3, gy + 3], fill=(96, 98, 112))
    d.ellipse([122, 40, 150, 62], fill=(255, 255, 255, 150))
    save(finish(img), "textures", "item", "artist_mic.png")
    # pizza sword
    img = canvas(); d = ImageDraw.Draw(img)
    u = (0.7071, -0.7071); n = (0.7071, 0.7071)
    B = (84, 172); T = (214, 42)
    def P(base, du, dn): return (base[0] + u[0] * du + n[0] * dn, base[1] + u[1] * du + n[1] * dn)
    L = math.hypot(T[0] - B[0], T[1] - B[1])
    blade = [P(B, 0, 26), P(B, L * 0.86, 26), P(B, L, 0), P(B, L * 0.86, -26), P(B, 0, -26)]
    d.polygon(blade, fill=(170, 100, 20))
    inner = [P(B, 6, 18), P(B, L * 0.84, 18), P(B, L * 0.95, 0), P(B, L * 0.84, -18), P(B, 6, -18)]
    d.polygon(inner, fill=(255, 196, 60))
    for du, dn, r in ((40, 0, 11), (78, 4, 11), (112, -6, 10), (146, 2, 9)):
        x, y = P(B, du, dn)
        d.ellipse([x - r, y - r, x + r, y + r], fill=(205, 40, 36), outline=(120, 20, 20), width=2)
    d.line([P(B, -4, -44), P(B, -4, 44)], fill=(60, 60, 70), width=22)
    d.line([P(B, -4, -40), P(B, -4, 40)], fill=(120, 120, 135), width=12)
    d.line([P(B, -10, 0), P(B, -62, 0)], fill=(80, 50, 24), width=24)
    x, y = P(B, -70, 0)
    d.ellipse([x - 20, y - 20, x + 20, y + 20], fill=(212, 160, 52), outline=(90, 60, 20), width=4)
    save(finish(img), "textures", "item", "pizza_sword.png")
    # pack icon
    pi = Image.new("RGBA", (128, 128), (20, 16, 30, 255))
    pd = ImageDraw.Draw(pi)
    pd.rectangle([0, 0, 127, 127], outline=(165, 70, 255), width=6)
    big = canvas(); bd = ImageDraw.Draw(big)
    music_note(bd, 96, 190, 1.4, (255, 140, 0), outline=(120, 50, 0))
    pi.alpha_composite(big.resize((128, 128), Image.LANCZOS))
    os.makedirs(ROOT, exist_ok=True)
    pi.save(os.path.join(ROOT, "pack.png"))

# ------------------------------------------------------------- pack structure
def write_structure(item_names):
    write_json({"pack": {"description": "Underground Artists - menus, icons and items",
                         "min_format": 75, "max_format": 75}}, ROOT, "pack.mcmeta")
    providers = [{"type": "space", "advances": {"\uF808": -8, "\uF801": -1}}]
    for i, (key, _n, _c) in enumerate(ARTISTS):
        providers.append({"type": "bitmap", "file": f"undergroundartists:gui/menu_{key}.png",
                          "ascent": 13, "height": 256, "chars": [chr(0xE010 + i)]})
    providers.append({"type": "bitmap", "file": "undergroundartists:gui/trust.png",
                      "ascent": 13, "height": 256, "chars": [chr(0xE020)]})
    write_json({"providers": providers}, NS, "font", "gui.json")
    handheld = {"artist_mic", "pizza_sword"}
    for name in item_names:
        write_json({"model": {"type": "minecraft:model", "model": f"undergroundartists:item/{name}"}},
                   NS, "items", f"{name}.json")
        write_json({"parent": "minecraft:item/handheld" if name in handheld else "minecraft:item/generated",
                    "textures": {"layer0": f"undergroundartists:item/{name}"}},
                   NS, "models", "item", f"{name}.json")

def main():
    names = []
    for i, (key, name, accent) in enumerate(ARTISTS):
        menu_texture(key, name, accent)
        artist_icon(key, name, accent)
        names.append(f"artist_{key}")
        for n in range(3):
            ability_icon(key, n, accent)
            names.append(f"ability_{key}_{n + 1}")
    trust_texture()
    make_items()
    names += ["lock", "chip_unlocked", "chip_locked", "btn_trust", "btn_hype", "btn_shuffle", "btn_back",
              "music_note", "artist_shuffler", "artist_mic", "pizza_sword"]
    write_structure(names)
    print(f"Generated {len(names)} item models into {os.path.normpath(ROOT)}")

if __name__ == "__main__":
    main()
