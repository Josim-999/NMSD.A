# Original score + sound design + mix + assembly for THE VANGUARD: LAST LIGHT
# All music is synthesized here from scratch (numpy). No samples, no external audio.
import numpy as np, soundfile as sf, subprocess, json, sys, os
sys.argv = [sys.argv[0], "plan"] + sys.argv[1:]
src = open("comic.py").read().split("if __name__")[0]
exec(src)                       # gives S, PLAN, XF, total_len
SR = 44100
D = [d for d, _ in PLAN]
starts = [0.0]
for d in D[:-1]: starts.append(starts[-1] + d - XF)
total = starts[-1] + D[-1]; n = int(total * SR) + SR
print("total", total)

# ---------------------------------------------------------------- moods per shot
MOOD = {}
def setm(rng, m):
    for i in rng: MOOD[i] = m
setm([0], "epic"); setm(range(1, 6), "mystery"); setm(range(6, 12), "action")
setm(range(12, 16), "tension"); setm([16], "wonder"); setm([17], "action"); setm(range(18, 21), "wonder")
setm([21], "tension"); setm([22, 23], "warm"); setm(range(24, 27), "tension")
setm(range(27, 30), "action"); setm([30], "grief"); setm(range(31, 34), "dread"); setm([34, 35], "grief")
setm([36, 37], "hope"); setm(range(38, 43), "rising"); setm([43, 44], "tension"); setm([45, 46], "action")
setm(range(47, 51), "rising"); setm([51, 52], "triumph"); setm([53], "warm"); setm([54], "triumph")
setm(range(55, 59), "warm"); setm([59], "epic")

m_ = lambda r: (r, (0, 3, 7)); M_ = lambda r: (r, (0, 4, 7))
P = {  # bpm, progression (root offset from D, triad), layers
 "epic":    dict(bpm=84,  prog=[M_(0), M_(7), m_(9), M_(5)], pad=1.0, ost=0, drum="epic", brass=1, choir=1, bell=0),
 "mystery": dict(bpm=56,  prog=[m_(0), M_(8), m_(5), M_(7)], pad=0.8, ost=0, drum="none", brass=0, choir=0.6, bell=0.5),
 "action":  dict(bpm=132, prog=[m_(0), M_(8), M_(3), M_(10)], pad=0.8, ost=1, drum="action", brass=0.8, choir=0, bell=0),
 "tension": dict(bpm=96,  prog=[m_(0), m_(0), M_(8), M_(7)], pad=0.8, ost=0.6, drum="pulse", brass=0, choir=0, bell=0),
 "wonder":  dict(bpm=70,  prog=[M_(0), M_(4), M_(9), M_(5)], pad=0.9, ost=0, drum="none", brass=0, choir=0.8, bell=1),
 "warm":    dict(bpm=72,  prog=[M_(0), M_(7), m_(9), M_(5)], pad=0.9, ost=0, drum="none", brass=0, choir=0, bell=0.8),
 "grief":   dict(bpm=50,  prog=[m_(0), M_(8), m_(5), m_(0)], pad=1.0, ost=0, drum="none", brass=0, choir=0.7, bell=0),
 "dread":   dict(bpm=76,  prog=[m_(0), M_(1), m_(0), M_(8)], pad=1.0, ost=0.7, drum="epic", brass=0.7, choir=1, bell=0),
 "hope":    dict(bpm=64,  prog=[m_(9), M_(5), M_(0), M_(7)], pad=0.8, ost=0, drum="none", brass=0, choir=0, bell=0.9),
 "rising":  dict(bpm=108, prog=[m_(9), M_(5), M_(0), M_(7)], pad=1.0, ost=1, drum="build", brass=0.8, choir=0.7, bell=0.4),
 "triumph": dict(bpm=96,  prog=[M_(0), M_(7), m_(9), M_(5)], pad=1.0, ost=0.8, drum="epic", brass=1.2, choir=1.2, bell=0.5),
}
MOTIF_MAJ = [[(12, 2), (14, 1), (16, 1)], [(14, 3), (11, 1)], [(9, 2), (12, 1), (16, 1)], [(14, 4)]]
MOTIF_MIN = [[(12, 2), (14, 1), (15, 1)], [(14, 3), (10, 1)], [(8, 2), (12, 1), (15, 1)], [(14, 4)]]
BASE = 50  # D3

