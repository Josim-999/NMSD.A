# Realistic-proportion human figures (replaces the stick-figure heroes in comic.py).
# Inserted into comic.py's namespace: uses INK, OX, OY, lerpc, CH, POSES, math.
LIGHT = (-0.45, -0.89)              # light comes from the upper left
OUTW = 3                            # thin ink: illustrated, not cartoon

GENDER = dict(nova="f", cinder="f", tide="f", shade="f", girl="f")
EYEC = dict(nova=(70, 45, 25), volt=(60, 110, 200), cinder=(40, 120, 60), tide=(40, 90, 110), girl=(60, 40, 25), guardian=(90, 110, 140))

def dk(c, k): return lerpc(c, (8, 5, 12), k)
def lt(c, k): return lerpc(c, (255, 250, 240), k)
def skin_sh(c): return lerpc(c, (70, 30, 35), 0.38)

def skeleton(pose, t, s, facing, tall=1.0, wid=1.0, female=False):
    aF, aB, lF, lB, rot, lift = POSES.get(pose, POSES["stand"])
    if pose == "run":
        ph = t * 9
        aF = (55 * math.sin(ph), 60); aB = (-55 * math.sin(ph), 60)
        lF = (45 * math.sin(ph), -40 * max(0, -math.cos(ph)) - 10); lB = (-45 * math.sin(ph), -40 * max(0, math.cos(ph)) - 10)
        rot, lift = 14, 8 * abs(math.sin(ph))
    if pose in ("float", "fly"): lift += 14 * math.sin(t * 2.2)
    if pose == "cast": aF = (aF[0] + 3 * math.sin(t * 8), aF[1])
    if pose == "stand":  # breathing + weight shift
        aF = (aF[0] + 2 * math.sin(t * 1.6), aF[1]); aB = (aB[0] - 2 * math.sin(t * 1.6), aB[1])
    L = dict(thigh=102 * tall, shin=100 * tall, torso=138 * tall, up=74 * tall, fore=68 * tall)
    def limb(origin, a1, a2, l1, l2):
        r1 = math.radians(a1); x1 = origin[0] + math.sin(r1) * l1; y1 = origin[1] + math.cos(r1) * l1
        r2 = math.radians(a1 + a2); x2 = x1 + math.sin(r2) * l2; y2 = y1 + math.cos(r2) * l2
        return [origin, (x1, y1), (x2, y2)]
    hip = (0, 0); neck = (0, -L["torso"])
    breath = 1.5 * math.sin(t * 1.6)
    sx = (40 if not female else 32) * wid
    shF = (sx, neck[1] + 15 * tall + breath); shB = (-sx * 0.82, neck[1] + 15 * tall + breath)
    hxo = (15 if not female else 17) * wid
    J = dict(hip=hip, neck=(0, neck[1] + breath), head=(0, neck[1] - 16 * tall - 25 * tall + breath),
             armF=limb(shF, aF[0], aF[1], L["up"], L["fore"]), armB=limb(shB, aB[0], aB[1], L["up"], L["fore"]),
             legF=limb((hxo, 0), lF[0], lF[1], L["thigh"], L["shin"]), legB=limb((-hxo * 0.85, 0), lB[0], lB[1], L["thigh"], L["shin"]))
    ra = math.radians(rot)
    def tf(p):
        x, y = p; xr = x * math.cos(ra) - y * math.sin(ra); yr = x * math.sin(ra) + y * math.cos(ra)
        return (xr * s * facing, yr * s)
    out = {}
    for k, v in J.items(): out[k] = [tf(p) for p in v] if isinstance(v, list) else tf(v)
    return out, (L["thigh"] + L["shin"]) * s, lift * s, ra

# ---------------------------------------------------------------- shape helpers
def tube(p0, p1, w0, w1, bulge=0.0, bpos=0.4, n=7):
    dx, dy = p1[0] - p0[0], p1[1] - p0[1]; Ln = math.hypot(dx, dy) or 1e-3
    ux, uy = dx / Ln, dy / Ln; nx, ny = -uy, ux
    left, right, mid = [], [], []
    for k in range(n + 1):
        u = k / n; b = bulge * math.exp(-((u - bpos) / 0.28) ** 2)
        w = (w0 + (w1 - w0) * u + b) / 2
        cx, cy = p0[0] + dx * u, p0[1] + dy * u
        left.append((cx + nx * w, cy + ny * w)); right.append((cx - nx * w, cy - ny * w)); mid.append((cx, cy, w))
    # rounded caps
    capA = [(p0[0] - ux * w0 * 0.35 + nx * w0 * 0.3 * j, p0[1] - uy * w0 * 0.35 + ny * w0 * 0.3 * j) for j in (-1, 1)]
    capB = [(p1[0] + ux * w1 * 0.3 + nx * w1 * 0.25 * j, p1[1] + uy * w1 * 0.3 + ny * w1 * 0.25 * j) for j in (1, -1)]
    poly = [capA[1]] + left + [capB[0], capB[1]] + right[::-1] + [capA[0]]
    lit_left = (nx * LIGHT[0] + ny * LIGHT[1]) < 0
    return dict(poly=poly, left=left, right=right, mid=mid, n=(nx, ny), lit_left=lit_left)

def ink_group(c, polys):
    for p in polys: c.d.polygon(c.P(p), fill=INK, outline=INK, width=OUTW * 2)

def shade_tube(c, tb, base, shadow, hi=True):
    """fill, then shadow half on the side away from the light, plus a rim highlight"""
    c.d.polygon(c.P(tb["poly"]), fill=base)
    dark_edge = tb["right"] if tb["lit_left"] else tb["left"]
    sgn = -1 if tb["lit_left"] else 1
    nx, ny = tb["n"]
    inner = [(x + nx * w * 0.15 * sgn * -1, y + ny * w * 0.15 * sgn * -1) for (x, y, w) in tb["mid"]]
    c.d.polygon(c.P(dark_edge + inner[::-1]), fill=shadow)
    if hi:
        lit_edge = tb["left"] if tb["lit_left"] else tb["right"]
        hl = [(x + (mx - x) * 0.22, y + (my - y) * 0.22) for (x, y), (mx, my, _) in zip(lit_edge, tb["mid"])]
        c.d.line(c.P(hl[1:-1]), fill=lt(base, 0.35), width=2)

def ellipse_pts(cx, cy, rx, ry, a0=0, a1=360, n=24):
    return [(cx + rx * math.cos(math.radians(a0 + (a1 - a0) * k / n)), cy + ry * math.sin(math.radians(a0 + (a1 - a0) * k / n))) for k in range(n + 1)]

def right_part(pts, xcut, keep_right=True):
    sel = [p for p in pts if (p[0] >= xcut) == keep_right]
    if len(sel) < 3: return None
    ys = [p[1] for p in sel]
    return sel + [(xcut, max(ys)), (xcut, min(ys))]

