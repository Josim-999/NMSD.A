"""Tomorrow, Together - procedurally drawn short film.
Usage: python3 film.py <scene_index>  -> writes scene_<i>.mp4 (silent)
"""
import sys, math, random, subprocess
import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

W, H, FPS = 1280, 720, 24
SS = 1.1                      # render slightly larger for a slow camera push
RW, RH = int(W * SS), int(H * SS)
FONT_B = "/usr/share/fonts/opentype/inter/InterDisplay-Bold.otf"
FONT_M = "/usr/share/fonts/opentype/inter/InterDisplay-Medium.otf"
FONT_T = "/usr/share/fonts/opentype/inter/Inter-Thin.otf"

SKIN = (92, 58, 40); SKIN2 = (120, 78, 55); HAIR = (28, 20, 18)
YELLOW = (255, 196, 46); TEAL = (40, 170, 160); WHITE = (250, 248, 240)
GLOW = (120, 230, 255)

DUR = {0: 4.5, 1: 9, 2: 9, 3: 9, 4: 9, 5: 9, 6: 9.5, 7: 6}

def lerp(a, b, t): return a + (b - a) * t
def lerpc(c1, c2, t): return tuple(int(lerp(a, b, t)) for a, b in zip(c1, c2))
def ease(t): t = max(0, min(1, t)); return t * t * (3 - 2 * t)

def vgrad(stops, w=RW, h=RH):
    """vertical gradient from list of (pos, color)"""
    ys = np.linspace(0, 1, h)[:, None]
    out = np.zeros((h, 1, 3))
    for (p0, c0), (p1, c1) in zip(stops, stops[1:]):
        m = (ys >= p0) & (ys <= p1)
        t = np.clip((ys - p0) / max(1e-6, p1 - p0), 0, 1)
        for k in range(3):
            out[:, :, k] = np.where(m, c0[k] + (c1[k] - c0[k]) * t, out[:, :, k])
    return Image.fromarray(np.repeat(out, w, axis=1).astype(np.uint8))

def glow_layer(size, draw_fn, blur=18, scale=4):
    """draw on a small canvas, blur, upscale: cheap soft glow"""
    w, h = size[0] // scale, size[1] // scale
    g = Image.new("RGB", (w, h), (0, 0, 0))
    draw_fn(ImageDraw.Draw(g), 1 / scale)
    g = g.filter(ImageFilter.GaussianBlur(blur / scale))
    return g.resize(size, Image.BILINEAR)

def add(base, layer):
    a = np.asarray(base, dtype=np.int16) + np.asarray(layer, dtype=np.int16)
    return Image.fromarray(np.clip(a, 0, 255).astype(np.uint8))

def circle(d, x, y, r, fill, outline=None, width=1):
    d.ellipse([x - r, y - r, x + r, y + r], fill=fill, outline=outline, width=width)

def person(d, x, y, s, shirt, skin=SKIN, hair=HAIR, bracelet=False, coat=None, headwrap=None, facing=0, arm_up=0.0):
    """stylised figure standing with feet at (x,y), height ~ 100*s"""
    # legs
    d.rounded_rectangle([x - 14 * s, y - 42 * s, x - 3 * s, y], 4 * s, fill=(50, 50, 70))
    d.rounded_rectangle([x + 3 * s, y - 42 * s, x + 14 * s, y], 4 * s, fill=(50, 50, 70))
    # body
    body = coat or shirt
    d.rounded_rectangle([x - 20 * s, y - 88 * s, x + 20 * s, y - 38 * s], 14 * s, fill=body)
    if coat:
        d.polygon([(x - 7 * s, y - 88 * s), (x + 7 * s, y - 88 * s), (x, y - 66 * s)], fill=shirt)
    # arms
    d.rounded_rectangle([x - 28 * s, y - 84 * s, x - 18 * s, y - 50 * s], 5 * s, fill=body)
    ax, ay = x + 23 * s, y - 82 * s
    ex = ax + math.sin(arm_up * 2.2) * 30 * s; ey = ay + math.cos(arm_up * 2.2) * 32 * s
    d.line([ax, ay, ex, ey], fill=body, width=int(10 * s))
    circle(d, ex, ey, 5 * s, skin)
    if bracelet:
        circle(d, x - 23 * s, y - 52 * s, 4 * s, None, outline=(200, 90, 60), width=max(1, int(2.5 * s)))
    circle(d, x - 23 * s, y - 47 * s, 5 * s, skin)
    # head
    d.rectangle([x - 5 * s, y - 96 * s, x + 5 * s, y - 86 * s], fill=skin)
    circle(d, x, y - 108 * s, 17 * s, skin)
    if headwrap:
        d.chord([x - 20 * s, y - 136 * s, x + 20 * s, y - 100 * s], 180, 360, fill=headwrap)
        circle(d, x, y - 128 * s, 13 * s, headwrap)
    else:
        d.chord([x - 18 * s, y - 128 * s, x + 18 * s, y - 100 * s], 170, 370, fill=hair)
    # face: eyes + smile
    fx = x + facing * 6 * s
    circle(d, fx - 6 * s, y - 109 * s, 1.8 * s, (20, 15, 10))
    circle(d, fx + 6 * s, y - 109 * s, 1.8 * s, (20, 15, 10))
    d.arc([fx - 6 * s, y - 106 * s, fx + 6 * s, y - 97 * s], 20, 160, fill=(40, 20, 15), width=max(1, int(1.6 * s)))

