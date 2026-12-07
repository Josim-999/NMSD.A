#!/usr/bin/env python3
"""Video Studio 3.35 free cloud worker (runs on a free GitHub Actions machine with a virtual Android phone).

The phone drops each new video job, encrypted, on a free relay (ntfy.sh) the moment the headline is entered.
This worker picks it up within seconds, has the job's key unwrapped by the key opener (only for this workflow,
proved with GitHub's signed OIDC token), makes the video with the same app on the virtual phone, and leaves the
encrypted result as a release asset. The phone brings it home by itself, even if it was offline the whole time.
Nothing readable ever touches the logs, the relay or the repository: everything is encrypted with the job's key.
"""
import base64, gzip, hashlib, hmac, io, json, os, subprocess, sys, time, urllib.request, urllib.error, zipfile

from cryptography.hazmat.primitives.ciphers import Cipher, algorithms, modes

QUEUE = os.environ.get("VS_QUEUE", "vs-q-65a1470dd4702b027f573309")
NTFY = "https://ntfy.sh"
KEYS = "https://videostudio-key.vercel.app/api/open"
PKG = "com.videostudio.app"
D = f"/sdcard/Android/data/{PKG}/files/cloud"
START = time.time()
STOP_NEW = START + float(os.environ.get("VS_HOURS", "5.1")) * 3600
JOB_LIMIT = 40 * 60
REPO = os.environ.get("GITHUB_REPOSITORY", "")
UA = {"User-Agent": "videostudio-cloud"}


def log(*a):
    print(time.strftime("%H:%M:%S"), *a, flush=True)


# ---- crypto: the same "VSB1" box as the app (AES-256-CTR + HMAC-SHA256, keys derived from the job key) ----
def _keys(k):
    return hmac.new(k, b"vs-enc", hashlib.sha256).digest(), hmac.new(k, b"vs-mac", hashlib.sha256).digest()


def box(k, plain):
    ek, mk = _keys(k)
    iv = os.urandom(16)
    enc = Cipher(algorithms.AES(ek), modes.CTR(iv)).encryptor()
    body = b"VSB1" + iv + enc.update(plain) + enc.finalize()
    return body + hmac.new(mk, body, hashlib.sha256).digest()


def unbox(k, data):
    ek, mk = _keys(k)
    if data[:4] != b"VSB1" or len(data) < 52:
        raise ValueError("not a box")
    body, tag = data[:-32], data[-32:]
    if not hmac.compare_digest(hmac.new(mk, body, hashlib.sha256).digest(), tag):
        raise ValueError("box was changed")
    dec = Cipher(algorithms.AES(ek), modes.CTR(body[4:20])).decryptor()
    return dec.update(body[20:]) + dec.finalize()


def status_topic(job_id, k):
    return "vs-s-" + hashlib.sha256(job_id.encode() + k).hexdigest()[:24]


# ---- http ----
def http(url, data=None, headers=None, timeout=60, method=None):
    req = urllib.request.Request(url, data=data, headers={**UA, **(headers or {})}, method=method)
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return r.read()


def post_status(job_id, k, **st):
    st["t"] = int(time.time())
    try:
        http(f"{NTFY}/{status_topic(job_id, k)}", base64.b64encode(box(k, json.dumps(st).encode())), timeout=20)
    except Exception as e:
        log("status not sent:", type(e).__name__)


def statuses(job_id, k):
    out = []
    try:
        raw = http(f"{NTFY}/{status_topic(job_id, k)}/json?poll=1&since=24h", timeout=30).decode()
        for line in raw.splitlines():
            m = json.loads(line)
            if m.get("event") == "message":
                try:
                    out.append(json.loads(unbox(k, base64.b64decode(m["message"]))))
                except Exception:
                    pass
    except Exception:
        pass
    return out


def oidc():
    url = os.environ.get("ACTIONS_ID_TOKEN_REQUEST_URL") or open(os.path.expanduser("~/.vs_oidc_url")).read().strip()
    tok = os.environ.get("ACTIONS_ID_TOKEN_REQUEST_TOKEN") or open(os.path.expanduser("~/.vs_oidc_tok")).read().strip()
    raw = http(url + "&audience=videostudio-cloud", headers={"Authorization": "bearer " + tok})
    return json.loads(raw)["value"]