# ---------------------------------------------------------------- body parts
def limb_parts(J, P, key, s, wid, female, arm):
    a = [P(p) for p in J[key]]
    if arm:
        w0, w1, w2 = (23 if female else 29) * s * wid, (15 if female else 18) * s * wid, (11 if female else 13) * s * wid
        up = tube(a[0], a[1], w0, w1, bulge=(4 if female else 8) * s * wid, bpos=0.3)
        fo = tube(a[1], a[2], w1 * 1.02, w2, bulge=(3 if female else 5) * s * wid, bpos=0.25)
    else:
        w0, w1, w2 = (38 if female else 40) * s * wid, (20 if female else 23) * s * wid, (12 if female else 14) * s * wid
        up = tube(a[0], a[1], w0, w1, bulge=(4 if female else 6) * s * wid, bpos=0.25)
        fo = tube(a[1], a[2], w1, w2, bulge=(8 if female else 10) * s * wid, bpos=0.3)
    return a, up, fo

def hand(c, p, prev, s, col, pose, front):
    dx, dy = p[0] - prev[0], p[1] - prev[1]; L = math.hypot(dx, dy) or 1; ux, uy = dx / L, dy / L; nx, ny = -uy, ux
    if pose == "cast" and front:   # open palm, fingers spread
        palm = [(p[0] + nx * 7 * s, p[1] + ny * 7 * s), (p[0] + ux * 14 * s + nx * 8 * s, p[1] + uy * 14 * s + ny * 8 * s),
                (p[0] + ux * 14 * s - nx * 8 * s, p[1] + uy * 14 * s - ny * 8 * s), (p[0] - nx * 7 * s, p[1] - ny * 7 * s)]
        c.d.polygon(c.P(palm), fill=col, outline=INK, width=OUTW)
        for k in range(-2, 3):
            ang = math.atan2(uy, ux) + k * 0.28; bx, by = p[0] + ux * 13 * s + nx * k * 3.5 * s, p[1] + uy * 13 * s + ny * k * 3.5 * s
            ex, ey = bx + math.cos(ang) * 13 * s, by + math.sin(ang) * 13 * s
            c.d.line(c.P([(bx, by), (ex, ey)]), fill=INK, width=max(3, int(6 * s)) + 2); c.d.line(c.P([(bx, by), (ex, ey)]), fill=col, width=max(2, int(5 * s)))
    else:                          # fist / relaxed hand
        r = 9.5 * s
        cx, cy = p[0] + ux * r * 0.9, p[1] + uy * r * 0.9
        c.d.ellipse([cx - r + OX, cy - r * 1.1 + OY, cx + r + OX, cy + r * 1.1 + OY], fill=col, outline=INK, width=OUTW)
        c.d.line(c.P([(cx + nx * r * 0.6, cy + ny * r * 0.6), (cx + ux * r * 0.3, cy + uy * r * 0.3)]), fill=dk(col, 0.35), width=2)

def boot(c, p, prev, s, col, facing):
    dx, dy = p[0] - prev[0], p[1] - prev[1]; L = math.hypot(dx, dy) or 1; ux, uy = dx / L, dy / L
    fx, fy = -uy * facing, ux * facing   # forward along the ground, perpendicular to the shin
    if fx * facing < 0: fx, fy = -fx, -fy
    pts = [(p[0] - fx * 9 * s - ux * 10 * s, p[1] - fy * 9 * s - uy * 10 * s), (p[0] + fx * 9 * s - ux * 10 * s, p[1] + fy * 9 * s - uy * 10 * s),
           (p[0] + fx * 30 * s + ux * 6 * s, p[1] + fy * 30 * s + uy * 6 * s), (p[0] + fx * 31 * s + ux * 12 * s, p[1] + fy * 31 * s + uy * 12 * s),
           (p[0] - fx * 12 * s + ux * 12 * s, p[1] - fy * 12 * s + uy * 12 * s), (p[0] - fx * 12 * s + ux * 2 * s, p[1] - fy * 12 * s + uy * 2 * s)]
    c.d.polygon(c.P(pts), fill=col, outline=INK, width=OUTW)
    c.d.line(c.P([pts[4], pts[3]]), fill=dk(col, 0.5), width=max(2, int(4 * s)))
    c.d.line(c.P([pts[1], pts[2]]), fill=lt(col, 0.3), width=2)

def torso_poly(neck, hip, s, wid, female, kind):
    dx, dy = hip[0] - neck[0], hip[1] - neck[1]; L = math.hypot(dx, dy) or 1; ux, uy = dx / L, dy / L; nx, ny = -uy, ux
    if kind == "child": prof = [(0.0, 26), (0.12, 30), (0.4, 27), (0.7, 25), (1.0, 28)]
    elif female: prof = [(0.0, 15), (0.05, 30), (0.11, 39), (0.3, 37), (0.55, 29), (0.75, 32), (1.0, 40)]
    else: prof = [(0.0, 19), (0.05, 38), (0.11, 50), (0.3, 48), (0.55, 39), (0.78, 34), (1.0, 37)]
    left, right = [], []
    for u, w in prof:
        w *= s * wid; cx, cy = neck[0] + dx * u, neck[1] + dy * u
        left.append((cx + nx * w, cy + ny * w)); right.append((cx - nx * w, cy - ny * w))
    lit_left = (nx * LIGHT[0] + ny * LIGHT[1]) < 0
    return dict(poly=left + right[::-1], left=left, right=right, mid=[(neck[0] + dx * u, neck[1] + dy * u, w * s * wid) for u, w in prof],
                n=(nx, ny), lit_left=lit_left, u=(ux, uy), L=L)

def cape_draw(c, neck, hip, s, wid, facing, t, col, pose):
    back = -facing; sway = math.sin(t * 2.2) * 18 * s; sway2 = math.sin(t * 2.2 + 1.2) * 14 * s
    sh = dk(col, 0.35)
    if pose == "fallen": return
    if pose == "fly":
        tail = (neck[0] + back * 340 * s, neck[1] + 70 * s + sway)
        pts = [(neck[0] - 34 * s, neck[1] + 6 * s), (neck[0] + 34 * s, neck[1] + 6 * s),
               (tail[0] + back * 10 * s, tail[1] + 70 * s + sway2), (tail[0] + back * 40 * s, tail[1] + 10 * s), (tail[0], tail[1] - 55 * s)]
    else:
        bot = hip[1] + 175 * s
        pts = [(neck[0] - 40 * s * wid, neck[1] + 4 * s), (neck[0] + 40 * s * wid, neck[1] + 4 * s)]
        far = neck[0] + back * 95 * s
        for k in range(7):
            u = k / 6
            x = lerp(neck[0] + 70 * s * facing * 0.5, far + back * 30 * s, u) + sway * u + 6 * s * math.sin(t * 3 + k * 1.3)
            y = bot + (14 * s if k % 2 else 0) + 6 * s * math.sin(t * 2 + k)
            pts.append((x, y))
    c.d.polygon(c.P(pts), fill=col, outline=INK, width=OUTW)
    # folds
    top = ((pts[0][0] + pts[1][0]) / 2, pts[0][1])
    for k in range(2, len(pts), 2):
        c.d.line(c.P([(top[0] + (pts[k][0] - top[0]) * 0.25, top[1] + (pts[k][1] - top[1]) * 0.25), pts[k]]), fill=sh, width=max(3, int(9 * s)))
    c.d.line(c.P([pts[1], pts[2]]), fill=lt(col, 0.25), width=3)

