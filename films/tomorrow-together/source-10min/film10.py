"""Tomorrow, Together - 10 minute procedurally drawn film. Free & open-source stack only."""
import sys, math, random, subprocess, json, re
import numpy as np
from functools import lru_cache
from PIL import Image, ImageDraw, ImageFilter, ImageFont
from script import SHOTS

W, H, FPS = 1280, 720, 24
RW, RH = 1408, 792
FONT_B = "/usr/share/fonts/opentype/inter/InterDisplay-Bold.otf"
FONT_M = "/usr/share/fonts/opentype/inter/InterDisplay-Medium.otf"
SKIN = (92, 58, 40); SKIN2 = (120, 78, 55); SKIN3 = (196, 150, 120); SKIN4 = (160, 110, 80)
HAIR = (28, 20, 18); YELLOW = (255, 196, 46); TEAL = (40, 170, 160); WHITE = (250, 248, 240)
GLOW = (120, 230, 255)

def lerp(a, b, t): return a + (b - a) * t
def lerpc(c1, c2, t): t = max(0, min(1, t)); return tuple(int(lerp(a, b, t)) for a, b in zip(c1, c2))
def ease(t): t = max(0, min(1, t)); return t * t * (3 - 2 * t)

@lru_cache(maxsize=64)
def vgrad(stops, w=RW, h=RH):
    ys = np.linspace(0, 1, h)[:, None]
    out = np.zeros((h, 1, 3))
    for (p0, c0), (p1, c1) in zip(stops, stops[1:]):
        m = (ys >= p0) & (ys <= p1)
        tt = np.clip((ys - p0) / max(1e-6, p1 - p0), 0, 1)
        for k in range(3):
            out[:, :, k] = np.where(m, c0[k] + (c1[k] - c0[k]) * tt, out[:, :, k])
    return Image.fromarray(np.repeat(out, w, axis=1).astype(np.uint8))

def bg(stops): return vgrad(tuple(stops)).copy()

def glow_layer(draw_fn, blur=18, scale=4):
    w, h = RW // scale, RH // scale
    g = Image.new("RGB", (w, h))
    draw_fn(ImageDraw.Draw(g), 1 / scale)
    g = g.filter(ImageFilter.GaussianBlur(blur / scale))
    return g.resize((RW, RH), Image.BILINEAR)

def add(base, layer):
    a = np.asarray(base, dtype=np.int16) + np.asarray(layer, dtype=np.int16)
    return Image.fromarray(np.clip(a, 0, 255).astype(np.uint8))

def circle(d, x, y, r, fill, outline=None, width=1):
    if r <= 0: return
    d.ellipse([x - r, y - r, x + r, y + r], fill=fill, outline=outline, width=width)

def person(d, x, y, s, shirt, skin=SKIN, hair=HAIR, bracelet=False, coat=None, headwrap=None, facing=0, arm_up=0.0,
           pants=(50, 50, 70), long_hair=False, glasses=False, walk=None):
    lo = hi = 0
    if walk is not None:
        lo = math.sin(walk) * 6 * s; hi = -lo
    d.rounded_rectangle([x - 14 * s + lo, y - 42 * s, x - 3 * s + lo, y], 4 * s, fill=pants)
    d.rounded_rectangle([x + 3 * s + hi, y - 42 * s, x + 14 * s + hi, y], 4 * s, fill=pants)
    body = coat or shirt
    d.rounded_rectangle([x - 20 * s, y - 88 * s, x + 20 * s, y - 38 * s], 14 * s, fill=body)
    if coat:
        d.polygon([(x - 7 * s, y - 88 * s), (x + 7 * s, y - 88 * s), (x, y - 66 * s)], fill=shirt)
    d.rounded_rectangle([x - 28 * s, y - 84 * s, x - 18 * s, y - 50 * s], 5 * s, fill=body)
    ax, ay = x + 23 * s, y - 82 * s
    ex = ax + math.sin(arm_up * 2.2) * 30 * s; ey = ay + math.cos(arm_up * 2.2) * 32 * s
    d.line([ax, ay, ex, ey], fill=body, width=max(1, int(10 * s)))
    circle(d, ex, ey, 5 * s, skin)
    if bracelet:
        circle(d, x - 23 * s, y - 52 * s, 4 * s, None, outline=(200, 90, 60), width=max(1, int(2.5 * s)))
    circle(d, x - 23 * s, y - 47 * s, 5 * s, skin)
    d.rectangle([x - 5 * s, y - 96 * s, x + 5 * s, y - 86 * s], fill=skin)
    if long_hair:
        d.rounded_rectangle([x - 19 * s, y - 122 * s, x + 19 * s, y - 84 * s], 10 * s, fill=hair)
    circle(d, x, y - 108 * s, 17 * s, skin)
    if headwrap:
        d.chord([x - 20 * s, y - 136 * s, x + 20 * s, y - 100 * s], 180, 360, fill=headwrap)
        circle(d, x, y - 128 * s, 13 * s, headwrap)
    else:
        d.chord([x - 18 * s, y - 128 * s, x + 18 * s, y - 100 * s], 170, 370, fill=hair)
    fx = x + facing * 6 * s
    if glasses:
        d.rounded_rectangle([fx - 13 * s, y - 113 * s, fx + 13 * s, y - 105 * s], 3 * s, fill=(30, 40, 60), outline=GLOW, width=max(1, int(1.5 * s)))
    else:
        circle(d, fx - 6 * s, y - 109 * s, 1.8 * s, (20, 15, 10)); circle(d, fx + 6 * s, y - 109 * s, 1.8 * s, (20, 15, 10))
    d.arc([fx - 6 * s, y - 106 * s, fx + 6 * s, y - 97 * s], 20, 160, fill=(40, 20, 15), width=max(1, int(1.6 * s)))

def amara_child(d, x, y, s, **kw): person(d, x, y, s, YELLOW, bracelet=True, **kw)
def amara_adult(d, x, y, s, **kw): person(d, x, y, s, YELLOW, bracelet=True, coat=(245, 248, 252), **kw)

def sparkles(d, t, n, box, color, seed, sc=1.0, speed=20):
    rnd = random.Random(seed); x0, y0, x1, y1 = box
    for i in range(n):
        px = rnd.uniform(x0, x1); py = rnd.uniform(y0, y1); sp = rnd.uniform(0.3, 1); ph = rnd.uniform(0, 6.28)
        yy = py - (t * speed * sp) % (y1 - y0)
        if yy < y0: yy += (y1 - y0)
        a = 0.5 + 0.5 * math.sin(t * 2 * sp + ph)
        circle(d, px * sc, yy * sc, (1.5 + 2.5 * sp) * sc, lerpc((0, 0, 0), color, a))

def stars(d, t, n, seed, h=RH * 0.6, col=(255, 255, 240)):
    rnd = random.Random(seed)
    for i in range(n):
        x = rnd.uniform(0, RW); y = rnd.uniform(0, h); a = 0.5 + 0.5 * math.sin(t * rnd.uniform(1, 3) + i)
        circle(d, x, y, rnd.uniform(0.8, 2), lerpc((20, 20, 40), col, a))

def planet_holo(d, cx, cy, r, t, earth=False, ring=True):
    circle(d, cx, cy, r, None, outline=GLOW, width=3)
    for k in range(-2, 3):
        yy = cy + k * r * 0.33; hw = math.sqrt(max(0, r * r - (yy - cy) ** 2))
        d.arc([cx - hw, yy - hw * 0.12, cx + hw, yy + hw * 0.12], 0, 360, fill=(70, 160, 200), width=2)
    for k in range(6):
        ww = abs(math.cos((t * 0.6 + k / 6 * math.pi) % math.pi)) * r
        d.arc([cx - ww, cy - r, cx + ww, cy + r], 0, 360, fill=(70, 160, 200), width=2)
    if earth:
        rnd = random.Random(3)
        for i in range(45):
            lon = rnd.uniform(0, 6.28); lat = rnd.uniform(-1.1, 1.1); rr = rnd.uniform(0.06, 0.16)
            x = math.sin(lon + t * 0.5) * math.cos(lat); z = math.cos(lon + t * 0.5) * math.cos(lat)
            if z > 0: circle(d, cx + x * r * 0.92, cy + math.sin(lat) * r * 0.92, rr * r * (0.4 + 0.6 * z), (80, 220, 140))
    elif ring:
        d.arc([cx - r * 1.7, cy - r * 0.35, cx + r * 1.7, cy + r * 0.35], 0, 360, fill=(255, 210, 120), width=3)

