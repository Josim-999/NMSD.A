#!/usr/bin/env python3
"""Install what is missing, then start the agent. Usage: python start.py"""
import os
import re
import secrets
import shutil
import subprocess
import sys
import tarfile
import threading
import time
import urllib.request
import webbrowser
from pathlib import Path

ROOT = Path(__file__).resolve().parent
PORT = int(os.getenv("PORT", "8000"))
VENV = ROOT / ".venv"
PY = VENV / ("Scripts/python.exe" if os.name == "nt" else "bin/python")


def install():
    if sys.version_info < (3, 10):
        sys.exit("Python 3.10 or newer is needed: https://www.python.org/downloads/")
    req = ROOT / "requirements.txt"
    stamp = VENV / "installed.txt"
    if not stamp.exists() or stamp.read_text() != req.read_text():
        print("Installing packages (first run only)...")
        subprocess.check_call([sys.executable, "-m", "venv", str(VENV)])
        subprocess.check_call([str(PY), "-m", "pip", "install", "-q", "-r", str(req)])
        stamp.write_text(req.read_text())
    env = ROOT / ".env"
    if not env.exists():
        text = (ROOT / ".env.example").read_text()
        env.write_text(text.replace("DASHBOARD_PASSWORD=\n", f"DASHBOARD_PASSWORD={secrets.token_urlsafe(9)}\n", 1))
        if os.name != "nt":
            env.chmod(0o600)


def download_models():
    from app import config, speech
    config.MODELS_DIR.mkdir(parents=True, exist_ok=True)
    for name, url in speech.model_urls().items():
        target = config.MODELS_DIR / name
        if target.exists():
            continue
        part = config.MODELS_DIR / (url.rsplit("/", 1)[1] + ".part")

        def progress(n, size, total, name=name):
            print(f"\rDownloading {name}: {min(100, n * size * 100 // max(total, 1))}%", end="", flush=True)
        urllib.request.urlretrieve(url, part, progress)
        print()
        if url.endswith(".tar.bz2"):
            temp = config.MODELS_DIR / "unpacking"
            shutil.rmtree(temp, ignore_errors=True)
            with tarfile.open(part) as t:
                t.extractall(temp, filter="data")
            (temp / name).rename(target)
            shutil.rmtree(temp)
            part.unlink()
        else:
            part.rename(target)


def open_tunnel():
    """A free temporary https address from Cloudflare. Returns (process, url)."""
    exe = shutil.which("cloudflared")
    if not exe:
        return None, ""
    p = subprocess.Popen([exe, "tunnel", "--url", f"http://localhost:{PORT}"],
                         stdout=subprocess.DEVNULL, stderr=subprocess.PIPE, text=True, errors="replace")
    found, ready = [], threading.Event()

    def read():  # keep reading, or the full pipe would block cloudflared
        for line in p.stderr:
            m = re.search(r"https://(?!api\.)[a-z0-9-]+\.trycloudflare\.com", line)
            if m and not found:
                found.append(m.group(0))
                ready.set()
        ready.set()
    threading.Thread(target=read, daemon=True).start()
    ready.wait(30)
    return p, found[0] if found else ""


def main():
    if Path(sys.prefix).resolve() != VENV.resolve():
        install()
        try:
            sys.exit(subprocess.call([str(PY), str(Path(__file__).resolve())]))
        except KeyboardInterrupt:
            sys.exit()
    sys.path.insert(0, str(ROOT))
    from app import config
    if not config.DASHBOARD_PASSWORD:
        sys.exit("Set DASHBOARD_PASSWORD in .env")
    download_models()
    tunnel = None
    if config.TWILIO_ACCOUNT_SID and not config.PUBLIC_URL:
        tunnel, config.PUBLIC_URL = open_tunnel()
        print(f"Public address: {config.PUBLIC_URL}" if config.PUBLIC_URL else
              "No public address: install cloudflared to make phone calls (see README).")
    print(f"\nDashboard: http://localhost:{PORT}\nUsername:  admin\nPassword:  {config.DASHBOARD_PASSWORD}\n")
    import uvicorn
    if not os.getenv("NO_BROWSER"):
        threading.Thread(target=lambda: (time.sleep(8), webbrowser.open(f"http://localhost:{PORT}")), daemon=True).start()
    try:
        uvicorn.run("app.main:app", host="127.0.0.1", port=PORT, log_level="warning")
    except KeyboardInterrupt:
        pass
    finally:
        if tunnel:
            tunnel.terminate()


if __name__ == "__main__":
    main()