def head_draw(c, cid, cfg, head, s, facing, t, holo=False):
    f = facing; hx, hy = head; tall = cfg.get("tall", 1.0)
    rx, ry = 21 * s * tall, 26.5 * s * tall
    if cid == "girl": rx, ry = 22 * s * 0.85, 26 * s * 0.85
    if cid == "iron": rx, ry = rx * 1.25, ry * 1.15
    skin = cfg["skin"]; ssh = skin_sh(skin)
    hcol, hstyle = cfg["hair"]
    # --- hair behind
    if hstyle in ("long", "pigtails") and hcol:
        if hstyle == "long":
            sw = 4 * s * math.sin(t * 1.8)
            back = [(hx - f * rx * 1.15, hy - ry * 0.6), (hx + f * rx * 0.6, hy - ry * 1.15), (hx + f * rx * 0.9, hy + ry * 0.2),
                    (hx + f * rx * 0.2 + sw, hy + ry * 2.3), (hx - f * rx * 1.25 + sw, hy + ry * 2.4), (hx - f * rx * 1.35, hy + ry * 0.8)]
            c.d.polygon(c.P(back), fill=dk(hcol, 0.2), outline=INK, width=OUTW)
            for k in range(4):
                xx = hx - f * rx * (1.1 - k * 0.3) + sw * 0.5
                c.d.line(c.P([(xx, hy + ry * 0.2), (xx + sw * 0.6, hy + ry * 2.2)]), fill=lt(hcol, 0.15), width=2)
        else:
            for sx in (-1, 1):
                bx = hx + sx * rx * 1.15
                c.d.ellipse([bx - rx * 0.4 + OX, hy - ry * 0.1 + OY, bx + rx * 0.4 + OX, hy + ry * 0.9 + OY], fill=hcol, outline=INK, width=OUTW)
    if hstyle == "hood":
        hood = [(hx - f * rx * 1.6, hy + ry * 1.5), (hx - f * rx * 1.5, hy - ry * 0.7), (hx - f * rx * 0.2, hy - ry * 1.55),
                (hx + f * rx * 1.4, hy - ry * 0.6), (hx + f * rx * 1.5, hy + ry * 1.3)]
        c.d.polygon(c.P(hood), fill=cfg["cape"], outline=INK, width=OUTW)
    # --- head contour (three-quarter view)
    if hstyle == "helmet":
        hel = ellipse_pts(hx, hy - ry * 0.05, rx * 1.12, ry * 1.12)
        c.d.polygon(c.P(hel), fill=cfg["suit"], outline=INK, width=OUTW)
        sh = right_part(hel, hx + rx * 0.35, keep_right=True)
        if sh: c.d.polygon(c.P(sh), fill=dk(cfg["suit"], 0.3))
        vis = [(hx - f * rx * 0.2, hy - ry * 0.35), (hx + f * rx * 1.12, hy - ry * 0.3), (hx + f * rx * 1.05, hy + ry * 0.15), (hx - f * rx * 0.1, hy + ry * 0.1)]
        c.d.polygon(c.P(vis), fill=(20, 40, 55), outline=INK, width=OUTW)
        c.d.line(c.P([(vis[0][0], vis[0][1] + 4 * s), (vis[1][0], vis[1][1] + 4 * s)]), fill=cfg["trim"], width=max(2, int(4 * s)))
        c.gline([vis[0], vis[1]], (20, 120, 140), 18 * s)
        c.d.line(c.P([(hx - f * rx * 0.6, hy - ry * 1.0), (hx - f * rx * 0.75, hy + ry * 0.8)]), fill=dk(cfg["suit"], 0.4), width=2)
        return
    face = ellipse_pts(hx, hy, rx, ry, 180 if f > 0 else 0, 300 if f > 0 else -120, 10)  # back + top of skull
    if f < 0: face = [(2 * hx - x, y) for x, y in ellipse_pts(hx, hy, rx, ry, 180, 300, 10)]
    jaw_w = 0.55 if GENDER.get(cid) else 0.65
    front = [(hx + f * rx * 0.85, hy - ry * 0.55), (hx + f * rx * 1.0, hy - ry * 0.18), (hx + f * rx * 0.96, hy - ry * 0.05),
             (hx + f * rx * 1.13, hy + ry * 0.22), (hx + f * rx * 0.98, hy + ry * 0.32), (hx + f * rx * 1.0, hy + ry * 0.5),
             (hx + f * rx * 0.9, hy + ry * 0.62), (hx + f * rx * 0.86, hy + ry * 0.8), (hx + f * rx * 0.62, hy + ry * 1.0),
             (hx + f * rx * 0.1, hy + ry * 1.0), (hx - f * rx * jaw_w, hy + ry * 0.62), (hx - f * rx * 0.85, hy + ry * 0.3)]
    contour = face + front
    fillc = skin if hstyle != "mask" else (232, 230, 236)
    c.d.polygon(c.P(contour), fill=fillc, outline=INK, width=OUTW)
    # ear
    ex = hx - f * rx * 0.42
    c.d.ellipse([ex - rx * 0.16 + OX, hy - ry * 0.1 + OY, ex + rx * 0.16 + OX, hy + ry * 0.32 + OY], fill=fillc, outline=INK, width=2)
    # form shadow on the side away from the light + under the jaw
    shp = right_part(contour, hx + rx * 0.3)
    if shp: c.d.polygon(c.P(shp), fill=skin_sh(fillc) if hstyle != "mask" else (190, 188, 200))
    c.d.polygon(c.P([(hx - f * rx * jaw_w, hy + ry * 0.62), (hx + f * rx * 0.1, hy + ry * 1.0), (hx + f * rx * 0.62, hy + ry * 1.0), (hx + f * rx * 0.2, hy + ry * 0.9)]), fill=skin_sh(fillc))
    # cheek highlight
    c.d.ellipse([hx + f * rx * 0.25 - rx * 0.2 + OX, hy + ry * 0.12 + OY, hx + f * rx * 0.25 + rx * 0.2 + OX, hy + ry * 0.32 + OY], fill=lt(fillc, 0.18))
    # --- features
    blink = (t * 0.37) % 4.1 < 0.12
    glow = cfg.get("eyes")
    for k, (ex_, scale) in enumerate(((hx + f * rx * 0.62, 1.0), (hx + f * rx * 0.05, 0.82))):
        ey = hy - ry * 0.08; ew, eh = rx * 0.22 * scale, ry * 0.085
        if hstyle in ("mask",) or glow:
            col = glow or (170, 140, 255)
            c.d.polygon(c.P([(ex_ - ew, ey), (ex_, ey - eh), (ex_ + ew, ey), (ex_, ey + eh * 0.8)]), fill=col)
            c.gcirc(ex_, ey, rx * 0.55, lerpc((0, 0, 0), col, 0.55))
            continue
        if blink:
            c.d.line(c.P([(ex_ - ew, ey), (ex_ + ew, ey)]), fill=INK, width=2); continue
        c.d.polygon(c.P([(ex_ - ew, ey), (ex_ - ew * 0.2, ey - eh), (ex_ + ew, ey - eh * 0.2), (ex_ + ew * 0.3, ey + eh)]), fill=(245, 240, 235))
        ir = eh * 0.95; ix = ex_ + f * ew * 0.25
        c.d.ellipse([ix - ir + OX, ey - ir + OY, ix + ir + OX, ey + ir + OY], fill=EYEC.get(cid, (75, 50, 30)))
        c.d.ellipse([ix - ir * 0.45 + OX, ey - ir * 0.45 + OY, ix + ir * 0.45 + OX, ey + ir * 0.45 + OY], fill=(10, 8, 10))
        c.d.ellipse([ix - ir * 0.2 + f * ir * 0.3 + OX, ey - ir * 0.6 + OY, ix + ir * 0.15 + f * ir * 0.3 + OX, ey - ir * 0.25 + OY], fill=(255, 255, 255))
        c.d.line(c.P([(ex_ - ew * 1.05, ey + 1), (ex_ - ew * 0.2, ey - eh * 1.05), (ex_ + ew * 1.05, ey - eh * 0.25)]), fill=INK, width=max(2, int(3 * s)))
        if GENDER.get(cid): c.d.line(c.P([(ex_ + ew * 0.7, ey - eh * 0.5), (ex_ + ew * 1.25, ey - eh * 0.9)]), fill=INK, width=2)  # lashes
        # brow
        bc = dk(hcol or (60, 40, 30), 0.25) if hcol else (60, 40, 30)
        c.d.line(c.P([(ex_ - ew * 1.1, ey - eh * 2.0), (ex_ + ew * 0.1, ey - eh * 2.7), (ex_ + ew * 1.1, ey - eh * 2.3)]), fill=bc, width=max(2, int((3 if GENDER.get(cid) else 5) * s)))
    if hstyle != "mask":
        # nose and mouth
        nx_ = hx + f * rx * 1.08
        c.d.line(c.P([(hx + f * rx * 0.88, hy - ry * 0.02), (nx_, hy + ry * 0.24), (hx + f * rx * 0.86, hy + ry * 0.3)]), fill=dk(skin, 0.45), width=2)
        my = hy + ry * 0.5
        lip = (175, 85, 85) if GENDER.get(cid) else dk(skin, 0.3)
        c.d.line(c.P([(hx + f * rx * 0.48, my), (hx + f * rx * 0.72, my - ry * 0.02), (hx + f * rx * 0.94, my)]), fill=dk(skin, 0.6), width=2)
        c.d.line(c.P([(hx + f * rx * 0.55, my + ry * 0.06), (hx + f * rx * 0.88, my + ry * 0.06)]), fill=lip, width=max(2, int(3 * s)))
    else:
        c.d.line(c.P([(hx + f * rx * 0.5, hy + ry * 0.55), (hx + f * rx * 0.9, hy + ry * 0.55)]), fill=(120, 115, 130), width=2)
    # --- hair / headgear in front
    if hstyle == "long" or hstyle == "pigtails":
        top = [(hx - f * rx * 1.15, hy + ry * 0.1), (hx - f * rx * 1.15, hy - ry * 0.7), (hx - f * rx * 0.3, hy - ry * 1.18), (hx + f * rx * 0.7, hy - ry * 1.05),
               (hx + f * rx * 1.08, hy - ry * 0.45), (hx + f * rx * 0.6, hy - ry * 0.6), (hx + f * rx * 0.1, hy - ry * 0.5), (hx - f * rx * 0.55, hy - ry * 0.2), (hx - f * rx * 0.75, hy + ry * 0.35)]
        c.d.polygon(c.P(top), fill=hcol, outline=INK, width=OUTW)
        c.d.line(c.P([(hx - f * rx * 0.3, hy - ry * 1.05), (hx + f * rx * 0.5, hy - ry * 0.7)]), fill=lt(hcol, 0.3), width=max(2, int(4 * s)))
    elif hstyle == "spiky":
        sp = [(hx - f * rx * 1.1, hy - ry * 0.05)]
        for k in range(7):
            u = k / 6; bx = hx - f * rx * 1.1 + f * rx * 2.25 * u
            sp.append((bx - f * rx * 0.25, hy - ry * (1.05 + 0.55 * (k % 2 == 0)) - ry * 0.25 * math.sin(u * 3.1) + 2 * s * math.sin(t * 7 + k)))
            sp.append((bx, hy - ry * (0.85 if k < 6 else 0.4)))
        sp.append((hx + f * rx * 0.4, hy - ry * 0.6)); sp.append((hx - f * rx * 0.6, hy - ry * 0.45))
        c.d.polygon(c.P(sp), fill=hcol, outline=INK, width=OUTW)
        c.gpoly(sp, (60, 60, 30))
    elif hstyle == "flame":
        fl = [(hx - f * rx * 1.15, hy - ry * 0.1)]
        for k in range(1, 8):
            u = k / 8; bx = hx - f * rx * 1.15 + f * rx * 2.2 * u - f * 10 * s * math.sin(t * 6 + k)
            fl.append((bx, hy - ry * (1.0 + (0.9 if k % 2 else 0.2)) + 6 * s * math.sin(t * 9 + k)))
        fl += [(hx + f * rx * 1.05, hy - ry * 0.4), (hx + f * rx * 0.3, hy - ry * 0.65), (hx - f * rx * 0.6, hy - ry * 0.3)]
        c.d.polygon(c.P(fl), fill=hcol, outline=INK, width=OUTW)
        inner = [(hx + (x - hx) * 0.7, hy - ry * 0.5 + (y - hy + ry * 0.5) * 0.6) for x, y in fl]
        c.d.polygon(c.P(inner), fill=(255, 210, 90)); c.gpoly(fl, (130, 55, 10))
    elif hstyle == "leaves":
        for k in range(9):
            a = math.pi * (0.95 + k * 0.14); lx, ly = hx + math.cos(a) * rx * 1.05, hy + math.sin(a) * ry * 1.0 - 4 * s
            r = rx * (0.42 + 0.08 * (k % 2))
            c.d.ellipse([lx - r + OX, ly - r * 0.75 + OY, lx + r + OX, ly + r * 0.75 + OY], fill=hcol if k % 2 else dk(hcol, 0.2), outline=INK, width=2)
        for k in range(3):  # bark grain on face
            yy = hy + ry * (0.15 + k * 0.25)
            c.d.line(c.P([(hx - f * rx * 0.7, yy), (hx + f * rx * 0.1, yy + 3 * s)]), fill=dk(skin, 0.35), width=2)
    elif hstyle == "hood":
        c.d.polygon(c.P([(hx - f * rx * 1.0, hy + ry * 1.2), (hx - f * rx * 1.1, hy - ry * 0.75), (hx - f * rx * 0.1, hy - ry * 1.3),
                         (hx + f * rx * 1.2, hy - ry * 0.55), (hx + f * rx * 0.75, hy - ry * 0.45), (hx - f * rx * 0.3, hy - ry * 0.75), (hx - f * rx * 0.55, hy + ry * 1.0)]),
                        fill=dk(cfg["cape"], 0.1), outline=INK, width=OUTW)
    elif hstyle == "beard":
        c.d.polygon(c.P([(hx - f * rx * 0.55, hy + ry * 0.2), (hx + f * rx * 0.95, hy + ry * 0.35), (hx + f * rx * 0.8, hy + ry * 1.3),
                         (hx + f * rx * 0.2, hy + ry * 1.9), (hx - f * rx * 0.3, hy + ry * 1.2)]), fill=hcol, outline=INK, width=OUTW)
        c.d.line(c.P([(hx + f * rx * 0.55, my - ry * 0.05), (hx + f * rx * 0.95, my + ry * 0.05)]), fill=dk(hcol, 0.2), width=3)
        c.d.polygon(c.P([(hx - f * rx * 1.05, hy + ry * 0.1), (hx - f * rx * 1.0, hy - ry * 0.75), (hx, hy - ry * 1.12), (hx + f * rx * 0.8, hy - ry * 0.9),
                         (hx + f * rx * 0.3, hy - ry * 0.6), (hx - f * rx * 0.6, hy - ry * 0.3)]), fill=hcol, outline=INK, width=OUTW)
    if cfg.get("mask"):   # domino mask
        c.d.polygon(c.P([(hx - f * rx * 0.15, hy - ry * 0.25), (hx + f * rx * 1.02, hy - ry * 0.28), (hx + f * rx * 0.95, hy + ry * 0.08),
                         (hx + f * rx * 0.35, hy + ry * 0.05), (hx - f * rx * 0.2, hy + ry * 0.08)]), fill=cfg["mask"])
        for ex_, sc in ((hx + f * rx * 0.62, 1.0), (hx + f * rx * 0.05, 0.82)):
            c.d.ellipse([ex_ - rx * 0.17 * sc + OX, hy - ry * 0.15 + OY, ex_ + rx * 0.17 * sc + OX, hy - ry * 0.0 + OY], fill=(240, 245, 255))
    if cfg.get("crown"):
        cr = [(hx - f * rx * 0.85, hy - ry * 0.75), (hx - f * rx * 0.55, hy - ry * 1.35), (hx - f * rx * 0.2, hy - ry * 0.95), (hx + f * rx * 0.1, hy - ry * 1.55),
              (hx + f * rx * 0.4, hy - ry * 0.95), (hx + f * rx * 0.75, hy - ry * 1.3), (hx + f * rx * 0.95, hy - ry * 0.65)]
        c.d.polygon(c.P(cr), fill=(240, 195, 70), outline=INK, width=OUTW)
        c.d.line(c.P([cr[0], cr[-1]]), fill=(255, 235, 150), width=2)