def unwrap(wrapped):
    body = json.dumps({"token": oidc(), "wrapped": [wrapped]}).encode()
    r = json.loads(http(KEYS, body, {"Content-Type": "application/json"}))
    k = r.get("keys", [None])[0]
    if not k:
        raise ValueError("the key opener refused this job")
    return base64.b64decode(k)


# ---- GitHub (the runner's own token; the repository is public, so results are downloadable without login) ----
def gh(*args, check=True):
    return subprocess.run(["gh", *args], capture_output=True, text=True, check=check)


def released(job_id):
    return gh("api", f"repos/{REPO}/releases/tags/cj-{job_id}", check=False).returncode == 0


def cleanup_old():
    try:
        rels = json.loads(gh("api", f"repos/{REPO}/releases?per_page=100").stdout)
        now = time.time()
        for r in rels:
            tag = r.get("tag_name", "")
            if not tag.startswith("cj-"):
                continue
            age = now - time.mktime(time.strptime(r["created_at"], "%Y-%m-%dT%H:%M:%SZ"))
            if age > 2 * 86400:
                gh("api", "-X", "DELETE", f"repos/{REPO}/releases/{r['id']}", check=False)
                gh("api", "-X", "DELETE", f"repos/{REPO}/git/refs/tags/{tag}", check=False)
                log("cleaned", tag)
    except Exception as e:
        log("cleanup skipped:", type(e).__name__)


def next_worker():
    """Queues the next worker right away, so the cloud never stops, even if this one is cut off."""
    if os.path.exists("android/cloud/worker.off"):
        log("worker.off present: no next worker")
        return
    r = gh("api", "-X", "POST", f"repos/{REPO}/actions/workflows/cloud-worker.yml/dispatches",
           "-f", "ref=" + os.environ.get("GITHUB_REF_NAME", ""), check=False)
    log("next worker queued" if r.returncode == 0 else "could not queue next worker: " + r.stderr[:200])


# ---- the virtual phone ----
def adb(*args, timeout=120):
    return subprocess.run(["adb", *args], capture_output=True, text=True, timeout=timeout)


def run_job(job_id, k, payload):
    os.makedirs("out", exist_ok=True)
    for f in os.listdir("out"):
        os.remove(os.path.join("out", f))
    adb("uninstall", PKG)
    r = adb("install", "-r", "-g", "app.apk", timeout=300)
    if r.returncode != 0:
        return None, "Could not install the app on the virtual phone."
    adb("shell", "am", "start", "-W", "-n", f"{PKG}/.cloud.CloudRunActivity", "--ez", "prepare", "true")
    time.sleep(4)
    adb("shell", "mkdir", "-p", D)
    with open("job.json", "w") as f:
        json.dump({"project": payload["project"], "sent": payload.get("sent", 0)}, f)
    with open("settings.json", "w") as f:
        json.dump(payload.get("settings", {}), f)
    adb("push", "job.json", f"{D}/job.json")
    adb("push", "settings.json", f"{D}/settings.json")
    os.remove("settings.json"); os.remove("job.json")
    adb("shell", "am", "start", "-n", f"{PKG}/.cloud.CloudRunActivity", "--es", "job", job_id)
    t0 = time.time(); last = ""; n = 0
    while time.time() - t0 < JOB_LIMIT:
        time.sleep(10); n += 1
        end = adb("shell", f"[ -f {D}/done.txt ] || [ -f {D}/error.txt ] && echo end").stdout
        if "end" in end:
            break
        if n % 3 == 0:
            line = adb("shell", f"tail -n 1 {D}/progress.txt 2>/dev/null").stdout.strip()
            if line and line != last:
                last = line
                post_status(job_id, k, state="working", step=line[:160])
            adb("shell", "input", "keyevent", "KEYCODE_WAKEUP")
        if n % 6 == 0 and any(s.get("state") == "cancel" for s in statuses(job_id, k)):
            adb("shell", "am", "force-stop", PKG)
            return None, "cancel"
    adb("pull", f"{D}/out.mp4", "out/video.mp4")
    adb("pull", f"{D}/out.json", "out/project.json")
    adb("pull", f"{D}/out_credits.txt", "out/credits.txt")
    adb("pull", f"{D}/error.txt", "out/error.txt")
    adb("shell", "rm", "-rf", D)
    adb("uninstall", PKG)  # the job's settings leave the virtual phone with the app
    if os.path.exists("out/video.mp4") and os.path.getsize("out/video.mp4") > 10000:
        return "out", None
    err = open("out/error.txt").read()[:400] if os.path.exists("out/error.txt") else "The virtual phone did not finish the video in time."
    return None, err