def sparkles(d, t, n, box, color, seed, sc=1.0):
    rnd = random.Random(seed)
    x0, y0, x1, y1 = box
    for i in range(n):
        px = rnd.uniform(x0, x1); py = rnd.uniform(y0, y1); sp = rnd.uniform(0.3, 1)
        ph = rnd.uniform(0, 6.28)
        yy = py - (t * 20 * sp) % (y1 - y0)
        if yy < y0: yy += (y1 - y0)
        a = 0.5 + 0.5 * math.sin(t * 2 * sp + ph)
        r = (1.5 + 2.5 * sp) * sc
        circle(d, px * sc, yy * sc, r, lerpc((0, 0, 0), color, a))

# ---------------------------------------------------------------- scenes

def planet_holo(d, cx, cy, r, t, sc=1.0, earth=False):
    cx, cy, r = cx * sc, cy * sc, r * sc
    circle(d, cx, cy, r, None, outline=GLOW, width=max(1, int(3 * sc)))
    # latitude lines rotate
    for k in range(-2, 3):
        yy = cy + k * r * 0.33
        hw = math.sqrt(max(0, r * r - (yy - cy) ** 2))
        d.arc([cx - hw, yy - hw * 0.12, cx + hw, yy + hw * 0.12], 0, 360, fill=(70, 160, 200), width=max(1, int(1.5 * sc)))
    for k in range(6):
        ph = (t * 0.6 + k / 6 * math.pi) % math.pi
        ww = abs(math.cos(ph)) * r
        d.arc([cx - ww, cy - r, cx + ww, cy + r], 0, 360, fill=(70, 160, 200), width=max(1, int(1.5 * sc)))
    if earth:
        rnd = random.Random(3)
        for i in range(40):
            lon = rnd.uniform(0, 6.28); lat = rnd.uniform(-1.1, 1.1); rr = rnd.uniform(0.06, 0.16)
            x = math.sin(lon + t * 0.5) * math.cos(lat); z = math.cos(lon + t * 0.5) * math.cos(lat)
            if z > 0:
                px, py = cx + x * r * 0.92, cy + math.sin(lat) * r * 0.92
                circle(d, px, py, rr * r * (0.4 + 0.6 * z), (80, 220, 140))
    else:
        # ring
        d.arc([cx - r * 1.7, cy - r * 0.35, cx + r * 1.7, cy + r * 0.35], 0, 360, fill=(255, 210, 120), width=max(1, int(3 * sc)))