def hz(m): return 440.0 * 2 ** ((m - 69) / 12)
rng = np.random.default_rng(7)
def add(buf_l, buf_r, s0, sig, pan=0.0, g=1.0):
    if s0 >= n: return
    e = min(n, s0 + len(sig)); sig = sig[:e - s0] * g
    buf_l[s0:e] += sig * np.sqrt((1 - pan) / 2)
    buf_r[s0:e] += sig * np.sqrt((1 + pan) / 2)

def saw(f, dur, harm=6, det=(0.0,), vib=0.0):
    t = np.arange(int(dur * SR), dtype=np.float32) / SR; out = np.zeros_like(t)
    ph_v = vib * np.sin(2 * np.pi * 5.2 * t) if vib else 0
    for d in det:
        ff = f * (1 + d)
        for k in range(1, harm + 1):
            if ff * k > 9000: break
            out += np.sin(2 * np.pi * ff * k * t + k * ph_v * 0.02 * k) / k
    return out / len(det), t

def env_adsr(t, dur, a, r):
    return np.clip(np.minimum(t / max(a, 1e-3), (dur - t) / max(r, 1e-3)), 0, 1).astype(np.float32)

def pad_note(m, dur, g):
    s, t = saw(hz(m), dur + 0.9, harm=5, det=(-0.0018, 0.0021))
    return s * env_adsr(t, dur + 0.9, 0.7, 0.9) * g

def choir_note(m, dur, g):
    f = hz(m); t = np.arange(int((dur + 1.0) * SR), dtype=np.float32) / SR; out = np.zeros_like(t)
    vib = 1 + 0.006 * np.sin(2 * np.pi * 5.0 * t)
    for k in range(1, 14):
        fk = f * k
        if fk > 5000: break
        a = np.exp(-((fk - 750) / 180) ** 2) + 0.6 * np.exp(-((fk - 1150) / 220) ** 2) + 0.25 * np.exp(-((fk - 2600) / 300) ** 2) + 0.08 / k
        out += a * np.sin(2 * np.pi * fk * np.cumsum(vib) / SR)
    return out * env_adsr(t, dur + 1.0, 0.9, 1.0) * g

def brass_note(m, dur, g):
    s, t = saw(hz(m), dur + 0.25, harm=10, det=(-0.001, 0.0012))
    bright = np.clip(t / 0.12, 0, 1)
    s2, _ = saw(hz(m), dur + 0.25, harm=3)
    return (s2 * (1 - bright) + s * bright) * env_adsr(t, dur + 0.25, 0.06, 0.25) * g

def pluck(m, dur, g, dec=9.0, harm=4):
    s, t = saw(hz(m), dur, harm=harm)
    return s * np.exp(-t * dec).astype(np.float32) * g

def bell(m, g):
    t = np.arange(int(2.5 * SR), dtype=np.float32) / SR; f = hz(m)
    s = np.sin(2 * np.pi * f * t) + 0.4 * np.sin(2 * np.pi * f * 2.76 * t) * np.exp(-t * 3) + 0.2 * np.sin(2 * np.pi * f * 5.4 * t) * np.exp(-t * 6)
    return s * np.exp(-t * 1.8) * g

def lowpass_box(x, k):
    c = np.cumsum(np.concatenate([[0], x])); return ((c[k:] - c[:-k]) / k).astype(np.float32)