# ---------------------------------------------------------------- the figure
def draw_hero(c, cid, x, gy, pose, s, facing, t, pos):
    holo = cid == "echo_holo"
    cfg = dict(CH["echo"]) if holo else CH[cid]
    if facing == 0: facing = 1
    female = GENDER.get(cid) == "f"
    tall = cfg.get("tall", 1.0)
    if cid == "girl": tall = 0.62
    wid0 = cfg.get("wid", 1.0) * (0.92 if female else 1.0)
    J, g2h, lift, ra = skeleton(pose, t, s, facing, tall, min(wid0, 1.3), female)
    hx, hy = x, gy - g2h - lift
    if pose == "kneel": hy = gy - g2h * 0.55
    if pose == "fallen": hy = gy - 30 * s
    P = lambda p: (hx + p[0], hy + p[1])
    wid = min(wid0, 1.3)
    neck = P(J["neck"]); head = P(J["head"]); hip = P(J["hip"])
    pos[cid] = dict(hand=P(J["armF"][2]), center=((neck[0] + hip[0]) / 2, (neck[1] + hip[1]) / 2), head=head, s=s)
    if holo:
        for k in ("legF", "legB", "armF", "armB"):
            pts = [P(p) for p in J[k]]; c.gline(pts, (40, 160, 200), 26 * s)
            c.d.line(c.P(pts), fill=(120, 230, 255), width=2)
        tp = torso_poly(neck, hip, s, 1.0, False, "adult"); c.gpoly(tp["poly"], (30, 120, 160))
        c.d.polygon(c.P(tp["poly"]), outline=(120, 230, 255), width=2)
        for yy in range(int(neck[1] - 60 * s), int(hip[1] + 200 * s), max(4, int(8 * s))):
            c.d.line([(x - 60 * s + OX, yy + OY), (x + 60 * s + OX, yy + OY)], fill=(30, 70, 90), width=1)
        c.d.ellipse([head[0] - 22 * s + OX, head[1] - 27 * s + OY, head[0] + 22 * s + OX, head[1] + 27 * s + OY], outline=(120, 230, 255), width=2)
        c.gcirc(head[0], head[1], 40 * s, (60, 180, 220)); return
    if pose not in ("fly", "float", "fallen"):   # contact shadow on the ground
        try:
            gc = c.im.getpixel((int(x + OX), int(min(gy + 6, 1070) + OY)))
            sw = 70 * s * wid
            c.d.ellipse([x - sw + OX, gy - 6 * s + OY, x + sw + OX, gy + 10 * s + OY], fill=dk(gc, 0.45))
        except Exception: pass
    suit, trim, skin = cfg["suit"], cfg["trim"], cfg["skin"]
    trimc = trim if trim != INK else (28, 28, 34)
    robe = cid in ("mourn", "guardian")
    if cfg.get("cape"): cape_draw(c, neck, hip, s, wid, facing, t, cfg["cape"], pose)
    child = "child" if cid == "girl" else "adult"
    # --- back limbs (cooler and darker: depth)
    for key, arm in (("legB", False), ("armB", True)):
        a, up, fo = limb_parts(J, P, key, s, wid, female, arm)
        ink_group(c, [up["poly"], fo["poly"]])
        base = dk(suit, 0.3)
        shade_tube(c, up, base, dk(suit, 0.5), hi=False); shade_tube(c, fo, base, dk(suit, 0.5), hi=False)
        if arm: hand(c, a[2], a[1], s, dk(trimc if cid not in ("girl", "guardian", "mourn") else skin, 0.3), pose, False)
        else: boot(c, a[2], a[1], s, dk(trimc, 0.3), facing)
    # --- front leg
    a, up, fo = limb_parts(J, P, "legF", s, wid, female, False)
    ink_group(c, [up["poly"], fo["poly"]])
    shade_tube(c, up, suit, dk(suit, 0.32)); shade_tube(c, fo, suit, dk(suit, 0.32))
    if cid in ("nova", "tide", "volt", "cinder"):   # tall boot cuff
        cuff = tube(((a[1][0] * 0.45 + a[2][0] * 0.55), (a[1][1] * 0.45 + a[2][1] * 0.55)), a[2], 20 * s * wid, 13 * s * wid)
        shade_tube(c, cuff, trimc, dk(trimc, 0.35))
    boot(c, a[2], a[1], s, trimc, facing)
    # knee seam line
    c.d.arc([a[1][0] - 8 * s + OX, a[1][1] - 6 * s + OY, a[1][0] + 8 * s + OX, a[1][1] + 6 * s + OY], 20, 160, fill=dk(suit, 0.45), width=2)
    # --- robe skirt
    if robe:
        sk = [(hip[0] - 40 * s, hip[1] - 20 * s), (hip[0] + 40 * s, hip[1] - 20 * s), (hip[0] + 75 * s, hip[1] + 175 * s), (hip[0] - 75 * s, hip[1] + 175 * s)]
        c.d.polygon(c.P(sk), fill=suit, outline=INK, width=OUTW)
        for k in (-1, 0, 1): c.d.line(c.P([(hip[0] + k * 14 * s, hip[1]), (hip[0] + k * 34 * s, hip[1] + 170 * s)]), fill=dk(suit, 0.3), width=3)
        shp = right_part(sk, hip[0] + 20 * s)
        if shp: c.d.polygon(c.P(shp), fill=dk(suit, 0.25))
    if cid == "girl":   # dress skirt
        sk = [(hip[0] - 26 * s, hip[1] - 25 * s), (hip[0] + 26 * s, hip[1] - 25 * s), (hip[0] + 48 * s, hip[1] + 40 * s), (hip[0] - 48 * s, hip[1] + 40 * s)]
        c.d.polygon(c.P(sk), fill=suit, outline=INK, width=OUTW)
    # --- torso
    tp = torso_poly(neck, hip, s, wid, female, child)
    nk = tube((neck[0], neck[1] + 8 * s), (head[0] * 0.25 + neck[0] * 0.75, head[1] * 0.45 + neck[1] * 0.55), (15 if female else 19) * s * tall, (12 if female else 16) * s * tall)
    ink_group(c, [tp["poly"], nk["poly"]])
    shade_tube(c, nk, skin if cid not in ("echo", "mourn") else suit, skin_sh(skin) if cid not in ("echo", "mourn") else dk(suit, 0.35), hi=False)
    c.d.polygon(c.P(tp["poly"]), fill=suit)
    dark_edge = tp["right"] if tp["lit_left"] else tp["left"]
    nx, ny = tp["n"]; sg = 1 if tp["lit_left"] else -1
    inner = [(mx - nx * w * 0.25 * sg, my - ny * w * 0.25 * sg) for (mx, my, w) in tp["mid"]]
    c.d.polygon(c.P(dark_edge + inner[::-1]), fill=dk(suit, 0.32))
    ux, uy = tp["u"]; L = tp["L"]
    def at(u, v):  # point on torso: u along spine (0 neck..1 hip), v across (-1..1 of 40px)
        return (neck[0] + ux * L * u + nx * v * 40 * s * wid, neck[1] + uy * L * u + ny * v * 40 * s * wid)
    # anatomy / costume lines
    if not robe and child == "adult":
        if female:
            for v in (-0.45, 0.45): c.d.arc([at(0.3, v)[0] - 15 * s + OX, at(0.3, v)[1] - 10 * s + OY, at(0.3, v)[0] + 15 * s + OX, at(0.3, v)[1] + 10 * s + OY], 20, 160, fill=dk(suit, 0.35), width=2)
        else:
            c.d.line(c.P([at(0.12, 0), at(0.36, 0)]), fill=dk(suit, 0.35), width=2)
            for v in (-1, 1): c.d.line(c.P([at(0.36, 0), at(0.33, v * 0.85)]), fill=dk(suit, 0.35), width=2)
            for k in range(3): c.d.line(c.P([at(0.48 + k * 0.1, -0.3), at(0.48 + k * 0.1, 0.3)]), fill=dk(suit, 0.22), width=2)
        # side panels in trim colour
        for v in (-0.92, 0.92): c.d.line(c.P([at(0.15, v), at(0.55, v * 0.72), at(0.95, v * 0.85)]), fill=trimc, width=max(2, int(5 * s)))
        # collar
        c.d.line(c.P([at(0.02, -0.4), at(0.1, 0), at(0.02, 0.4)]), fill=trimc, width=max(2, int(5 * s)))
    # belt
    b0, b1 = at(0.88, -0.95), at(0.88, 0.95)
    c.d.line(c.P([b0, b1]), fill=INK, width=max(4, int(12 * s)) + 4); c.d.line(c.P([b0, b1]), fill=trimc, width=max(3, int(12 * s)))
    bc = at(0.88, 0); c.d.rectangle([bc[0] - 7 * s + OX, bc[1] - 7 * s + OY, bc[0] + 7 * s + OX, bc[1] + 7 * s + OY], fill=lt(trimc, 0.3), outline=INK, width=2)
    # emblem
    em = cfg.get("emblem"); ex, ey = at(0.3, 0); er = 17 * s
    if em == "star":
        st = [(ex + math.cos(-math.pi / 2 + k * math.pi / 5) * (er if k % 2 == 0 else er * 0.42), ey + math.sin(-math.pi / 2 + k * math.pi / 5) * (er if k % 2 == 0 else er * 0.42)) for k in range(10)]
        c.d.polygon(c.P(st), fill=trimc, outline=INK, width=2); c.gpoly(st, (60, 50, 15))
    elif em == "bolt": c.d.polygon(c.P([(ex - 6 * s, ey - er), (ex + 8 * s, ey - er), (ex, ey - 2 * s), (ex + 10 * s, ey - 2 * s), (ex - 8 * s, ey + er), (ex - 2 * s, ey + 2 * s), (ex - 11 * s, ey + 2 * s)]), fill=(25, 25, 30))
    elif em == "flame": c.d.polygon(c.P([(ex, ey - er), (ex + er * 0.6, ey + er * 0.5), (ex, ey + er * 0.25), (ex - er * 0.6, ey + er * 0.5)]), fill=trimc, outline=INK, width=2)
    elif em == "ring": c.d.ellipse([ex - er * 0.7 + OX, ey - er * 0.7 + OY, ex + er * 0.7 + OX, ey + er * 0.7 + OY], fill=trimc, outline=INK, width=2); c.gcirc(ex, ey, er * 2, (20, 90, 100))
    elif em == "wave": c.d.line(c.P([(ex - er, ey), (ex - er / 2, ey - 6 * s), (ex, ey), (ex + er / 2, ey - 6 * s), (ex + er, ey)]), fill=trimc, width=max(2, int(5 * s)))
    elif em == "leaf": c.d.polygon(c.P([(ex, ey - er), (ex + er * 0.55, ey), (ex, ey + er), (ex - er * 0.55, ey)]), fill=(90, 170, 70), outline=INK, width=2)
    if cid == "echo":
        for v in (-0.5, 0.5): c.gline([at(0.2, v), at(0.8, v)], (20, 110, 130), 10 * s); c.d.line(c.P([at(0.2, v), at(0.8, v)]), fill=trim, width=2)
    if cid in ("iron", "iron_sapling"):
        for k in range(5): c.d.line(c.P([at(0.1, -0.8 + k * 0.4), at(0.5, -0.7 + k * 0.38), at(0.95, -0.8 + k * 0.4)]), fill=dk(suit, 0.35), width=3)
    if cid == "volt":
        c.d.polygon(c.P([at(0.05, 0.95), at(0.4, 0.55), at(0.45, 0.85), at(0.9, 0.45), at(0.55, 0.95), at(0.5, 0.7)]), fill=(28, 28, 34))
    # --- head
    head_draw(c, cid, cfg, head, s, facing, t)
    # --- front arm
    a, up, fo = limb_parts(J, P, "armF", s, wid, female, True)
    ink_group(c, [up["poly"], fo["poly"]])
    sleeve = suit
    shade_tube(c, up, sleeve, dk(sleeve, 0.32)); shade_tube(c, fo, sleeve, dk(sleeve, 0.32))
    if cid in ("nova", "tide", "volt", "cinder", "echo"):   # gauntlet
        gl = tube(((a[1][0] * 0.4 + a[2][0] * 0.6), (a[1][1] * 0.4 + a[2][1] * 0.6)), a[2], 16 * s * wid, 12 * s * wid)
        shade_tube(c, gl, trimc, dk(trimc, 0.35))
    hand(c, a[2], a[1], s, trimc if cid not in ("girl", "guardian", "mourn", "iron", "iron_sapling") else skin, pose, True)
    # deltoid cap
    sx_, sy_ = a[0]; r = (12 if female else 16) * s * wid
    c.d.chord([sx_ - r + OX, sy_ - r + OY, sx_ + r + OX, sy_ + r + OY], 180, 360, fill=lt(suit, 0.06))
    mid = ((neck[0] + hip[0]) / 2, (neck[1] + hip[1]) / 2)
    if cid == "nova": c.gcirc(mid[0], mid[1], 150 * s, (55, 50, 20))
    if cid == "guardian": c.gcirc(mid[0], mid[1], 260 * s, (90, 80, 40))
    if cid == "cinder": c.gcirc(head[0], head[1] - 20 * s, 80 * s, (90, 35, 5))