def scene0(t, D):  # intro: night to dawn, title
    k = ease(t / D)
    bg = vgrad([(0, lerpc((8, 10, 30), (40, 60, 120), k)), (0.7, lerpc((20, 20, 50), (250, 150, 90), k)), (1, lerpc((10, 10, 25), (255, 200, 120), k))])
    d = ImageDraw.Draw(bg)
    # horizon city silhouette
    rnd = random.Random(5)
    x = 0
    while x < RW:
        w = rnd.randint(30, 90); h = rnd.randint(40, 200)
        d.rectangle([x, RH - h, x + w, RH], fill=lerpc((5, 5, 15), (60, 50, 70), k))
        x += w
    g = glow_layer((RW, RH), lambda gd, s: (circle(gd, RW / 2 * s, RH * s, 260 * s * (0.3 + k), lerpc((0, 0, 0), (255, 170, 80), k)),
                                            sparkles(gd, t, 70, (0, 0, RW, RH), (180, 220, 255), 1, s)), blur=40)
    return add(bg, g), [("Tomorrow, Together", ease((t - 1.2) / 1.5) * (1 - ease((t - 3.6) / 0.8)), 76, FONT_B, 0.45)]

def scene1(t, D):  # learning
    bg = vgrad([(0, (70, 55, 60)), (1, (40, 32, 38))])
    d = ImageDraw.Draw(bg)
    # window with dawn
    wx0, wy0, wx1, wy1 = 120, 90, 640, 480
    win = vgrad([(0, (120, 160, 220)), (0.6, (255, 180, 120)), (1, (255, 220, 160))], wx1 - wx0, wy1 - wy0)
    wd = ImageDraw.Draw(win)
    circle(wd, 300, 330 - t * 6, 60, (255, 235, 180))
    for i in range(6):
        wd.rectangle([i * 90, 300 + (i * 37) % 80, i * 90 + 70, 400], fill=(150, 100, 100))
    bg.paste(win, (wx0, wy0))
    d.rectangle([wx0 - 12, wy0 - 12, wx1 + 12, wy1 + 12], outline=(110, 80, 60), width=16)
    d.line([(wx0 + wx1) / 2, wy0, (wx0 + wx1) / 2, wy1], fill=(110, 80, 60), width=10)
    # sunbeam
    beam = Image.new("RGB", (RW, RH)); bd = ImageDraw.Draw(beam)
    bd.polygon([(wx0, wy0), (wx1, wy0), (1200, RH), (420, RH)], fill=(40, 28, 10))
    bg = add(bg, beam.filter(ImageFilter.GaussianBlur(30)))
    d = ImageDraw.Draw(bg)
    # desk
    d.rectangle([380, 560, 1300, 600], fill=(140, 90, 55)); d.rectangle([400, 600, 430, RH], fill=(110, 70, 40)); d.rectangle([1230, 600, 1260, RH], fill=(110, 70, 40))
    d.polygon([(700, 560), (860, 545), (900, 560), (740, 575)], fill=(240, 235, 220))  # notebook
    # girl seated (draw standing figure but desk covers legs)
    lift = ease((t - 3) / 2.5)
    person(d, 1000, 722, 2.4, YELLOW, bracelet=True, facing=-1, arm_up=0.3 + lift * 0.9)
    d.rectangle([380, 560, 1300, 600], fill=(140, 90, 55))
    def gl(gd, s):
        planet_holo(gd, 790, 360, 75 + 6 * math.sin(t * 1.3), t, s)
        gd.polygon([(760 * s, 555 * s), (820 * s, 555 * s), (870 * s, 420 * s), (710 * s, 420 * s)], fill=(20, 60, 80))
        sparkles(gd, t, 40, (650, 250, 950, 560), GLOW, 2, s)
    bg = add(bg, glow_layer((RW, RH), gl, blur=14, scale=2))
    d = ImageDraw.Draw(bg)
    planet_holo(d, 790, 360, 75 + 6 * math.sin(t * 1.3), t)
    return bg, []