def taiko(g, f0=62, dec=5.5):
    t = np.arange(int(1.2 * SR), dtype=np.float32) / SR
    f = f0 * (1 + 0.8 * np.exp(-t * 30)); ph = 2 * np.pi * np.cumsum(f) / SR
    body = np.sin(ph) * np.exp(-t * dec)
    nz = lowpass_box(rng.standard_normal(len(t) + 40).astype(np.float32), 40)[:len(t)] * np.exp(-t * 25) * 0.8
    return (body + nz) * g

def snare_hit(g):
    t = np.arange(int(0.3 * SR), dtype=np.float32) / SR
    nz = rng.standard_normal(len(t)).astype(np.float32); nz = nz - lowpass_box(np.concatenate([nz, np.zeros(9, np.float32)]), 10)[:len(t)]
    return (nz * 0.6 + np.sin(2 * np.pi * 190 * t)) * np.exp(-t * 22) * g

def boom(g, dur=2.5):
    t = np.arange(int(dur * SR), dtype=np.float32) / SR
    f = 30 + 70 * np.exp(-t * 4); ph = 2 * np.pi * np.cumsum(f) / SR
    nz = lowpass_box(rng.standard_normal(len(t) + 200).astype(np.float32), 200)[:len(t)] * 6
    return (np.sin(ph) * 1.2 + nz) * np.exp(-t * 2.2) * g

def whoosh(g, dur=1.6):
    t = np.arange(int(dur * SR), dtype=np.float32) / SR
    nz = rng.standard_normal(len(t) + 30).astype(np.float32)
    band = lowpass_box(nz, 6)[:len(t)] - lowpass_box(nz, 30)[:len(t)]
    e = np.sin(np.pi * np.clip(t / dur, 0, 1)) ** 2
    return band * e * 2.2 * g

def zap(g, dur=0.9):
    t = np.arange(int(dur * SR), dtype=np.float32) / SR
    f = 1800 * np.exp(-t * 3) + 200; ph = 2 * np.pi * np.cumsum(f) / SR
    s = np.sign(np.sin(ph)) * 0.3 + rng.standard_normal(len(t)).astype(np.float32) * 0.25 * (np.sin(2 * np.pi * 37 * t) > 0)
    return s * np.exp(-t * 3.5) * g

def mood_at(tt):
    i = max(k for k in range(len(starts)) if starts[k] <= tt)
    return i, MOOD[i]