# ---------------------------------------------------------------- painted scenery + spectres
def tree(c, x, y, s, col=(80, 160, 70), grow=1.0):
    if grow <= 0: return
    s *= grow
    tr = [(x - 11 * s, y), (x - 6 * s, y - 95 * s), (x + 6 * s, y - 95 * s), (x + 12 * s, y)]
    c.d.polygon(c.P(tr), fill=(92, 62, 40), outline=INK, width=2)
    c.d.polygon(c.P([(x + 1 * s, y), (x + 1 * s, y - 95 * s), (x + 6 * s, y - 95 * s), (x + 12 * s, y)]), fill=(66, 44, 30))
    blobs = [(0, -135, 55), (-40, -100, 42), (40, -100, 42), (0, -175, 38), (-25, -150, 34), (28, -150, 34)]
    for dx, dy, r in blobs: c.circ(x + dx * s, y + dy * s, r * s + 2, INK, ink=False)
    for dx, dy, r in blobs: c.circ(x + dx * s, y + dy * s, r * s, dk(col, 0.3), ink=False)
    for dx, dy, r in blobs: c.circ(x + (dx - r * 0.18) * s, y + (dy - r * 0.2) * s, r * s * 0.78, col, ink=False)
    for dx, dy, r in blobs[3:]: c.circ(x + (dx - r * 0.3) * s, y + (dy - r * 0.35) * s, r * s * 0.35, lt(col, 0.25), ink=False)