def scene2(t, D):  # health
    bg = vgrad([(0, (235, 225, 205)), (0.72, (220, 205, 180)), (0.72, (150, 120, 95)), (1, (120, 95, 75))])
    d = ImageDraw.Draw(bg)
    d.rectangle([980, 150, 1140, 300], fill=(255, 255, 255), outline=(200, 190, 170), width=6)
    d.rectangle([1045, 175, 1075, 275], fill=(220, 70, 70)); d.rectangle([1010, 210, 1110, 240], fill=(220, 70, 70))
    # doorway with light + girl
    d.rectangle([60, 180, 260, 540], fill=(255, 230, 170))
    person(d, 160, 530, 1.9, YELLOW, bracelet=True, facing=1)
    # elder seated on bench
    d.rectangle([520, 470, 820, 500], fill=(130, 90, 60))
    laugh = ease((t - 4) / 1.5)
    person(d, 640, 540, 2.3, (180, 110, 160), skin=SKIN2, hair=(210, 210, 210), facing=1, arm_up=laugh * 0.5)
    d.rectangle([520, 470, 820, 500], fill=(130, 90, 60))
    # nurse
    person(d, 930, 560, 2.5, TEAL, skin=(110, 70, 50), facing=-1, arm_up=1.25)
    # tablet
    tx, ty = 770, 390
    d.rounded_rectangle([tx, ty, tx + 120, ty + 80], 8, fill=(20, 40, 60))
    def gl(gd, s):
        gd.rounded_rectangle([tx * s, ty * s, (tx + 120) * s, (ty + 80) * s], 8 * s, fill=(30, 120, 140))
        circle(gd, 640 * s, 300 * s, 140 * s * laugh, (60, 40, 0))
    bg = add(bg, glow_layer((RW, RH), gl, blur=24))
    d = ImageDraw.Draw(bg)
    pts = []
    for i in range(60):
        x = tx + 8 + i * 1.73
        ph = (i / 60 + t * 0.6) % 1
        y = ty + 45 - (30 if 0.45 < ph < 0.5 else (-12 if 0.5 < ph < 0.55 else 0))
        pts.append((x, y))
    d.line(pts, fill=(120, 255, 200), width=3)
    if laugh > 0.2:
        a = laugh
        circle(d, tx + 100, ty + 18, 9, lerpc((20, 40, 60), (120, 255, 160), a))
        d.line([(tx + 95, ty + 18), (tx + 99, ty + 23), (tx + 106, ty + 13)], fill=(20, 40, 60), width=3)
    return bg, []

def scene3(t, D):  # planet / farms
    bg = vgrad([(0, (110, 160, 220)), (0.45, (255, 190, 120)), (0.55, (255, 215, 150)), (1, (255, 215, 150))])
    d = ImageDraw.Draw(bg)
    circle(d, 900, 330, 70, (255, 240, 200))
    # turbines
    for i, tx in enumerate([180, 300, 1180]):
        d.line([tx, 390, tx, 250], fill=(240, 240, 245), width=5)
        for b in range(3):
            a = t * 1.5 + i + b * 2.094
            d.line([tx, 250, tx + math.cos(a) * 55, 250 + math.sin(a) * 55], fill=(245, 245, 250), width=4)
    # hills
    d.ellipse([-300, 360, 900, 700], fill=(110, 170, 80)); d.ellipse([500, 370, 1700, 720], fill=(95, 155, 70))
    d.rectangle([0, 470, RW, RH], fill=(80, 145, 60))
    # crop rows in perspective
    for i in range(-14, 15):
        d.line([RW / 2 + i * 12, 470, RW / 2 + i * 160, RH], fill=(60, 120, 45), width=6)
    # drones
    def gl(gd, s):
        circle(gd, 900 * s, 330 * s, 160 * s, (90, 60, 20))
        for i in range(5):
            x = ((t * 70 + i * 260) % (RW + 200)) - 100
            y = 260 + 30 * math.sin(t + i)
            for m in range(10):
                circle(gd, (x + random.Random(i * 99 + m).uniform(-25, 25)) * s, (y + 20 + m * 14) * s, 3 * s, (60, 90, 110))
    bg = add(bg, glow_layer((RW, RH), gl, blur=16, scale=2))
    d = ImageDraw.Draw(bg)
    for i in range(5):
        x = ((t * 70 + i * 260) % (RW + 200)) - 100
        y = 260 + 30 * math.sin(t + i)
        d.rounded_rectangle([x - 22, y - 6, x + 22, y + 6], 4, fill=(250, 250, 255))
        d.rectangle([x - 16, y - 9, x + 16, y - 7], fill=(40, 60, 100))  # solar
        for sx in (-26, 26):
            d.line([x + sx - 10, y - 10, x + sx + 10, y - 10], fill=(200, 200, 210), width=2)
    # walkers
    wx = 520 + t * 12
    person(d, wx, 690, 2.0, (90, 120, 170), facing=1)
    person(d, wx + 70, 690, 1.45, YELLOW, bracelet=True, facing=1)
    return bg, []

