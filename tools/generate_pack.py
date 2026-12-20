#!/usr/bin/env python3
"""
Generates the whole Underground Artists resource pack (Minecraft 1.21.11, pack format 75)
into ../resourcepack. Needs: pip install pillow

    python tools/generate_pack.py

Every texture is drawn in code so you can tweak colors/shapes and regenerate.
"""
import json, math, os, random, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gui_art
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

# ---------------------------------------------------------------- icon drawing
# All item textures are native 16x16. Shapes are described in a 256-unit design space and
# mapped down by PD, which draws without anti-aliasing so edges stay crisp (pixel art).
class PD:
    def __init__(self, img, px=16, scale=1.0):
        self.img = img
        self.raw = ImageDraw.Draw(img)
        self.k = px / 256.0
        self.sc = scale

    def _c(self, v): return ((v - 128) * self.sc + 128) * self.k
    def _pt(self, p): return (self._c(p[0]), self._c(p[1]))
    def _w(self, w): return max(1, round(w * self.sc * self.k))
    def _box(self, b):
        x0, y0, x1, y1 = (self._c(v) for v in b)
        return [x0, y0, max(x0, x1 - 0.5), max(y0, y1 - 0.5)]

    def line(self, xy, fill=None, width=1, joint=None):
        self.raw.line([self._pt(p) for p in xy], fill=fill, width=self._w(width))
    def rectangle(self, b, fill=None, outline=None, width=1):
        self.raw.rectangle(self._box(b), fill=fill, outline=outline, width=self._w(width))
    def rounded_rectangle(self, b, radius=0, fill=None, outline=None, width=1):
        self.raw.rounded_rectangle(self._box(b), radius=radius * self.sc * self.k, fill=fill, outline=outline, width=self._w(width))
    def ellipse(self, b, fill=None, outline=None, width=1):
        self.raw.ellipse(self._box(b), fill=fill, outline=outline, width=self._w(width))
    def arc(self, b, start, end, fill=None, width=1):
        self.raw.arc(self._box(b), start, end, fill=fill, width=self._w(width))
    def pieslice(self, b, start, end, fill=None, outline=None):
        self.raw.pieslice(self._box(b), start, end, fill=fill, outline=outline)
    def polygon(self, pts, fill=None, outline=None):
        self.raw.polygon([self._pt(p) for p in pts], fill=fill, outline=outline)

def new_img(): return Image.new("RGBA", (16, 16), (0, 0, 0, 0))

def icon_base(accent, locked=False):
    img = new_img()
    raw = ImageDraw.Draw(img)
    base = (40, 40, 46) if locked else mix((14, 12, 20), accent, 0.22)
    edge = (95, 95, 105) if locked else accent
    raw.rounded_rectangle([0, 0, 15, 15], radius=3, fill=base, outline=edge)
    raw.line([(3, 1), (12, 1)], fill=mix(base, edge, 0.4))
    return img, PD(img, scale=0.8)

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
    shape = SHAPES[key][n]
    if shape in ASCII_GLYPHS:
        ascii_glyph(img, ASCII_GLYPHS[shape], accent)
    else:
        glyph(d, shape, accent)
    save(img, "textures", "item", f"ability_{key}_{n + 1}.png")

def artist_icon(key, name, accent):
    img = new_img()
    d = ImageDraw.Draw(img)
    d.ellipse([0, 0, 15, 15], fill=dark(accent, 0.25), outline=accent)
    d.ellipse([2, 2, 13, 13], fill=mix(dark(accent, 0.55), accent, 0.35))
    ch = "9" if key == "nine_vicious" else name[0]
    f = font(8)
    bb = d.textbbox((0, 0), ch, font=f)
    d.text((round(8 - (bb[2] - bb[0]) / 2 - bb[0]), round(8 - (bb[3] - bb[1]) / 2 - bb[1])), ch, font=f, fill=(255, 255, 255))
    d.point([(12, 3)], fill=light(accent, 0.85))
    save(img, "textures", "item", f"artist_{key}.png")

def music_note(d, cx, cy, s, col, outline=None):
    d.ellipse([cx - 34 * s, cy - 26 * s, cx + 34 * s, cy + 26 * s], fill=col, outline=outline)
    d.rectangle([cx + 20 * s, cy - 120 * s, cx + 36 * s, cy], fill=col, outline=outline)
    d.polygon([(cx + 36 * s, cy - 120 * s), (cx + 92 * s, cy - 76 * s), (cx + 36 * s, cy - 64 * s)], fill=col, outline=outline)