def tree(d, x, y, s, col=(90, 160, 80), trunk=(110, 75, 50), grow=1.0):
    if grow <= 0: return
    s = s * grow
    d.rectangle([x - 6 * s, y - 60 * s, x + 6 * s, y], fill=trunk)
    for dx, dy, r in [(0, -90, 38), (-28, -70, 28), (28, -70, 28), (0, -120, 26)]:
        circle(d, x + dx * s, y + dy * s, r * s, col)

def skyline(d, seed, base, col, h0=60, h1=260, win=None, t=0, x0=0, x1=RW, wmin=40, wmax=110):
    rnd = random.Random(seed); x = x0
    while x < x1:
        w = rnd.randint(wmin, wmax); h = rnd.randint(h0, h1)
        d.rectangle([x, base - h, x + w - 6, base], fill=col)
        if win:
            for wy in range(int(base - h + 12), int(base - 10), 22):
                for wx in range(int(x + 8), int(x + w - 16), 16):
                    if rnd.random() < 0.55:
                        d.rectangle([wx, wy, wx + 7, wy + 10], fill=win)
        x += w

def cloud(d, x, y, s, col=(255, 255, 255)):
    for dx, dy, r in [(0, 0, 30), (30, 5, 24), (-30, 6, 22), (14, -16, 22)]:
        circle(d, x + dx * s, y + dy * s, r * s, col)

def drone(d, x, y, s=1.0):
    d.rounded_rectangle([x - 22 * s, y - 6 * s, x + 22 * s, y + 6 * s], 4 * s, fill=(250, 250, 255))
    d.rectangle([x - 16 * s, y - 9 * s, x + 16 * s, y - 7 * s], fill=(40, 60, 100))
    for sx in (-26, 26):
        d.line([x + (sx - 10) * s, y - 10 * s, x + (sx + 10) * s, y - 10 * s], fill=(200, 200, 210), width=2)

def turbine(d, x, base, h, t, ph=0, col=(240, 240, 245)):
    d.line([x, base, x, base - h], fill=col, width=5)
    for b in range(3):
        a = t * 1.5 + ph + b * 2.094
        d.line([x, base - h, x + math.cos(a) * h * 0.4, base - h + math.sin(a) * h * 0.4], fill=col, width=4)

def solar_row(d, x, y, n, w=70, h=30):
    for i in range(n):
        xx = x + i * (w + 12)
        d.polygon([(xx, y), (xx + w, y), (xx + w - 10, y - h), (xx + 10, y - h)], fill=(40, 70, 140), outline=(150, 180, 230))
        d.line([xx + w / 2, y, xx + w / 2, y + 18], fill=(120, 120, 130), width=3)

def tablet(d, x, y, w, h, screen=(30, 120, 140)):
    d.rounded_rectangle([x, y, x + w, y + h], 8, fill=(20, 30, 40)); d.rounded_rectangle([x + 5, y + 5, x + w - 5, y + h - 5], 5, fill=screen)

def bubble(d, x, y, w, h, col):
    d.rounded_rectangle([x - w / 2, y - h / 2, x + w / 2, y + h / 2], 14, fill=col)
    for j in range(3):
        d.line([x - w / 2 + 14, y - 8 + j * 8, x - w / 2 + 14 + [w - 28, w * 0.5, w * 0.7][j], y - 8 + j * 8], fill=(90, 110, 140), width=3)

def floor(d, y, col): d.rectangle([0, y, RW, RH], fill=col)

# ================================================================ shots
def s_title(t, D, title=True):
    k = ease(t / D)
    im = bg([(0, lerpc((8, 10, 30), (40, 60, 120), k)), (0.7, lerpc((20, 20, 50), (250, 150, 90), k)), (1, lerpc((10, 10, 25), (255, 200, 120), k))])
    d = ImageDraw.Draw(im)
    skyline(d, 5, RH, lerpc((5, 5, 15), (60, 50, 70), k), 40, 220)
    return add(im, glow_layer(lambda g, s: (circle(g, RW / 2 * s, RH * s, 280 * s * (0.3 + k), lerpc((0, 0, 0), (255, 170, 80), k)),
                                           sparkles(g, t, 80, (0, 0, RW, RH), (180, 220, 255), 1, s)), blur=40))

def s_night_city(t, D):
    im = bg([(0, (6, 8, 25)), (0.75, (25, 25, 60)), (1, (40, 30, 60))])
    d = ImageDraw.Draw(im); stars(d, t, 120, 2)
    circle(d, 1150, 130, 40, (230, 230, 210)); circle(d, 1165, 120, 38, (6, 8, 25))
    skyline(d, 11, RH - 40, (18, 18, 40), 120, 380, (255, 200, 110), t)
    skyline(d, 12, RH, (10, 10, 25), 60, 200, (200, 160, 90), t, wmin=60, wmax=140)
    # flicker of "fear" red screens turning warm
    k = ease((t - 4) / 6)
    g = glow_layer(lambda g, s: [circle(g, (200 + i * 260) * s, (300 + (i % 2) * 90) * s, 50 * s, lerpc((120, 0, 20), (120, 90, 20), k)) for i in range(5)], blur=40)
    return add(im, g)

def s_dawn_city(t, D):
    k = ease(t / D)
    im = bg([(0, lerpc((60, 70, 130), (120, 170, 230), k)), (0.6, (255, 170, 110)), (1, (255, 215, 150))])
    d = ImageDraw.Draw(im)
    sy = 640 - k * 240; circle(d, 700, sy, 80, (255, 240, 200))
    skyline(d, 21, RH - 50, (110, 80, 100), 120, 360, None)
    for i in range(6): tree(d, 80 + i * 260, RH - 30, 1.1, (80, 140, 80))
    skyline(d, 22, RH, (70, 50, 70), 40, 140, None, wmin=80, wmax=160)
    for i in range(4): cloud(d, (100 + i * 380 + t * 15) % (RW + 200) - 100, 120 + (i % 2) * 60, 1.3, (255, 230, 210))
    return add(im, glow_layer(lambda g, s: circle(g, 700 * s, sy * s, 280 * s, (110, 70, 25)), blur=50))

def s_study_window(t, D):
    im = bg([(0, (70, 55, 60)), (1, (40, 32, 38))]); d = ImageDraw.Draw(im)
    wx0, wy0, wx1, wy1 = 120, 90, 640, 480
    win = vgrad(((0, (120, 160, 220)), (0.6, (255, 180, 120)), (1, (255, 220, 160))), wx1 - wx0, wy1 - wy0).copy()
    wd = ImageDraw.Draw(win); circle(wd, 300, 330 - t * 4, 60, (255, 235, 180))
    for i in range(6): wd.rectangle([i * 90, 300 + (i * 37) % 80, i * 90 + 70, 400], fill=(150, 100, 100))
    im.paste(win, (wx0, wy0)); d.rectangle([wx0 - 12, wy0 - 12, wx1 + 12, wy1 + 12], outline=(110, 80, 60), width=16)
    d.line([(wx0 + wx1) / 2, wy0, (wx0 + wx1) / 2, wy1], fill=(110, 80, 60), width=10)
    d.rectangle([1100, 160, 1300, 420], fill=(95, 70, 60))
    for r in range(4):
        for b in range(6): d.rectangle([1110 + b * 31, 170 + r * 62, 1132 + b * 31, 222 + r * 62], fill=[(200, 80, 70), (80, 140, 200), (230, 180, 60), (90, 170, 110)][(r + b) % 4])
    lift = ease((t - 3) / 2.5) * (0.6 + 0.4 * math.sin(t * 0.8))
    amara_child(d, 1000, 762, 2.4, facing=-1, arm_up=0.3 + lift * 0.9)
    d.rectangle([380, 600, RW, 640], fill=(140, 90, 55))
    d.polygon([(700, 600), (860, 585), (900, 600), (740, 615)], fill=(240, 235, 220))
    def gl(g, s):
        planet_holo(g, 790 * s, 400 * s, (75 + 6 * math.sin(t * 1.3)) * s, t)
        g.polygon([(760 * s, 595 * s), (820 * s, 595 * s), (870 * s, 460 * s), (710 * s, 460 * s)], fill=(20, 60, 80))
        sparkles(g, t, 40, (650, 290, 950, 600), GLOW, 2, s)
    im = add(im, glow_layer(gl, blur=14, scale=2)); d = ImageDraw.Draw(im)
    planet_holo(d, 790, 400, 75 + 6 * math.sin(t * 1.3), t)
    return im