def scene4(t, D):  # connection
    bg = vgrad([(0, (255, 220, 170)), (1, (240, 180, 130))])
    d = ImageDraw.Draw(bg)
    # right side: night snowy city in a screen frame
    sx0, sy0, sx1, sy1 = 760, 140, 1300, 560
    night = vgrad([(0, (20, 30, 70)), (1, (60, 70, 120))], sx1 - sx0, sy1 - sy0)
    nd = ImageDraw.Draw(night)
    rnd = random.Random(8)
    for i in range(10):
        bx = i * 60; bh = rnd.randint(80, 220)
        nd.rectangle([bx, sy1 - sy0 - bh, bx + 50, sy1 - sy0], fill=(30, 35, 60))
        for wy in range(sy1 - sy0 - bh + 10, sy1 - sy0 - 10, 25):
            nd.rectangle([bx + 10, wy, bx + 18, wy + 10], fill=(255, 220, 120))
    person(nd, 270, 430, 2.0, (200, 60, 70), skin=SKIN2, facing=-1, arm_up=0.7 + 0.25 * math.sin(t * 4))
    for i in range(60):
        px = rnd.uniform(0, sx1 - sx0); py = (rnd.uniform(0, 500) + t * 40 * rnd.uniform(0.5, 1.2)) % (sy1 - sy0)
        circle(nd, px, py, 2, (240, 240, 255))
    bg.paste(night, (sx0, sy0))
    d.rounded_rectangle([sx0 - 14, sy0 - 14, sx1 + 14, sy1 + 14], 20, outline=(40, 40, 50), width=14)
    # kitchen left
    d.rectangle([0, 560, 760, RH], fill=(170, 110, 70))
    d.rectangle([60, 120, 300, 330], fill=(255, 245, 210), outline=(150, 100, 70), width=8)
    circle(d, 180, 230, 40, (255, 210, 120))
    for i in range(3):
        circle(d, 380 + i * 60, 200, 22, [(230, 90, 60), (250, 180, 60), (120, 180, 80)][i])
    d.line([360, 230, 560, 230], fill=(120, 80, 50), width=6)
    person(d, 360, 690, 2.6, (230, 120, 40), skin=(85, 55, 38), headwrap=(40, 140, 120), facing=1, arm_up=0.6 + 0.15 * math.sin(t * 3))
    d.rectangle([0, 560, 760, 580], fill=(140, 90, 55))
    # translation bubbles travelling between
    def gl(gd, s):
        for i in range(4):
            p = ((t * 0.25 + i / 4) % 1)
            x = lerp(480, 900, p) if i % 2 == 0 else lerp(900, 480, p); y = 360 - math.sin(p * math.pi) * 180
            gd.rounded_rectangle([(x - 40) * s, (y - 20) * s, (x + 40) * s, (y + 20) * s], 14 * s, fill=(60, 160, 200) if i % 2 else (200, 140, 60))
    bg = add(bg, glow_layer((RW, RH), gl, blur=18, scale=2))
    d = ImageDraw.Draw(bg)
    for i in range(4):
        p = ((t * 0.25 + i / 4) % 1)
        x = lerp(480, 900, p) if i % 2 == 0 else lerp(900, 480, p); y = 360 - math.sin(p * math.pi) * 180
        a = math.sin(p * math.pi)
        col = lerpc((255, 220, 170), WHITE, a)
        d.rounded_rectangle([x - 40, y - 20, x + 40, y + 20], 14, fill=col)
        for j in range(3):
            d.line([x - 26, y - 8 + j * 8, x - 26 + [52, 36, 44][j], y - 8 + j * 8], fill=lerpc(col, (90, 110, 140), a), width=3)
    return bg, []

