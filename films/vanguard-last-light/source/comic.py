"""THE VANGUARD: LAST LIGHT - comic-book renderer (original characters). 1920x1080, drawn at 12 fps, output 24 fps."""
import sys, math, random, subprocess, json, re, os
import numpy as np
from functools import lru_cache
from PIL import Image, ImageDraw, ImageFilter, ImageFont
from screenplay import S

W, H = 1920, 1080
RW, RH = 2112, 1188          # 10% overscan for camera
OX, OY = (RW - W) // 2, (RH - H) // 2   # design coords are 1920x1080, offset into overscan
AFPS, FPS = 12, 24
INK = (18, 14, 22)
FB = "fonts/Bangers-Regular.ttf"; FC = "fonts/ComicNeue-Bold.ttf"; FCR = "fonts/ComicNeue-Regular.ttf"

def lerp(a, b, t): return a + (b - a) * t
def lerpc(c1, c2, t): t = max(0, min(1, t)); return tuple(int(lerp(a, b, t)) for a, b in zip(c1, c2))
def ease(t): t = max(0, min(1, t)); return t * t * (3 - 2 * t)
@lru_cache(maxsize=None)
def font(path, size): return ImageFont.truetype(path, size)

@lru_cache(maxsize=96)
def vgrad(stops, w=RW, h=RH):
    ys = np.linspace(0, 1, h)[:, None]; out = np.zeros((h, 1, 3))
    for (p0, c0), (p1, c1) in zip(stops, stops[1:]):
        m = (ys >= p0) & (ys <= p1); tt = np.clip((ys - p0) / max(1e-6, p1 - p0), 0, 1)
        for k in range(3): out[:, :, k] = np.where(m, c0[k] + (c1[k] - c0[k]) * tt, out[:, :, k])
    return Image.fromarray(np.repeat(out, w, axis=1).astype(np.uint8))