def s_village_class(t, D):
    im = bg([(0, (140, 190, 235)), (0.55, (250, 225, 180)), (0.55, (200, 150, 100)), (1, (180, 130, 85))]); d = ImageDraw.Draw(im)
    tree(d, 1250, 470, 2.6, (80, 150, 70))
    d.polygon([(150, 260), (650, 160), (1150, 260)], fill=(150, 100, 60))  # thatched roof
    d.rectangle([200, 260, 1100, 440], fill=(225, 190, 140))
    d.rectangle([520, 290, 780, 420], fill=(40, 70, 60))  # board
    for i in range(4): d.line([550, 320 + i * 25, 550 + (i * 37 + int(t * 20)) % 200, 320 + i * 25], fill=(240, 240, 230), width=3)
    person(d, 860, 560, 2.2, (150, 60, 120), skin=SKIN2, long_hair=True, facing=-1, arm_up=1.1 + 0.2 * math.sin(t))
    rnd = random.Random(7)
    kids = []
    for row in range(2):
        for c in range(6):
            x = 140 + c * 200 + row * 90; y = 640 + row * 110
            kids.append((x, y, rnd.choice([(220, 90, 90), (90, 130, 220), (90, 180, 120), (230, 150, 60), (180, 110, 200)]), rnd.choice([SKIN, SKIN2, SKIN4])))
    for x, y, col, sk in kids:
        person(d, x, y, 1.3, col, skin=sk, facing=0)
    for x, y, col, sk in kids:
        tablet(d, x - 30, y - 50, 60, 36, screen=(40, 110, 130))
    def gl(g, s):
        for i, (x, y, _, _) in enumerate(kids):
            circle(g, x * s, (y - 32) * s, (36 + 8 * math.sin(t * 2 + i)) * s, (20, 70, 90))
    return add(im, glow_layer(gl, blur=20, scale=2))

def s_clinic(t, D):
    im = bg([(0, (235, 225, 205)), (0.72, (220, 205, 180)), (0.72, (150, 120, 95)), (1, (120, 95, 75))]); d = ImageDraw.Draw(im)
    d.rectangle([1040, 150, 1200, 300], fill=(255, 255, 255), outline=(200, 190, 170), width=6)
    d.rectangle([1105, 175, 1135, 275], fill=(220, 70, 70)); d.rectangle([1070, 210, 1170, 240], fill=(220, 70, 70))
    d.rectangle([60, 180, 260, 570], fill=(255, 230, 170)); amara_child(d, 160, 560, 1.9, facing=1)
    laugh = ease((t - 6) / 2)
    d.rectangle([520, 500, 820, 530], fill=(130, 90, 60))
    person(d, 640, 570, 2.3, (180, 110, 160), skin=SKIN2, hair=(210, 210, 210), facing=1, arm_up=laugh * 0.5)
    d.rectangle([520, 500, 820, 530], fill=(130, 90, 60))
    person(d, 950, 590, 2.5, TEAL, skin=(110, 70, 50), facing=-1, arm_up=1.25)
    tx, ty = 790, 420
    d.rounded_rectangle([tx, ty, tx + 120, ty + 80], 8, fill=(20, 40, 60))
    im = add(im, glow_layer(lambda g, s: (g.rounded_rectangle([tx * s, ty * s, (tx + 120) * s, (ty + 80) * s], 8 * s, fill=(30, 120, 140)),
                                          circle(g, 640 * s, 330 * s, 160 * s * laugh, (60, 40, 0))), blur=24))
    d = ImageDraw.Draw(im); pts = []
    for i in range(60):
        ph = (i / 60 + t * 0.6) % 1
        pts.append((tx + 8 + i * 1.73, ty + 45 - (30 if 0.45 < ph < 0.5 else (-12 if 0.5 < ph < 0.55 else 0))))
    d.line(pts, fill=(120, 255, 200), width=3)
    if laugh > 0.2:
        circle(d, tx + 100, ty + 18, 9, lerpc((20, 40, 60), (120, 255, 160), laugh))
        d.line([(tx + 95, ty + 18), (tx + 99, ty + 23), (tx + 106, ty + 13)], fill=(20, 40, 60), width=3)
    return im

def s_molecules(t, D):
    im = bg([(0, (12, 24, 48)), (1, (20, 50, 80))]); d = ImageDraw.Draw(im)
    rnd = random.Random(5)
    atoms = [(rnd.uniform(-1, 1), rnd.uniform(-1, 1), rnd.uniform(-1, 1)) for _ in range(26)]
    cols = [(255, 120, 120), (120, 200, 255), (255, 230, 120), (160, 255, 170)]
    a = t * 0.4
    proj = []
    for i, (x, y, z) in enumerate(atoms):
        xr = x * math.cos(a) - z * math.sin(a); zr = x * math.sin(a) + z * math.cos(a)
        sc = 1 / (2.6 - zr)
        proj.append((RW / 2 + xr * 900 * sc, RH / 2 + y * 700 * sc * 0.8, 26 * sc * 2, zr, cols[i % 4]))
    order = sorted(range(len(proj)), key=lambda i: proj[i][3])
    for i in range(len(proj)):
        for j in range(i + 1, len(proj)):
            if math.dist(atoms[i], atoms[j]) < 0.75:
                d.line([proj[i][:2], proj[j][:2]], fill=(90, 140, 190), width=3)
    for i in order:
        x, y, r, z, c = proj[i]; circle(d, x, y, r, lerpc((20, 40, 70), c, 0.5 + z * 0.4))
    # scanning beam + found
    found = ease((t - 7) / 2)
    sx = (t * 160) % RW
    g = glow_layer(lambda g, s: (g.rectangle([(sx - 20) * s, 0, (sx + 20) * s, RH * s], fill=(10, 60, 80)),
                                 circle(g, proj[order[-1]][0] * s, proj[order[-1]][1] * s, 120 * s * found, (100, 90, 20))), blur=30)
    im = add(im, g); d = ImageDraw.Draw(im)
    # data columns
    for c in range(14):
        x = 40 + c * 100
        for r in range(8):
            y = (r * 90 + t * 60 * (1 + c % 3)) % RH
            d.text((x, y), random.Random(c * 10 + r).choice(["C6H12", "N2", "0.98", "AI", "OK", "H2O", "fit", "92%"]), fill=(40, 90, 120), font=ImageFont.truetype(FONT_M, 14))
    return im

def s_farm(t, D):
    im = bg([(0, (110, 160, 220)), (0.45, (255, 190, 120)), (0.55, (255, 215, 150)), (1, (255, 215, 150))]); d = ImageDraw.Draw(im)
    circle(d, 960, 330, 70, (255, 240, 200))
    for i, tx in enumerate([180, 300, 1260]): turbine(d, tx, 400, 140, t, i)
    d.ellipse([-300, 380, 900, 720], fill=(110, 170, 80)); d.ellipse([500, 390, 1700, 740], fill=(95, 155, 70))
    floor(d, 490, (80, 145, 60))
    for i in range(-16, 17): d.line([RW / 2 + i * 12, 490, RW / 2 + i * 160, RH], fill=(60, 120, 45), width=6)
    def gl(g, s):
        circle(g, 960 * s, 330 * s, 160 * s, (90, 60, 20))
        for i in range(5):
            x = ((t * 60 + i * 300) % (RW + 200)) - 100; y = 270 + 30 * math.sin(t + i)
            for m in range(10): circle(g, (x + random.Random(i * 99 + m).uniform(-25, 25)) * s, (y + 20 + m * 14) * s, 3 * s, (60, 90, 110))
        for k in range(8):
            px = 150 + k * 160; circle(g, px * s, 700 * s, (14 + 10 * math.sin(t * 3 + k)) * s, (20, 80, 60))
    im = add(im, glow_layer(gl, blur=16, scale=2)); d = ImageDraw.Draw(im)
    for i in range(5):
        x = ((t * 60 + i * 300) % (RW + 200)) - 100; drone(d, x, 270 + 30 * math.sin(t + i))
    for k in range(8):
        px = 150 + k * 160; d.rectangle([px - 3, 680, px + 3, 712], fill=(200, 200, 210)); circle(d, px, 678, 6, (120, 255, 200))
    wx = 560 + t * 10
    person(d, wx, 720, 2.0, (200, 80, 120), skin=SKIN2, headwrap=(230, 160, 40), facing=1, walk=t * 4)
    tablet(d, wx + 20, 560, 50, 34)
    return im