def scene5(t, D):  # creativity
    bg = vgrad([(0, (245, 240, 230)), (0.8, (235, 228, 215)), (0.8, (190, 170, 150)), (1, (170, 150, 130))])
    d = ImageDraw.Draw(bg)
    wall = (110, 80, 1300, 560)
    prog = ease((t - 0.5) / 7)
    rnd = random.Random(4)
    # mural elements: sun, tree, houses; outlines first then colour
    elems = []
    elems.append(("c", (300, 220, 80), (255, 190, 60)))
    for i in range(14):
        elems.append(("c", (700 + rnd.uniform(-170, 170), 230 + rnd.uniform(-90, 90), rnd.uniform(45, 75)), rnd.choice([(90, 180, 90), (120, 200, 100), (250, 120, 140), (70, 160, 120)])))
    elems.insert(1, ("r", (680, 300, 720, 540), (120, 80, 50)))
    for i in range(4):
        elems.append(("r", (920 + i * 85, 400 - (i % 2) * 40, 990 + i * 85, 540), [(90, 140, 220), (240, 150, 70), (200, 90, 120), (120, 190, 200)][i]))
    n = len(elems)
    for i, (kind, g, col) in enumerate(elems):
        local = ease(prog * n - i)
        outline = GLOW
        if kind == "c":
            x, y, r = g
            circle(d, x, y, r, lerpc((245, 240, 230), col, local) if local > 0 else None, outline=outline if local < 1 else None, width=3)
        else:
            d.rectangle(g, fill=lerpc((245, 240, 230), col, local) if local > 0 else None, outline=outline if local < 1 else None, width=3)
    # projector glow beam
    def gl(gd, s):
        gd.polygon([(640 * s, 760 * s), (110 * s, 80 * s), (1300 * s, 80 * s)], fill=(10, 30, 40))
        sparkles(gd, t, 30, (110, 80, 1300, 560), (255, 220, 120), 9, s)
    bg = add(bg, glow_layer((RW, RH), gl, blur=30))
    d = ImageDraw.Draw(bg)
    # kids
    person(d, 330, 700, 2.0, (220, 90, 90), skin=SKIN2, facing=-1, arm_up=0.9 + 0.2 * math.sin(t * 3))
    person(d, 600, 700, 2.2, YELLOW, bracelet=True, facing=-1, arm_up=1.1 + 0.3 * math.sin(t * 2.5))
    person(d, 1050, 700, 1.9, (90, 130, 220), skin=(180, 130, 100), hair=(90, 50, 30), facing=-1, arm_up=0.8 + 0.2 * math.sin(t * 3.5 + 1))
    return bg, []

def scene6(t, D):  # tomorrow
    k = ease(t / D)
    bg = vgrad([(0, lerpc((80, 110, 170), (140, 180, 230), k)), (0.6, (255, 190, 130)), (1, (255, 225, 170))])
    d = ImageDraw.Draw(bg)
    circle(d, 1060, 520 - k * 80, 90, (255, 240, 200))
    # window mullions
    for x in range(0, RW, 220):
        d.rectangle([x, 0, x + 10, RH], fill=(210, 215, 225))
    d.rectangle([0, 560, RW, RH], fill=(225, 230, 240))
    # team silhouettes
    for i, x in enumerate([120, 250, 1250]):
        person(d, x, 640, 1.7, (150, 170, 200), skin=[(90, 60, 45), (200, 160, 130), (150, 100, 70)][i], coat=(235, 240, 248), facing=1 if x < 600 else -1)
    def gl(gd, s):
        circle(gd, 1060 * s, (520 - k * 80) * s, 220 * s, (90, 60, 20))
        circle(gd, 560 * s, 330 * s, 150 * s, (10, 50, 70))
        sparkles(gd, t, 40, (380, 150, 760, 520), GLOW, 6, s)
    bg = add(bg, glow_layer((RW, RH), gl, blur=24, scale=2))
    d = ImageDraw.Draw(bg)
    planet_holo(d, 560, 330, 120, t, earth=True)
    person(d, 860, 700, 3.0, YELLOW, bracelet=True, coat=(245, 248, 252), facing=1 if t > 4 else -1, arm_up=0.25)
    return bg, []

def scene7(t, D):  # end title
    bg = vgrad([(0, (40, 50, 90)), (0.6, (230, 140, 100)), (1, (255, 200, 140))])
    g = glow_layer((RW, RH), lambda gd, s: (circle(gd, RW / 2 * s, RH * 0.95 * s, 380 * s, (120, 80, 30)), sparkles(gd, t, 60, (0, 0, RW, RH), (255, 230, 180), 11, s)), blur=40)
    return add(bg, g), [("Tomorrow, Together", ease((t - 0.3) / 1.2), 80, FONT_B, 0.42),
                        ("The future is something we build.", ease((t - 1.6) / 1.2), 34, FONT_M, 0.6)]