def cloud(c, x, y, s, col=(255, 255, 255)):
    parts = [(0, 0, 45), (45, 8, 36), (-45, 9, 33), (20, -24, 33), (-18, -18, 30), (70, 14, 24), (-68, 15, 22)]
    for dx, dy, r in parts: c.circ(x + dx * s, y + dy * s + 6 * s, r * s, lerpc(col, (150, 160, 190), 0.4), ink=False)
    for dx, dy, r in parts: c.circ(x + dx * s, y + dy * s - 2 * s, r * s * 0.92, col, ink=False)
    for dx, dy, r in parts[:4]: c.circ(x + (dx - 8) * s, y + (dy - 12) * s, r * s * 0.5, lt(col, 0.5), ink=False)
    c.gcirc(x, y, 70 * s, (18, 18, 22))

def draw_wraith(c, x, gy, s, t, i, pos):
    bx = x + 30 * math.sin(t * 1.7 + i); by = gy - 420 * s + 25 * math.sin(t * 2.3 + i * 2)
    V = (22, 18, 32); E = (100, 60, 170)
    # torn cloak trailing to wisps
    hem = []
    for k in range(11):
        u = k / 10; xx = bx - 85 * s + 170 * s * u + 12 * s * math.sin(t * 3 + k)
        hem.append((xx, by + (150 + (55 if k % 2 else 0)) * s + 18 * s * math.sin(t * 4 + k * 1.7)))
    body = [(bx - 40 * s, by - 50 * s), (bx + 40 * s, by - 50 * s), (bx + 70 * s, by + 40 * s)] + hem[::-1][:0] + hem[::-1] + [(bx - 70 * s, by + 40 * s)]
    body = [(bx - 40 * s, by - 50 * s), (bx + 40 * s, by - 50 * s), (bx + 75 * s, by + 50 * s)] + hem[::-1] + [(bx - 75 * s, by + 50 * s)]
    c.gpoly(body, (28, 12, 45))
    c.d.polygon(c.P(body), fill=V, outline=E, width=3)
    for k in range(1, 10, 2):
        c.d.line(c.P([(bx + (k - 5) * 9 * s, by - 20 * s), hem[k]]), fill=(12, 10, 18), width=max(2, int(6 * s)))
    # skeletal arms reaching
    for sx in (-1, 1):
        sh_ = (bx + sx * 45 * s, by - 20 * s); el = (bx + sx * 95 * s, by + 25 * s + 10 * s * math.sin(t * 2 + sx))
        wr = (bx + sx * 125 * s, by - 5 * s + 14 * s * math.sin(t * 2.5 + sx))
        c.d.line(c.P([sh_, el, wr]), fill=E, width=max(3, int(14 * s)) + 4, joint="curve"); c.d.line(c.P([sh_, el, wr]), fill=V, width=max(2, int(14 * s)), joint="curve")
        for f in range(-1, 2):
            a = math.atan2(wr[1] - el[1], wr[0] - el[0]) + f * 0.35
            c.d.line(c.P([wr, (wr[0] + math.cos(a) * 26 * s, wr[1] + math.sin(a) * 26 * s), (wr[0] + math.cos(a + sx * 0.6) * 36 * s, wr[1] + math.sin(a + sx * 0.6) * 36 * s)]), fill=(150, 140, 175), width=max(2, int(4 * s)))
    # hood with a void face
    hood = [(bx - 52 * s, by - 10 * s), (bx - 46 * s, by - 95 * s), (bx, by - 140 * s), (bx + 46 * s, by - 95 * s), (bx + 52 * s, by - 10 * s)]
    c.d.polygon(c.P(hood), fill=(34, 28, 48), outline=E, width=3)
    c.d.ellipse([bx - 30 * s + OX, by - 100 * s + OY, bx + 30 * s + OX, by - 25 * s + OY], fill=(4, 3, 8))
    for sx in (-1, 1):
        ex, ey = bx + sx * 13 * s, by - 68 * s
        c.d.polygon(c.P([(ex - 10 * s, ey - 2 * s * sx), (ex + 10 * s, ey + 2 * s * sx), (ex + 8 * s, ey + 4 * s), (ex - 8 * s, ey + 3 * s)]), fill=(225, 215, 255))
        c.gcirc(ex, ey, 30 * s, (70, 50, 120))
    pos.setdefault("wraiths", []).append((bx, by))