def s_market(t, D):
    im = bg([(0, (160, 210, 240)), (0.6, (255, 235, 200)), (0.6, (210, 170, 120)), (1, (190, 150, 100))]); d = ImageDraw.Draw(im)
    skyline(d, 31, 480, (230, 200, 170), 80, 200)
    rnd = random.Random(2)
    for i in range(5):
        x = 60 + i * 280
        d.polygon([(x, 380), (x + 240, 380), (x + 220, 330), (x + 20, 330)], fill=[(230, 80, 80), (60, 150, 200), (240, 180, 60), (90, 170, 100), (200, 100, 180)][i])
        d.rectangle([x + 10, 380, x + 230, 560], fill=(170, 120, 80))
        for j in range(12):
            circle(d, x + 30 + (j % 6) * 36, 520 + (j // 6) * 20, 14, rnd.choice([(230, 70, 60), (250, 160, 40), (120, 190, 70), (250, 220, 70), (160, 80, 160)]))
    for i in range(7):
        x = (i * 230 + t * (30 + i * 8)) % (RW + 200) - 100
        person(d, x, 760, 1.8, rnd.choice([(220, 90, 90), (90, 130, 220), (90, 180, 120), (230, 150, 60)]), skin=rnd.choice([SKIN, SKIN2, SKIN4]), facing=1, walk=t * 5 + i)
    # delivery van
    vx = (t * 90) % (RW + 400) - 300
    d.rounded_rectangle([vx, 600, vx + 220, 690], 20, fill=(250, 250, 255)); d.rectangle([vx + 160, 615, vx + 210, 650], fill=(130, 200, 230))
    circle(d, vx + 50, 692, 20, (40, 40, 50)); circle(d, vx + 175, 692, 20, (40, 40, 50))
    d.text((vx + 30, 625), "FRESH", fill=(80, 170, 100), font=ImageFont.truetype(FONT_B, 26))
    return im

def s_energy(t, D):
    k = 0.5 + 0.5 * math.sin(t * 0.35)
    im = bg([(0, lerpc((120, 170, 230), (30, 40, 90), k)), (0.6, lerpc((255, 220, 170), (120, 80, 120), k)), (0.6, (90, 150, 80)), (1, (70, 120, 60))]); d = ImageDraw.Draw(im)
    circle(d, 300, 200 + k * 300, 60, (255, 240, 200))
    for i in range(6): turbine(d, 750 + i * 110, 470, 150 - i * 8, t * 1.4, i)
    for r in range(3): solar_row(d, 60 + r * 30, 560 + r * 70, 7)
    # grid lines + flowing energy
    poles = [(700, 600), (900, 560), (1100, 520), (1300, 480)]
    for a, b in zip(poles, poles[1:]): d.line([a, b], fill=(60, 60, 70), width=3)
    d.rectangle([1250, 380, 1380, 480], fill=(70, 80, 100)); d.text((1265, 410), "STORE", fill=(150, 255, 200), font=ImageFont.truetype(FONT_B, 24))
    def gl(g, s):
        circle(g, 300 * s, (200 + k * 300) * s, 160 * s, lerpc((90, 60, 20), (20, 15, 5), k))
        for i in range(8):
            p = (t * 0.3 + i / 8) % 1; seg = min(2, int(p * 3)); lp = p * 3 - seg
            x = lerp(poles[seg][0], poles[seg + 1][0], lp); y = lerp(poles[seg][1], poles[seg + 1][1], lp)
            circle(g, x * s, y * s, 14 * s, (40, 120, 90))
        g.rectangle([1250 * s, (480 - 100 * (0.3 + 0.7 * (1 - k))) * s, 1380 * s, 480 * s], fill=(20, 80, 50))
    return add(im, glow_layer(gl, blur=16, scale=2))

def s_forest(t, D):
    im = bg([(0, (130, 190, 235)), (0.5, (220, 235, 220)), (0.5, (150, 120, 80)), (1, (120, 95, 65))]); d = ImageDraw.Draw(im)
    rnd = random.Random(9)
    for row in range(4):
        for i in range(10):
            x = 50 + i * 145 + (row % 2) * 70; y = 420 + row * 100
            gr = ease((t - 1 - (i * 0.25 + row * 0.6)) / 2.5)
            d.ellipse([x - 20, y - 4, x + 20, y + 4], fill=(100, 80, 55))
            tree(d, x, y, 0.6 + row * 0.25, rnd.choice([(70, 150, 70), (90, 170, 80), (60, 130, 70)]), grow=max(0.15, gr))
    # satellite + scan
    sx = 200 + t * 80
    d.rectangle([sx - 20, 60, sx + 20, 90], fill=(220, 220, 230)); d.rectangle([sx - 70, 68, sx - 24, 82], fill=(50, 80, 150)); d.rectangle([sx + 24, 68, sx + 70, 82], fill=(50, 80, 150))
    return add(im, glow_layer(lambda g, s: g.polygon([(sx * s, 90 * s), ((sx - 160) * s, RH * s), ((sx + 160) * s, RH * s)], fill=(15, 45, 30)), blur=30))

def waves(d, t, y0, cols, amp=10):
    for k, col in enumerate(cols):
        pts = [(x, y0 + k * 40 + amp * math.sin(x / 90 + t * (1 + k * 0.3) + k)) for x in range(0, RW + 20, 20)]
        d.polygon(pts + [(RW, RH), (0, RH)], fill=col)

def s_ocean(t, D):
    im = bg([(0, (120, 180, 230)), (0.4, (220, 235, 245)), (0.4, (40, 120, 170)), (1, (10, 40, 80))]); d = ImageDraw.Draw(im)
    for i in range(3): cloud(d, (200 + i * 450 + t * 12) % (RW + 200) - 100, 100 + i * 30, 1.4)
    waves(d, t, 316, [(50, 140, 190)], 6)
    bx = 200 + t * 35
    d.polygon([(bx, 300), (bx + 200, 300), (bx + 170, 335), (bx + 30, 335)], fill=(250, 250, 255)); d.rectangle([bx + 70, 260, bx + 130, 300], fill=(230, 240, 250))
    d.rectangle([bx + 80, 268, bx + 120, 285], fill=(40, 70, 140))
    # plastic being collected
    rnd = random.Random(4)
    for i in range(14):
        px = rnd.uniform(0, RW); py = rnd.uniform(330, 440)
        if px > bx + 60: d.rectangle([px, py, px + 14, py + 8], fill=rnd.choice([(230, 80, 80), (80, 160, 230), (240, 220, 80)]))
    # whale underwater
    wx = RW - (t * 50) % (RW + 600) + 200
    d.ellipse([wx - 180, 520, wx + 180, 620], fill=(40, 70, 110)); d.polygon([(wx + 170, 570), (wx + 260, 530), (wx + 250, 610)], fill=(40, 70, 110))
    circle(d, wx - 120, 560, 6, (220, 230, 240))
    for i in range(12):
        fx = (i * 130 + t * 70) % RW; fy = 450 + (i * 53) % 250
        d.polygon([(fx, fy), (fx + 22, fy - 8), (fx + 22, fy + 8)], fill=(250, 180, 80))
    return add(im, glow_layer(lambda g, s: [circle(g, (wx - 50 + k * 40) * s, (520 - k * 30 - (t * 30 % 60)) * s, (20 + k * 10) * s, (0, 30, 40)) for k in range(4)], blur=20))

def s_reef(t, D):
    im = bg([(0, (40, 140, 190)), (1, (8, 40, 80))]); d = ImageDraw.Draw(im)
    floor(d, 640, (210, 190, 140))
    rnd = random.Random(8)
    for i in range(16):
        x = 40 + i * 88; gr = ease((t - i * 0.25) / 2.5)
        col = rnd.choice([(255, 120, 150), (255, 170, 90), (180, 120, 240), (120, 230, 200)])
        for b in range(5):
            a = -math.pi / 2 + (b - 2) * 0.35
            L = 120 * gr * rnd.uniform(0.6, 1)
            d.line([x, 650, x + math.cos(a) * L, 650 + math.sin(a) * L], fill=col, width=10)
            circle(d, x + math.cos(a) * L, 650 + math.sin(a) * L, 9 * gr, col)
    for i in range(20):
        fx = (i * 97 + t * (40 + i % 5 * 12)) % (RW + 100) - 50; fy = 200 + (i * 71) % 330 + 10 * math.sin(t * 2 + i)
        c = [(255, 200, 60), (255, 120, 80), (120, 200, 255)][i % 3]
        d.ellipse([fx - 16, fy - 8, fx + 16, fy + 8], fill=c); d.polygon([(fx - 16, fy), (fx - 28, fy - 9), (fx - 28, fy + 9)], fill=c)
    # little robot gardener
    rx = 300 + t * 40
    d.rounded_rectangle([rx - 40, 560, rx + 40, 600], 12, fill=(230, 235, 240)); circle(d, rx + 30, 575, 7, GLOW)
    def gl(g, s):
        for i in range(8): g.polygon([((i * 200 + t * 20) % RW * s, 0), (((i * 200 + t * 20) % RW + 80) * s, 0), (((i * 200 + t * 20) % RW - 100) * s, RH * s)], fill=(20, 40, 45))
        circle(g, (rx + 30) * s, 575 * s, 30 * s, (20, 70, 90))
    return add(im, glow_layer(gl, blur=30))

def bus(d, x, y, col=(60, 170, 120)):
    d.rounded_rectangle([x, y - 80, x + 300, y], 18, fill=col)
    for i in range(6): d.rectangle([x + 20 + i * 45, y - 66, x + 55 + i * 45, y - 36], fill=(190, 230, 250))
    circle(d, x + 60, y + 4, 18, (40, 40, 50)); circle(d, x + 240, y + 4, 18, (40, 40, 50))

def s_city_day(t, D):
    im = bg([(0, (130, 190, 240)), (0.62, (235, 240, 240)), (0.62, (200, 200, 195)), (1, (170, 175, 170))]); d = ImageDraw.Draw(im)
    skyline(d, 41, 490, (190, 205, 220), 150, 380, (230, 240, 250))
    for x in range(0, RW, 300):  # rooftop gardens
        d.rectangle([x + 40, 300, x + 140, 310], fill=(100, 170, 90))
    skyline(d, 42, 490, (230, 220, 205), 60, 200, (250, 240, 220), wmin=90, wmax=160)
    for i in range(9): tree(d, 60 + i * 170, 560, 1.0, (90, 170, 80))
    d.rectangle([0, 600, RW, 640], fill=(120, 125, 130))
    bus(d, (t * 80) % (RW + 600) - 400, 630)
    rnd = random.Random(6)
    for i in range(8):
        x = (i * 190 + t * (25 + i * 5)) % (RW + 200) - 100
        person(d, x, 760, 1.5, rnd.choice([(220, 90, 90), (90, 130, 220), (90, 180, 120), (230, 150, 60), YELLOW]), skin=rnd.choice([SKIN, SKIN2, SKIN3, SKIN4]), facing=1, walk=t * 5 + i)
    # bicycle
    bxx = (t * 120) % (RW + 300) - 150
    circle(d, bxx, 700, 22, None, (40, 40, 40), 4); circle(d, bxx + 60, 700, 22, None, (40, 40, 40), 4)
    d.line([bxx, 700, bxx + 30, 670, bxx + 60, 700], fill=(220, 80, 80), width=4)
    return im

def s_city_night(t, D):
    im = bg([(0, (10, 14, 40)), (0.65, (40, 40, 90)), (0.65, (30, 30, 45)), (1, (20, 20, 30))]); d = ImageDraw.Draw(im)
    stars(d, t, 80, 3, 300)
    skyline(d, 51, 515, (30, 32, 60), 150, 400, (255, 210, 120))
    lamps = [80 + i * 160 for i in range(9)]
    wx = (t * 70) % (RW + 200) - 100
    for x in lamps: d.line([x, 700, x, 560], fill=(80, 80, 90), width=5)
    person(d, wx, 760, 1.6, YELLOW, skin=SKIN, facing=1, walk=t * 5)
    def gl(g, s):
        for x in lamps:
            b = max(0.15, 1 - abs(x - wx) / 260)
            circle(g, x * s, 560 * s, 90 * s * b, lerpc((0, 0, 0), (140, 110, 50), b))
            g.polygon([((x - 10) * s, 560 * s), ((x + 10) * s, 560 * s), ((x + 70) * s, RH * s), ((x - 70) * s, RH * s)], fill=lerpc((0, 0, 0), (60, 50, 20), b))
    return add(im, glow_layer(gl, blur=20, scale=2))

def s_video_call(t, D):
    im = bg([(0, (255, 220, 170)), (1, (240, 180, 130))]); d = ImageDraw.Draw(im)
    sx0, sy0, sx1, sy1 = 800, 140, 1340, 560
    night = vgrad(((0, (20, 30, 70)), (1, (60, 70, 120))), sx1 - sx0, sy1 - sy0).copy(); nd = ImageDraw.Draw(night)
    rnd = random.Random(8)
    for i in range(10):
        bx = i * 60; bh = rnd.randint(80, 220); nd.rectangle([bx, sy1 - sy0 - bh, bx + 50, sy1 - sy0], fill=(30, 35, 60))
        for wy in range(sy1 - sy0 - bh + 10, sy1 - sy0 - 10, 25): nd.rectangle([bx + 10, wy, bx + 18, wy + 10], fill=(255, 220, 120))
    person(nd, 270, 430, 2.0, (200, 60, 70), skin=SKIN2, facing=-1, arm_up=0.7 + 0.25 * math.sin(t * 4))
    for i in range(60):
        nd.ellipse([0, 0, 0, 0]); px = rnd.uniform(0, sx1 - sx0); py = (rnd.uniform(0, 500) + t * 40 * rnd.uniform(0.5, 1.2)) % (sy1 - sy0); circle(nd, px, py, 2, (240, 240, 255))
    im.paste(night, (sx0, sy0)); d.rounded_rectangle([sx0 - 14, sy0 - 14, sx1 + 14, sy1 + 14], 20, outline=(40, 40, 50), width=14)
    d.rectangle([0, 600, 800, RH], fill=(170, 110, 70))
    d.rectangle([60, 120, 300, 330], fill=(255, 245, 210), outline=(150, 100, 70), width=8); circle(d, 180, 230, 40, (255, 210, 120))
    for i in range(3): circle(d, 380 + i * 60, 200, 22, [(230, 90, 60), (250, 180, 60), (120, 180, 80)][i])
    d.line([360, 230, 560, 230], fill=(120, 80, 50), width=6)
    person(d, 380, 730, 2.6, (230, 120, 40), skin=(85, 55, 38), headwrap=(40, 140, 120), facing=1, arm_up=0.6 + 0.15 * math.sin(t * 3))
    d.rectangle([0, 600, 800, 620], fill=(140, 90, 55))
    def path(i, p): return (lerp(500, 940, p) if i % 2 == 0 else lerp(940, 500, p)), 380 - math.sin(p * math.pi) * 180
    im = add(im, glow_layer(lambda g, s: [g.rounded_rectangle([(path(i, (t * 0.22 + i / 4) % 1)[0] - 50) * s, (path(i, (t * 0.22 + i / 4) % 1)[1] - 22) * s,
                                                               (path(i, (t * 0.22 + i / 4) % 1)[0] + 50) * s, (path(i, (t * 0.22 + i / 4) % 1)[1] + 22) * s], 14 * s,
                                                              fill=(60, 160, 200) if i % 2 else (200, 140, 60)) for i in range(4)], blur=18, scale=2))
    d = ImageDraw.Draw(im)
    for i in range(4):
        p = (t * 0.22 + i / 4) % 1; x, y = path(i, p); bubble(d, x, y, 100, 44, lerpc((255, 220, 170), WHITE, math.sin(p * math.pi)))
    return im

def s_globe_links(t, D):
    im = bg([(0, (8, 12, 35)), (1, (20, 30, 70))]); d = ImageDraw.Draw(im); stars(d, t, 150, 4, RH)
    cx, cy, r = RW / 2, RH / 2 + 20, 250
    circle(d, cx, cy, r, (30, 80, 150))
    rnd = random.Random(3); pts = []
    for i in range(40):
        lon = rnd.uniform(0, 6.28); lat = rnd.uniform(-1.1, 1.1); rr = rnd.uniform(0.05, 0.14)
        x = math.sin(lon + t * 0.25) * math.cos(lat); z = math.cos(lon + t * 0.25) * math.cos(lat)
        if z > 0:
            px, py = cx + x * r * 0.95, cy + math.sin(lat) * r * 0.95
            circle(d, px, py, rr * r * (0.4 + 0.6 * z), (90, 180, 110)); pts.append((px, py))
    def gl(g, s):
        circle(g, cx * s, cy * s, (r + 30) * s, (10, 30, 60))
        for i in range(len(pts) - 1):
            if (i * 7) % 3 == 0:
                a, b = pts[i], pts[(i * 5 + 3) % len(pts)]
                mx, my = (a[0] + b[0]) / 2, (a[1] + b[1]) / 2 - 80
                for k in range(12):
                    u = k / 11; x = (1 - u) ** 2 * a[0] + 2 * (1 - u) * u * mx + u * u * b[0]; y = (1 - u) ** 2 * a[1] + 2 * (1 - u) * u * my + u * u * b[1]
                    circle(g, x * s, y * s, 4 * s, (120, 200, 255))
    im = add(im, glow_layer(gl, blur=10, scale=2))
    return im

def s_accessibility(t, D):
    im = bg([(0, (255, 190, 140)), (0.5, (250, 220, 190)), (0.62, (200, 190, 170)), (1, (170, 160, 140))]); d = ImageDraw.Draw(im)
    skyline(d, 61, 480, (230, 190, 170), 80, 220)
    d.rectangle([0, 600, RW, 620], fill=(150, 145, 135))
    for i in range(3): d.rectangle([420 + i * 60, 620 + i * 20, 900, 640 + i * 20], fill=(180, 175, 165))  # steps
    tx = 300 + t * 18
    person(d, tx, 700, 2.3, (90, 110, 180), skin=SKIN2, glasses=True, facing=1, walk=t * 3)
    person(d, 1150, 700, 2.2, (220, 120, 160), skin=SKIN3, long_hair=True, hair=(120, 70, 40), facing=-1, arm_up=0.9 + 0.2 * math.sin(t * 3))
    def gl(g, s):
        g.polygon([(tx + 10) * s, 450 * s, (tx + 350) * s, 560 * s, (tx + 350) * s, 720 * s], fill=(15, 50, 60))
        circle(g, 1150 * s, 470 * s, 70 * s, (30, 60, 80))
    im = add(im, glow_layer(gl, blur=26))
    d = ImageDraw.Draw(im)
    lab = ["step ahead", "friend smiling", "orange sky"][int(t / 4) % 3]
    f = ImageFont.truetype(FONT_M, 24)
    d.rounded_rectangle([tx + 40, 380, tx + 60 + f.getlength(lab), 420], 12, fill=(20, 40, 60)); d.text((tx + 50, 385), lab, fill=GLOW, font=f)
    d.rounded_rectangle([960, 330, 1330, 380], 12, fill=(255, 255, 255)); d.text((975, 340), "\"So good to see you!\"", fill=(40, 60, 90), font=f)
    return im

def wheelchair(d, x, y, s, shirt, skin):
    circle(d, x, y - 30 * s, 32 * s, None, (60, 60, 70), max(2, int(5 * s)))
    person(d, x + 5 * s, y - 20 * s, s, shirt, skin=skin, facing=1, pants=(60, 60, 90))
    d.rectangle([x - 30 * s, y - 70 * s, x + 30 * s, y - 60 * s], fill=(60, 60, 70))

def s_wheelchair_park(t, D):
    im = bg([(0, (140, 200, 240)), (0.55, (230, 240, 230)), (0.55, (130, 190, 100)), (1, (100, 160, 80))]); d = ImageDraw.Draw(im)
    for i in range(7): tree(d, 80 + i * 210, 470, 1.5, (80, 150, 70))
    d.rounded_rectangle([0, 600, RW, 680], 30, fill=(225, 215, 195))
    x = 150 + t * 45
    wheelchair(d, x, 680, 1.8, (230, 120, 60), SKIN)
    person(d, x + 140, 680, 1.9, YELLOW, bracelet=True, facing=-1, walk=t * 5)
    d.polygon([(1100, 600), (1380, 520), (1380, 600)], fill=(200, 190, 175))  # ramp
    return add(im, glow_layer(lambda g, s: sparkles(g, t, 40, (0, 0, RW, 500), (255, 255, 200), 12, s, 10), blur=8, scale=2))

def s_mural(t, D):
    im = bg([(0, (245, 240, 230)), (0.8, (235, 228, 215)), (0.8, (190, 170, 150)), (1, (170, 150, 130))]); d = ImageDraw.Draw(im)
    prog = ease((t - 0.5) / (D * 0.7)); rnd = random.Random(4)
    elems = [("c", (300, 220, 80), (255, 190, 60)), ("r", (680, 300, 720, 600), (120, 80, 50))]
    for i in range(14): elems.append(("c", (700 + rnd.uniform(-170, 170), 230 + rnd.uniform(-90, 90), rnd.uniform(45, 75)), rnd.choice([(90, 180, 90), (120, 200, 100), (250, 120, 140), (70, 160, 120)])))
    for i in range(5): elems.append(("r", (920 + i * 85, 440 - (i % 2) * 40, 990 + i * 85, 600), [(90, 140, 220), (240, 150, 70), (200, 90, 120), (120, 190, 200), (250, 200, 80)][i]))
    n = len(elems)
    for i, (kind, g, col) in enumerate(elems):
        lo = ease(prog * n - i); fill = lerpc((245, 240, 230), col, lo) if lo > 0 else None; out = GLOW if lo < 1 else None
        if kind == "c": circle(d, g[0], g[1], g[2], fill, outline=out, width=3)
        else: d.rectangle(g, fill=fill, outline=out, width=3)
    im = add(im, glow_layer(lambda g, s: (g.polygon([(700 * s, 800 * s), (110 * s, 80 * s), (1350 * s, 80 * s)], fill=(10, 30, 40)),
                                          sparkles(g, t, 30, (110, 80, 1300, 600), (255, 220, 120), 9, s)), blur=30))
    d = ImageDraw.Draw(im)
    person(d, 330, 760, 2.0, (220, 90, 90), skin=SKIN2, facing=-1, arm_up=0.9 + 0.2 * math.sin(t * 3))
    amara_child(d, 620, 760, 2.2, facing=-1, arm_up=1.1 + 0.3 * math.sin(t * 2.5))
    person(d, 1100, 760, 1.9, (90, 130, 220), skin=SKIN3, hair=(90, 50, 30), facing=-1, arm_up=0.8 + 0.2 * math.sin(t * 3.5 + 1))
    return im

def s_music(t, D):
    im = bg([(0, (60, 30, 80)), (1, (130, 60, 90))]); d = ImageDraw.Draw(im)
    floor(d, 620, (90, 50, 70))
    person(d, 450, 720, 2.6, (90, 180, 200), skin=SKIN, facing=1, arm_up=0.4)
    # humming waveform transforms into notes
    pts = [(560 + i * 6, 420 + 30 * math.sin(i / 5 + t * 4) * math.sin(i / 40 * math.pi)) for i in range(120)]
    def gl(g, s):
        g.line([(x * s, y * s) for x, y in pts], fill=(120, 200, 255), width=max(1, int(6 * s)))
        for k in range(10):
            p = (t * 0.15 + k / 10) % 1; x = 1300 * p + 100; y = 200 + 60 * math.sin(k + t)
            circle(g, x * s, y * s, 18 * s, (120, 80, 140))
    im = add(im, glow_layer(gl, blur=12, scale=2)); d = ImageDraw.Draw(im)
    d.line(pts, fill=(200, 240, 255), width=3)
    for k in range(10):
        p = (t * 0.15 + k / 10) % 1; x = 1300 * p + 100; y = 200 + 60 * math.sin(k + t)
        circle(d, x, y, 12, (255, 230, 150)); d.line([x + 11, y, x + 11, y - 40], fill=(255, 230, 150), width=4)
    # grandmother writing on right
    person(d, 1100, 720, 2.3, (200, 120, 60), skin=SKIN2, hair=(220, 220, 220), facing=-1)
    tablet(d, 980, 520, 110, 75, screen=(250, 245, 230))
    for i in range(int(min(5, t))): d.line([990, 535 + i * 11, 990 + 80, 535 + i * 11], fill=(120, 120, 140), width=2)
    return im

def table(d, x0, x1, y, col=(150, 100, 60)):
    d.rectangle([x0, y, x1, y + 20], fill=col); d.rectangle([x0 + 20, y + 20, x0 + 40, RH], fill=col); d.rectangle([x1 - 40, y + 20, x1 - 20, RH], fill=col)

def s_family_time(t, D):
    im = bg([(0, (255, 200, 140)), (1, (230, 160, 110))]); d = ImageDraw.Draw(im)
    d.rectangle([100, 100, 600, 420], fill=(255, 210, 150), outline=(140, 90, 60), width=10)
    circle(d, 350, 380 - t * 6, 70, (255, 160, 90))
    people = [(820, SKIN, (220, 90, 90), False), (980, SKIN2, (90, 130, 220), False), (1140, SKIN, YELLOW, True), (680, SKIN2, (200, 120, 60), False)]
    for i, (x, sk, sh, br) in enumerate(people):
        person(d, x, 700, 2.0 if i != 2 else 1.6, sh, skin=sk, bracelet=br, facing=-1 if x > 900 else 1, arm_up=0.5 + 0.2 * math.sin(t * 2 + i))
    table(d, 560, 1300, 600)
    for i in range(5): circle(d, 640 + i * 140, 590, 26, (250, 245, 235)); circle(d, 640 + i * 140, 588, 16, [(220, 120, 60), (120, 180, 80), (240, 200, 80), (200, 80, 80), (150, 100, 60)][i])
    # robot doing dishes in background
    rx = 1300
    d.rounded_rectangle([rx - 40, 380, rx + 40, 480], 16, fill=(230, 235, 240)); circle(d, rx, 360, 28, (230, 235, 240)); circle(d, rx - 9, 358, 5, GLOW); circle(d, rx + 9, 358, 5, GLOW)
    return add(im, glow_layer(lambda g, s: (circle(g, 900 * s, 450 * s, 400 * s, (50, 30, 5)), circle(g, 350 * s, (380 - t * 6) * s, 200 * s, (90, 50, 20))), blur=50))

def s_community(t, D):
    im = bg([(0, (120, 180, 235)), (0.6, (240, 230, 210)), (0.6, (120, 180, 90)), (1, (90, 150, 70))]); d = ImageDraw.Draw(im)
    for i in range(6): tree(d, 100 + i * 250, 470, 1.4, (80, 150, 70))
    # garden beds
    for i in range(4): d.rectangle([150 + i * 300, 560, 380 + i * 300, 600], fill=(120, 80, 50)); [circle(d, 170 + i * 300 + j * 40, 555, 14, (90, 180, 80)) for j in range(6)]
    rnd = random.Random(10)
    for i in range(9):
        x = 100 + i * 150 + 20 * math.sin(t + i)
        person(d, x, 740, rnd.uniform(1.3, 2.0), rnd.choice([(220, 90, 90), (90, 130, 220), (90, 180, 120), (230, 150, 60), YELLOW, (180, 110, 200)]),
               skin=rnd.choice([SKIN, SKIN2, SKIN3, SKIN4]), facing=rnd.choice([-1, 1]), arm_up=0.6 + 0.4 * math.sin(t * 2 + i), long_hair=i % 3 == 0)
    return add(im, glow_layer(lambda g, s: sparkles(g, t, 40, (0, 0, RW, 520), (255, 255, 210), 13, s, 8), blur=8, scale=2))

def s_lab(t, D):
    k = ease(t / D)
    im = bg([(0, lerpc((80, 110, 170), (140, 180, 230), k)), (0.6, (255, 190, 130)), (1, (255, 225, 170))]); d = ImageDraw.Draw(im)
    circle(d, 1160, 560 - k * 100, 90, (255, 240, 200))
    for x in range(0, RW, 220): d.rectangle([x, 0, x + 10, RH], fill=(210, 215, 225))
    floor(d, 600, (225, 230, 240))
    for i, x in enumerate([120, 260, 1330]):
        person(d, x, 690, 1.7, (150, 170, 200), skin=[(90, 60, 45), SKIN3, (150, 100, 70)][i], coat=(235, 240, 248), facing=1 if x < 600 else -1, long_hair=i == 1, hair=(80, 50, 30) if i == 1 else HAIR)
    im = add(im, glow_layer(lambda g, s: (circle(g, 1160 * s, (560 - k * 100) * s, 220 * s, (90, 60, 20)), circle(g, 600 * s, 360 * s, 160 * s, (10, 50, 70)),
                                          sparkles(g, t, 40, (420, 180, 800, 560), GLOW, 6, s)), blur=24, scale=2))
    d = ImageDraw.Draw(im); planet_holo(d, 600, 360, 125, t, earth=True)
    amara_adult(d, 920, 760, 3.0, facing=1 if t > 5 else -1, arm_up=0.25)
    return im

def s_space(t, D):
    im = bg([(0, (5, 5, 20)), (0.6, (40, 20, 50)), (0.6, (170, 90, 60)), (1, (130, 60, 40))]); d = ImageDraw.Draw(im); stars(d, t, 200, 7, RH * 0.6)
    circle(d, 1100, 160, 50, (200, 160, 120)); d.arc([1020, 140, 1180, 180], 0, 360, fill=(230, 200, 150), width=3)
    rnd = random.Random(2)
    pts = [(x, 475 + rnd.randint(-20, 20)) for x in range(0, RW + 60, 60)]
    d.polygon(pts + [(RW, RH), (0, RH)], fill=(150, 75, 50))
    # domes
    for i, (x, r) in enumerate([(350, 130), (650, 90), (880, 110)]):
        d.chord([x - r, 620 - r, x + r, 620 + r], 180, 360, fill=(200, 230, 240))
        for j in range(5): circle(d, x - r * 0.7 + j * r * 0.35, 600, 14, (90, 180, 90))
    d.rectangle([200, 620, 1050, 640], fill=(180, 170, 170))
    # rocket rising
    ry = 520 - max(0, t - 3) ** 2 * 6
    d.polygon([(1250, ry - 80), (1225, ry), (1275, ry)], fill=(240, 240, 245)); d.rectangle([1225, ry, 1275, ry + 70], fill=(240, 240, 245))
    def gl(g, s):
        circle(g, 1250 * s, (ry + 100) * s, 50 * s * (1 if t > 3 else 0), (150, 80, 20))
        for x, r in [(350, 130), (650, 90), (880, 110)]: circle(g, x * s, 600 * s, r * s, (20, 50, 30))
        # telescope scan finding planet
        circle(g, 250 * s, 160 * s, 60 * s * ease((t - 4) / 2), (30, 80, 100))
    im = add(im, glow_layer(gl, blur=24, scale=2)); d = ImageDraw.Draw(im)
    f = ease((t - 4) / 2)
    if f > 0: circle(d, 250, 160, 18, lerpc((5, 5, 20), (90, 200, 240), f)); d.text((280, 180), "new world", fill=lerpc((5, 5, 20), GLOW, f), font=ImageFont.truetype(FONT_M, 22))
    return im

def s_council(t, D):
    im = bg([(0, (240, 230, 215)), (0.7, (225, 215, 195)), (0.7, (160, 130, 100)), (1, (140, 110, 85))]); d = ImageDraw.Draw(im)
    d.ellipse([280, 560, 1130, 690], fill=(150, 100, 60))
    rnd = random.Random(11); cols = [(220, 90, 90), (90, 130, 220), (90, 180, 120), (230, 150, 60), (180, 110, 200), YELLOW, TEAL]
    seats = [(320 + i * 130, 590 if i % 2 else 560) for i in range(7)]
    for i, (x, y) in enumerate(seats):
        person(d, x, y + 10, 1.9, cols[i], skin=[SKIN, SKIN3, SKIN2, SKIN4, SKIN, SKIN3, SKIN2][i], facing=0, long_hair=i % 2 == 0, hair=HAIR if i % 3 else (110, 70, 40),
               headwrap=(200, 80, 60) if i == 4 else None, arm_up=0.6 + (0.6 if int(t / 3) % 7 == i else 0))
    d.ellipse([280, 600, 1130, 730], fill=(150, 100, 60))
    def gl(g, s):
        circle(g, 705 * s, 420 * s, 110 * s, (20, 60, 80))
    im = add(im, glow_layer(gl, blur=30, scale=2)); d = ImageDraw.Draw(im)
    planet_holo(d, 705, 420, 60, t, ring=False)
    for i, word in enumerate(["fairness", "honesty", "everyone"]):
        a = ease((t - 2 - i * 2.5) / 1)
        if a > 0:
            f = ImageFont.truetype(FONT_B, 30); x = 160 + i * 430; y = 160
            d.rounded_rectangle([x, y, x + 260, y + 56], 20, fill=lerpc((240, 230, 215), (255, 255, 255), a)); d.text((x + 130 - f.getlength(word) / 2, y + 10), word, fill=lerpc((240, 230, 215), (60, 90, 140), a), font=f)
    return im

def s_hands(t, D):
    im = bg([(0, (40, 50, 90)), (0.6, (230, 140, 100)), (1, (255, 200, 140))]); d = ImageDraw.Draw(im)
    skins = [SKIN, SKIN3, SKIN2, SKIN4, (70, 45, 30), (210, 170, 140)]
    cx, cy = RW / 2, RH / 2 + 60
    k = ease(t / 4)
    for i, sk in enumerate(skins):
        a = i / len(skins) * 2 * math.pi + t * 0.05
        r = lerp(560, 150, k)
        x = cx + math.cos(a) * r; y = cy + math.sin(a) * r * 0.55
        d.line([x + math.cos(a) * 400, y + math.sin(a) * 220, x, y], fill=sk, width=46); circle(d, x, y, 34, sk)
    return add(im, glow_layer(lambda g, s: (circle(g, cx * s, cy * s, 220 * s * k, (120, 90, 40)), sparkles(g, t, 50, (0, 0, RW, RH), (255, 230, 180), 14, s)), blur=40))

def s_teaching(t, D):
    im = bg([(0, (30, 30, 70)), (0.6, (200, 110, 90)), (0.6, (110, 70, 60)), (1, (80, 50, 45))]); d = ImageDraw.Draw(im)
    stars(d, t, 60, 9, 250)
    skyline(d, 71, 470, (60, 40, 60), 60, 180, (255, 200, 110))
    d.rectangle([380, 620, 1000, 650], fill=(140, 90, 55))  # bench
    amara_adult(d, 560, 760, 2.6, facing=1, arm_up=0.8 + 0.2 * math.sin(t))
    person(d, 820, 760, 1.8, (230, 100, 140), skin=SKIN2, long_hair=False, facing=-1, arm_up=1.0 + 0.4 * math.sin(t * 2))
    d.rectangle([380, 620, 1000, 650], fill=(140, 90, 55))
    def gl(g, s):
        planet_holo(g, 690 * s, 330 * s, 70 * s, t)
        sparkles(g, t, 40, (500, 200, 900, 500), GLOW, 15, s)
    im = add(im, glow_layer(gl, blur=14, scale=2)); d = ImageDraw.Draw(im); planet_holo(d, 690, 330, 70, t)
    return im

def s_sunrise_end(t, D):
    k = ease(t / D)
    im = bg([(0, lerpc((40, 50, 100), (120, 170, 230), k)), (0.6, (255, 170, 110)), (1, (255, 215, 150))]); d = ImageDraw.Draw(im)
    sy = 640 - k * 200; circle(d, RW / 2, sy, 90, (255, 240, 200))
    d.ellipse([-200, 520, RW + 200, 1000], fill=(90, 150, 80))
    rnd = random.Random(16)
    for i in range(11):
        x = 150 + i * 110
        person(d, x, 700 + abs(i - 5) * 6, 1.5, rnd.choice([(220, 90, 90), (90, 130, 220), (90, 180, 120), (230, 150, 60), YELLOW, (180, 110, 200)]),
               skin=rnd.choice([SKIN, SKIN2, SKIN3, SKIN4]), facing=0, arm_up=1.4 if i % 2 else 0.4)
    return add(im, glow_layer(lambda g, s: circle(g, RW / 2 * s, sy * s, 350 * s, (120, 80, 30)), blur=50))

def s_end_title(t, D): return s_title(D, D)

KIND = {k[2:]: v for k, v in globals().items() if k.startswith("s_")}

# ================================================================ timing
VO = json.load(open("vo_dur.json"))
def plan():
    pad = {}
    durs = []
    for i, (ch, kind, txt) in enumerate(SHOTS):
        v = VO[str(i)]
        if kind == "title": d = 7
        elif kind == "end_title": d = 9
        else: d = v + 9.0 + (2.5 if ch else 0)
        durs.append(d)
    return durs
DURS = plan()
VO_START = lambda i: 2.0 + (2.5 if SHOTS[i][0] and SHOTS[i][1] not in ("title",) else 0)

def text_center(img, txt, y, size, font, alpha, color=WHITE, shadow=True):
    if alpha <= 0.01: return
    f = ImageFont.truetype(font, size)
    ov = Image.new("RGBA", img.size, (0, 0, 0, 0)); od = ImageDraw.Draw(ov)
    w = od.textlength(txt, font=f); x = (img.size[0] - w) / 2
    if shadow: od.text((x + 2, y + 3), txt, font=f, fill=(0, 0, 0, int(150 * alpha)))
    od.text((x, y), txt, font=f, fill=color + (int(255 * alpha),)); img.alpha_composite(ov)

def wrap(txt, size, maxw):
    f = ImageFont.truetype(FONT_M, size); lines = [""]
    for w_ in txt.split():
        test = (lines[-1] + " " + w_).strip()
        if f.getlength(test) > maxw and lines[-1]: lines.append(w_)
        else: lines[-1] = test
    return lines

def sentences(txt):
    parts = re.split(r'(?<=[.!?:])\s+', txt.strip())
    out = []; buf = ""
    for p in parts:
        buf = (buf + " " + p).strip()
        if len(buf) > 40: out.append(buf); buf = ""
    if buf: out.append(buf) if not out else out.__setitem__(-1, out[-1] + " " + buf) if len(buf) < 25 else out.append(buf)
    return out

def render(i):
    ch, kind, txt = SHOTS[i]; D = DURS[i]; n = int(round(D * FPS))
    fn = KIND[kind]
    caps = []
    if txt:
        segs = sentences(txt); total = sum(len(s) for s in segs); vs = VO_START(i); vd = VO[str(i)]; acc = 0
        for s in segs:
            a = vs + vd * acc / total; acc += len(s); b = vs + vd * acc / total
            caps.append((a, b + 0.3, s))
    rnd = random.Random(i)
    zdir = rnd.choice([1, -1]); px = rnd.uniform(-0.03, 0.03)
    p = subprocess.Popen(["ffmpeg", "-y", "-loglevel", "error", "-f", "rawvideo", "-pix_fmt", "rgb24", "-s", f"{W}x{H}", "-r", str(FPS), "-i", "-",
                          "-c:v", "libx264", "-preset", "fast", "-crf", "20", "-pix_fmt", "yuv420p", f"shot_{i:02d}.mp4"], stdin=subprocess.PIPE)
    for f in range(n):
        t = f / FPS
        img = fn(t, D)
        u = t / D
        zoom = 1.0 + 0.07 * (u if zdir > 0 else 1 - u)
        cw, chh = RW / zoom, RH / zoom
        cx = RW / 2 + px * RW * (u - 0.5); cy = RH / 2
        img = img.crop((int(cx - cw / 2), int(cy - chh / 2), int(cx + cw / 2), int(cy + chh / 2))).resize((W, H), Image.BICUBIC).convert("RGBA")
        if kind == "title":
            text_center(img, "Tomorrow, Together", H * 0.40, 84, FONT_B, ease((t - 1.5) / 1.5) * (1 - ease((t - 5.8) / 0.8)))
            text_center(img, "A film about the future we can build", H * 0.55, 30, FONT_M, ease((t - 2.5) / 1.5) * (1 - ease((t - 5.8) / 0.8)))
        if kind == "end_title":
            text_center(img, "Tomorrow, Together", H * 0.36, 84, FONT_B, ease((t - 0.5) / 1.2))
            text_center(img, "The future is something we build.", H * 0.52, 34, FONT_M, ease((t - 1.8) / 1.2))
            text_center(img, "Made entirely with free, open-source tools", H * 0.86, 20, FONT_M, ease((t - 3.5) / 1.2) * 0.85)
        if ch and kind != "title":
            a = ease((t - 0.3) / 0.7) * (1 - ease((t - 3.6) / 0.7))
            if a > 0:
                ov = Image.new("RGBA", img.size, (0, 0, 0, 0)); ImageDraw.Draw(ov).rectangle([0, 0, W, H], fill=(0, 0, 0, int(90 * a))); img.alpha_composite(ov)
                parts = ch.split(": ")
                if len(parts) == 2:
                    text_center(img, parts[0].upper(), H * 0.36, 26, FONT_M, a)
                    text_center(img, parts[1], H * 0.43, 64, FONT_B, a)
                else:
                    text_center(img, parts[0], H * 0.42, 64, FONT_B, a)
        for (a0, b0, s) in caps:
            a = ease((t - a0) / 0.3) * (1 - ease((t - b0) / 0.3))
            if a > 0.01:
                lines = wrap(s, 32, 1020)
                ov = Image.new("RGBA", img.size, (0, 0, 0, 0)); od = ImageDraw.Draw(ov)
                top = H - 56 - 44 * len(lines)
                od.rounded_rectangle([100, top - 14, W - 100, H - 42], 18, fill=(0, 0, 0, int(115 * a))); img.alpha_composite(ov)
                for li, line in enumerate(lines): text_center(img, line, top + li * 44, 32, FONT_M, a)
        frame = img.convert("RGB")
        fade = 1
        if i == 0: fade = min(1, t / 1.0)
        if i == len(SHOTS) - 1: fade = min(1, (D - t) / 2.0)
        if fade < 1: frame = Image.fromarray((np.asarray(frame) * max(0, fade)).astype(np.uint8))
        p.stdin.write(frame.tobytes())
    p.stdin.close(); p.wait()

if __name__ == "__main__":
    if sys.argv[1] == "plan":
        print(len(SHOTS), "shots, total", sum(DURS) - 0.8 * (len(SHOTS) - 1))
    elif sys.argv[1] == "sheet":
        ims = []
        for i, (ch, kind, txt) in enumerate(SHOTS):
            ims.append(KIND[kind](DURS[i] * 0.6, DURS[i]).resize((320, 180)))
        cols = 6; rows = (len(ims) + cols - 1) // cols
        sh = Image.new("RGB", (320 * cols, 180 * rows))
        for k, im in enumerate(ims): sh.paste(im, ((k % cols) * 320, (k // cols) * 180))
        sh.save("sheet10.png")
    else:
        for a in sys.argv[1:]: render(int(a))