SCENES = [scene0, scene1, scene2, scene3, scene4, scene5, scene6, scene7]
CAPTIONS = {1: "Some people imagine the future with fear. Let's imagine it with hope.",
            2: "A doctor's skill, carried to every village, every hour of the day.",
            3: "Farms that waste nothing. Cities that breathe. A planet we can heal.",
            4: "No language, no distance, keeping people apart.",
            5: "Tools that don't replace our imagination. They set it free.",
            6: "The future isn't something that happens to us. It's something we build. Together."}
CHAPTER = {1: "LEARNING", 2: "HEALTH", 3: "PLANET", 4: "CONNECTION", 5: "CREATIVITY", 6: "TOMORROW"}

def text_center(img, txt, y, size, font, alpha, color=WHITE, shadow=True):
    if alpha <= 0: return
    f = ImageFont.truetype(font, size)
    ov = Image.new("RGBA", img.size, (0, 0, 0, 0)); od = ImageDraw.Draw(ov)
    w = od.textlength(txt, font=f)
    x = (img.size[0] - w) / 2
    if shadow:
        od.text((x + 2, y + 3), txt, font=f, fill=(0, 0, 0, int(140 * alpha)))
    od.text((x, y), txt, font=f, fill=color + (int(255 * alpha),))
    img.alpha_composite(ov)

def wrap(txt, font, size, maxw):
    f = ImageFont.truetype(font, size); words = txt.split(); lines = [""]
    for w_ in words:
        test = (lines[-1] + " " + w_).strip()
        if f.getlength(test) > maxw and lines[-1]: lines.append(w_)
        else: lines[-1] = test
    return lines

def render(i):
    D = DUR[i]; n = int(D * FPS)
    p = subprocess.Popen(["ffmpeg", "-y", "-loglevel", "error", "-f", "rawvideo", "-pix_fmt", "rgb24", "-s", f"{W}x{H}", "-r", str(FPS),
                          "-i", "-", "-c:v", "libx264", "-preset", "medium", "-crf", "18", "-pix_fmt", "yuv420p", f"scene_{i}.mp4"], stdin=subprocess.PIPE)
    for f in range(n):
        t = f / FPS
        img, titles = SCENES[i](t, D)
        # slow camera push-in
        zoom = 1.0 + 0.08 * (t / D)
        cw, ch = RW / zoom, RH / zoom
        cx, cy = RW / 2, RH / 2
        img = img.crop((int(cx - cw / 2), int(cy - ch / 2), int(cx + cw / 2), int(cy + ch / 2))).resize((W, H), Image.BICUBIC).convert("RGBA")
        for (txt, a, size, font, yrel) in titles:
            text_center(img, txt, H * yrel, size, font, a)
        if i in CAPTIONS:
            a = ease((t - 1.0) / 0.5) * (1 - ease((t - (D - 0.9)) / 0.5))
            ca = ease((t - 0.2) / 0.6) * (1 - ease((t - 3.2) / 0.6))
            text_center(img, CHAPTER[i], 40, 22, FONT_M, ca * 0.9)
            lines = wrap(CAPTIONS[i], FONT_M, 34, 1000)
            if a > 0:
                ov = Image.new("RGBA", img.size, (0, 0, 0, 0)); od = ImageDraw.Draw(ov)
                top = H - 60 - 46 * len(lines)
                od.rounded_rectangle([110, top - 16, W - 110, H - 44], 18, fill=(0, 0, 0, int(110 * a)))
                img.alpha_composite(ov)
                for li, line in enumerate(lines):
                    text_center(img, line, top + li * 46, 34, FONT_M, a)
        # vignette-ish fade in/out
        fade = min(1, t / 0.4, (D - t) / 0.4) if i in (0, 7) else 1
        frame = img.convert("RGB")
        if fade < 1:
            frame = Image.fromarray((np.asarray(frame) * max(0, fade)).astype(np.uint8))
        p.stdin.write(frame.tobytes())
    p.stdin.close(); p.wait()

if __name__ == "__main__":
    for a in sys.argv[1:]:
        render(int(a))