# ---------------------------------------------------------------- score, bar by bar
mL = np.zeros(n, np.float32); mR = np.zeros(n, np.float32)   # tonal
dL = np.zeros(n, np.float32); dR = np.zeros(n, np.float32)   # drums (less reverb)
tt = 0.0; bar = 0; prev_shot = -1
while tt < total - 0.5:
    shot, mood = mood_at(tt); p = P[mood]
    beat = 60.0 / p["bpm"]; bl = 4 * beat
    root, tri = p["prog"][bar % 4]; s0 = int(tt * SR)
    fade = min(1.0, (total - tt) / 6.0)
    # strings pad: bass + triad in two octaves
    pg = 0.05 * p["pad"] * fade
    add(mL, mR, s0, pad_note(BASE + root - 12, bl, pg * 1.3), 0.0)
    for j, iv in enumerate(tri):
        add(mL, mR, s0, pad_note(BASE + 12 + root + iv, bl, pg * 0.8), [-0.5, 0.1, 0.5][j])
        add(mL, mR, s0, pad_note(BASE + root + iv, bl, pg * 0.6), [0.4, -0.3, 0.0][j])
    # choir
    if p["choir"]:
        for j, iv in enumerate(tri):
            add(mL, mR, s0, choir_note(BASE + 12 + root + iv, bl, 0.022 * p["choir"] * fade), [-0.6, 0.0, 0.6][j])
    # string ostinato (16ths for action, 8ths otherwise)
    if p["ost"]:
        sub = 4 if mood == "action" else 2; step = beat / sub
        pat = [0, 12, 7, 12] if tri[1] == 4 else [0, 12, 7, 15]
        for k in range(4 * sub):
            m = BASE + root + pat[k % 4]; acc = 1.3 if k % sub == 0 else 0.8
            add(mL, mR, s0 + int(k * step * SR), pluck(m, step * 1.6, 0.05 * p["ost"] * acc * fade, dec=10, harm=5), 0.35 if k % 2 else -0.35)
    # bells / celesta arpeggio
    if p["bell"]:
        arp = [tri[0] + 24, tri[1] + 24, tri[2] + 24, tri[1] + 36]
        for k in range(4):
            add(mL, mR, s0 + int(k * beat * SR), bell(BASE + root + arp[k], 0.035 * p["bell"] * fade), [-0.5, 0.2, 0.5, -0.2][k])
    # brass leitmotif
    if p["brass"]:
        motif = MOTIF_MAJ if tri[1] == 4 or mood in ("epic", "triumph", "rising") else MOTIF_MIN
        off = 0.0
        for (iv, nb) in motif[bar % 4]:
            m = BASE + iv + (0 if mood in ("epic", "triumph", "rising") else 0)
            add(mL, mR, s0 + int(off * beat * SR), brass_note(m, nb * beat * 0.95, 0.04 * p["brass"] * fade), -0.15)
            add(mL, mR, s0 + int(off * beat * SR), brass_note(m - 12, nb * beat * 0.95, 0.025 * p["brass"] * fade), 0.2)
            off += nb
    # percussion
    dg = fade
    if p["drum"] == "action":
        for b_ in [0, 1.5, 2, 3, 3.5]: add(dL, dR, s0 + int(b_ * beat * SR), taiko(0.22 * dg), 0.0)
        for b_ in [1, 3]: add(dL, dR, s0 + int(b_ * beat * SR), snare_hit(0.12 * dg), 0.2)
    elif p["drum"] == "epic":
        add(dL, dR, s0, taiko(0.32 * dg, f0=48, dec=3.5)); add(dL, dR, s0 + int(2 * beat * SR), taiko(0.25 * dg, f0=55))
        add(dL, dR, s0 + int(2.5 * beat * SR), taiko(0.14 * dg)); add(dL, dR, s0 + int(3.5 * beat * SR), taiko(0.14 * dg))
    elif p["drum"] == "pulse":
        for b_ in range(4): add(dL, dR, s0 + int(b_ * beat * SR), taiko(0.12 * dg, f0=45, dec=8))
    elif p["drum"] == "build":
        for b_ in range(8): add(dL, dR, s0 + int(b_ * beat / 2 * SR), taiko((0.08 + 0.02 * (bar % 4)) * dg, f0=58, dec=7))
        if bar % 4 == 3:
            for b_ in range(8): add(dL, dR, s0 + int((2 + b_ / 4) * beat * SR), snare_hit((0.05 + 0.012 * b_) * dg))
    tt += bl; bar += 1

# chapter-card impacts and SFX
for i, sh in enumerate(S):
    if sh["part"] and sh["part"] not in ("END",):
        add(dL, dR, int((starts[i] + 0.4) * SR), boom(0.35)); add(dL, dR, int((starts[i] + 0.4) * SR), taiko(0.3, f0=40, dec=2.5))
    if sh.get("sfx"):
        st = starts[i] + (0.6 if not sh["part"] else 4.4); w = sh["sfx"].upper()
        if w.startswith(("Z", "SN", "BW")): add(dL, dR, int(st * SR), zap(0.5))
        if w.startswith(("FW", "WH", "SH", "VW", "VR")): add(dL, dR, int(st * SR), whoosh(0.6))
        else: add(dL, dR, int(st * SR), boom(0.55))
    if MOOD[i] == "action" or i in (51, 52):
        add(dL, dR, int((starts[i] + 0.2) * SR), whoosh(0.25, 1.2), pan=(-0.6 if i % 2 else 0.6))