def elder_tree(c, t):
    """an ancient gnarled tree whose bark has grown into a wise old face"""
    BK, BKd, BKl = (88, 62, 44), (58, 40, 30), (128, 96, 68)
    trunk = [(1300, 925), (1345, 760), (1360, 520), (1330, 300), (1395, 250), (1450, 280), (1510, 245), (1570, 300), (1540, 520), (1555, 760), (1610, 925)]
    roots = [[(1300, 925), (1220, 945), (1180, 960)], [(1610, 925), (1700, 950), (1750, 962)], [(1400, 925), (1380, 960)], [(1510, 925), (1540, 962)]]
    canopy = [(1450, 150, 230), (1250, 260, 170), (1660, 250, 175), (1330, 120, 150), (1580, 110, 150), (1450, 300, 160), (1150, 360, 110), (1760, 350, 110)]
    for dx, dy, r in canopy: c.circ(dx, dy, r + 3, INK, ink=False)
    for dx, dy, r in canopy: c.circ(dx, dy, r, (34, 82, 44), ink=False)
    for dx, dy, r in canopy: c.circ(dx - r * 0.15, dy - r * 0.2, r * 0.8, (52, 118, 60), ink=False)
    for dx, dy, r in canopy[:5]: c.circ(dx - r * 0.35, dy - r * 0.4, r * 0.35, (88, 160, 84), ink=False)
    for rt in roots: c.d.line(c.P(rt), fill=INK, width=34, joint="curve"); c.d.line(c.P(rt), fill=BK, width=26, joint="curve")
    c.d.polygon(c.P(trunk), fill=BK, outline=INK, width=4)
    c.d.polygon(c.P([(1460, 925), (1480, 520), (1450, 280), (1510, 245), (1570, 300), (1540, 520), (1555, 760), (1610, 925)]), fill=BKd)
    for k in range(9):  # bark grain
        x0 = 1350 + k * 25; c.d.line(c.P([(x0, 900), (x0 + 8 * math.sin(k), 760), (x0 - 6, 640)]), fill=BKd if k < 5 else (44, 30, 22), width=3)
    # the face: heavy brow ridge, knot eyes, long nose ridge, mouth crease, mossy beard
    c.d.polygon(c.P([(1370, 485), (1450, 465), (1530, 485), (1515, 505), (1450, 492), (1385, 505)]), fill=BKl, outline=INK, width=3)
    breath = 0.5 + 0.5 * math.sin(t * 0.8)
    for sx in (-1, 1):
        ex = 1450 + sx * 42
        c.d.ellipse([ex - 22 + OX, 505 + OY, ex + 22 + OX, 540 + OY], fill=(30, 20, 14), outline=INK, width=3)
        c.d.ellipse([ex - 9 + OX, 513 + OY, ex + 9 + OX, 531 + OY], fill=lerpc((200, 150, 60), (255, 225, 130), breath))
        c.gcirc(ex, 522, 55, lerpc((60, 45, 10), (110, 85, 25), breath))
        c.d.arc([ex - 30 + OX, 535 + OY, ex + 30 + OX, 565 + OY], 200, 340, fill=BKd, width=3)  # under-eye folds
    c.d.polygon(c.P([(1440, 500), (1462, 500), (1478, 610), (1450, 625), (1424, 610)]), fill=BKl, outline=INK, width=3)
    c.d.line(c.P([(1395, 650), (1425, 668), (1450, 672), (1478, 668), (1505, 650)]), fill=(30, 20, 14), width=6)
    for sx in (-1, 1): c.d.line(c.P([(1450 + sx * 60, 590), (1450 + sx * 75, 650)]), fill=BKd, width=4)
    moss = [(1390, 680), (1510, 680), (1495, 760), (1470, 800), (1450, 830), (1428, 795), (1405, 760)]
    c.d.polygon(c.P(moss), fill=(70, 120, 62), outline=INK, width=3)
    for k in range(5): c.d.line(c.P([(1405 + k * 22, 690), (1415 + k * 18, 780 - abs(k - 2) * 15)]), fill=(48, 92, 46), width=3)