def handle(env):
    job_id = "".join(c for c in str(env.get("id", "")) if c.isalnum())[:40]
    if not job_id or job_id in DONE:
        return
    DONE.add(job_id)
    if released(job_id):
        return
    try:
        k = unwrap(env["w"])
        payload = json.loads(gzip.decompress(unbox(k, base64.b64decode(env["b"]))))
    except Exception as e:
        log("job", job_id[:6], "could not be opened:", type(e).__name__, str(e)[:80])
        return
    st = statuses(job_id, k)
    if any(s.get("state") in ("done", "failed", "cancel") for s in st):
        return
    if time.time() - payload.get("sent", 0) / 1000 > 20 * 3600:
        return
    log("job", job_id[:6], "taken")
    post_status(job_id, k, state="taken", step="The free cloud phone took this video")
    try:
        out, err = run_job(job_id, k, payload)
    except Exception as e:
        out, err = None, f"Cloud error: {type(e).__name__}"
    if err == "cancel":
        log("job", job_id[:6], "cancelled by the phone")
        return
    if out:
        buf = io.BytesIO()
        with zipfile.ZipFile(buf, "w", zipfile.ZIP_STORED) as z:
            for name in ("video.mp4", "project.json", "credits.txt"):
                p = os.path.join(out, name)
                if os.path.exists(p):
                    z.write(p, name)
        with open("result.bin", "wb") as f:
            f.write(box(k, buf.getvalue()))
        r = gh("release", "create", f"cj-{job_id}", "result.bin", "--title", f"cloud job {job_id[:6]}",
               "--notes", "Encrypted Video Studio result (only the phone that sent the job can open it).",
               "--target", os.environ.get("GITHUB_SHA", ""), check=False)
        os.remove("result.bin")
        if r.returncode == 0:
            post_status(job_id, k, state="done", step="Video made in the free cloud", size=os.path.getsize("out/video.mp4"))
            log("job", job_id[:6], "done")
        else:
            post_status(job_id, k, state="failed", step="Could not send the finished video back.")
            log("release failed:", r.stderr[:200])
    else:
        post_status(job_id, k, state="failed", step=(err or "")[:300])
        log("job", job_id[:6], "failed")


DONE = set()


def main():
    next_worker()
    cleanup_old()
    since = "20h"
    beat = 0
    while time.time() < STOP_NEW:
        if time.time() - beat > 600:
            beat = time.time()
            try:
                http(f"{NTFY}/{QUEUE}-alive", str(int(beat)).encode(), timeout=20)
            except Exception:
                pass
        try:
            raw = http(f"{NTFY}/{QUEUE}/json?poll=1&since={since}", timeout=40).decode()
            msgs = [json.loads(l) for l in raw.splitlines() if l.strip()]
        except Exception as e:
            log("relay not reachable:", type(e).__name__)
            time.sleep(30)
            continue
        for m in msgs:
            if m.get("event") != "message":
                continue
            since = m.get("id", since)
            try:
                text = m.get("message", "")
                att = m.get("attachment") or {}
                if att.get("url"):
                    text = http(att["url"], timeout=60).decode()
                handle(json.loads(text))
            except Exception as e:
                log("message skipped:", type(e).__name__)
        time.sleep(15)
    log("this worker's time is up; the next one carries on")


if __name__ == "__main__":
    if len(sys.argv) > 1 and sys.argv[1] == "selftest":
        k = os.urandom(32)
        assert unbox(k, box(k, b"hello")) == b"hello"
        print("box ok")
    else:
        main()