# reverb (multi-tap, decorrelated L/R)
def reverb(x, taps, mix):
    out = x.copy()
    for dl, g in taps:
        k = int(dl * SR); out[k:] += x[:-k] * g
    return out * (1 - mix) + out * mix
TL = [(0.089, .42), (0.131, .36), (0.197, .30), (0.263, .26), (0.347, .2), (0.461, .15), (0.613, .1), (0.83, .06)]
TR = [(0.097, .42), (0.143, .36), (0.211, .30), (0.281, .26), (0.367, .2), (0.487, .15), (0.641, .1), (0.87, .06)]
mL = reverb(mL, TL, 1); mR = reverb(mR, TR, 1)
dL = reverb(dL, TL[:4], 1) * 0.9; dR = reverb(dR, TR[:4], 1) * 0.9
musL = mL + dL; musR = mR + dR
gfade = np.minimum(1, np.arange(n) / (2.0 * SR)).astype(np.float32); musL *= gfade; musR *= gfade

# ---------------------------------------------------------------- dialogue + ducking
vo = np.zeros(n, np.float32); duck = np.ones(n, np.float32)
for i, (dd, items) in enumerate(PLAN):
    for (t0, d, who, txt, fn) in items:
        s, sr = sf.read(fn, dtype="float32")
        if s.ndim > 1: s = s.mean(1)
        s = np.interp(np.arange(int(len(s) * SR / sr)) * sr / SR, np.arange(len(s)), s).astype(np.float32)
        s = s / (np.sqrt(np.mean(s ** 2)) + 1e-6) * 0.085           # level-match every line
        a = int((starts[i] + t0) * SR); b = min(n, a + len(s)); vo[a:b] += s[:b - a]
        duck[max(0, a - int(0.35 * SR)):min(n, b + int(0.45 * SR))] = 0.32
k = int(0.3 * SR); duck = lowpass_box(np.concatenate([np.ones(k // 2, np.float32), duck, np.ones(k - k // 2, np.float32)]), k)[:n]
mpk = max(np.abs(musL).max(), np.abs(musR).max()); musL /= mpk; musR /= mpk
outL = musL * 0.55 * duck + vo; outR = musR * 0.55 * duck + vo
pk = max(np.abs(outL).max(), np.abs(outR).max()); outL /= pk / 0.95; outR /= pk / 0.95
N_ = int(total * SR)
sf.write("mix_epic.wav", np.stack([outL[:N_], outR[:N_]], 1), SR, subtype="PCM_16")
print("mix written", N_ / SR)
if "--mixonly" in sys.argv: sys.exit()

# ---------------------------------------------------------------- assembly (1080p master)
N = len(S); inputs = []
for i in range(N): inputs += ["-i", f"shots/shot_{i:02d}.mp4"]
fc = ""; prev = "[0:v]"; acc = D[0]
for i in range(1, N):
    off = acc - XF; fc += f"{prev}[{i}:v]xfade=transition=fade:duration={XF}:offset={off:.3f}[v{i}];"; prev = f"[v{i}]"; acc = off + D[i]
fc += f"[{N}:a]loudnorm=I=-16:TP=-1.5:LRA=11[a]"
open("fc_epic.txt", "w").write(fc)
subprocess.run(["ffmpeg", "-y", "-loglevel", "error", *inputs, "-i", "mix_epic.wav", "-filter_complex_script", "fc_epic.txt",
                "-map", prev, "-map", "[a]", "-c:v", "libx264", "-crf", "20", "-preset", "medium", "-tune", "animation", "-pix_fmt", "yuv420p",
                "-c:a", "aac", "-b:a", "192k", "-ar", "48000", "-movflags", "+faststart", "The-Vanguard-Last-Light-1080p.mp4"], check=True)
print("1080p done")