class Canvas:
    """drawing in design coords (1920x1080) on an overscanned canvas"""
    def __init__(self, stops):
        self.im = vgrad(tuple(stops)).copy(); self.d = ImageDraw.Draw(self.im)
        self.glow = Image.new("RGB", (RW // 4, RH // 4)); self.g = ImageDraw.Draw(self.glow)
    # main
    def P(self, pts): return [(x + OX, y + OY) for x, y in pts]
    def poly(self, pts, fill, ink=True, w=5):
        self.d.polygon(self.P(pts), fill=fill, outline=INK if ink else None, width=w if ink else 1)
    def line(self, pts, fill, w, ink=True):
        if ink: self.d.line(self.P(pts), fill=INK, width=int(w + 9), joint="curve")
        self.d.line(self.P(pts), fill=fill, width=int(w), joint="curve")
        if ink:
            for x, y in (pts[0], pts[-1]): self.circ(x, y, w / 2 + 4.5, INK, ink=False)
        for x, y in (pts[0], pts[-1]): self.circ(x, y, w / 2, fill, ink=False)
    def circ(self, x, y, r, fill, ink=True, w=5, outline=None):
        if r <= 0: return
        self.d.ellipse([x - r + OX, y - r + OY, x + r + OX, y + r + OY], fill=fill, outline=(outline or INK) if (ink or outline) else None, width=w)
    def rect(self, box, fill, ink=True, w=5, r=0):
        x0, y0, x1, y1 = box
        if r: self.d.rounded_rectangle([x0 + OX, y0 + OY, x1 + OX, y1 + OY], r, fill=fill, outline=INK if ink else None, width=w)
        else: self.d.rectangle([x0 + OX, y0 + OY, x1 + OX, y1 + OY], fill=fill, outline=INK if ink else None, width=w)
    def text(self, xy, s, f, fill): self.d.text((xy[0] + OX, xy[1] + OY), s, font=f, fill=fill)
    # glow (quarter res)
    def gcirc(self, x, y, r, col):
        if r > 0: self.g.ellipse([(x + OX - r) / 4, (y + OY - r) / 4, (x + OX + r) / 4, (y + OY + r) / 4], fill=col)
    def gline(self, pts, col, w): self.g.line([((x + OX) / 4, (y + OY) / 4) for x, y in pts], fill=col, width=max(1, int(w / 4)))
    def gpoly(self, pts, col): self.g.polygon([((x + OX) / 4, (y + OY) / 4) for x, y in pts], fill=col)
    def finish(self, blur=10):
        g = self.glow.filter(ImageFilter.GaussianBlur(blur)).resize((RW, RH), Image.BILINEAR)
        a = np.asarray(self.im, dtype=np.int16) + np.asarray(g, dtype=np.int16)
        return Image.fromarray(np.clip(a, 0, 255).astype(np.uint8))

# ======================================================== characters
SK1, SK2, SK3, SK4 = (92, 58, 40), (125, 82, 58), (205, 160, 128), (165, 112, 80)
CH = {
 "nova":  dict(skin=SK4, suit=(35, 75, 200), trim=(250, 195, 50), cape=(245, 180, 40), hair=((25, 18, 20), "long"), emblem="star", eyes=None, wid=1.0),
 "volt":  dict(skin=SK2, suit=(255, 210, 40), trim=INK, cape=None, hair=((245, 245, 250), "spiky"), mask=INK, emblem="bolt", wid=0.9),
 "cinder": dict(skin=SK3, suit=(205, 55, 30), trim=(255, 150, 40), cape=None, hair=((255, 120, 30), "flame"), emblem="flame", wid=0.95),
 "echo":  dict(skin=SK1, suit=(185, 195, 212), trim=(40, 220, 240), cape=None, hair=(None, "helmet"), emblem="ring", wid=1.1),
 "echo_holo": dict(holo=True),
 "tide":  dict(skin=SK1, suit=(20, 150, 150), trim=(250, 200, 70), cape=(15, 90, 120), hair=((30, 110, 140), "long"), crown=True, emblem="wave", wid=1.0),
 "shade": dict(skin=SK3, suit=(52, 30, 72), trim=(150, 80, 220), cape=(35, 20, 50), hair=((60, 35, 85), "hood"), eyes=(200, 120, 255), emblem=None, wid=0.95),
 "iron":  dict(skin=(115, 78, 48), suit=(110, 75, 45), trim=(80, 52, 32), cape=None, hair=((70, 150, 60), "leaves"), eyes=(255, 200, 80), emblem="leaf", wid=1.5),
 "iron_sapling": dict(skin=(130, 100, 55), suit=(120, 95, 50), trim=(90, 140, 60), cape=None, hair=((110, 200, 90), "leaves"), eyes=(255, 220, 120), emblem="leaf", wid=1.2),
 "mourn": dict(skin=(235, 235, 240), suit=(60, 60, 72), trim=(30, 30, 38), cape=(25, 22, 30), hair=(None, "mask"), eyes=(170, 140, 255), emblem=None, wid=0.85, tall=1.15),
 "guardian": dict(skin=SK3, suit=(245, 225, 170), trim=(230, 180, 70), cape=(250, 240, 210), hair=((240, 240, 240), "beard"), emblem="star", wid=1.1),
 "girl":  dict(skin=SK1, suit=(240, 110, 160), trim=(255, 255, 255), cape=None, hair=((25, 18, 20), "pigtails"), emblem=None, wid=0.9),
}
POSES = {  # armF, armB (upper,fore) ; legF, legB (thigh, shin) ; rot ; lift
 "stand": ((14, 8), (-14, -6), (5, 0), (-5, 0), 0, 0),
 "punch": ((92, 0), (-35, 95), (32, -12), (-32, 8), 6, 0),
 "cast":  ((86, -4), (70, -6), (16, 0), (-16, 0), -4, 0),
 "kneel": ((35, 40), (-10, 10), (85, -85), (-15, 95), 0, -78),
 "float": ((68, -12), (-68, 12), (6, 18), (-6, 22), 0, 150),
 "fly":   ((168, 0), (-25, 10), (-4, 8), (8, 14), 62, 300),
 "fallen": ((40, 20), (-60, -10), (8, 4), (-12, 6), 90, -150),
}

def skeleton(pose, t, s, facing, tall=1.0):
    aF, aB, lF, lB, rot, lift = POSES.get(pose, POSES["stand"])
    if pose == "run":
        ph = t * 9
        aF = (55 * math.sin(ph), 60); aB = (-55 * math.sin(ph), 60)
        lF = (45 * math.sin(ph), -40 * max(0, -math.cos(ph)) - 10); lB = (-45 * math.sin(ph), -40 * max(0, math.cos(ph)) - 10)
        rot, lift = 18, 10 * abs(math.sin(ph))
    if pose in ("float", "fly"): lift += 14 * math.sin(t * 2.2)
    if pose == "cast": aF = (aF[0] + 3 * math.sin(t * 8), aF[1])
    L = dict(thigh=88 * tall, shin=88 * tall, torso=132 * tall, up=72 * tall, fore=66 * tall)
    def limb(origin, a1, a2, l1, l2):
        r1 = math.radians(a1); x1 = origin[0] + math.sin(r1) * l1; y1 = origin[1] + math.cos(r1) * l1
        r2 = math.radians(a1 + a2); x2 = x1 + math.sin(r2) * l2; y2 = y1 + math.cos(r2) * l2
        return [origin, (x1, y1), (x2, y2)]
    hip = (0, 0); neck = (0, -L["torso"])
    shF = (12, neck[1] + 12); shB = (-12, neck[1] + 12)
    J = dict(hip=hip, neck=neck, head=(0, neck[1] - 16 - 36),
             armF=limb(shF, aF[0], aF[1], L["up"], L["fore"]), armB=limb(shB, aB[0], aB[1], L["up"], L["fore"]),
             legF=limb((8, 0), lF[0], lF[1], L["thigh"], L["shin"]), legB=limb((-8, 0), lB[0], lB[1], L["thigh"], L["shin"]))
    # rotate around hip, then scale/flip, then lift
    ra = math.radians(rot)
    def tf(p):
        x, y = p; xr = x * math.cos(ra) - y * math.sin(ra); yr = x * math.sin(ra) + y * math.cos(ra)
        return (xr * s * facing, yr * s)
    out = {}
    for k, v in J.items(): out[k] = [tf(p) for p in v] if isinstance(v, list) else tf(v)
    ground_to_hip = (L["thigh"] + L["shin"]) * s
    return out, ground_to_hip, lift * s, ra

def draw_hero(c, cid, x, gy, pose, s, facing, t, pos):
    cfg = CH[cid.replace("_holo", "")] if cid != "echo_holo" else dict(CH["echo"], holo=True)
    if cid == "echo_holo": cfg = dict(CH["echo"]); holo = True
    else: holo = False
    if facing == 0: facing = 1
    J, g2h, lift, ra = skeleton(pose, t, s, facing, cfg.get("tall", 1.0))
    hx, hy = x, gy - g2h - lift
    if pose == "kneel": hy = gy - g2h * 0.55
    if pose == "fallen": hy = gy - 30 * s
    P = lambda p: (hx + p[0], hy + p[1])
    wid = cfg.get("wid", 1.0)
    neck = P(J["neck"]); head = P(J["head"]); hip = P(J["hip"])
    pos[cid] = dict(hand=P(J["armF"][2]), center=((neck[0] + hip[0]) / 2, (neck[1] + hip[1]) / 2), head=head, s=s)
    if holo:
        for k in ("legF", "legB", "armF", "armB"): c.gline([P(p) for p in J[k]], (40, 160, 200), 28 * s)
        c.gline([hip, neck], (40, 160, 200), 60 * s); c.gcirc(head[0], head[1], 40 * s, (60, 180, 220))
        for k in ("legF", "legB", "armF", "armB"): c.d.line(c.P([P(p) for p in J[k]]), fill=(120, 230, 255), width=3)
        c.d.line(c.P([hip, neck]), fill=(120, 230, 255), width=3)
        c.circ(head[0], head[1], 36 * s, None, ink=False, outline=(120, 230, 255), w=3)
        return
    suit, trim, skin = cfg["suit"], cfg["trim"], cfg["skin"]
    lw = 26 * s * wid
    # cape behind
    if cfg.get("cape"):
        sway = math.sin(t * 2.5) * 20 * s
        back = -facing
        if pose == "fly":
            tail = (neck[0] + back * 330 * s, neck[1] + 60 * s + sway)
            c.poly([(neck[0] - 30 * s, neck[1]), (neck[0] + 30 * s, neck[1]), (tail[0], tail[1] + 60 * s), (tail[0] + back * 20 * s, tail[1] - 50 * s)], cfg["cape"])
        elif pose == "fallen":
            pass
        else:
            bottom = hip[1] + 170 * s
            c.poly([(neck[0] - 34 * s * wid, neck[1] + 4), (neck[0] + 34 * s * wid, neck[1] + 4),
                    (neck[0] + back * 70 * s + 60 * s + sway, bottom), (neck[0] + back * 110 * s + sway * 1.5, bottom + 15 * s),
                    (neck[0] + back * 70 * s - 60 * s + sway, bottom)], cfg["cape"])
    # back limbs
    c.line([P(p) for p in J["legB"]], lerpc(suit, (0, 0, 0), 0.25), lw)
    c.line([P(p) for p in J["armB"]], lerpc(suit, (0, 0, 0), 0.25), lw * 0.82)
    # torso: V shape
    tw = 46 * s * wid; bw = 30 * s * wid
    ang = ra * facing
    def rot_off(dx, dy): return (dx * math.cos(ang) - dy * math.sin(ang), dx * math.sin(ang) + dy * math.cos(ang))
    pts = []
    for dx, dy, base in ((-tw, 0, neck), (tw, 0, neck), (bw, 0, hip), (-bw, 0, hip)):
        ox, oy = rot_off(dx, dy); pts.append((base[0] + ox, base[1] + oy))
    if cid == "mourn" or cid == "guardian":  # robe
        r1 = rot_off(-60 * s, 0); r2 = rot_off(60 * s, 0)
        c.poly([(neck[0] + rot_off(-tw, 0)[0], neck[1]), (neck[0] + rot_off(tw, 0)[0], neck[1]), (hip[0] + r2[0], hip[1] + 120 * s), (hip[0] + r1[0], hip[1] + 120 * s)], suit)
    c.poly(pts, suit)
    # belt + emblem
    mid = ((neck[0] + hip[0]) / 2, (neck[1] + hip[1]) / 2)
    c.line([(pts[3][0], pts[3][1] - 6), (pts[2][0], pts[2][1] - 6)], trim, 12 * s, ink=False)
    em = cfg.get("emblem"); ex, ey = mid[0], mid[1] - 18 * s; er = 22 * s
    if em == "star":
        st = [(ex + math.cos(-math.pi / 2 + k * math.pi / 5) * (er if k % 2 == 0 else er * 0.45), ey + math.sin(-math.pi / 2 + k * math.pi / 5) * (er if k % 2 == 0 else er * 0.45)) for k in range(10)]
        c.poly(st, trim, w=3)
    elif em == "bolt": c.poly([(ex - 8 * s, ey - er), (ex + 10 * s, ey - er), (ex, ey - 2 * s), (ex + 12 * s, ey - 2 * s), (ex - 10 * s, ey + er), (ex - 2 * s, ey + 2 * s), (ex - 14 * s, ey + 2 * s)], (20, 20, 25), w=2)
    elif em == "flame": c.poly([(ex, ey - er), (ex + er * 0.7, ey + er * 0.6), (ex, ey + er * 0.3), (ex - er * 0.7, ey + er * 0.6)], trim, w=3)
    elif em == "ring": c.circ(ex, ey, er * 0.8, trim, w=3); c.gcirc(ex, ey, er * 2, (20, 90, 100))
    elif em == "wave": c.line([(ex - er, ey), (ex - er / 2, ey - 8 * s), (ex, ey), (ex + er / 2, ey - 8 * s), (ex + er, ey)], trim, 6 * s, ink=False)
    elif em == "leaf": c.poly([(ex, ey - er), (ex + er * 0.6, ey), (ex, ey + er), (ex - er * 0.6, ey)], (90, 170, 70), w=3)
    if cid in ("iron", "iron_sapling"):  # bark lines
        for k in range(4): c.d.line(c.P([(mid[0] - 25 * s + k * 16 * s, neck[1] + 20 * s), (mid[0] - 20 * s + k * 16 * s, hip[1] - 10 * s)]), fill=cfg["trim"], width=3)
    # front limbs
    c.line([P(p) for p in J["legF"]], suit, lw)
    for leg in ("legF", "legB"):  # boots
        fx_, fy_ = P(J[leg][2]); c.circ(fx_, fy_, lw * 0.62, trim if trim != INK else (30, 30, 35), w=4)
    c.line([P(p) for p in J["armF"]], suit, lw * 0.82)
    hxF, hyF = P(J["armF"][2]); c.circ(hxF, hyF, lw * 0.5, trim if cid not in ("girl",) else skin, w=4)
    # head
    hr = 36 * s * (1.15 if cid in ("iron",) else 1.0)
    hcol, hstyle = cfg["hair"]
    if hstyle == "long": c.poly([(head[0] - hr * 1.05, head[1] - hr * 0.3), (head[0] + hr * 1.05, head[1] - hr * 0.3), (head[0] + hr * 1.0 - facing * 10 * s, head[1] + hr * 2.0), (head[0] - hr * 1.0 - facing * 10 * s, head[1] + hr * 2.0)], hcol)
    if hstyle == "hood": c.poly([(head[0] - hr * 1.3, head[1] + hr * 1.3), (head[0], head[1] - hr * 1.6), (head[0] + hr * 1.3, head[1] + hr * 1.3)], cfg["cape"])
    if hstyle == "pigtails":
        for sx in (-1, 1): c.circ(head[0] + sx * hr * 1.1, head[1] - hr * 0.2, hr * 0.45, hcol)
    c.circ(head[0], head[1], hr, skin if hstyle not in ("helmet",) else cfg["suit"])
    fx = head[0] + facing * hr * 0.3
    if hstyle == "helmet":
        c.rect((fx - hr * 0.75, head[1] - hr * 0.3, fx + hr * 0.75, head[1] + hr * 0.15), cfg["trim"], w=3, r=int(6 * s))
        c.gline([(fx - hr * 0.7, head[1] - hr * 0.1), (fx + hr * 0.7, head[1] - hr * 0.1)], (30, 140, 160), 20 * s)
    elif hstyle == "mask":
        c.circ(fx - hr * 0.3, head[1] - hr * 0.05, hr * 0.17, INK, ink=False); c.circ(fx + hr * 0.3, head[1] - hr * 0.05, hr * 0.17, INK, ink=False)
        c.gcirc(fx, head[1], hr * 1.2, (40, 30, 70))
    else:
        if cfg.get("mask"):
            c.rect((fx - hr * 0.8, head[1] - hr * 0.35, fx + hr * 0.8, head[1] + hr * 0.05), cfg["mask"], ink=False, r=int(8 * s))
            c.circ(fx - hr * 0.33, head[1] - hr * 0.15, hr * 0.13, (255, 255, 255), ink=False); c.circ(fx + hr * 0.33, head[1] - hr * 0.15, hr * 0.13, (255, 255, 255), ink=False)
        elif cfg.get("eyes"):
            for sx in (-1, 1): c.circ(fx + sx * hr * 0.32, head[1] - hr * 0.1, hr * 0.13, cfg["eyes"], ink=False); c.gcirc(fx + sx * hr * 0.32, head[1] - hr * 0.1, hr * 0.5, lerpc((0, 0, 0), cfg["eyes"], 0.6))
        else:
            for sx in (-1, 1): c.circ(fx + sx * hr * 0.32, head[1] - hr * 0.1, hr * 0.1, INK, ink=False)
        if hstyle != "hood" or True:
            c.d.arc([fx - hr * 0.35 + OX, head[1] + hr * 0.1 + OY, fx + hr * 0.35 + OX, head[1] + hr * 0.5 + OY], 20, 160, fill=INK, width=max(2, int(4 * s)))
    if hstyle == "short" or hstyle == "long" or hstyle == "pigtails":
        c.d.chord([head[0] - hr + OX, head[1] - hr * 1.12 + OY, head[0] + hr + OX, head[1] + hr * 0.5 + OY], 180, 360, fill=hcol, outline=INK, width=4)
    elif hstyle == "spiky":
        c.poly([(head[0] - hr, head[1] - hr * 0.2)] + [(head[0] - hr + k * hr * 0.4, head[1] - hr * (1.7 if k % 2 else 0.9)) for k in range(1, 6)] + [(head[0] + hr, head[1] - hr * 0.2)], hcol)
    elif hstyle == "flame":
        fl = [(head[0] - hr * 1.1, head[1] - hr * 0.1)] + [(head[0] - hr + k * hr * 0.33 - facing * 15 * s * math.sin(t * 6 + k), head[1] - hr * (2.1 if k % 2 else 1.0) + 8 * s * math.sin(t * 9 + k)) for k in range(1, 7)] + [(head[0] + hr * 1.1, head[1] - hr * 0.1)]
        c.poly(fl, hcol); c.gpoly(fl, (120, 50, 10))
    elif hstyle == "leaves":
        for k in range(7):
            a = math.pi + k * math.pi / 6; c.circ(head[0] + math.cos(a) * hr * 1.0, head[1] + math.sin(a) * hr * 1.0 - 8 * s, hr * 0.42, hcol, w=3)
    elif hstyle == "beard":
        c.poly([(head[0] - hr * 0.8, head[1] + hr * 0.2), (head[0] + hr * 0.8, head[1] + hr * 0.2), (head[0], head[1] + hr * 1.9)], hcol)
        c.d.chord([head[0] - hr + OX, head[1] - hr * 1.12 + OY, head[0] + hr + OX, head[1] + hr * 0.3 + OY], 180, 360, fill=hcol, outline=INK, width=4)
    if cfg.get("crown"):
        c.poly([(head[0] - hr * 0.8, head[1] - hr * 0.8), (head[0] - hr * 0.5, head[1] - hr * 1.5), (head[0] - hr * 0.2, head[1] - hr * 0.95), (head[0], head[1] - hr * 1.7), (head[0] + hr * 0.2, head[1] - hr * 0.95), (head[0] + hr * 0.5, head[1] - hr * 1.5), (head[0] + hr * 0.8, head[1] - hr * 0.8)], (250, 200, 70), w=3)
    if cid == "nova": c.gcirc(mid[0], mid[1], 160 * s, (60, 55, 20))
    if cid == "guardian": c.gcirc(mid[0], mid[1], 260 * s, (90, 80, 40))

def draw_king(c, x, gy, pose, s, facing, t, pos, cracked=0.0):
    """giant villain: void silhouette, violet rim, crown of dead suns"""
    s = s * 0.55
    by = 14 * s * math.sin(t * 1.3)
    cx, cy = x, 330 + 190 * s + by
    V = (14, 9, 22); RIM = (150, 70, 230)
    # cloak
    sway = 25 * s * math.sin(t * 1.1)
    cloak = [(cx - 110 * s, cy - 120 * s), (cx + 110 * s, cy - 120 * s), (cx + 240 * s + sway, cy + 330 * s)] + \
            [(cx + 240 * s - k * 60 * s + sway * (1 - k / 8), cy + 330 * s + (40 if k % 2 else -10) * s) for k in range(1, 9)] + [(cx - 240 * s, cy + 330 * s)]
    c.gpoly([(px, py) for px, py in cloak], (45, 15, 70))
    c.d.polygon(c.P(cloak), fill=V, outline=RIM, width=max(3, int(4 * s)))
    # arms
    armL = [(cx - 100 * s, cy - 100 * s), (cx - 230 * s, cy + 20 * s), (cx - 260 * s, cy + 150 * s)]
    if pose == "cast": armR = [(cx + 100 * s * facing, cy - 100 * s), (cx + 250 * s * facing, cy - 120 * s), (cx + 400 * s * facing, cy - 140 * s)]
    else: armR = [(cx + 100 * s, cy - 100 * s), (cx + 230 * s, cy + 20 * s + sway), (cx + 260 * s, cy + 150 * s)]
    for a in (armL, armR):
        c.d.line(c.P(a), fill=RIM, width=int(70 * s) + 8, joint="curve"); c.d.line(c.P(a), fill=V, width=int(70 * s), joint="curve")
        c.circ(a[-1][0], a[-1][1], 46 * s, V, ink=False, outline=RIM, w=4)
    # head
    hx, hy = cx, cy - 190 * s
    c.circ(hx, hy, 85 * s, V, ink=False, outline=RIM, w=max(3, int(5 * s)))
    for sx in (-1, 1):
        ex = hx + sx * 32 * s; c.d.polygon(c.P([(ex - 22 * s, hy - 6 * s), (ex + 22 * s, hy - 14 * s), (ex + 16 * s, hy + 8 * s), (ex - 18 * s, hy + 10 * s)]), fill=(240, 235, 255))
        c.gcirc(ex, hy, 60 * s, (90, 80, 120))
    # crown of dead suns
    for k in range(7):
        a = math.pi + (k + 0.5) * math.pi / 7
        sx_, sy_ = hx + math.cos(a) * 130 * s, hy + math.sin(a) * 130 * s - 10 * s
        r = (26 if k % 2 else 34) * s
        relit = max(0, min(1, cracked * 7 - k * 0.6)) if cracked > 0 else 0
        c.circ(sx_, sy_, r, lerpc((8, 5, 12), (255, 220, 120), relit), ink=False, outline=RIM, w=4)
        c.gcirc(sx_, sy_, r * 2.4, lerpc((60, 20, 90), (160, 120, 40), relit))
    # core
    c.gcirc(cx, cy, 130 * s, (40, 10, 60))
    if cracked > 0:
        rnd = random.Random(5)
        for k in range(14):
            a = rnd.uniform(0, 6.28); L = rnd.uniform(60, 260) * s * min(1, cracked * 2)
            pts = [(cx, cy)]; px, py = cx, cy
            for m in range(4):
                px += math.cos(a + rnd.uniform(-0.5, 0.5)) * L / 4; py += math.sin(a + rnd.uniform(-0.5, 0.5)) * L / 4; pts.append((px, py))
            c.d.line(c.P(pts), fill=(255, 240, 190), width=max(2, int(6 * s))); c.gline(pts, (160, 130, 50), 30 * s)
    pos["king"] = dict(hand=armR[-1], center=(cx, cy), head=(hx, hy), s=s)

def draw_wraith(c, x, gy, s, t, i, pos):
    bx = x + 30 * math.sin(t * 1.7 + i); by = gy - 420 * s + 25 * math.sin(t * 2.3 + i * 2)
    pts = [(bx, by - 110 * s)]
    for k in range(13):
        a = -math.pi * 0.05 + k / 12 * math.pi * 1.1
        rr = 70 * s if k not in (0, 12) else 50 * s
        pts.append((bx + math.cos(a - math.pi / 2 + math.pi / 2) * 0 + (k - 6) * 13 * s, by + 120 * s + (25 * s if k % 2 else 0) + 10 * s * math.sin(t * 6 + k)))
    body = [(bx - 70 * s, by)] + pts[1:] + [(bx + 70 * s, by)]
    c.circ(bx, by - 20 * s, 72 * s, (30, 25, 45), ink=False, outline=(110, 70, 180), w=4)
    c.d.polygon(c.P(body), fill=(30, 25, 45), outline=(110, 70, 180), width=4)
    c.d.rectangle([bx - 66 * s + OX, by - 20 * s + OY, bx + 66 * s + OX, by + 40 * s + OY], fill=(30, 25, 45))
    for sx in (-1, 1): c.circ(bx + sx * 24 * s, by - 30 * s, 12 * s, (230, 230, 255), ink=False); c.gcirc(bx + sx * 24 * s, by - 30 * s, 36 * s, (60, 50, 100))
    pos.setdefault("wraiths", []).append((bx, by))

# ======================================================== backgrounds  (ground y in design coords)
def stars(c, t, n, seed, hmax=1080):
    rnd = random.Random(seed)
    for i in range(n):
        x = rnd.uniform(-90, 2010); y = rnd.uniform(-60, hmax); a = 0.5 + 0.5 * math.sin(t * rnd.uniform(1, 3) + i)
        c.circ(x, y, rnd.uniform(1, 2.6), lerpc((30, 30, 50), (255, 255, 235), a), ink=False)

def skyline(c, seed, base, col, h0, h1, win=None, x0=-100, x1=2020, wmin=60, wmax=170, ink=True, ruin=False):
    rnd = random.Random(seed); x = x0
    while x < x1:
        w = rnd.randint(wmin, wmax); h = rnd.randint(h0, h1)
        if ruin:
            pts = [(x, base), (x, base - h)] + [(x + w * k / 4, base - h + rnd.randint(0, 80)) for k in range(1, 4)] + [(x + w - 8, base - h * rnd.uniform(0.5, 0.9)), (x + w - 8, base)]
            c.poly(pts, col, ink=ink, w=4)
        else:
            c.rect((x, base - h, x + w - 8, base), col, ink=ink, w=4)
            if rnd.random() < 0.3: c.rect((x + w * 0.4, base - h - 40, x + w * 0.5, base - h), col, ink=ink, w=3)
        if win:
            for wy in range(int(base - h + 18), int(base - 14), 30):
                for wx in range(int(x + 12), int(x + w - 24), 22):
                    if rnd.random() < 0.5: c.rect((wx, wy, wx + 10, wy + 14), win, ink=False)
        x += w

def tree(c, x, y, s, col=(80, 160, 70), grow=1.0):
    if grow <= 0: return
    s *= grow
    c.rect((x - 9 * s, y - 90 * s, x + 9 * s, y), (110, 75, 45), w=3)
    for dx, dy, r in [(0, -135, 55), (-40, -100, 42), (40, -100, 42), (0, -175, 38)]: c.circ(x + dx * s, y + dy * s, r * s, col, w=4)

def cloud(c, x, y, s, col=(255, 255, 255)):
    for dx, dy, r in [(0, 0, 45), (45, 8, 36), (-45, 9, 33), (20, -24, 33)]: c.circ(x + dx * s, y + dy * s, r * s, col, w=4)

def waves(c, t, y0, cols, amp=14):
    for k, col in enumerate(cols):
        pts = [(x, y0 + k * 55 + amp * math.sin(x / 120 + t * (1 + k * 0.3) + k)) for x in range(-100, 2060, 30)]
        c.poly(pts + [(2020, 1180), (-100, 1180)], col, w=4)

def bg_draw(name, t, D):
    k = ease(t / max(D, 1e-3)); G = 920
    if name in ("title", "end_title"):
        c = Canvas([(0, (10, 8, 30)), (0.6, (60, 20, 70)), (1, (240, 120, 60))]); stars(c, t, 200, 1, 700)
        skyline(c, 3, 1100, (20, 12, 30), 100, 420, (255, 190, 90))
        c.gcirc(960, 1150, 700, (110, 50, 20)); return c, G
    if name == "space":
        c = Canvas([(0, (4, 4, 16)), (1, (20, 10, 40))]); stars(c, t, 320, 2)
        for i in range(6):  # nebula
            c.gcirc(300 + i * 280, 300 + (i % 3) * 200, 260, [(50, 10, 70), (10, 30, 70), (70, 20, 40)][i % 3])
        return c, 1000
    if name in ("city_day", "city_rebuild"):
        c = Canvas([(0, (120, 190, 245)), (0.65, (250, 235, 210)), (1, (250, 235, 210))])
        for i in range(4): cloud(c, (200 + i * 520 + t * 18) % 2200 - 150, 150 + (i % 2) * 70, 1.4)
        skyline(c, 11, 760, (170, 195, 225), 200, 520, (225, 240, 255))
        skyline(c, 12, 860, (235, 215, 190), 80, 300, (250, 240, 215), wmin=110, wmax=220)
        c.rect((-100, 860, 2020, 1190), (150, 150, 155), w=5)
        for i in range(10): tree(c, 50 + i * 210, 880, 0.9, (90, 175, 80))
        if name == "city_rebuild":
            for i in range(3):
                x = 400 + i * 600; c.line([(x, 860), (x, 320)], (240, 170, 40), 14); c.line([(x, 330), (x + 260 * (1 if i % 2 else -1), 330)], (240, 170, 40), 12)
        return c, 1000
    if name in ("hq_empty", "hq"):
        dim = name == "hq_empty"
        c = Canvas([(0, (40, 45, 70) if dim else (70, 85, 130)), (0.75, (60, 60, 90) if dim else (110, 120, 170)), (0.75, (35, 35, 50)), (1, (25, 25, 35))])
        c.rect((380, 120, 1540, 560), (20, 30, 55) if dim else (30, 60, 110), w=8)
        for i in range(7):  # team portraits / emblems
            x = 470 + i * 160; c.circ(x, 340, 55, (50, 55, 75) if dim else [(35, 75, 200), (255, 210, 40), (205, 55, 30), (185, 195, 212), (20, 150, 150), (52, 30, 72), (110, 75, 45)][i], w=5)
        c.text((690, 160), "THE VANGUARD", font(FB, 90), (90, 90, 110) if dim else (255, 220, 90))
        c.rect((560, 760, 1360, 800), (60, 55, 70), w=5)
        if not dim:
            c.gcirc(960, 340, 520, (25, 30, 60))
        return c, G
    if name == "lighthouse":
        c = Canvas([(0, (8, 12, 40)), (0.6, (30, 40, 90)), (0.6, (15, 30, 60)), (1, (8, 18, 40))]); stars(c, t, 150, 4, 600)
        c.circ(1650, 160, 60, (240, 240, 220), ink=False)
        c.poly([(150, 920), (500, 600), (900, 600), (1300, 920)], (40, 45, 55), w=5)  # cliff
        c.poly([(300, 600), (350, 150), (450, 150), (500, 600)], (230, 230, 235), w=6)
        for yy in (250, 380, 500): c.poly([(300 + (600 - yy) / 450 * 10, yy), (500 - (600 - yy) / 450 * 10, yy), (500 - (600 - yy - 40) / 450 * 10, yy + 40), (300 + (600 - yy - 40) / 450 * 10, yy + 40)], (210, 60, 60), w=3)
        c.rect((335, 90, 465, 150), (60, 60, 70), w=5)
        return c, G
    if name in ("lab", "map"):
        c = Canvas([(0, (15, 25, 45)), (0.78, (25, 40, 65)), (0.78, (30, 35, 45)), (1, (20, 22, 30))])
        for i in range(5): c.rect((120 + i * 350, 140, 420 + i * 350, 420), (10, 20, 35), w=6)
        return c, G
    if name == "storm":
        c = Canvas([(0, (20, 10, 35)), (0.55, (70, 30, 80)), (1, (120, 60, 70))])
        skyline(c, 21, 1000, (30, 20, 40), 200, 560, (255, 170, 90)); return c, 1000
    if name in ("city_battle", "final_battle"):
        fin = name == "final_battle"
        c = Canvas([(0, (60, 20, 50) if not fin else (30, 15, 50)), (0.6, (230, 110, 60) if not fin else (120, 50, 90)), (1, (250, 170, 90))])
        skyline(c, 31, 820, (110, 60, 70), 200, 560, None, ruin=True)
        c.rect((-100, 820, 2020, 1190), (90, 70, 70), w=5)
        if fin: c.poly([(860, 820), (920, 120), (1000, 120), (1060, 820)], (200, 190, 210), w=6)
        return c, 1000
    if name in ("ocean_city", "ocean_battle"):
        c = Canvas([(0, (20, 120, 170)), (1, (5, 30, 70))])
        for i in range(7):
            x = 100 + i * 280; h = 300 + (i * 97) % 300
            c.poly([(x - 50, 1000), (x - 20, 1000 - h), (x + 20, 1000 - h - 40), (x + 50, 1000)], [(250, 130, 160), (120, 220, 200), (190, 140, 240)][i % 3], w=5)
            c.gcirc(x, 1000 - h, 80, (20, 70, 80))
        c.rect((-100, 980, 2020, 1190), (200, 180, 130), w=5)
        return c, 1000
    if name == "forest":
        c = Canvas([(0, (20, 40, 50)), (0.7, (40, 80, 60)), (0.7, (40, 70, 40)), (1, (25, 50, 30))])
        for i in range(12): tree(c, i * 175 - 40, 760 + (i % 3) * 20, 1.6 + (i % 2) * 0.3, (40, 100 + (i * 13) % 50, 50))
        return c, G
    if name == "mountain":
        c = Canvas([(0, (150, 180, 220)), (0.7, (230, 230, 240)), (1, (240, 240, 250))])
        c.poly([(-100, 900), (500, 220), (1000, 900)], (120, 130, 160), w=5); c.poly([(380, 360), (500, 220), (620, 360), (540, 330), (460, 370)], (250, 250, 255), w=3)
        c.poly([(700, 900), (1400, 160), (2100, 900)], (100, 110, 140), w=5); c.poly([(1250, 320), (1400, 160), (1550, 320), (1440, 290), (1340, 330)], (250, 250, 255), w=3)
        c.rect((-100, 900, 2020, 1190), (235, 235, 245), w=5); return c, 1000
    if name == "campfire":
        c = Canvas([(0, (8, 10, 30)), (0.75, (25, 30, 60)), (0.75, (30, 30, 30)), (1, (20, 20, 20))]); stars(c, t, 250, 6, 700)
        c.poly([(-100, 820), (400, 600), (900, 820)], (15, 18, 30), ink=False); c.poly([(700, 820), (1400, 560), (2100, 820)], (12, 15, 25), ink=False)
        return c, G
    if name == "alien_world":
        c = Canvas([(0, lerpc((240, 150, 100), (20, 10, 30), k)), (0.6, lerpc((255, 200, 140), (40, 20, 50), k)), (0.6, (60, 40, 90)), (1, (30, 20, 50))])
        for i in range(9):
            x = i * 230; c.line([(x, 920), (x, 640)], (90, 60, 120), 16)
            c.circ(x, 620, 70, lerpc((150, 230, 200), (40, 40, 60), k), w=4)
        return c, 1000
    if name == "refugees":
        c = Canvas([(0, (20, 25, 50)), (0.7, (60, 60, 100)), (0.7, (50, 50, 60)), (1, (30, 30, 40))]); stars(c, t, 100, 7, 600)
        skyline(c, 41, 760, (40, 40, 60), 150, 400, (255, 210, 120)); return c, G
    if name == "king_sky":
        c = Canvas([(0, (15, 5, 25)), (0.6, (70, 30, 70)), (1, (130, 70, 80))])
        skyline(c, 51, 1040, (25, 15, 30), 150, 420, (255, 180, 90)); return c, 1100
    if name == "ruins":
        c = Canvas([(0, (60, 65, 85)), (0.7, (120, 115, 130)), (0.7, (90, 85, 90)), (1, (60, 55, 60))])
        skyline(c, 61, 760, (70, 65, 80), 150, 420, None, ruin=True)
        c.circ(1500, 220, 70, (180, 150, 120), ink=False); return c, G
    if name == "shelter":
        c = Canvas([(0, (60, 45, 40)), (0.78, (90, 70, 55)), (0.78, (70, 55, 45)), (1, (50, 40, 35))])
        for i in range(5): c.rect((80 + i * 380, 600, 330 + i * 380, 720), (120, 90, 140) if i % 2 else (90, 120, 150), w=4, r=20)
        return c, G
    if name == "world_run":
        c = Canvas([(0, (40, 80, 150)), (1, (20, 40, 80))]); return c, 1000
    if name == "spire":
        c = Canvas([(0, (30, 20, 50)), (0.6, (150, 80, 90)), (0.6, (80, 70, 80)), (1, (50, 45, 55))])
        c.circ(960, 740, 70, (200, 120, 80), ink=False)
        c.poly([(860, 920), (920, 140), (1000, 140), (1060, 920)], (200, 190, 210), w=6); return c, 1000
    if name == "beacon":
        c = Canvas([(0, (10, 15, 40)), (1, (30, 30, 70))]); stars(c, t, 150, 8, 500)
        c.poly([(760, 1000), (900, 160), (1020, 160), (1160, 1000)], (200, 195, 215), w=6); return c, 1000
    if name == "world_lights":
        c = Canvas([(0, (4, 6, 20)), (1, (10, 15, 40))]); stars(c, t, 250, 9); return c, 1000
    if name in ("climax", "climax_white"):
        c = Canvas([(0, (30, 10, 40)), (0.6, (200, 120, 90)), (1, (255, 220, 150))]); return c, 1100
    if name == "guardian":
        c = Canvas([(0, (20, 20, 60)), (1, (80, 60, 110))]); stars(c, t, 220, 10); return c, 1000
    if name == "sunrise":
        c = Canvas([(0, lerpc((60, 70, 140), (120, 180, 240), k)), (0.6, (255, 180, 120)), (1, (255, 220, 160))])
        sy = 760 - k * 260; c.circ(960, sy, 120, (255, 245, 210), ink=False); c.gcirc(960, sy, 500, (130, 90, 30))
        skyline(c, 71, 1020, (90, 70, 100), 150, 420, None); return c, 1000
    c = Canvas([(0, (100, 100, 120)), (1, (50, 50, 60))]); return c, G

# ======================================================== effects
ENEMIES = ("king", "mourn")
def fx_draw(c, name, t, D, pos, G, phase):
    k = ease(t / max(D, 1e-3))
    if phase == "back":
        if name == "stars_dying":
            rnd = random.Random(3)
            for i in range(60):
                x, y = rnd.uniform(0, 1920), rnd.uniform(0, 900); die = ease((t - i * 0.15) / 1.0)
                c.circ(x, y, 7, lerpc((255, 240, 200), (20, 10, 30), die), ink=False); c.gcirc(x, y, 30, lerpc((100, 90, 60), (0, 0, 0), die))
        elif name == "sea_night": waves(c, t, 900, [(20, 40, 80), (15, 30, 65)])
        elif name == "elder_tree":
            c.rect((1350, 200, 1550, 920), (90, 60, 40), w=6)
            for dx, dy, r in [(1450, 180, 280), (1250, 300, 180), (1650, 300, 180)]: c.circ(dx, dy, r, (50, 120, 60), w=6)
            for sx in (-1, 1): c.circ(1450 + sx * 40, 520, 14, (255, 220, 120), ink=False); c.gcirc(1450 + sx * 40, 520, 50, (100, 80, 20))
            c.d.arc([1400 + OX, 560 + OY, 1500 + OX, 620 + OY], 20, 160, fill=INK, width=6)
        elif name == "campfire":
            c.poly([(900, 900), (960, 880), (1020, 900)], (90, 60, 40), w=4)
            fl = [(900, 900)] + [(900 + i * 20, 880 - (60 if i % 2 else 20) - 25 * math.sin(t * 8 + i)) for i in range(1, 6)] + [(1020, 900)]
            c.poly(fl, (255, 160, 40), w=3); c.gcirc(960, 850, 330, (130, 70, 15))
        elif name == "holo_map":
            c.circ(960, 420, 230, None, ink=False, outline=(80, 200, 240), w=4); c.gcirc(960, 420, 300, (10, 50, 70))
            for i in range(8):
                a = t * 0.4 + i * 0.785; c.circ(960 + math.cos(a) * 200, 420 + math.sin(a) * 70, 10, (150, 230, 255), ink=False)
            c.circ(960 + 150 * math.cos(t * 0.2), 380, 26, (40, 10, 60), ink=False, outline=(170, 90, 240), w=4)
        elif name == "screens":
            for i in range(5):
                x0 = 120 + i * 350
                for j in range(6): c.rect((x0 + 20, 170 + j * 38, x0 + 20 + ((j * 53 + int(t * 40) + i * 30) % 260), 190 + j * 38), (40, 160, 200), ink=False)
                c.gpoly([(x0, 140), (x0 + 300, 140), (x0 + 300, 420), (x0, 420)], (5, 25, 35))
            c.circ(1460, 280, 90 + 6 * math.sin(t), (5, 0, 10), ink=False, outline=(170, 90, 240), w=5)
        elif name == "graph":
            pts = [(200 + i * 30, 700 - (i ** 1.5) * 4 - 20 * math.sin(i)) for i in range(int(min(45, t * 6)))]
            if len(pts) > 1: c.line(pts, (255, 70, 70), 8, ink=False); c.gline(pts, (120, 20, 20), 40)
        elif name == "world_map":
            for i in range(8):
                x = (i * 300 - t * 600) % 2400 - 200; c.poly([(x, 950), (x + 60, 600 - (i % 3) * 80), (x + 140, 950)], (60, 90, 140), w=4)
                c.text((x, 980), ["LAGOS", "MUMBAI", "RIO", "TOKYO", "CAIRO", "PARIS", "LIMA", "SEOUL"][i], font(FB, 50), (255, 230, 120))
        elif name == "ships":
            for i in range(7):
                x = (i * 300 + t * (40 + i * 6)) % 2200 - 150; y = 150 + (i * 70) % 400
                c.poly([(x, y), (x + 90, y - 18), (x + 120, y), (x + 90, y + 18)], (200, 210, 230), w=3); c.gcirc(x - 10, y, 40, (60, 90, 120))
        elif name == "screens_crowd":
            for i in range(14):
                x = 80 + i * 135; c.circ(x, 930, 40, (40, 40, 55), ink=False); c.rect((x - 40, 950, x + 40, 1100), (40, 40, 55), ink=False)
        elif name == "dark_sky":
            for i in range(6): c.gcirc(200 + i * 330, 150, 220, (30, 0, 40))
        elif name in ("crowd_small",):
            rnd = random.Random(4)
            for i in range(40):
                x = i * 50 + rnd.uniform(-10, 10); c.circ(x, 1010, 14, (20, 15, 25), ink=False); c.rect((x - 12, 1020, x + 12, 1070), (20, 15, 25), ink=False)
        elif name == "sun_dying":
            r = 140; c.circ(400, 280, r, lerpc((255, 220, 120), (30, 10, 40), ease((t - 4) / 5)), ink=False); c.gcirc(400, 280, 450 * (1 - ease((t - 4) / 5)), (130, 80, 20))
        elif name == "dawn_dim": c.gcirc(960, 740, 260, (80, 30, 10))
        elif name in ("world_lights", "world_lights_big"):
            big = name == "world_lights_big"; cx, cy, r = 960, (560 if big else 1250), (420 if big else 560)
            c.circ(cx, cy, r, (20, 50, 110), w=6); rnd = random.Random(3)
            for i in range(int(min(260, t * (70 if big else 40)))):
                a = rnd.uniform(0, 6.28); rr = math.sqrt(rnd.random()) * r * 0.95
                x, y = cx + math.cos(a) * rr, cy + math.sin(a) * rr * 0.95
                c.circ(x, y, 4, (255, 230, 150), ink=False); c.gcirc(x, y, 16, (120, 100, 40))
        elif name == "drawing":
            c.rect((1250, 480, 1550, 700), (250, 248, 240), w=5)
            for i, col in enumerate([(35, 75, 200), (255, 210, 40), (205, 55, 30), (185, 195, 212), (20, 150, 150), (52, 30, 72), (110, 75, 45)]):
                c.circ(1290 + i * 40, 620, 15, col, w=2)
            c.circ(1490, 520, 26, (255, 220, 80), w=2)
        elif name == "candles":
            for i in range(9):
                x = 100 + i * 220; c.rect((x - 8, 860, x + 8, 910), (240, 235, 220), w=2)
                c.circ(x, 848 + 3 * math.sin(t * 7 + i), 8, (255, 190, 60), ink=False); c.gcirc(x, 848, 70, (110, 70, 20))
        elif name == "sprout":
            gr = ease((t - 1) / 4); c.line([(960, 920), (960, 920 - 160 * gr)], (90, 180, 70), 10, ink=False)
        elif name == "roots":
            for i in range(5):
                x0 = 700 + i * 60; pts = [(x0, 960)] + [(x0 + m * 120 + 40 * math.sin(m + i + t), 960 - m * 70 * ease(t / 2)) for m in range(1, 7)]
                c.line(pts, (110, 80, 45), 18)
        elif name == "beacon_build" or name == "beacon_on":
            on = name == "beacon_on"
            c.circ(960, 160, 40, (255, 250, 220) if on else (90, 90, 110), w=5)
            if on:
                for i in range(12):
                    a = i / 12 * 6.28 + t * 0.3; c.gline([(960, 160), (960 + math.cos(a) * 1400, 160 + math.sin(a) * 1400)], (100, 100, 70), 50)
        elif name == "sunrise_full": pass
        elif name == "cranes": pass
    if phase == "front":
        if name == "birds":
            for i in range(7):
                x = (i * 260 + t * 90) % 2100 - 100; y = 200 + (i * 47) % 200 + 10 * math.sin(t * 3 + i)
                c.d.line(c.P([(x - 16, y - 8 * math.sin(t * 10 + i)), (x, y), (x + 16, y - 8 * math.sin(t * 10 + i))]), fill=INK, width=4)
        elif name in ("dust", "ash"):
            rnd = random.Random(2)
            for i in range(80):
                x = rnd.uniform(0, 1920); y = (rnd.uniform(0, 1080) + t * 25 * rnd.uniform(0.3, 1)) % 1080; c.circ(x, y, 2.5, (200, 190, 180) if name == "dust" else (90, 90, 95), ink=False)
        elif name in ("snow",):
            rnd = random.Random(5)
            for i in range(160):
                x = (rnd.uniform(0, 1920) + 30 * math.sin(t + i)) % 1920; y = (rnd.uniform(0, 1080) + t * 60 * rnd.uniform(0.5, 1.2)) % 1080; c.circ(x, y, rnd.uniform(2, 4.5), (245, 245, 255), ink=False)
        elif name == "embers":
            rnd = random.Random(6)
            for i in range(60):
                x = rnd.uniform(0, 1920); y = 1080 - (rnd.uniform(0, 1080) + t * 50 * rnd.uniform(0.5, 1.2)) % 1080; c.circ(x, y, 3, (255, 140, 50), ink=False); c.gcirc(x, y, 14, (100, 40, 10))
        elif name == "fireflies":
            rnd = random.Random(7)
            for i in range(50):
                x = rnd.uniform(0, 1920) + 30 * math.sin(t * 0.7 + i); y = rnd.uniform(200, 950) + 20 * math.sin(t + i * 2)
                a = 0.5 + 0.5 * math.sin(t * 3 + i); c.gcirc(x, y, 18, lerpc((0, 0, 0), (140, 130, 40), a)); c.circ(x, y, 3, lerpc((60, 80, 40), (255, 250, 150), a), ink=False)
        elif name == "bubbles":
            rnd = random.Random(8)
            for i in range(50):
                x = rnd.uniform(0, 1920) + 15 * math.sin(t * 2 + i); y = 1080 - (rnd.uniform(0, 1080) + t * 70 * rnd.uniform(0.5, 1.2)) % 1080
                c.circ(x, y, rnd.uniform(4, 12), None, ink=False, outline=(200, 240, 255), w=2)
        elif name == "light_rays":
            for i in range(7):
                x = (i * 320 + t * 15) % 2300 - 200; c.gpoly([(x, -60), (x + 120, -60), (x - 160, 1140), (x - 300, 1140)], (25, 50, 55))
        elif name == "lightning":
            if int(t * 2.3) % 3 == 0:
                rnd = random.Random(int(t * 2.3)); x = rnd.uniform(200, 1700); pts = [(x, -60)]
                for m in range(8): x += rnd.uniform(-60, 60); pts.append((x, m * 110))
                c.line(pts, (240, 230, 255), 6, ink=False); c.gline(pts, (140, 120, 200), 60)
        elif name == "crack_sky":
            c.gline([(600, 0), (900, 200), (1100, 120), (1350, 300)], (120, 60, 160), 80)
            c.d.line(c.P([(600, 0), (900, 200), (1100, 120), (1350, 300)]), fill=(230, 200, 255), width=8)
        elif name == "speedlines":
            rnd = random.Random(int(t * 12))
            for i in range(30):
                y = rnd.uniform(0, 1080); x = rnd.uniform(-100, 1900); c.d.line(c.P([(x, y), (x + rnd.uniform(150, 400), y)]), fill=(255, 255, 255), width=3)
            if "volt" in pos:
                vx, vy = pos["volt"]["center"]
                for i in range(6): c.gline([(vx - 400 - i * 30, vy - 60 + i * 25), (vx, vy - 60 + i * 25)], (120, 110, 20), 18)
        elif name == "fire_beam" and "cinder" in pos:
            hx, hy = pos["cinder"]["hand"]; tx = 300 if hx > 960 else 1700
            tgt = pos.get("wraiths", [(tx, hy)])[0]
            pts = [(hx, hy), ((hx + tgt[0]) / 2, (hy + tgt[1]) / 2 + 30 * math.sin(t * 8)), tgt]
            c.line(pts, (255, 170, 40), 22, ink=True); c.gline(pts, (150, 70, 10), 110)
        elif name in ("void_beam",):
            src = pos.get("king", pos.get("mourn"))
            if src:
                hx, hy = src["hand"]; tgt = (300, 900)
                for cid in ("iron", "volt", "cinder"):
                    if cid in pos: tgt = pos[cid]["center"]
                c.line([(hx, hy), tgt], (60, 20, 90), 30); c.gline([(hx, hy), tgt], (80, 30, 120), 140)
        elif name == "light_burst" or name == "light_burst_small":
            p = pos.get("nova", pos.get("volt"))
            if p:
                r = (600 if name == "light_burst" else 260) * ease(t / 1.2)
                c.gcirc(p["center"][0], p["center"][1], r, (140, 130, 80))
                for i in range(16):
                    a = i / 16 * 6.28; c.gline([p["center"], (p["center"][0] + math.cos(a) * r * 1.6, p["center"][1] + math.sin(a) * r * 1.6)], (110, 100, 50), 24)
        elif name == "portal":
            r = 260 * (1 - ease((t - 7) / 3)); c.circ(1350, 450, r, (8, 0, 15), ink=False, outline=(170, 90, 240), w=8); c.gcirc(1350, 450, r * 1.3, (70, 20, 100))
        elif name == "shadow_mist":
            for i in range(10): c.gcirc(560 + 60 * math.sin(t + i), 600 + i * 40, 120, (25, 10, 40))
        elif name == "water_wave":
            hgt = 360 + 60 * math.sin(t * 2)
            pts = [(x, 1080 - hgt * (0.5 + 0.5 * math.sin(x / 140 - t * 3))) for x in range(-100, 2060, 40)]
            c.poly(pts + [(2020, 1190), (-100, 1190)], (40, 160, 200), w=5)
            for x, y in pts[::3]: c.circ(x, y, 10, (230, 250, 255), ink=False)
        elif name == "fire_ring":
            if "cinder" in pos:
                cx, cy = pos["cinder"]["center"]; ok = ease((t - 6) / 3)
                for i in range(14):
                    a = i / 14 * 6.28 + t; x, y = cx + math.cos(a) * 200, cy + math.sin(a) * 120
                    col = lerpc((255, 80, 20), (255, 210, 80), ok); c.circ(x, y, 22 + 8 * math.sin(t * 9 + i), col, w=3); c.gcirc(x, y, 60, lerpc((120, 30, 0), (130, 100, 20), ok))
        elif name == "shadow_chains":
            tgt = pos.get("mourn", pos.get("king"))
            if tgt:
                cx, cy = tgt["center"]
                for i in range(5):
                    a = i * 1.25 + t * 0.6; pts = [(cx + math.cos(a + m * 0.4) * (180 - m * 20), cy + math.sin(a + m * 0.4) * (120 - m * 10)) for m in range(8)]
                    c.line(pts, (60, 30, 90), 14); c.gline(pts, (90, 40, 140), 60)
        elif name in ("combo_beam", "combo_beam_absorb", "mega_beam"):
            tgt = (pos.get("mourn") or pos.get("king") or {"center": (1700, 500)})["center"]
            cols = {"nova": (255, 245, 200), "cinder": (255, 140, 40), "volt": (255, 240, 80), "tide": (80, 200, 240), "iron": (130, 200, 90), "echo": (90, 230, 250)}
            for cid, col in cols.items():
                if cid in pos:
                    hx, hy = pos[cid]["hand"]; w_ = 70 if name == "mega_beam" else 26
                    c.line([(hx, hy), tgt], col, w_, ink=True); c.gline([(hx, hy), tgt], lerpc((0, 0, 0), col, 0.55), w_ * 5)
            c.gcirc(tgt[0], tgt[1], 260 if name != "combo_beam_absorb" else 160, (150, 120, 70) if name != "combo_beam_absorb" else (80, 20, 110))
        elif name == "impact":
            tgt = (pos.get("mourn") or pos.get("king") or ({"center": pos["wraiths"][0]} if pos.get("wraiths") else {"center": (1500, 500)}))["center"]
            r = 140 + 60 * math.sin(t * 10)
            star = [(tgt[0] + math.cos(i / 20 * 6.28) * (r if i % 2 else r * 0.45), tgt[1] + math.sin(i / 20 * 6.28) * (r if i % 2 else r * 0.45)) for i in range(20)]
            c.poly(star, (255, 240, 120), w=6)
        elif name == "debris":
            rnd = random.Random(9)
            for i in range(26):
                x = rnd.uniform(0, 1920); y = (rnd.uniform(0, 1000) + t * 130 * rnd.uniform(0.6, 1.4)) % 1100; s_ = rnd.uniform(8, 22)
                c.poly([(x, y - s_), (x + s_, y), (x, y + s_ * 0.6), (x - s_ * 0.8, y)], (110, 100, 100), w=3)
        elif name == "lamp_on":
            on = ease((t - 4) / 1.5) if True else 1
            c.circ(400, 120, 34, lerpc((80, 80, 70), (255, 250, 210), on), w=4)
            if on > 0:
                a = t * 0.8; c.gpoly([(400, 120), (400 + math.cos(a) * 1600, 120 + math.sin(a) * 300 - 120), (400 + math.cos(a) * 1600, 120 + math.sin(a) * 300 + 120)], lerpc((0, 0, 0), (130, 120, 70), on))
                c.gcirc(400, 120, 200 * on, (140, 130, 80))
        elif name == "fire_wall":
            for i in range(20):
                x = 300 + i * 70; h_ = 260 + 60 * math.sin(t * 7 + i)
                fl = [(x - 40, 1000), (x, 1000 - h_), (x + 40, 1000)]; c.poly(fl, (255, 190, 60), w=3); c.gpoly(fl, (130, 80, 10))
        elif name == "light_rivers":
            for i in range(9):
                x0 = 100 + i * 220
                pts = [(x0 + 60 * math.sin(m * 0.6 + t + i), 1100 - m * 90) for m in range(13)]
                c.gline(pts, (140, 120, 60), 50); c.d.line(c.P(pts), fill=(255, 240, 180), width=5)
        elif name == "cracks_king": pass
        elif name == "nova_star":
            if "nova" in pos:
                cx, cy = pos["nova"]["center"]; r = 160 + 400 * ease(t / 6)
                c.gcirc(cx, cy, r, (200, 190, 140)); c.gcirc(cx, cy, r * 0.5, (255, 250, 220))
                for i in range(24):
                    a = i / 24 * 6.28 + t * 0.4; c.gline([(cx, cy), (cx + math.cos(a) * r * 2, cy + math.sin(a) * r * 2)], (130, 120, 70), 20)
        elif name == "white_flash":
            a = 1 - ease((t - 0.5) / 4); c.gpoly([(-100, -100), (2020, -100), (2020, 1180), (-100, 1180)], lerpc((0, 0, 0), (255, 255, 255), a))
        elif name == "suns_relit":
            for i in range(7):
                a = math.pi + (i + 0.5) * math.pi / 7; x, y = 960 + math.cos(a) * 420, 620 + math.sin(a) * 420
                lit = ease((t - 2 - i * 0.6) / 1.2); c.circ(x, y, 50, lerpc((10, 5, 15), (255, 225, 130), lit), ink=False, outline=(150, 70, 230), w=5)
                c.gcirc(x, y, 160 * lit, (140, 110, 40))
        elif name == "soft_glow": c.gcirc(1150, 500, 500, (60, 50, 30))
        elif name == "confetti":
            rnd = random.Random(11)
            for i in range(120):
                x = rnd.uniform(0, 1920) + 20 * math.sin(t * 2 + i); y = (rnd.uniform(-1080, 0) + t * 120 * rnd.uniform(0.5, 1.2)) % 1180 - 50
                c.rect((x, y, x + 10, y + 16), rnd.choice([(255, 210, 40), (35, 75, 200), (205, 55, 30), (20, 150, 150), (150, 80, 220)]), ink=False)
        elif name == "stars" and False: pass

def comic_text_box(img, box_xy, lines, fnt, fill=(255, 236, 140), pad=18, maxw=None):
    d = ImageDraw.Draw(img)
    lh = fnt.size + 8; w = max(d.textlength(l, font=fnt) for l in lines) + pad * 2; h = lh * len(lines) + pad * 2 - 8
    x, y = box_xy
    d.rectangle([x + 6, y + 6, x + w + 6, y + h + 6], fill=(0, 0, 0))
    d.rectangle([x, y, x + w, y + h], fill=fill, outline=INK, width=5)
    for i, l in enumerate(lines): d.text((x + pad, y + pad + i * lh), l, font=fnt, fill=INK)
    return w, h

def wrap(txt, fnt, maxw):
    d = ImageDraw.Draw(Image.new("L", (1, 1))); lines = [""]
    for w_ in txt.split():
        test = (lines[-1] + " " + w_).strip()
        if d.textlength(test, font=fnt) > maxw and lines[-1]: lines.append(w_)
        else: lines[-1] = test
    return lines

def speech_bubble(img, anchor, txt, fnt, side_hint):
    d = ImageDraw.Draw(img)
    lines = wrap(txt, fnt, 620); lh = fnt.size + 8
    w = max(d.textlength(l, font=fnt) for l in lines) + 56; h = lh * len(lines) + 40
    ax, ay = anchor
    x = min(max(40, ax - w / 2 + side_hint * 120), W - w - 40); y = max(40, ay - h - 140)
    tail = [(x + w * 0.4, y + h - 6), (x + w * 0.6, y + h - 6), (ax, min(ay - 20, y + h + 110))]
    d.ellipse([x - 14, y - 10, x + w + 14, y + h + 10], fill=(255, 255, 255), outline=INK, width=5)
    d.polygon(tail, fill=(255, 255, 255)); d.line([tail[0], tail[2], tail[1]], fill=INK, width=5)
    for i, l in enumerate(lines): d.text((x + 28, y + 20 + i * lh), l, font=fnt, fill=INK)

def sfx_text(img, word, t, seed):
    if not word: return
    a = ease(t / 0.25); sc = 1.35 - 0.35 * ease(t / 0.4)
    fnt = font(FB, int(170 * sc))
    lay = Image.new("RGBA", (1700, 420), (0, 0, 0, 0)); d = ImageDraw.Draw(lay)
    rnd = random.Random(seed); col = rnd.choice([(255, 220, 40), (255, 90, 60), (90, 220, 255), (255, 255, 255)])
    d.text((850, 210), word, font=fnt, fill=col, anchor="mm", stroke_width=12, stroke_fill=INK)
    lay = lay.rotate(rnd.uniform(-9, 9), resample=Image.BICUBIC)
    if a < 1: lay.putalpha(lay.getchannel("A").point(lambda v: int(v * a)))
    img.alpha_composite(lay, (int(rnd.uniform(60, 260)), int(rnd.uniform(60, 220))))

_HT = None
def halftone():
    global _HT
    if _HT is None:
        yy, xx = np.mgrid[0:H, 0:W]; per = 9
        dx = (xx % per) - per / 2; dy = ((yy + (xx // per % 2) * per / 2) % per) - per / 2
        _HT = (np.sqrt(dx * dx + dy * dy) < 2.6).astype(np.float32)
    return _HT

SPEAKER = {"NOVA": ["nova"], "IRON": ["iron", "iron_sapling"], "VOLT": ["volt"], "CINDER": ["cinder"], "ECHO": ["echo", "echo_holo"], "TIDE": ["tide"],
           "SHADE": ["shade"], "KING": ["king", "guardian"], "MOURN": ["mourn"], "GIRL": ["girl"], "ELDER": ["elder"]}
NAMES = {"NOVA": "NOVA RAY", "IRON": "IRONWOOD", "VOLT": "VOLT", "CINDER": "CINDER", "ECHO": "ECHO", "TIDE": "TIDECALLER", "SHADE": "SHADE",
         "KING": "THE HOLLOW KING", "MOURN": "MOURN", "GIRL": "LITTLE GIRL", "ELDER": "GRANDMOTHER TREE"}

def chunks(txt):
    parts = re.split(r'(?<=[.!?])\s+', txt.strip()); out = []; buf = ""
    for p in parts:
        buf = (buf + " " + p).strip()
        if len(buf.split()) >= 9: out.append(buf); buf = ""
    if buf:
        if out and len(buf.split()) < 5: out[-1] += " " + buf
        else: out.append(buf)
    return out

# ======================================================== timing
VO = json.load(open("vo_dur.json"))
def timeline(pad_per_shot):
    plan = []
    for i, sh in enumerate(S):
        if sh["part"] in ("TITLE",): plan.append((12.0, [])); continue
        if sh["part"] == "END": plan.append((14.0, [])); continue
        t0 = 4.2 if sh["part"] else 1.3; items = []
        for j, (who, txt) in enumerate(sh["lines"]):
            d = VO[f"vo/{i:02d}_{j}.wav"]; items.append((t0, d, who, txt, f"vo/{i:02d}_{j}.wav")); t0 += d + 0.55
        plan.append((t0 + 1.6 + sh["extra"] + pad_per_shot, items))
    return plan
XF = 0.5
def total_len(plan): return sum(d for d, _ in plan) - XF * (len(plan) - 1)
base = total_len(timeline(0))
PAD = max(0.0, (1800 - base) / (len(S) - 2))
PLAN = timeline(PAD)

def render(i):
    sh = S[i]; D, items = PLAN[i]; nA = int(D * AFPS)
    out = f"shots/shot_{i:02d}.mp4"; os.makedirs("shots", exist_ok=True)
    p = subprocess.Popen(["ffmpeg", "-y", "-loglevel", "error", "-f", "rawvideo", "-pix_fmt", "rgb24", "-s", f"{W}x{H}", "-r", str(AFPS), "-i", "-",
                          "-vf", f"fps={FPS}", "-c:v", "libx264", "-preset", "fast", "-crf", "18", "-pix_fmt", "yuv420p", out], stdin=subprocess.PIPE)
    caps = []
    for (t0, d, who, txt, fn) in items:
        cs = chunks(txt); tot = sum(len(c) for c in cs); acc = 0
        for cc in cs:
            a = t0 + d * acc / tot; acc += len(cc); b = t0 + d * acc / tot; caps.append((a, b + 0.25, who, cc))
    rnd = random.Random(i * 7)
    pan_dir = rnd.choice([-1, 1])
    ht = halftone()
    for f in range(nA):
        t = f / AFPS
        c, G = bg_draw(sh["bg"], t, D)
        pos = {}
        if sh["bg"] == "forest": pos["elder"] = dict(head=(1450, 560), center=(1450, 600), hand=(1450, 600), s=1)
        for fx in sh["fx"]: fx_draw(c, fx, t, D, pos, G, "back")
        widx = 0
        order = sorted(sh["chars"], key=lambda ch: 0 if ch[0] == "king" else 1)
        for (cid, x, pose, s, facing) in order:
            if cid == "king": draw_king(c, x, G, pose, s * 0.95, facing or 1, t, pos, cracked=ease((t - 3) / 5) if "cracks_king" in sh["fx"] or sh["bg"] == "climax" else 0)
            elif cid == "wraith": draw_wraith(c, x, G, s, t, widx, pos); widx += 1
            else: draw_hero(c, cid, x, G, pose, s, facing, t, pos)
        for fx in sh["fx"]: fx_draw(c, fx, t, D, pos, G, "front")
        img = c.finish(blur=9)
        # camera
        u = t / D; cam = sh["cam"]
        zoom = {"push": 1.0 + 0.09 * u, "pull": 1.09 - 0.09 * u, "pan": 1.05, "shake": 1.06}[cam]
        cx = RW / 2 + (pan_dir * (u - 0.5) * 120 if cam == "pan" else 0); cy = RH / 2
        if cam == "shake": cx += 9 * math.sin(t * 37) * (1 - u * 0.5); cy += 7 * math.cos(t * 41) * (1 - u * 0.5)
        cw, chh = RW / zoom, RH / zoom
        img = img.crop((int(cx - cw / 2), int(cy - chh / 2), int(cx - cw / 2) + int(cw), int(cy - chh / 2) + int(chh))).resize((W, H), Image.BILINEAR)
        # halftone shading in dark areas
        a = np.asarray(img, dtype=np.float32); L = a.mean(axis=2)
        dark = np.clip((150 - L) / 150, 0, 1) * 0.32 * ht
        a *= (1 - dark)[:, :, None]
        img = Image.fromarray(a.astype(np.uint8)).convert("RGBA")
        # sfx
        if sh["sfx"]:
            st = 0.6 if not sh["part"] else 4.4
            if st <= t <= st + 2.6: sfx_text(img, sh["sfx"], t - st, i)
        # captions & bubbles
        for (a0, b0, who, txt) in caps:
            if a0 <= t <= b0:
                if who == "N":
                    comic_text_box(img, (60, 50), wrap(txt, font(FC, 40), 980), font(FC, 40))
                else:
                    sp = next((pos[cid] for cid in SPEAKER[who] if cid in pos), None)
                    if sp:
                        hx, hy = sp["head"]; ax = (hx + OX - RW / 2) * zoom + W / 2 - (cx - RW / 2) * zoom
                        ay = (hy + OY - RH / 2) * zoom + H / 2 - (cy - RH / 2) * zoom - 60 * sp["s"]
                        speech_bubble(img, (ax, max(260, ay)), txt, font(FC, 40), 1 if ax < W / 2 else -1)
                    else:
                        comic_text_box(img, (60, 50), [NAMES[who] + ":"] + wrap(txt, font(FC, 40), 980), font(FC, 40), fill=(255, 255, 255))
        # titles
        if sh["part"] == "TITLE" or sh["part"] == "END":
            d = ImageDraw.Draw(img)
            al = ease((t - 1.0) / 1.2) * (1 - ease((t - (D - 1.5)) / 1.2))
            if al > 0:
                lay = Image.new("RGBA", (W, H), (0, 0, 0, 0)); ld = ImageDraw.Draw(lay)
                if sh["part"] == "TITLE":
                    ld.text((W / 2, 330), "THE VANGUARD", font=font(FB, 230), fill=(255, 215, 60), anchor="mm", stroke_width=14, stroke_fill=INK)
                    ld.text((W / 2, 520), "LAST LIGHT", font=font(FB, 150), fill=(255, 255, 255), anchor="mm", stroke_width=12, stroke_fill=INK)
                    ld.text((W / 2, 680), "An original comic-book epic", font=font(FC, 48), fill=(255, 240, 220), anchor="mm", stroke_width=4, stroke_fill=INK)
                else:
                    ld.text((W / 2, 380), "THE END", font=font(FB, 220), fill=(255, 215, 60), anchor="mm", stroke_width=14, stroke_fill=INK)
                    ld.text((W / 2, 560), "Light is something you share.", font=font(FC, 60), fill=(255, 255, 255), anchor="mm", stroke_width=5, stroke_fill=INK)
                    ld.text((W / 2, 900), "Original story & characters  |  Made with free, open-source tools", font=font(FC, 34), fill=(255, 240, 220), anchor="mm", stroke_width=3, stroke_fill=INK)
                lay.putalpha(lay.getchannel("A").point(lambda v: int(v * al))); img.alpha_composite(lay)
        elif sh["part"]:
            al = ease((t - 0.2) / 0.6) * (1 - ease((t - 3.4) / 0.6))
            if al > 0:
                lay = Image.new("RGBA", (W, H), (0, 0, 0, 0)); ld = ImageDraw.Draw(lay)
                ld.rectangle([0, 0, W, H], fill=(0, 0, 0, 120))
                parts = sh["part"].split(": ")
                ld.text((W / 2, 430), parts[0], font=font(FB, 110), fill=(255, 215, 60), anchor="mm", stroke_width=10, stroke_fill=INK)
                if len(parts) > 1: ld.text((W / 2, 580), parts[1], font=font(FB, 150), fill=(255, 255, 255), anchor="mm", stroke_width=12, stroke_fill=INK)
                lay.putalpha(lay.getchannel("A").point(lambda v: int(v * al))); img.alpha_composite(lay)
        # comic panel border
        d = ImageDraw.Draw(img); d.rectangle([0, 0, W - 1, H - 1], outline=(250, 248, 240), width=16); d.rectangle([16, 16, W - 17, H - 17], outline=INK, width=6)
        frame = img.convert("RGB")
        if i == 0 and t < 1.5: frame = Image.fromarray((np.asarray(frame) * (t / 1.5)).astype(np.uint8))
        if i == len(S) - 1 and t > D - 2.5: frame = Image.fromarray((np.asarray(frame) * max(0, (D - t) / 2.5)).astype(np.uint8))
        p.stdin.write(frame.tobytes())
    p.stdin.close(); p.wait()

if __name__ == "__main__":
    if sys.argv[1] == "plan":
        print(len(S), "shots; base", round(base), "pad", round(PAD, 2), "total", round(total_len(PLAN)))
    elif sys.argv[1] == "sheet":
        idx = [int(a) for a in sys.argv[2:]] or list(range(len(S)))
        ims = []
        for i in idx:
            sh = S[i]; D = PLAN[i][0]; t = D * 0.5
            c, G = bg_draw(sh["bg"], t, D); pos = {}
            if sh["bg"] == "forest": pos["elder"] = dict(head=(1450, 560), center=(1450, 600), hand=(1450, 600), s=1)
            for fx in sh["fx"]: fx_draw(c, fx, t, D, pos, G, "back")
            widx = 0
            for (cid, x, pose, s, facing) in sorted(sh["chars"], key=lambda ch: 0 if ch[0] == "king" else 1):
                if cid == "king": draw_king(c, x, G, pose, s * 0.95, facing or 1, t, pos, cracked=0.5 if sh["bg"] == "climax" else 0)
                elif cid == "wraith": draw_wraith(c, x, G, s, t, widx, pos); widx += 1
                else: draw_hero(c, cid, x, G, pose, s, facing, t, pos)
            for fx in sh["fx"]: fx_draw(c, fx, t, D, pos, G, "front")
            ims.append(c.finish(9).crop((OX, OY, OX + W, OY + H)).resize((480, 270)))
        cols = 5; rows = (len(ims) + cols - 1) // cols; sh_ = Image.new("RGB", (480 * cols, 270 * rows))
        for k, im in enumerate(ims): sh_.paste(im, ((k % cols) * 480, (k // cols) * 270))
        sh_.save("sheet.png")
    else:
        for a in sys.argv[1:]: render(int(a))