PIZZA_PALETTE = {
    "O": (70, 34, 12), "Y": (255, 205, 80), "y": (232, 150, 42), "R": (214, 48, 42), "r": (150, 28, 28),
    "C": (210, 125, 45), "G": (170, 172, 188), "g": (104, 106, 124), "H": (122, 76, 38), "P": (245, 195, 70),
}

def pizza_sword_pixels():
    """Hand-placed 16x16 pixel art: a blade shaped like a pepperoni pizza slice with a crust base."""
    g = [["."] * 16 for _ in range(16)]
    def put(x, y, c):
        if 0 <= x < 16 and 0 <= y < 16:
            g[y][x] = c
    put(14, 1, "Y")
    for y in (2,):
        put(13, y, "Y"); put(14, y, "y")
    for y in range(3, 7):                       # cheese blade, 3 wide per row
        put(14 - y, y, "Y"); put(15 - y, y, "Y"); put(16 - y, y, "y")
    for y in (7, 8):                            # crust band at the base of the slice
        put(14 - y, y, "C"); put(15 - y, y, "C"); put(16 - y, y, "C")
    for (x, y) in ((12, 3), (10, 5), (13, 2)):  # pepperoni
        put(x, y, "R")
    put(11, 4, "r") if False else None
    for (x, y) in ((4, 7), (5, 8), (6, 9), (7, 10), (8, 11), (5, 7), (6, 8) if False else (5, 6), (7, 9), (6, 10)):
        if g[y][x] == ".":
            put(x, y, "G")
    for (x, y) in ((4, 8), (5, 9), (6, 8)):
        if g[y][x] == ".":
            put(x, y, "g")
    for (x, y) in ((5, 10), (4, 11), (3, 12), (2, 13), (6, 11) if False else (5, 11), (4, 12), (3, 13)):
        if g[y][x] == ".":
            put(x, y, "H")
    put(1, 14, "P"); put(2, 14, "P"); put(1, 13, "P")
    # automatic dark outline
    filled = {(x, y) for y in range(16) for x in range(16) if g[y][x] != "."}
    for y in range(16):
        for x in range(16):
            if g[y][x] == "." and any((x + dx, y + dy) in filled for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                g[y][x] = "O"
    img = new_img()
    for y in range(16):
        for x in range(16):
            if g[y][x] != ".":
                img.putpixel((x, y), PIZZA_PALETTE[g[y][x]] + (255,))
    return img

def make_items():
    # lock
    img, d = icon_base((140, 140, 150), locked=True)
    d.arc([84, 40, 172, 140], 180, 360, fill=(170, 170, 180), width=16)
    d.line([(88, 92), (88, 130)], fill=(170, 170, 180), width=16)
    d.line([(168, 92), (168, 130)], fill=(170, 170, 180), width=16)
    d.rounded_rectangle([60, 118, 196, 214], radius=16, fill=(200, 60, 60), outline=(255, 150, 150), width=6)
    d.ellipse([116, 148, 140, 172], fill=(30, 10, 10))
    d.rectangle([124, 164, 132, 192], fill=(30, 10, 10))
    save(img, "textures", "item", "lock.png")
    # chips
    img, d = icon_base((70, 220, 110))
    d.line([(64, 132), (112, 182), (196, 78)], fill=(180, 255, 200), width=26, joint="curve")
    save(img, "textures", "item", "chip_unlocked.png")
    img, d = icon_base((220, 70, 80))
    music_note(d, 108, 176, 1.0, (255, 170, 180))
    d.line([(150, 150), (214, 214)], fill=(255, 80, 80), width=14)
    d.line([(214, 150), (150, 214)], fill=(255, 80, 80), width=14)
    save(img, "textures", "item", "chip_locked.png")
    # buttons
    acc = (90, 210, 205)
    img, d = icon_base(acc)
    for cx, s in ((88, 0.9), (172, 0.9)):
        d.ellipse([cx - 28, 62, cx + 28, 118], fill=light(acc, 0.7))
        d.pieslice([cx - 52, 118, cx + 52, 230], 180, 360, fill=light(acc, 0.7))
    d.line([(100, 196), (126, 218), (176, 160)], fill=(255, 255, 255), width=12, joint="curve")
    save(img, "textures", "item", "btn_trust.png")
    img, d = icon_base((255, 180, 50))
    d.polygon([(128, 28), (176, 100), (196, 150), (176, 212), (128, 232), (80, 212), (60, 150), (84, 100), (104, 130)], fill=(255, 120, 30))
    d.polygon([(128, 92), (160, 152), (146, 206), (128, 218), (110, 206), (96, 152)], fill=(255, 220, 90))
    save(img, "textures", "item", "btn_hype.png")
    img, d = icon_base((100, 200, 255))
    d.arc([44, 44, 212, 212], 200, 330, fill=(190, 235, 255), width=18)
    d.arc([44, 44, 212, 212], 20, 150, fill=(190, 235, 255), width=18)
    d.polygon([(190, 36), (236, 100), (150, 96)], fill=(190, 235, 255))
    d.polygon([(66, 220), (20, 156), (106, 160)], fill=(190, 235, 255))
    save(img, "textures", "item", "btn_shuffle.png")
    img, d = icon_base((200, 200, 215))
    d.polygon([(40, 128), (120, 54), (120, 100), (216, 100), (216, 156), (120, 156), (120, 202)], fill=(230, 230, 245))
    save(img, "textures", "item", "btn_back.png")
    # real items (transparent background, like vanilla items)
    img = new_img(); d = PD(img)
    d.ellipse([20, 20, 236, 236], fill=(170, 90, 255, 55))
    music_note(d, 104, 188, 1.15, (200, 130, 255), outline=(90, 30, 160))
    for (x, y, r) in ((200, 70, 26), (60, 80, 16), (210, 190, 14)):
        d.polygon(star_points(x, y, r, r * 0.3, 4), fill=(235, 205, 255))
    save(img, "textures", "item", "music_note.png")
    img = new_img(); d = PD(img)
    d.ellipse([22, 22, 234, 234], fill=(18, 40, 58), outline=(110, 215, 255), width=12)
    d.arc([58, 58, 198, 198], 205, 335, fill=(170, 235, 255), width=16)
    d.arc([58, 58, 198, 198], 25, 155, fill=(170, 235, 255), width=16)
    d.polygon([(176, 52), (214, 100), (140, 98)], fill=(170, 235, 255))
    d.polygon([(80, 204), (42, 156), (116, 158)], fill=(170, 235, 255))
    save(img, "textures", "item", "artist_shuffler.png")
    save(pizza_sword_pixels(), "textures", "item", "pizza_sword.png")
    # pack icon (128x128)
    pi = Image.new("RGBA", (128, 128), (20, 16, 30, 255))
    ImageDraw.Draw(pi).rectangle([0, 0, 127, 127], outline=(165, 70, 255), width=6)
    music_note(PD(pi, px=128), 96, 190, 1.4, (255, 140, 0), outline=(120, 50, 0))
    os.makedirs(ROOT, exist_ok=True)
    pi.save(os.path.join(ROOT, "pack.png"))

# ---- hand-drawn 12x12 glyphs for the shapes that don't survive automatic downscaling
def _rain_rows():
    g = [["."] * 12 for _ in range(12)]
    for cx, cy in ((3, 0), (8, 1), (5, 5), (10, 6), (1, 7)):
        for dx, dy, c in ((0, 0, "A"), (-1, 1, "A"), (0, 1, "A"), (1, 1, "A"), (-1, 2, "W"), (0, 2, "A"), (1, 2, "A"), (0, 3, "A")):
            x, y = cx + dx, cy + dy
            if 0 <= x < 12 and 0 <= y < 12:
                g[y][x] = c
    return ["".join(r) for r in g]

ASCII_GLYPHS = {
    "skull": ["...wwwwww...", "..wwwwwwww..", ".wwwwwwwwww.", ".wwkkwwkkww.", ".wwkkwwkkww.",
              ".wwwwwwwwww.", "..wwwkkwww..", "...wwwwww...", "...wkwkwkw..", "...wwwwwww.."],
    "spiral": ["............", "..AAAAAAAA..", "..A......A..", "..A.AAAA.A..", "..A.A..A.A..", "..A.A.WA.A..",
               "..A.A....A..", "..A.AAAAAA..", "..A.........", "..AAAAAAAAA."],
    "target": ["....AAAA....", "..AA....AA..", ".A..AAAA..A.", ".A.A....A.A.", "A..A.rr.A..A", "A..A.rr.A..A",
               ".A.A....A.A.", ".A..AAAA..A.", "..AA....AA..", "....AAAA...."],
    "rain": _rain_rows(),
}

def ascii_glyph(img, rows, accent, ox=2, oy=2, extra=None):
    pal = {"A": accent, "W": light(accent, 0.75), "D": dark(accent, 0.6), "w": (240, 240, 250), "k": (20, 16, 26),
           "r": (235, 50, 50), "R": (255, 100, 100), "G": (190, 255, 210), "g": (100, 220, 140)}
    if extra:
        pal.update(extra)
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch in pal:
                img.putpixel((ox + x, oy + y), pal[ch] + (255,))

def ascii_item(rows, palette, outline=(40, 18, 70)):
    img = new_img()
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch in palette:
                img.putpixel((x, y), palette[ch] + (255,))
    filled = {(x, y) for y in range(16) for x in range(16) if img.getpixel((x, y))[3]}
    for y in range(16):
        for x in range(16):
            if (x, y) not in filled and any((x + dx, y + dy) in filled for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                img.putpixel((x, y), outline + (255,))
    return img

def make_items_pixel():
    # music note (transparent background)
    note = ["................", ".......PPPPP....", ".......PpPPPP...", ".......Pp..PPP..", ".......Pp...PP..",
            ".......Pp....P..", ".......Pp.......", ".......Pp.......", "....PPPPp.......", "...PppPPP.......",
            "...PpPPPP.......", "...PPPPPP.......", "....PPPP........", "................"]
    img = ascii_item(note, {"P": (190, 120, 255), "p": (235, 205, 255)})
    for (x, y) in ((12, 9), (2, 3), (13, 12)):
        img.putpixel((x, y), (240, 215, 255, 255))
    save(img, "textures", "item", "music_note.png")
    # artist shuffler: two crossing arrows on a dark disc
    img = new_img()
    r = ImageDraw.Draw(img)
    r.ellipse([0, 0, 15, 15], fill=(18, 40, 58), outline=(110, 215, 255))
    c = (190, 240, 255)
    r.line([(3, 11), (5, 11), (9, 5), (11, 5)], fill=c)
    r.line([(3, 4), (5, 4), (9, 10), (11, 10)], fill=c)
    r.polygon([(11, 3), (13, 5), (11, 7)], fill=c)
    r.polygon([(11, 8), (13, 10), (11, 12)], fill=c)
    save(img, "textures", "item", "artist_shuffler.png")
    # chips + trust button
    img, _ = icon_base((70, 220, 110))
    ascii_glyph(img, [".........GG.", "........GG..", ".......GG...", "G.....GG....", "GG...GG.....", ".GG.GG......",
                      "..GGG.......", "...G........"], (70, 220, 110), oy=3)
    save(img, "textures", "item", "chip_unlocked.png")
    img, _ = icon_base((220, 70, 80))
    ascii_glyph(img, ["R......R", ".R....R.", "..R..R..", "...RR...", "...RR...", "..R..R..", ".R....R.", "R......R"],
                (220, 70, 80), ox=4, oy=4)
    save(img, "textures", "item", "chip_locked.png")
    img, _ = icon_base((90, 210, 205))
    ascii_glyph(img, ["..ww....ww..", ".wwww..wwww.", ".wwww..wwww.", "..ww....ww..", ".wwwwwwwwww.", "wwwwwwwwwwww",
                      "wwwwwwwwwwww"], (90, 210, 205), oy=3)
    save(img, "textures", "item", "btn_trust.png")

# ------------------------------------------------------------------- on-screen ability bar
# The bar reuses the 16x16 ability icons. Each HUD glyph cell is 16x20 source pixels (16px icon + 4px of
# transparent padding that lifts it above the action bar baseline), drawn 1:1 (height 20 = 20 rows).
# Set HUD_ASCENT to 40 for the big 2x bar, and change the advances in the plugin to 33 / 11 (gap 5).
HUD_ASCENT = 20
DIGIT_ROWS = {
    "0": "111101101101111", "1": "010110010010111", "2": "111001111100111", "3": "111001111001111",
    "4": "101101111001001", "5": "111100111001111", "6": "111100111101111", "7": "111001010010010",
    "8": "111101111101111", "9": "111101111001111",
}

def hud_digit(ch):
    """3x5 pixel digit with a 1px black outline, in a 5x20 cell, vertically centred on the icon."""
    cell = Image.new("RGBA", (5, 20), (0, 0, 0, 0))
    bits = DIGIT_ROWS[ch]
    on = {(x + 1, y + 6) for y in range(5) for x in range(3) if bits[y * 3 + x] == "1"}
    for (x, y) in on:
        for dx in (-1, 0, 1):
            for dy in (-1, 0, 1):
                if (x + dx, y + dy) not in on:
                    cell.putpixel((x + dx, y + dy), (0, 0, 0, 255))
    for (x, y) in on:
        cell.putpixel((x, y), (255, 255, 255, 255))
    if cell.getpixel((4, 8))[3] == 0:
        cell.putpixel((4, 8), (0, 0, 0, 1))      # pin the glyph width (right-most column must be non-empty)
    return cell

def hud_overlay(k):
    """Dark sweep over the top k rows of the icon (k/16 of the cooldown left), bright edge on its lower rim."""
    mask = Image.new("L", (16, 16), 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, 15, 15], radius=3, fill=255)
    cell = Image.new("RGBA", (16, 20), (0, 0, 0, 0))
    for y in range(k):
        for x in range(16):
            if mask.getpixel((x, y)):
                edge = (y == k - 1 and k < 16)
                cell.putpixel((x, y), (215, 215, 232, 200) if edge else (6, 5, 10, 190))
    if cell.getpixel((15, 8))[3] == 0:
        cell.putpixel((15, 8), (0, 0, 0, 1))
    return cell

def build_hud():
    """Contract with the plugin (graphicHud in Java):
       icons    U+E100 + artistIndex*3 + slot   (row 8 = locked)          icon advance = 17
       overlay  U+E140 + (frame-1)              (frame 1..16)             advance = 17
       digits   U+E160 + digit                                           advance = 6
       spaces   U+E200 + (advance + 64)         (advance -64..64)"""
    item = os.path.join(NS, "textures", "item")
    icons = Image.new("RGBA", (16 * 3, 20 * 9), (0, 0, 0, 0))
    for i, (key, _n, _c) in enumerate(ARTISTS):
        for n in range(3):
            icons.paste(Image.open(os.path.join(item, f"ability_{key}_{n + 1}.png")).convert("RGBA"), (16 * n, 20 * i))
    lock = Image.open(os.path.join(item, "lock.png")).convert("RGBA")
    for n in range(3):
        icons.paste(lock, (16 * n, 20 * 8))
    save(icons, "textures", "gui", "hud_icons.png")
    overlay = Image.new("RGBA", (16 * 16, 20), (0, 0, 0, 0))
    for k in range(1, 17):
        overlay.paste(hud_overlay(k), (16 * (k - 1), 0))
    save(overlay, "textures", "gui", "hud_overlay.png")
    digits = Image.new("RGBA", (5 * 10, 20), (0, 0, 0, 0))
    for d in range(10):
        digits.paste(hud_digit(str(d)), (5 * d, 0))
    save(digits, "textures", "gui", "hud_digits.png")
    providers = [{"type": "space", "advances": {chr(0xE200 + n + 64): n for n in range(-64, 65)}},
                 {"type": "bitmap", "file": "undergroundartists:gui/hud_icons.png", "ascent": HUD_ASCENT, "height": HUD_ASCENT,
                  "chars": ["".join(chr(0xE100 + r * 3 + c) for c in range(3)) for r in range(9)]},
                 {"type": "bitmap", "file": "undergroundartists:gui/hud_overlay.png", "ascent": HUD_ASCENT, "height": HUD_ASCENT,
                  "chars": ["".join(chr(0xE140 + k) for k in range(16))]},
                 {"type": "bitmap", "file": "undergroundartists:gui/hud_digits.png", "ascent": HUD_ASCENT, "height": HUD_ASCENT,
                  "chars": ["".join(chr(0xE160 + d) for d in range(10))]}]
    write_json({"providers": providers}, NS, "font", "hud.json")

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
    handheld = {"pizza_sword"}
    for name in item_names:
        write_json({"model": {"type": "minecraft:model", "model": f"undergroundartists:item/{name}"}},
                   NS, "items", f"{name}.json")
        write_json({"parent": "minecraft:item/handheld" if name in handheld else "minecraft:item/generated",
                    "textures": {"layer0": f"undergroundartists:item/{name}"}},
                   NS, "models", "item", f"{name}.json")

def main():
    names = []
    for i, (key, name, accent) in enumerate(ARTISTS):
        save(gui_art.menu_image(key, name, accent), "textures", "gui", f"menu_{key}.png")
        artist_icon(key, name, accent)
        names.append(f"artist_{key}")
        for n in range(3):
            ability_icon(key, n, accent)
            names.append(f"ability_{key}_{n + 1}")
    save(gui_art.trust_image(), "textures", "gui", "trust.png")
    make_items()
    make_items_pixel()
    build_hud()   # needs the item textures, so it runs after them
    names += ["lock", "chip_unlocked", "chip_locked", "btn_trust", "btn_hype", "btn_shuffle", "btn_back",
              "music_note", "artist_shuffler", "pizza_sword"]
    write_structure(names)
    import generate_sounds
    generate_sounds.generate(NS)
    print(f"Generated {len(names)} item models into {os.path.normpath(ROOT)}")

if __name__ == "__main__":
    main()
