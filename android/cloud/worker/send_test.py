#!/usr/bin/env python3
"""Sends one test job exactly like the phone does (used by the 'Cloud worker test' workflow), then waits for the
finished, encrypted video and opens it, proving the whole free-cloud path end to end."""
import base64, gzip, json, os, sys, time, io, zipfile, urllib.request
sys.path.insert(0, os.path.dirname(__file__))
import worker
from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import padding

PUBLIC_KEY = "MIIBojANBgkqhkiG9w0BAQEFAAOCAY8AMIIBigKCAYEAncjGjQ6SBO22M03D2JBR6xtpIgWS4YSRsjcOFlD1nMS4U5QJBBghrDpFCgQXUiuXIfoekwbX4TEIyv4pU9OkZpDINMfvYYz5KM/paiQJ05IVv70/rk9P0nfC6luze987fgT2US+mrzXKvGijijKCz7jvCsCnvGNMrW7Q4tE974zi05urAKWLT5MH46bbO5C9hUIGijsfGemE1n6do4wccEuwrfO0kkoRro0t9HBkdUv89WKhjqotrd3+HqZlsEMLIWNynJiKmDcnoWDO+vVQ0GmqG6q035c9JtA4TuYcdLEo8Ru2E+PD94RhAiKjVpRRuU9e/rRtx8qOe7xrp9wUoLgw6FzLZlwBAvohXcB5RnlCA+wWfKM7z0aquUxgozXnQeWoabWuxcS7xYmls6QMW0Kbik3nHt4w3mieK5FKqCm7LoysloeEI1X2CrEvAeylhmW0tJDYTtEWOK8eVMcbjiDULaBqZdHjFWBQY9ceo7cvSCw2ReINIDF9Ae0TQNaJAgMBAAE="


def envelope(job_id, k, payload):
    pub = serialization.load_der_public_key(base64.b64decode(PUBLIC_KEY))
    w = pub.encrypt(k, padding.OAEP(mgf=padding.MGF1(hashes.SHA256()), algorithm=hashes.SHA256(), label=None))
    b = worker.box(k, gzip.compress(json.dumps(payload).encode()))
    return json.dumps({"v": 1, "id": job_id, "w": base64.b64encode(w).decode(), "b": base64.b64encode(b).decode()})


def main():
    job_id = "test" + os.urandom(6).hex()
    k = os.urandom(32)
    project = json.load(open("android/cloud/proof-job.json"))["project"]
    project["id"] = "cloudtest" + job_id[-6:]
    env = envelope(job_id, k, {"project": project, "settings": {}, "sent": int(time.time() * 1000)})
    worker.http(f"{worker.NTFY}/{worker.QUEUE}", env.encode(), timeout=30)
    print("test job sent:", job_id, "bytes:", len(env), flush=True)
    t0 = time.time()
    url = f"https://github.com/{worker.REPO}/releases/download/cj-{job_id}/result.bin"
    while time.time() - t0 < 50 * 60:
        time.sleep(30)
        st = worker.statuses(job_id, k)
        if st:
            print("status:", st[-1].get("state"), st[-1].get("step", "")[:100], flush=True)
        if st and st[-1].get("state") == "failed":
            sys.exit("cloud said failed: " + st[-1].get("step", ""))
        try:
            data = worker.http(url, timeout=120)
        except Exception:
            continue
        z = zipfile.ZipFile(io.BytesIO(worker.unbox(k, data)))
        names = z.namelist()
        size = len(z.read("video.mp4"))
        print("::notice title=Free cloud works::video came back and opened: %d bytes, files %s" % (size, names))
        return
    sys.exit("no result in 50 minutes")


if __name__ == "__main__":
    main()
