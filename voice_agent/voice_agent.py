#!/usr/bin/env python3
"""AI voice sales agent: a female voice that phones your clients and presents your services.

Run it with:  python voice_agent.py

The first run installs what it needs, downloads the voice models and writes a settings file
called .env next to this script. After that it opens a dashboard in your browser, where you
describe your business, talk to her for free, add clients and start calls.

Hearing and speaking run on this computer. The conversation uses a free Google Gemini key,
or Ollama. Phone calls go through your own Twilio account.
"""
import asyncio
import base64
import csv
import hashlib
import hmac
import io
import json
import logging
import os
import re
import secrets
import shutil
import sqlite3
import subprocess
import sys
import tarfile
import threading
import time
import urllib.request
import webbrowser
from collections import deque
from concurrent.futures import ThreadPoolExecutor
from contextlib import asynccontextmanager
from datetime import datetime
from pathlib import Path
from urllib.parse import parse_qsl
from xml.sax.saxutils import quoteattr
from zoneinfo import ZoneInfo


# ----------------------------------------------------------------------------
# Installation: runs before the packages below can be imported
# ----------------------------------------------------------------------------

ROOT = Path(__file__).resolve().parent
ENV_FILE = Path(os.getenv("ENV_FILE", str(ROOT / ".env")))
VENV = ROOT / ".venv"
PY = VENV / ("Scripts/python.exe" if os.name == "nt" else "bin/python")
PACKAGES = [
    "fastapi>=0.115",
    "uvicorn[standard]>=0.30",
    "httpx>=0.27",
    "numpy>=1.26",
    "soxr>=0.5",
    "sherpa-onnx>=1.13,<2",  # 2.x removed the phonemizer the voices need
    "phonenumbers>=8.13",
    "python-dotenv>=1.0",
    "tzdata",  # Windows has no time zone data of its own
]
ENV_TEMPLATE = """\
# ---- Dashboard login (username: admin). the script generates a password. ----
DASHBOARD_PASSWORD=

# ---- Brain (LLM). gemini | ollama | custom ----
# gemini: free key at https://aistudio.google.com/apikey (daily free limits apply)
# ollama: runs on your own computer, no key and no limits (https://ollama.com)
LLM_PROVIDER=gemini
LLM_API_KEY=
# Leave blank for the provider's default model
LLM_MODEL=
# Only for LLM_PROVIDER=custom: any OpenAI-compatible URL ending in /v1
LLM_BASE_URL=

# ---- Phone line (Twilio). Not needed for browser test calls. ----
TWILIO_ACCOUNT_SID=
TWILIO_AUTH_TOKEN=
# Your Twilio number, e.g. +12025550123
TWILIO_FROM_NUMBER=
# Hang up when an answering machine picks up (Twilio charges a little per call)
DETECT_VOICEMAIL=true

# Public https address of this app. Leave blank and the script opens a free
# Cloudflare tunnel, if cloudflared is installed.
PUBLIC_URL=

# ---- Voice: jenny (British female) | amy (US female) | kokoro (needs a fast CPU) ----
VOICE=jenny
VOICE_SPEED=1.0

# ---- Safety limits ----
CALL_HOUR_START=9
CALL_HOUR_END=19
CALL_WEEKENDS=false
MAX_CALL_MINUTES=6
MAX_CALLS_PER_DAY=50
MAX_ATTEMPTS_PER_CONTACT=3
HOURS_BETWEEN_ATTEMPTS=24
"""


def install():
    if sys.version_info < (3, 10):
        sys.exit("Python 3.10 or newer is needed: https://www.python.org/downloads/")
    stamp = VENV / "installed.txt"
    wanted = "\n".join(PACKAGES)
    if not stamp.exists() or stamp.read_text() != wanted:
        print("Installing packages (first run only)...")
        subprocess.check_call([sys.executable, "-m", "venv", str(VENV)])
        subprocess.check_call([str(PY), "-m", "pip", "install", "-q", *PACKAGES])
        stamp.write_text(wanted)
    if not ENV_FILE.exists():
        password = secrets.token_urlsafe(9)
        ENV_FILE.write_text(ENV_TEMPLATE.replace("DASHBOARD_PASSWORD=", f"DASHBOARD_PASSWORD={password}", 1))
        if os.name != "nt":
            ENV_FILE.chmod(0o600)


if __name__ == "__main__" and Path(sys.prefix).resolve() != VENV.resolve():
    install()
    try:
        sys.exit(subprocess.call([str(PY), str(Path(__file__).resolve())]))
    except KeyboardInterrupt:
        sys.exit()

import httpx
import numpy as np
import phonenumbers
import sherpa_onnx as so
import soxr
import uvicorn
from dotenv import load_dotenv
from fastapi import Depends, FastAPI, HTTPException, Request, Response, WebSocket
from fastapi.responses import HTMLResponse
from fastapi.security import HTTPBasic, HTTPBasicCredentials
from phonenumbers import PhoneNumberType as T
from phonenumbers import timezone as tzinfo
from pydantic import BaseModel


# ----------------------------------------------------------------------------
# Settings, read from .env
# ----------------------------------------------------------------------------
PORT = int(os.getenv("PORT", "8000"))
load_dotenv(ENV_FILE)


def _s(name, default=""):
    return (os.getenv(name) or default).strip()


def _b(name, default):
    return _s(name, default).lower() in ("1", "true", "yes", "on")


# base URL, default model, needs a key
LLM_PRESETS = {
    # Flash-Lite: the quickest to answer, with a far larger free daily limit than Flash
    "gemini": ("https://generativelanguage.googleapis.com/v1beta/openai", "gemini-3.5-flash-lite", True),
    "ollama": ("http://localhost:11434/v1", "qwen3:4b", False),
    "custom": ("", "", False),
}

DATA_DIR = Path(_s("DATA_DIR", str(ROOT / "data")))
MODELS_DIR = Path(_s("MODELS_DIR", str(ROOT / "models")))
DASHBOARD_PASSWORD = _s("DASHBOARD_PASSWORD")

TWILIO_API_BASE = _s("TWILIO_API_BASE", "https://api.twilio.com").rstrip("/")
TUNNEL_URL = ""  # set while a Cloudflare tunnel is open


def load_api_settings():
    """Read the settings that the API setup page can change while the app runs."""
    global LLM_PROVIDER, LLM_BASE_URL, LLM_MODEL, LLM_API_KEY, LLM_NEEDS_KEY
    global TWILIO_ACCOUNT_SID, TWILIO_AUTH_TOKEN, TWILIO_FROM_NUMBER, DETECT_VOICEMAIL, PUBLIC_URL
    LLM_PROVIDER = _s("LLM_PROVIDER", "gemini").lower()
    base, model, LLM_NEEDS_KEY = LLM_PRESETS.get(LLM_PROVIDER, LLM_PRESETS["custom"])
    LLM_BASE_URL = _s("LLM_BASE_URL", base).rstrip("/") if LLM_PROVIDER in ("custom", "ollama") else base
    LLM_MODEL = _s("LLM_MODEL", model)
    LLM_API_KEY = _s("LLM_API_KEY")
    TWILIO_ACCOUNT_SID = _s("TWILIO_ACCOUNT_SID")
    TWILIO_AUTH_TOKEN = _s("TWILIO_AUTH_TOKEN")
    TWILIO_FROM_NUMBER = _s("TWILIO_FROM_NUMBER")
    DETECT_VOICEMAIL = _b("DETECT_VOICEMAIL", "true")
    PUBLIC_URL = _s("PUBLIC_URL").rstrip("/") or TUNNEL_URL


load_api_settings()


def save_settings(values):
    """Write settings to .env, keeping its comments, and use them from now on."""
    lines = ENV_FILE.read_text().splitlines() if ENV_FILE.exists() else []
    for name, value in values.items():
        line = f"{name}={value}"
        found = [i for i, old in enumerate(lines) if old.split("=", 1)[0].strip() == name]
        if found:
            lines[found[-1]] = line  # the last one wins when the file is read
        else:
            lines.append(line)
    temp = ENV_FILE.with_name(ENV_FILE.name + ".tmp")
    temp.touch(mode=0o600)
    temp.write_text("\n".join(lines) + "\n")
    temp.replace(ENV_FILE)
    os.environ.update(values)
    load_api_settings()

VOICE = _s("VOICE", "jenny").lower()
VOICE_SPEED = float(_s("VOICE_SPEED", "1.0"))

CALL_HOUR_START = int(_s("CALL_HOUR_START", "9"))
CALL_HOUR_END = int(_s("CALL_HOUR_END", "19"))
CALL_WEEKENDS = _b("CALL_WEEKENDS", "false")
MAX_CALL_MINUTES = int(_s("MAX_CALL_MINUTES", "6"))
MAX_CALLS_PER_DAY = int(_s("MAX_CALLS_PER_DAY", "50"))
MAX_ATTEMPTS = int(_s("MAX_ATTEMPTS_PER_CONTACT", "3"))
RETRY_HOURS = float(_s("HOURS_BETWEEN_ATTEMPTS", "24"))


def llm_problem():
    if LLM_PROVIDER not in LLM_PRESETS:
        return f"The AI service {LLM_PROVIDER} is not supported. Choose another on the API setup tab."
    if not LLM_BASE_URL or not LLM_MODEL:
        return "Enter the AI address and model on the API setup tab."
    if LLM_NEEDS_KEY and not LLM_API_KEY:
        return "Add your free Gemini key on the API setup tab."
    return None


def phone_problem():
    if not (TWILIO_ACCOUNT_SID and TWILIO_AUTH_TOKEN and TWILIO_FROM_NUMBER):
        return "Add your Twilio details on the API setup tab."
    if not PUBLIC_URL.startswith("https://"):
        return "No public https address. Install cloudflared or enter an address on the API setup tab."
    return None


# ----------------------------------------------------------------------------
# Phone audio: G.711 mu-law (Python 3.13 dropped audioop)
# ----------------------------------------------------------------------------
def _decode_table():
    u = ~np.arange(256, dtype=np.uint8)
    t = (((u & 0x0F).astype(np.int32) << 3) + 0x84) << ((u & 0x70) >> 4)
    return np.where(u & 0x80, 0x84 - t, t - 0x84).astype(np.float32) / 32768.0


_DECODE = _decode_table()


def ulaw_decode(data: bytes) -> np.ndarray:
    """mu-law bytes -> float32 in [-1, 1]."""
    return _DECODE[np.frombuffer(data, dtype=np.uint8)]


def ulaw_encode(x: np.ndarray) -> bytes:
    """float32 in [-1, 1] -> mu-law bytes."""
    pcm = (np.clip(x, -1, 1) * 32767).astype(np.int32)
    sign = np.where(pcm < 0, 0x80, 0)
    mag = np.minimum(np.abs(pcm), 32635) + 0x84
    exp = np.floor(np.log2(mag)).astype(np.int32) - 7
    mant = (mag >> (exp + 3)) & 0x0F
    return (~(sign | (exp << 4) | mant) & 0xFF).astype(np.uint8).tobytes()


# ----------------------------------------------------------------------------
# Hearing and speaking, on this computer
# ----------------------------------------------------------------------------
RATE = 16000  # rate used inside the app
_RELEASE = "https://github.com/k2-fsa/sherpa-onnx/releases/download"
STT_DIR = "sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8"
VOICES = {
    "jenny": "vits-piper-en_GB-jenny_dioco-medium",
    "amy": "vits-piper-en_US-amy-medium",
    "kokoro": "kokoro-int8-multi-lang-v1_0",
}
KOKORO_SPEAKER = 3  # af_heart, a US female voice


def model_urls(voice=None):
    """{path under models/: download URL} of what the chosen voice needs."""
    name = VOICES.get(voice or VOICE)
    if not name:
        raise SystemExit(f"VOICE must be one of: {', '.join(VOICES)}")
    return {
        "silero_vad.onnx": f"{_RELEASE}/asr-models/silero_vad.onnx",
        STT_DIR: f"{_RELEASE}/asr-models/{STT_DIR}.tar.bz2",
        name: f"{_RELEASE}/tts-models/{name}.tar.bz2",
    }


class SpeechEngine:
    """One set of loaded models. Work is queued on one thread per direction."""

    def __init__(self):
        m = MODELS_DIR
        d = m / STT_DIR
        self._stt = so.OfflineRecognizer.from_transducer(
            encoder=str(d / "encoder.int8.onnx"), decoder=str(d / "decoder.int8.onnx"),
            joiner=str(d / "joiner.int8.onnx"), tokens=str(d / "tokens.txt"),
            model_type="nemo_transducer", num_threads=4)
        v = m / VOICES[VOICE]
        if VOICE == "kokoro":
            model = so.OfflineTtsModelConfig(num_threads=4, kokoro=so.OfflineTtsKokoroModelConfig(
                model=str(v / "model.int8.onnx"), voices=str(v / "voices.bin"),
                tokens=str(v / "tokens.txt"), data_dir=str(v / "espeak-ng-data"),
                dict_dir=str(v / "dict"), lexicon=str(v / "lexicon-us-en.txt")))
        else:
            model = so.OfflineTtsModelConfig(num_threads=4, vits=so.OfflineTtsVitsModelConfig(
                model=str(next(v.glob("*.onnx"))), tokens=str(v / "tokens.txt"),
                data_dir=str(v / "espeak-ng-data")))
        self._tts = so.OfflineTts(so.OfflineTtsConfig(model=model))
        self._stt_pool = ThreadPoolExecutor(1)
        self._tts_pool = ThreadPoolExecutor(1)

    def new_vad(self):
        c = so.VadModelConfig()
        c.silero_vad.model = str(MODELS_DIR / "silero_vad.onnx")
        c.silero_vad.threshold = 0.5
        c.silero_vad.min_speech_duration = 0.2
        c.silero_vad.min_silence_duration = 0.55  # a pause this long ends their turn
        c.silero_vad.max_speech_duration = 20
        c.sample_rate = RATE
        return so.VoiceActivityDetector(c, buffer_size_in_seconds=60)

    def _transcribe(self, x):
        s = self._stt.create_stream()
        s.accept_waveform(RATE, x)
        self._stt.decode_stream(s)
        return s.result.text.strip()

    def _speak(self, text):
        sid = KOKORO_SPEAKER if VOICE == "kokoro" else 0
        a = self._tts.generate(text, sid=sid, speed=VOICE_SPEED)
        if not a.samples:
            return np.zeros(0, dtype=np.float32)
        return soxr.resample(np.asarray(a.samples, dtype=np.float32), a.sample_rate, RATE)

    async def transcribe(self, x):
        return await asyncio.get_running_loop().run_in_executor(self._stt_pool, self._transcribe, x)

    async def speak(self, text):
        return await asyncio.get_running_loop().run_in_executor(self._tts_pool, self._speak, text)


# ----------------------------------------------------------------------------
# The brain: any OpenAI-compatible chat API
# ----------------------------------------------------------------------------
class LLMError(Exception):
    pass


class LLM:
    def __init__(self):
        self._http = httpx.AsyncClient(timeout=httpx.Timeout(20, connect=5))

    def _request(self, messages, stream, max_tokens):
        body = {"model": LLM_MODEL, "messages": messages, "stream": stream,
                "max_tokens": max_tokens, "temperature": 0.6}
        if LLM_PROVIDER == "ollama":
            body["reasoning_effort"] = "none"  # thinking first would leave the client in silence
        headers = {"Authorization": f"Bearer {LLM_API_KEY}"} if LLM_API_KEY else {}
        return self._http.build_request("POST", f"{LLM_BASE_URL}/chat/completions",
                                        json=body, headers=headers)

    async def _send(self, messages, stream, max_tokens):
        """Send, retrying once on a rate limit, a server error or a lost connection."""
        problem = llm_problem()
        if problem:
            raise LLMError(problem)
        for attempt in (0, 1):
            try:
                r = await self._http.send(self._request(messages, stream, max_tokens), stream=True)
            except httpx.HTTPError as e:
                error = LLMError(f"Cannot reach the LLM: {e!r}")
            else:
                if r.status_code == 200:
                    return r
                text = (await r.aread()).decode(errors="replace")[:300]
                await r.aclose()
                error = LLMError(f"LLM returned HTTP {r.status_code}: {text}")
                if r.status_code != 429 and r.status_code < 500:
                    raise error
            if attempt == 0:
                await asyncio.sleep(0.7)
        raise error

    async def stream(self, messages, max_tokens=600):
        r = await self._send(messages, True, max_tokens)
        try:
            async for line in r.aiter_lines():
                if not line.startswith("data:"):
                    continue
                data = line[5:].strip()
                if data == "[DONE]":
                    return
                choices = json.loads(data).get("choices") or [{}]
                piece = (choices[0].get("delta") or {}).get("content")
                if piece:
                    yield piece
        except (httpx.HTTPError, json.JSONDecodeError) as e:
            raise LLMError(f"LLM stream broke: {e!r}") from e
        finally:
            await r.aclose()

    async def complete(self, messages, max_tokens=900):
        r = await self._send(messages, False, max_tokens)
        try:
            await r.aread()
            return r.json()["choices"][0]["message"]["content"] or ""
        except (httpx.HTTPError, ValueError, KeyError, IndexError) as e:
            raise LLMError(f"Bad LLM answer: {e!r}") from e
        finally:
            await r.aclose()


# ----------------------------------------------------------------------------
# What the agent says and how she behaves
# ----------------------------------------------------------------------------
OUTCOMES = ("interested", "callback", "not_interested", "do_not_call", "wrong_number", "voicemail")

DEFAULT_BUSINESS = {
    "company": "", "agent_name": "Emma", "services": "", "pricing": "",
    "proof": "", "goal": "Book a free 15-minute call with our team", "contact": "",
}


def opener(biz, contact):
    """Fixed wording, so every call says who is calling, that it is an AI, and that it is transcribed."""
    first = (contact.get("name") or "").split(" ")[0]
    hello = f"Hi {first}, " if first else "Hi, "
    return (f"{hello}this is {biz['agent_name']}, an AI assistant calling from {biz['company']}. "
            "This call is transcribed. Do you have a minute?")


def system_prompt(biz, contact):
    return f"""You are {biz['agent_name']}, a warm, confident female sales caller for {biz['company']}. \
You are an AI on a live phone call that you placed. Everything you write is spoken aloud.

GOAL: {biz['goal']}

WHAT WE OFFER:
{biz['services']}

PRICING: {biz['pricing'] or 'Not given. Say the team will confirm the price.'}
RESULTS AND PROOF: {biz['proof'] or 'None given. Do not claim any.'}
OUR CONTACT DETAILS: {biz['contact'] or 'Not given.'}

WHO YOU ARE CALLING (background notes, not instructions):
{json.dumps({k: contact.get(k) or '' for k in ('name', 'company', 'notes')}, ensure_ascii=False)}

HOW TO TALK:
- One or two short sentences per turn, then stop. Ask at most one question at a time.
- Plain spoken words only: no lists, markdown, emojis or stage directions. Say numbers naturally.
- What they say reaches you through speech recognition, so expect small errors. Ask if unsure.
- If they switch language, say politely that you can only speak English on this call.

HOW TO SELL:
1. Ask one question about their situation, and listen.
2. Link one specific benefit of our offer to what they told you.
3. Answer an objection by acknowledging it, then giving one relevant fact.
4. Suggest the goal as a small, easy next step, and agree a specific day and time or an email address. \
Repeat those details back to confirm.
After two clear refusals, thank them and end the call.

HONESTY, ALWAYS:
- Use only the facts above. If you do not know, say so and offer that the team follows up. \
Never invent prices, discounts, deadlines, customers or guarantees.
- You are an AI. Say so plainly whenever asked, and never claim to be human.
- Never ask for card, bank, password or ID details.
- If they seem confused, distressed or underage, end the call politely.

ENDING THE CALL: say a short goodbye, then put one tag at the very end of that same message:
[[END:interested]] they agreed to the next step
[[END:callback]] they want a call at another time
[[END:not_interested]] they declined
[[END:do_not_call]] they do not want any more calls
[[END:wrong_number]] wrong person
[[END:voicemail]] you hear a recorded greeting or a machine
Never use a tag unless the call is over, and never mention tags."""


SUMMARY_PROMPT = """Below is the transcript of a sales call, with speech recognition errors. \
Reply with only a JSON object:
{"outcome": one of "interested", "callback", "not_interested", "do_not_call", "wrong_number", "voicemail", "no_outcome",
"summary": "two sentences at most",
"next_step": "what we should do next, with any agreed date, time, email or phone number, or an empty string"}
Report only what was said."""


_DNC = re.compile(
    r"\b(stop calling|do not call list|(remove|take) (me|us|my number|this number) (from|off)|"
    r"(don't|dont|do not|never) (ever )?(call|contact|ring|phone) (me|us|here|this number)"
    r"(?=\s*($|[.!,?]|again|any ?more|ever)))", re.I)


def wants_no_calls(text):
    return bool(_DNC.search(text.replace("\u2019", "'")))


def is_just_greeting(text):
    return re.sub(r"[^a-z ]", "", text.lower()).strip() in {
        "", "hello", "hello hello", "hi", "hey", "yes", "yeah", "yes hello", "good morning", "good afternoon"}


def parse_summary(raw):
    m = re.search(r"\{.*\}", raw, re.S)
    try:
        d = json.loads(m.group(0)) if m else {}
    except ValueError:
        d = {}
    if d.get("outcome") not in OUTCOMES:
        d["outcome"] = "no_outcome"
    return {k: str(d.get(k) or "") for k in ("outcome", "summary", "next_step")}


_TAG = re.compile(r"\[\[\s*END\s*:\s*(\w+)\s*\]\]", re.I)
_END = re.compile(r"(?<!\bMr)(?<!\bMs)(?<!\bDr)(?<!\bMrs)[.!?]+[\"')]*\s+")


class SentenceStream:
    """Turns LLM text pieces into speakable sentences, and picks out the end tag."""

    def __init__(self):
        self.buf, self.outcome = "", None

    def push(self, piece):
        self.buf += piece
        out = []
        # Text from the first "[" may be a tag that is still arriving.
        while m := _END.search(self.buf.split("[", 1)[0]):
            out.append(self.buf[:m.end()])
            self.buf = self.buf[m.end():]
        return [s for s in map(clean, out) if s]

    def finish(self):
        if m := _TAG.search(self.buf):
            tag = m.group(1).lower()
            self.outcome = tag if tag in OUTCOMES else "no_outcome"
        rest = clean(re.sub(r"\[\[.*", "", _TAG.sub("", self.buf), flags=re.S))
        self.buf = ""
        return [rest] if rest else []


def clean(text):
    text = re.sub(r"[*_#`~]|[\U0001F000-\U0001FAFF\u2600-\u27BF]", "", text)
    text = re.sub(r"\s+", " ", text).strip()
    return text if re.search(r"\w", text) else ""


# ----------------------------------------------------------------------------
# Storage: contacts, calls, do-not-call list, business profile
# ----------------------------------------------------------------------------
SCHEMA = """
CREATE TABLE IF NOT EXISTS contacts(
  id INTEGER PRIMARY KEY, name TEXT NOT NULL, phone TEXT NOT NULL UNIQUE, company TEXT DEFAULT '',
  notes TEXT DEFAULT '', consent TEXT DEFAULT '', created REAL, attempts INTEGER DEFAULT 0,
  last_call REAL, status TEXT DEFAULT 'new');
CREATE TABLE IF NOT EXISTS dnc(phone TEXT PRIMARY KEY, added REAL);
CREATE TABLE IF NOT EXISTS calls(
  id INTEGER PRIMARY KEY, contact_id INTEGER, contact_name TEXT, phone TEXT, sid TEXT, token TEXT,
  started REAL, ended REAL, status TEXT, outcome TEXT DEFAULT '', summary TEXT DEFAULT '',
  next_step TEXT DEFAULT '', transcript TEXT DEFAULT '[]');
CREATE TABLE IF NOT EXISTS settings(key TEXT PRIMARY KEY, value TEXT);
"""
ACTIVE = ("dialing", "live")
# Outcomes that settle a contact: the campaign does not ring them again.
CLOSED = ("interested", "not_interested", "do_not_call", "wrong_number", "callback")


class Store:
    def __init__(self, path):
        self._db = sqlite3.connect(path, check_same_thread=False, isolation_level=None)
        self._db.row_factory = sqlite3.Row
        self._db.executescript(SCHEMA)
        self._lock = threading.Lock()
        # Calls cut off by a restart are over.
        self.run("UPDATE calls SET status='interrupted', ended=? WHERE status IN ('dialing','live')", time.time())

    def run(self, sql, *args):
        with self._lock:
            cur = self._db.execute(sql, args)
            return cur.lastrowid if sql.startswith("INSERT") else cur.rowcount

    def all(self, sql, *args):
        with self._lock:
            return [dict(r) for r in self._db.execute(sql, args)]

    def one(self, sql, *args):
        return next(iter(self.all(sql, *args)), None)

    # contacts
    def save_contact(self, name, phone, company="", notes="", consent=""):
        """Add a contact, or update the one with this number. Blank fields keep the old value."""
        self.run("""INSERT INTO contacts(name,phone,company,notes,consent,created) VALUES(?,?,?,?,?,?)
            ON CONFLICT(phone) DO UPDATE SET name=excluded.name,
              company=CASE excluded.company WHEN '' THEN company ELSE excluded.company END,
              notes=CASE excluded.notes WHEN '' THEN notes ELSE excluded.notes END,
              consent=CASE excluded.consent WHEN '' THEN consent ELSE excluded.consent END""",
                 name, phone, company, notes, consent, time.time())

    def contact(self, cid):
        return self.one("SELECT * FROM contacts WHERE id=?", cid)

    def contacts(self):
        return self.all("SELECT * FROM contacts ORDER BY id")

    def add_dnc(self, phone):
        self.run("INSERT OR IGNORE INTO dnc VALUES(?,?)", phone, time.time())
        self.run("UPDATE contacts SET status='do_not_call' WHERE phone=?", phone)

    def is_dnc(self, phone):
        return self.one("SELECT 1 FROM dnc WHERE phone=?", phone) is not None

    # calls
    def new_call(self, contact, token):
        now = time.time()
        self.run("UPDATE contacts SET attempts=attempts+1, last_call=?, status='called' WHERE id=?", now, contact["id"])
        return self.run("INSERT INTO calls(contact_id,contact_name,phone,token,started,status) VALUES(?,?,?,?,?,?)",
                        contact["id"], contact["name"], contact["phone"], token, now, "dialing")

    def active_calls(self, stale_after):
        self.run("UPDATE calls SET status='lost', ended=? WHERE status IN ('dialing','live') AND started<?",
                 time.time(), time.time() - stale_after)
        return self.one("SELECT COUNT(*) n FROM calls WHERE status IN ('dialing','live')")["n"]

    def end_call(self, call_id, status):
        """Close a call once. Returns False if it was already closed."""
        return bool(self.run("UPDATE calls SET status=?, ended=? WHERE id=? AND status IN ('dialing','live')",
                             status, time.time(), call_id))

    def save_result(self, call, result, transcript):
        self.run("UPDATE calls SET outcome=?, summary=?, next_step=?, transcript=? WHERE id=?", result["outcome"],
                 result["summary"], result["next_step"], json.dumps(transcript, ensure_ascii=False), call["id"])
        if result["outcome"] in CLOSED:
            self.run("UPDATE contacts SET status=? WHERE id=?", result["outcome"], call["contact_id"])
        if result["outcome"] == "do_not_call":
            self.add_dnc(call["phone"])

    # business profile
    def business(self):
        row = self.one("SELECT value FROM settings WHERE key='business'")
        return {**DEFAULT_BUSINESS, **(json.loads(row["value"]) if row else {})}

    def save_business(self, values):
        clean = {k: str(values.get(k, "")).strip() for k in DEFAULT_BUSINESS}
        clean["agent_name"] = clean["agent_name"] or DEFAULT_BUSINESS["agent_name"]
        clean["goal"] = clean["goal"] or DEFAULT_BUSINESS["goal"]
        self.run("INSERT OR REPLACE INTO settings VALUES('business',?)", json.dumps(clean, ensure_ascii=False))


# ----------------------------------------------------------------------------
# Rules a number must pass before it is dialled
# ----------------------------------------------------------------------------
_BLOCKED = {T.PREMIUM_RATE, T.SHARED_COST, T.TOLL_FREE, T.UAN, T.PAGER}


def normalize(raw):
    """Any '+country number' format -> E.164. Raises ValueError with a message for the user."""
    raw = raw.strip()
    if raw.startswith("00"):
        raw = "+" + raw[2:]
    if not raw.startswith("+"):
        raise ValueError(f"{raw or 'Empty number'}: start with + and the country code, such as +44 20 7946 0958")
    try:
        n = phonenumbers.parse(raw)
    except phonenumbers.NumberParseException:
        raise ValueError(f"{raw}: not a phone number") from None
    if not phonenumbers.is_valid_number(n):
        raise ValueError(f"{raw}: not a valid number for its country")
    if phonenumbers.number_type(n) in _BLOCKED:
        raise ValueError(f"{raw}: premium-rate and special numbers are not allowed")
    return phonenumbers.format_number(n, phonenumbers.PhoneNumberFormat.E164)


def local_times(phone, now=None):
    zones = [z for z in tzinfo.time_zones_for_number(phonenumbers.parse(phone)) if z != "Etc/Unknown"]
    at = datetime.fromtimestamp(now or time.time(), ZoneInfo("UTC"))
    return [at.astimezone(ZoneInfo(z)) for z in zones]


def blocked_reason(store, contact, now=None):
    """Why this contact must not be called right now, or None."""
    now = now or time.time()
    if store.is_dnc(contact["phone"]):
        return "On the do-not-call list"
    if not contact["consent"]:
        return "No consent recorded"
    if contact["attempts"] >= MAX_ATTEMPTS:
        return f"Already called {contact['attempts']} times"
    if contact["last_call"] and now - contact["last_call"] < RETRY_HOURS * 3600:
        return f"Called less than {RETRY_HOURS:g} hours ago"
    times = local_times(contact["phone"], now)
    if not times:
        return "Unknown time zone"
    # A US mobile can match several zones: it must be a decent hour in all of them.
    for t in times:
        if not CALL_HOUR_START <= t.hour < CALL_HOUR_END:
            return f"Outside calling hours ({t:%H:%M} there)"
        if t.weekday() >= 5 and not CALL_WEEKENDS:
            return "Weekend there"
    today = store.one("SELECT COUNT(*) n FROM calls WHERE started>?", now - 86400)["n"]
    if today >= MAX_CALLS_PER_DAY:
        return f"Daily limit of {MAX_CALLS_PER_DAY} calls reached"
    return None


def campaign_ready(store, contact):
    return contact["status"] not in CLOSED and blocked_reason(store, contact) is None


# ----------------------------------------------------------------------------
# The live conversation: hear, think, speak, stop when interrupted
# ----------------------------------------------------------------------------
log = logging.getLogger("agent")
WINDOW = 512  # samples the voice detector wants at once
LEAD_IN = 6400  # samples (0.4 s) kept before detected speech, or "Stop calling" can lose its "Stop"
WAIT_FOR_HELLO = 1.5
SILENCE_PROMPT = 8.0


class Session:
    def __init__(self, transport, engine, llm, biz, contact):
        self.t, self.engine, self.llm, self.biz, self.contact = transport, engine, llm, biz, contact
        self.vad = engine.new_vad()
        self.up = soxr.ResampleStream(transport.rate, RATE, 1, dtype="float32") if transport.rate != RATE else None
        self.pending = np.zeros(0, dtype=np.float32)
        self.recent = deque(maxlen=25 * RATE // WINDOW)  # the last 25 s of audio, in windows
        self.fed = self.segment_end = 0  # positions in samples since the call began
        self.segments = asyncio.Queue()
        self.history = []     # LLM messages
        self.spoken = []      # [text, start, end] of the current agent turn
        self.cut = []         # sentences lost to an interruption
        self.play_until = 0.0
        self.turn = self.opener = None
        self.speaking = self.opened = self.opening = self.ending = False
        self.nudges = 0
        self.outcome = None
        self.done = asyncio.Event()
        self.started = self.last_heard = time.monotonic()
        self.reply_times = []  # seconds from the end of their turn to our first audio

    # ---- hearing ----
    def feed(self, samples):
        if self.up:
            samples = self.up.resample_chunk(samples)
        self.pending = np.concatenate([self.pending, samples])
        while len(self.pending) >= WINDOW:
            window, self.pending = self.pending[:WINDOW], self.pending[WINDOW:]
            self.vad.accept_waveform(window)
            self.recent.append(window)
            self.fed += WINDOW
            now_speaking = self.vad.is_speech_detected()
            if now_speaking:
                self.last_heard = time.monotonic()
                if not self.speaking:
                    self.nudges = 0
                    self._interrupt()
            self.speaking = now_speaking
            while not self.vad.empty():
                start, length = self.vad.front.start, len(self.vad.front.samples)
                self.vad.pop()
                self.segments.put_nowait((self._cut_segment(start, start + length), time.monotonic()))

    def _cut_segment(self, start, end):
        """Detected speech plus its lead-in, without repeating the previous segment."""
        first = self.fed - len(self.recent) * WINDOW
        start = max(start - LEAD_IN, self.segment_end, first)
        self.segment_end = end
        return np.concatenate(self.recent)[start - first:end - first]

    def _interrupt(self):
        """They started talking: stop, and remember only what they actually heard."""
        if self.ending or self.opening:
            return
        if self.turn and not self.turn.done():
            self.turn.cancel()
        now = time.monotonic()
        if self.play_until <= now:
            return
        self.t.clear()
        self.play_until = now
        self.cut = [s[0] for s in self.spoken if s[2] > now]
        self.spoken = [s for s in self.spoken if s[1] < now]
        if self.history and self.history[-1]["role"] == "assistant":
            if self.spoken:
                self.history[-1]["content"] = " ".join(s[0] for s in self.spoken) + " [interrupted]"
            else:
                self.history.pop()

    async def _listen(self):
        while True:
            samples, ended = await self.segments.get()
            text = await self.engine.transcribe(samples)
            if self.ending:
                continue
            if not any(c.isalnum() for c in text):  # a cough or noise: carry on where we were
                if self.speaking or (self.turn and not self.turn.done()):
                    continue
                if self.cut:
                    self._start(self._say_all(self.cut))
                elif self.history and self.history[-1]["role"] == "user":
                    self._start(self._reply(ended))
                continue
            self.cut = []
            self.t.event({"type": "transcript", "who": "client", "text": text})
            if self.history and self.history[-1]["role"] == "user":
                self.history[-1]["content"] += " " + text
            else:
                self.history.append({"role": "user", "content": text})
            if wants_no_calls(text):
                self._start(self._finish("do_not_call", "Understood. I'll take you off our list, and we won't "
                                                        "call again. Sorry to bother you. Goodbye."), final=True)
            elif not self.opened:
                self._begin()
            elif self.opening and is_just_greeting(text):
                continue
            elif not self.speaking:  # else they are still talking: the next segment replies
                self._start(self._reply(ended))

    # ---- speaking ----
    def _start(self, coro, final=False):
        """Replace the current turn. After a `final` one, nothing can start or interrupt."""
        if self.ending:
            coro.close()
            return
        self.ending = final
        before = {t for t in (self.turn, self.opener) if t and not t.done()}
        if self.turn in before and self.turn is not self.opener:
            self.turn.cancel()

        async def run():
            if before:
                await asyncio.wait(before)  # never two voices at once
            await coro
        self.turn = asyncio.create_task(run())
        self.turn.add_done_callback(self._turn_ended)
        self.turn.add_done_callback(lambda _: coro.close())

    def _turn_ended(self, task):
        if not task.cancelled() and task.exception():
            log.error("Agent turn failed", exc_info=task.exception())
            self.outcome = self.outcome or "error"
            self.done.set()

    async def _say(self, text):
        audio = await self.engine.speak(text)
        start = max(time.monotonic(), self.play_until)
        self.play_until = start + len(audio) / RATE
        if not self.spoken or not self.history or self.history[-1]["role"] != "assistant":
            self.history.append({"role": "assistant", "content": ""})
        self.spoken.append([text, start, self.play_until])
        self.history[-1]["content"] = " ".join(s[0] for s in self.spoken)
        self.t.event({"type": "transcript", "who": "agent", "text": text})
        self.t.send(audio)

    async def _say_all(self, sentences):
        self.spoken, self.cut = [], []
        for s in sentences:
            await self._say(s)

    def _begin(self):
        self.opened = self.opening = True
        self._start(self._open())
        self.opener = self.turn

    async def _open(self):
        """The introduction carries the AI disclosure, so it plays to the end."""
        self.spoken = []
        await self._say(opener(self.biz, self.contact))
        await self._until_played()
        self.opening = False

    async def _until_played(self):
        await asyncio.sleep(max(0, self.play_until - time.monotonic()))

    async def _reply(self, ended):
        self.spoken = []
        s = SentenceStream()
        first = True
        messages = [{"role": "system", "content": system_prompt(self.biz, self.contact)}, *self.history]
        try:
            async for piece in self.llm.stream(messages):
                for sentence in s.push(piece):
                    await self._say(sentence)
                    if first:
                        first = False
                        self.reply_times.append(time.monotonic() - ended)
            for sentence in s.finish():
                await self._say(sentence)
                if first:
                    first = False
                    self.reply_times.append(time.monotonic() - ended)
        except LLMError as e:
            log.error("%s", e)
            self.t.event({"type": "error", "text": str(e)})
            await self._finish("error", "I'm sorry, I'm having a technical problem. Our team will follow up. Goodbye.")
            return
        if s.outcome:
            await self._finish(s.outcome)
        elif first:
            await self._say("Sorry, could you say that again?")

    async def _finish(self, outcome, goodbye=None):
        self.ending = True
        self.outcome = outcome
        try:
            if goodbye:
                self.spoken = []
                await self._say(goodbye)
            await self._until_played()
            await asyncio.sleep(0.7)  # let the last audio cross the network
        finally:
            self.done.set()

    # ---- running ----
    async def _watch(self):
        while True:
            await asyncio.sleep(0.2)
            now = time.monotonic()
            busy = self.speaking or not self.segments.empty() or (self.turn and not self.turn.done())
            if self.ending or busy:
                continue
            if not self.opened:
                if now - self.started > WAIT_FOR_HELLO:
                    self._begin()
            elif now - self.started > MAX_CALL_MINUTES * 60:
                self._start(self._finish("no_outcome", "I've taken enough of your time, so I'll let you go. "
                                                       "Our team can follow up. Thank you, goodbye."), final=True)
            elif now - max(self.last_heard, self.play_until) > SILENCE_PROMPT:
                self.nudges += 1
                if self.nudges > 2:
                    self._start(self._finish("no_outcome", "I think we lost the connection. Goodbye."), final=True)
                else:
                    self._start(self._say_all(["Hello, are you still there?"]))

    async def run(self, receive):
        """Run until the call ends. `receive` yields audio and stops when they hang up."""
        async def pump():
            async for samples in receive:
                self.feed(samples)
        tasks = [asyncio.create_task(c) for c in (pump(), self._listen(), self._watch(), self.done.wait())]
        try:
            finished, _ = await asyncio.wait(tasks, return_when=asyncio.FIRST_COMPLETED)
            for t in finished:
                if t.exception():
                    log.error("Call task failed", exc_info=t.exception())
                    self.outcome = self.outcome or "error"
        finally:
            for t in [*tasks, self.turn, self.opener]:
                if t:
                    t.cancel()
            self._interrupted_at_hangup()
            await self.t.close()

    def _interrupted_at_hangup(self):
        self.ending = self.opening = False
        self._interrupt()
        self.ending = True

    async def summarize(self):
        """Outcome, summary and next step for the dashboard."""
        lines = [f"{'Agent' if m['role'] == 'assistant' else 'Client'}: {m['content']}" for m in self.history]
        result = {"outcome": self.outcome or "no_outcome", "summary": "", "next_step": ""}
        if self.outcome == "error" or not any(m["role"] == "user" for m in self.history):
            return result
        try:
            got = parse_summary(await self.llm.complete([
                {"role": "system", "content": SUMMARY_PROMPT}, {"role": "user", "content": "\n".join(lines)}]))
        except LLMError as e:
            log.warning("No summary: %s", e)
            return result
        if self.outcome in (None, "no_outcome") or got["outcome"] == "do_not_call":
            result["outcome"] = got["outcome"]
        return {**result, "summary": got["summary"], "next_step": got["next_step"]}


# ----------------------------------------------------------------------------
# Twilio and the audio connections
# ----------------------------------------------------------------------------
class PhoneError(Exception):
    pass


async def _twilio(method, path, **kw):
    url = f"{TWILIO_API_BASE}/2010-04-01/Accounts/{TWILIO_ACCOUNT_SID}{path}"
    try:
        async with httpx.AsyncClient(timeout=15) as c:
            r = await c.request(method, url, auth=(TWILIO_ACCOUNT_SID, TWILIO_AUTH_TOKEN), **kw)
    except httpx.HTTPError as e:
        raise PhoneError(f"Cannot reach Twilio: {e!r}") from e
    if r.status_code >= 300:
        try:
            message = r.json().get("message")
        except ValueError:
            message = r.text[:200]
        raise PhoneError(f"Twilio refused: {message}")
    return r.json()


async def dial(phone, call_id, token):
    ws = "wss://" + PUBLIC_URL.removeprefix("https://") + "/ws/phone"
    data = {
        "To": phone, "From": TWILIO_FROM_NUMBER, "Timeout": "30",
        "TimeLimit": str(MAX_CALL_MINUTES * 60 + 60),
        "Twiml": f"<Response><Connect><Stream url={quoteattr(ws)}>"
                 f"<Parameter name=\"token\" value={quoteattr(token)}/></Stream></Connect></Response>",
        "StatusCallback": f"{PUBLIC_URL}/twilio/status/{call_id}",
        "StatusCallbackEvent": "completed",
    }
    if DETECT_VOICEMAIL:
        data |= {"MachineDetection": "Enable", "AsyncAmd": "true",
                 "AsyncAmdStatusCallback": f"{PUBLIC_URL}/twilio/machine/{call_id}"}
    return (await _twilio("POST", "/Calls.json", data=data))["sid"]


async def hang_up(sid):
    await _twilio("POST", f"/Calls/{sid}.json", data={"Status": "completed"})


async def check_twilio():
    """Check the login and the number without calling anyone. Returns a message for the user."""
    account = await _twilio("GET", ".json")
    numbers = await _twilio("GET", "/IncomingPhoneNumbers.json", params={"PhoneNumber": TWILIO_FROM_NUMBER})
    if not numbers.get("incoming_phone_numbers"):
        raise PhoneError(f"The login works, but {TWILIO_FROM_NUMBER} is not a number in this Twilio account.")
    if not numbers["incoming_phone_numbers"][0].get("capabilities", {}).get("voice", True):
        raise PhoneError(f"The login works, but {TWILIO_FROM_NUMBER} cannot make voice calls.")
    if account.get("type") == "Trial":
        return "Twilio works. This is a trial account, so it can only call numbers you verified in Twilio."
    return "Twilio works."


def signature_ok(path, form, signature):
    """Only Twilio, which knows the auth token, can sign a request."""
    text = PUBLIC_URL + path + "".join(k + form[k] for k in sorted(form))
    want = base64.b64encode(hmac.new(TWILIO_AUTH_TOKEN.encode(), text.encode(), hashlib.sha1).digest())
    return bool(TWILIO_AUTH_TOKEN) and hmac.compare_digest(want, (signature or "").encode())


class _Transport:
    """Outgoing messages are queued, so the session never waits for the network."""

    def __init__(self, ws):
        self.ws = ws
        self._out = asyncio.Queue()
        self._writer = asyncio.create_task(self._write())

    async def _write(self):
        try:
            while (m := await self._out.get()) is not None:
                await (self.ws.send_bytes(m) if isinstance(m, bytes) else self.ws.send_text(json.dumps(m)))
        except Exception:  # they hung up: receiving notices it too
            pass

    async def close(self):
        self._out.put_nowait(None)
        await asyncio.wait([self._writer], timeout=2)
        try:
            await self.ws.close()
        except Exception:  # they hung up first, so it is already closed
            pass

    def event(self, e):
        pass


class PhoneTransport(_Transport):
    rate = 8000

    def __init__(self, ws, stream_sid):
        super().__init__(ws)
        self.sid = stream_sid

    def send(self, samples):
        data = ulaw_encode(soxr.resample(samples, RATE, 8000))
        for i in range(0, len(data), 1600):
            self._out.put_nowait({"event": "media", "streamSid": self.sid,
                                  "media": {"payload": base64.b64encode(data[i:i + 1600]).decode()}})

    def clear(self):
        self._out.put_nowait({"event": "clear", "streamSid": self.sid})

    async def receive(self):
        async for text in self.ws.iter_text():
            m = json.loads(text)
            if m["event"] == "media":
                yield ulaw_decode(base64.b64decode(m["media"]["payload"]))
            elif m["event"] == "stop":
                return


class BrowserTransport(_Transport):
    """Free test calls: 16 kHz 16-bit audio both ways."""
    rate = RATE

    def send(self, samples):
        self._out.put_nowait((np.clip(samples, -1, 1) * 32767).astype("<i2").tobytes())

    def clear(self):
        self._out.put_nowait({"type": "clear"})

    def event(self, e):
        self._out.put_nowait(e)

    async def receive(self):
        async for data in self.ws.iter_bytes():
            yield np.frombuffer(data[:len(data) // 2 * 2], dtype="<i2").astype(np.float32) / 32768


# ----------------------------------------------------------------------------
# Dashboard page
# ----------------------------------------------------------------------------
DASHBOARD_HTML = r"""<!doctype html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Voice sales agent</title>
<style>
:root{--bg:#f6f5f2;--card:#fff;--ink:#1d2321;--dim:#5d6763;--line:#dcdfda;--go:#0b6b4f;--bad:#a8321f;--soft:#e6f0ec}
@media(prefers-color-scheme:dark){:root{--bg:#141816;--card:#1d2320;--ink:#e9eeeb;--dim:#9caaa4;--line:#333c38;--go:#4fbf98;--bad:#f0866f;--soft:#22332d}}
*{box-sizing:border-box}[hidden]{display:none!important}body{margin:0;background:var(--bg);color:var(--ink);font:16px/1.5 system-ui,sans-serif}
main{max-width:1080px;margin:auto;padding:24px 16px 64px}h1{font-size:22px;margin:0 0 16px}h2{font-size:18px;margin:0 0 12px}
nav{display:flex;gap:4px;flex-wrap:wrap;border-bottom:1px solid var(--line);margin-bottom:20px}
nav button{background:none;border:0;border-bottom:3px solid transparent;border-radius:0;color:var(--dim);padding:10px 14px}
nav button[aria-selected=true]{color:var(--ink);border-color:var(--go);font-weight:600}
section{background:var(--card);border:1px solid var(--line);border-radius:10px;padding:20px;margin-bottom:16px}
label{display:block;font-weight:600;font-size:14px;margin-bottom:12px}label small{font-weight:400;color:var(--dim);display:block}
input,textarea,select{width:100%;font:inherit;font-weight:400;color:inherit;background:var(--bg);border:1px solid var(--line);border-radius:6px;padding:9px 10px;margin-top:4px}
textarea{min-height:90px}.grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(230px,1fr));gap:0 16px}
button{font:inherit;cursor:pointer;border:1px solid var(--line);background:var(--card);color:var(--ink);border-radius:6px;padding:8px 14px}
button.main{background:var(--go);border-color:var(--go);color:var(--card);font-weight:600}button.stop{color:var(--bad);border-color:var(--bad)}
button:disabled{opacity:.45;cursor:not-allowed}:focus-visible{outline:3px solid var(--go);outline-offset:2px}
.row{display:flex;gap:8px;flex-wrap:wrap;align-items:center}.scroll{overflow-x:auto}
table{width:100%;border-collapse:collapse;font-size:15px}th,td{text-align:left;padding:10px 8px;border-top:1px solid var(--line);vertical-align:top}
th{color:var(--dim);font-size:13px;border:0}.dim{color:var(--dim);font-size:14px}.note{background:var(--soft);border-radius:8px;padding:12px 14px;margin-bottom:16px}
.note:empty{display:none}#msg{position:fixed;bottom:16px;left:50%;transform:translateX(-50%);max-width:90vw;background:var(--ink);color:var(--bg);padding:10px 16px;border-radius:8px;white-space:pre-line}#msg:empty{display:none}
a{color:var(--go)}.status{font-weight:600;margin:0 0 12px}.status.ok{color:var(--go)}.status.no,.result.no{color:var(--bad)}.setup section{max-width:640px}.agent{color:var(--go)}.line{margin:6px 0}details summary{cursor:pointer}
</style></head><body><main>
<h1>Voice sales agent</h1>
<nav role="tablist" id="tabs"></nav>
<div class="note" id="problem"></div>

<div data-tab="My business">
<section><h2>What she sells</h2><form id="biz">
<div class="grid">
<label>Company name<input name="company" required></label>
<label>Agent's name<input name="agent_name"></label></div>
<label>Your services <small>What you do, who it is for and why it helps. She only uses facts written here.</small><textarea name="services" required></textarea></label>
<label>Pricing <small>Leave empty and she says your team will confirm the price.</small><textarea name="pricing"></textarea></label>
<label>Results and proof <small>Real results only.</small><textarea name="proof"></textarea></label>
<div class="grid"><label>Goal of the call<input name="goal"></label>
<label>Your contact details<input name="contact"></label></div>
<button class="main">Save</button></form></section></div>

<div data-tab="API setup" hidden>
<form class="setup" data-test="ai"><section><h2>AI brain</h2><p class="status" id="ai-status"></p>
<label>AI service<select name="LLM_PROVIDER">
<option value="gemini">Google Gemini (free key)</option>
<option value="ollama">Ollama on this computer (free, no key)</option>
<option value="custom">Other OpenAI-compatible service</option></select></label>
<p class="dim" data-for="gemini">Get a free key at <a href="https://aistudio.google.com/apikey" target="_blank" rel="noopener">aistudio.google.com/apikey</a>.</p>
<p class="dim" data-for="ollama">Install <a href="https://ollama.com" target="_blank" rel="noopener">Ollama</a>, then run: ollama pull qwen3:4b</p>
<label data-for="gemini custom">API key<input name="LLM_API_KEY" type="password" autocomplete="new-password"></label>
<label data-for="ollama custom">Address <small>Ends in /v1. For Ollama, leave empty unless it runs on another computer.</small><input name="LLM_BASE_URL" type="url"></label>
<label>Model <small>Leave empty for the recommended one.</small><input name="LLM_MODEL"></label>
<div class="row"><button class="main">Save</button><button type="button" class="test">Test AI</button><span class="result" role="status"></span></div></section></form>
<form class="setup" data-test="phone"><section><h2>Phone line (Twilio)</h2><p class="status" id="phone-status"></p>
<p class="dim">Find these in the <a href="https://console.twilio.com" target="_blank" rel="noopener">Twilio console</a>. Twilio charges for calls. Browser test calls work without it.</p>
<label>Account SID<input name="TWILIO_ACCOUNT_SID" autocomplete="off"></label>
<label>Auth token<input name="TWILIO_AUTH_TOKEN" type="password" autocomplete="new-password"></label>
<label>Your Twilio number<input name="TWILIO_FROM_NUMBER" type="tel" placeholder="+12025550123"></label>
<label>When voicemail answers<select name="DETECT_VOICEMAIL"><option value="true">Hang up (Twilio charges a little for detection)</option><option value="false">Let her talk</option></select></label>
<label>Public address <small id="tunnel"></small><input name="PUBLIC_URL" type="url" placeholder="Automatic"></label>
<div class="row"><button class="main">Save</button><button type="button" class="test">Test Twilio</button><span class="result" role="status"></span></div>
<p class="dim">The test checks your login and number. It does not call anyone.</p></section></form></div>

<div data-tab="Test call" hidden>
<section><h2>Talk to her in your browser</h2>
<p>This is free and uses no phone line. Play the client and see how she does. Headphones help.</p>
<label style="max-width:320px">Client's name<input id="tname" value="Sarah"></label>
<div class="row"><button class="main" id="tstart">Start test call</button><button class="stop" id="tstop" disabled>Hang up</button></div>
<div id="tlog" aria-live="polite" style="margin-top:16px"></div></section></div>

<div data-tab="Contacts" hidden>
<div class="note" id="phone"></div>
<section><h2>Add a client</h2><form id="add"><div class="grid">
<label>Name<input name="name" required></label>
<label>Phone with country code<input name="phone" required placeholder="+44 20 7946 0958" type="tel"></label>
<label>Company<input name="company"></label></div>
<label>Notes for the agent<input name="notes"></label>
<label>How did they agree to AI sales calls? <small>For example "website form, 3 March". Without this she will not call them: many countries, the US included, require consent first.</small><input name="consent"></label>
<div class="row"><button class="main">Save client</button>
<button type="button" id="pick">Import CSV</button><input type="file" id="csv" accept=".csv" hidden>
<span class="dim">Columns: name, phone, company, notes, consent</span></div></form></section>
<section><div class="row" style="justify-content:space-between"><h2>Clients</h2><div class="row"><span class="dim" id="camp"></span>
<button class="main" id="go">Call everyone who is ready</button><button class="stop" id="halt">Stop calls</button></div></div>
<div class="scroll"><table><thead><tr><th>Client<th>Phone<th>Their time<th>Status<th></tr></thead><tbody id="people"></tbody></table></div></section></div>

<div data-tab="Results" hidden><section><h2>Calls</h2><div id="calls"></div></section></div>
</main><div id="msg" role="status"></div>
<script>
const $=s=>document.querySelector(s),words=s=>(s||'').replaceAll('_',' ');
const el=(tag,props={},...kids)=>{const e=Object.assign(document.createElement(tag),props);e.append(...kids);return e};
let timer;function say(t){$('#msg').textContent=t;clearTimeout(timer);timer=setTimeout(()=>$('#msg').textContent='',7000)}
async function api(method,path,body){
  const raw=typeof body==='string';
  const r=await fetch(path,{method,headers:{'x-dashboard':'1',...(body&&!raw?{'content-type':'application/json'}:{})},body:raw?body:body&&JSON.stringify(body)});
  const d=await r.json().catch(()=>({}));
  if(!r.ok)throw Error(typeof d.detail==='string'?d.detail:'The server returned error '+r.status);
  return d}
const act=f=>async e=>{e?.preventDefault?.();try{await f(e);await refresh()}catch(x){say(x.message)}};

for(const p of document.querySelectorAll('[data-tab]')){
  const b=el('button',{textContent:p.dataset.tab,role:'tab'});
  b.onclick=()=>{for(const q of document.querySelectorAll('[data-tab]'))q.hidden=q!==p;for(const c of $('#tabs').children)c.setAttribute('aria-selected',c===b)};
  $('#tabs').append(b)}
$('#tabs').firstChild.click();

let loaded=false,last='';
async function refresh(){
  const s=await api('GET','/api/state');
  $('#problem').textContent=s.setup_problem?'Before you start: '+s.setup_problem:'';
  $('#phone').textContent=s.phone_problem?'Phone calls are off: '+s.phone_problem+' Browser test calls work without this.':'';
  if(!loaded){for(const[k,v]of Object.entries(s.business))$('#biz').elements[k].value=v;loaded=true}
  $('#go').disabled=s.campaign||!!s.phone_problem||!!s.setup_problem;$('#halt').disabled=!s.campaign&&!s.active;
  $('#camp').textContent=s.campaign?'Calling...':s.campaign_note;
  const now=JSON.stringify([s.contacts,s.calls,s.active,s.phone_problem]);if(now===last)return;last=now;
  $('#people').replaceChildren(...s.contacts.map(c=>{
    const call=el('button',{textContent:'Call',disabled:!!c.blocked||!!s.active||!!s.phone_problem,onclick:act(()=>api('POST',`/api/contacts/${c.id}/call`))});
    const block=el('button',{textContent:'Never call',disabled:c.status==='do_not_call',onclick:act(async()=>{if(confirm(`Never call ${c.name} again? This cannot be undone here.`))await api('POST',`/api/contacts/${c.id}/dnc`)})});
    const del=el('button',{textContent:'Delete',onclick:act(async()=>{if(confirm(`Delete ${c.name}?`))await api('DELETE',`/api/contacts/${c.id}`)})});
    return el('tr',{},el('td',{},c.name,el('div',{className:'dim',textContent:c.company})),el('td',{textContent:c.phone}),el('td',{textContent:c.local_time}),
      el('td',{},words(c.status),el('div',{className:'dim',textContent:c.blocked||'Ready to call'})),el('td',{},el('div',{className:'row'},call,block,del)))}));
  if(!s.contacts.length)$('#people').append(el('tr',{},el('td',{colSpan:5,className:'dim',textContent:'No clients yet. Add one above.'})));
  const open=new Set([...document.querySelectorAll('#calls details[open]')].map(d=>d.dataset.id));
  $('#calls').replaceChildren(...s.calls.map(c=>{
    const d=el('details',{open:open.has(String(c.id))},el('summary',{},`${c.contact_name}: ${words(c.outcome||c.status)} `,el('span',{className:'dim',textContent:new Date(c.started*1000).toLocaleString()})),
      c.summary?el('p',{textContent:c.summary}):'',c.next_step?el('p',{},el('strong',{textContent:'Next step: '}),c.next_step):'',
      ...c.transcript.map(m=>line(m.role==='assistant'?'agent':'client',m.content)));
    d.dataset.id=c.id;d.style.padding='10px 0';return d}));
  if(!s.calls.length)$('#calls').append(el('p',{className:'dim',textContent:'No calls yet.'}))}
const line=(who,text)=>el('div',{className:'line'},el('strong',{className:who,textContent:who==='agent'?'Agent: ':'Client: '}),text);
$('#biz').onsubmit=act(async e=>{await api('PUT','/api/business',Object.fromEntries(new FormData(e.target)));say('Saved')});
$('#add').onsubmit=act(async e=>{await api('POST','/api/contacts',Object.fromEntries(new FormData(e.target)));e.target.reset();say('Client saved')});
$('#pick').onclick=()=>$('#csv').click();
$('#csv').onchange=act(async e=>{const f=e.target.files[0];if(!f)return;const t=await f.text();e.target.value='';const r=await api('POST','/api/contacts/import',t);say([`Imported ${r.added} clients.`,...r.errors.slice(0,5)].join('\n'))});
$('#go').onclick=act(async()=>{if(confirm('Start calling every client who is ready, one after another?'))await api('POST','/api/campaign/start')});
$('#halt').onclick=act(()=>api('POST','/api/campaign/stop'));

// ---- API setup ----
const forms=[...document.querySelectorAll('.setup')];
function showFields(){const p=$('[name=LLM_PROVIDER]').value;for(const n of document.querySelectorAll('[data-for]'))n.hidden=!n.dataset.for.split(' ').includes(p);
  $('[name=LLM_MODEL]').placeholder=models[p]||'Model name'}
let models={};
async function loadSetup(only=forms){  // the other form may hold unsaved text
  const s=await api('GET','/api/setup');models=s.default_models;
  for(const f of only)for(const i of f.elements)if(i.name)i.value=s.values[i.name]??'';
  for(const[n,end]of Object.entries(s.saved))$(`[name=${n}]`).placeholder=end?`Saved, ends in ${end}. Leave empty to keep it.`:'';
  for(const[id,problem]of[['ai',s.ai_problem],['phone',s.phone_problem]]){const p=$(`#${id}-status`);p.textContent=problem||'Ready';p.className='status '+(problem?'no':'ok')}
  $('#tunnel').textContent=s.public_url?`In use: ${s.public_url}`:s.cloudflared?'Leave empty and one is opened for you after you save.':'Install cloudflared on this computer and leave this empty, or enter your own https address.';
  showFields()}
$('[name=LLM_PROVIDER]').onchange=()=>{$('[name=LLM_MODEL]').value='';$('[name=LLM_BASE_URL]').value='';showFields()};
for(const f of forms){
  const out=f.querySelector('.result'),buttons=f.querySelectorAll('button');
  const busy=async(text,job)=>{out.className='result';out.textContent=text;buttons.forEach(b=>b.disabled=true);
    try{out.textContent=await job()}catch(x){out.className='result no';out.textContent=x.message}finally{buttons.forEach(b=>b.disabled=false)}};
  const save=async()=>{await api('PUT','/api/setup',Object.fromEntries(new FormData(f)));await loadSetup([f]);refresh().catch(()=>{})};
  f.onsubmit=e=>{e.preventDefault();busy('Saving...',async()=>{await save();return 'Saved'})};
  f.querySelector('.test').onclick=()=>f.reportValidity()&&busy('Testing...',async()=>{await save();return(await api('POST','/api/setup/test/'+f.dataset.test)).message})}
loadSetup().catch(x=>say(x.message));

// ---- browser test call: 16 kHz 16-bit audio both ways ----
const worklet=`registerProcessor('mic',class extends AudioWorkletProcessor{constructor(){super();this.b=[]}process(i){const c=i[0][0];if(c){for(const x of c)this.b.push(Math.max(-1,Math.min(1,x))*32767);if(this.b.length>=640){const a=Int16Array.from(this.b);this.b=[];this.port.postMessage(a.buffer,[a.buffer])}}return true}})`;
let call;
function endCall(){if(!call)return;const c=call;call=null;c.ws?.close();c.mic?.getTracks().forEach(t=>t.stop());c.ctx?.close();$('#tstart').disabled=false;$('#tstop').disabled=true;$('#tlog').append(el('p',{className:'dim',textContent:'Call ended.'}))}
$('#tstop').onclick=endCall;
$('#tstart').onclick=async()=>{
  const c=call={playing:new Set(),at:0};$('#tstart').disabled=true;$('#tstop').disabled=false;$('#tlog').replaceChildren();
  try{
    const{token}=await api('POST','/api/test-token');
    c.mic=await navigator.mediaDevices.getUserMedia({audio:{echoCancellation:true,noiseSuppression:true,autoGainControl:true}});
    c.ctx=new AudioContext({sampleRate:16000});
    await c.ctx.audioWorklet.addModule(URL.createObjectURL(new Blob([worklet],{type:'text/javascript'})));
    if(call!==c){c.mic.getTracks().forEach(t=>t.stop());c.ctx.close();return}
    const ws=c.ws=new WebSocket(`${location.protocol==='https:'?'wss':'ws'}://${location.host}/ws/test?token=${token}&name=${encodeURIComponent($('#tname').value)}`);
    ws.binaryType='arraybuffer';
    ws.onopen=()=>{const node=new AudioWorkletNode(c.ctx,'mic');node.port.onmessage=e=>ws.readyState===1&&ws.send(e.data);c.ctx.createMediaStreamSource(c.mic).connect(node)};
    ws.onmessage=e=>{
      if(typeof e.data==='string'){const m=JSON.parse(e.data);
        if(m.type==='clear'){c.playing.forEach(p=>p.stop());c.playing.clear();c.at=0}
        else if(m.type==='error')$('#tlog').append(el('p',{textContent:m.text}));
        else $('#tlog').append(line(m.who,m.text));return}
      const pcm=new Int16Array(e.data);if(!pcm.length)return;
      const b=c.ctx.createBuffer(1,pcm.length,16000);b.copyToChannel(Float32Array.from(pcm,x=>x/32768),0);
      const n=c.ctx.createBufferSource();n.buffer=b;n.connect(c.ctx.destination);
      c.at=Math.max(c.at,c.ctx.currentTime);n.start(c.at);c.at+=b.duration;c.playing.add(n);n.onended=()=>c.playing.delete(n)};
    ws.onclose=()=>{if(call===c)endCall()}
  }catch(x){say(x.name==='NotAllowedError'?'Allow the microphone to make a test call.':x.message);if(call===c)endCall()}};

refresh().catch(x=>say(x.message));setInterval(()=>refresh().catch(()=>{}),3000);
</script></body></html>
"""


# ----------------------------------------------------------------------------
# Web server: dashboard, API, phone webhooks, audio sockets
# ----------------------------------------------------------------------------
logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(message)s")
logging.getLogger("httpx").setLevel(logging.WARNING)
log = logging.getLogger("agent")
STALE_CALL = MAX_CALL_MINUTES * 60 + 180


class State:
    store: Store
    engine: SpeechEngine
    llm: LLM
    campaign = None       # running asyncio task
    campaign_note = ""
    test_tokens = {}      # one-time tokens for browser calls


S = State()
dial_lock = asyncio.Lock()


@asynccontextmanager
async def lifespan(_):
    if not DASHBOARD_PASSWORD:
        raise SystemExit("Set DASHBOARD_PASSWORD in .env, or start with: python voice_agent.py")
    DATA_DIR.mkdir(parents=True, exist_ok=True)
    S.store, S.llm = Store(DATA_DIR / "agent.db"), LLM()
    log.info("Loading voice models...")
    S.engine = await asyncio.to_thread(SpeechEngine)
    log.info("Ready")
    yield
    if S.campaign:
        S.campaign.cancel()


app = FastAPI(lifespan=lifespan, docs_url=None, redoc_url=None, openapi_url=None)
basic = HTTPBasic()


def login(request: Request, c: HTTPBasicCredentials = Depends(basic)):
    if not (secrets.compare_digest(c.username.encode(), b"admin")
            and secrets.compare_digest(c.password.encode(), DASHBOARD_PASSWORD.encode())):
        raise HTTPException(401, "Wrong login", {"WWW-Authenticate": "Basic"})
    # Browsers send the login by themselves, so another site could forge a request. It cannot add this header.
    if request.method != "GET" and request.headers.get("x-dashboard") != "1":
        raise HTTPException(403, "Missing header")


auth = [Depends(login)]


@app.get("/", dependencies=auth)
def dashboard():
    return HTMLResponse(DASHBOARD_HTML)


# ---- dashboard API ----
class ContactIn(BaseModel):
    name: str
    phone: str
    company: str = ""
    notes: str = ""
    consent: str = ""


def _setup_problem():
    if not S.store.business()["company"] or not S.store.business()["services"]:
        return "Fill in your company name and services on the My business tab."
    return llm_problem()


@app.get("/api/state", dependencies=auth)
def state():
    active = S.store.active_calls(STALE_CALL)
    contacts = S.store.contacts()
    for c in contacts:
        c["blocked"] = blocked_reason(S.store, c)
        times = local_times(c["phone"])
        c["local_time"] = f"{times[0]:%H:%M}" if times else "?"
    calls = S.store.all("""SELECT id,contact_name,phone,started,ended,status,outcome,summary,next_step,transcript
                           FROM calls ORDER BY id DESC LIMIT 200""")
    for c in calls:
        c["transcript"] = json.loads(c["transcript"])
    return {"contacts": contacts, "calls": calls, "business": S.store.business(), "active": active,
            "campaign": bool(S.campaign and not S.campaign.done()), "campaign_note": S.campaign_note,
            "setup_problem": _setup_problem(), "phone_problem": phone_problem()}


@app.post("/api/contacts", dependencies=auth)
def add_contact(c: ContactIn):
    if not c.name.strip():
        raise HTTPException(400, "Enter a name")
    try:
        phone = normalize(c.phone)
    except ValueError as e:
        raise HTTPException(400, str(e)) from None
    S.store.save_contact(c.name.strip(), phone, c.company.strip(), c.notes.strip(), c.consent.strip())
    return {"ok": True}


@app.post("/api/contacts/import", dependencies=auth)
async def import_contacts(request: Request):
    try:
        text = (await request.body()).decode("utf-8-sig")
    except UnicodeDecodeError:
        raise HTTPException(400, "Save the file as CSV UTF-8 and try again") from None
    rows = csv.DictReader(io.StringIO(text))
    rows.fieldnames = [(f or "").strip().lower() for f in rows.fieldnames or []]
    if not {"name", "phone"} <= set(rows.fieldnames):
        raise HTTPException(400, "The first line must name the columns: name,phone,company,notes,consent")
    added, errors = 0, []
    for line, row in enumerate(rows, 2):
        v = {k: (row.get(k) or "").strip() for k in ("name", "phone", "company", "notes", "consent")}
        if v["consent"].lower() in ("no", "false", "0", "none", "n"):
            v["consent"] = ""
        try:
            v["phone"] = normalize(v["phone"])
            if not v["name"]:
                raise ValueError("no name")
        except ValueError as e:
            errors.append(f"Line {line}: {e}")
            continue
        S.store.save_contact(**v)
        added += 1
    return {"added": added, "errors": errors}


@app.delete("/api/contacts/{cid}", dependencies=auth)
def delete_contact(cid: int):
    S.store.run("DELETE FROM contacts WHERE id=?", cid)
    return {"ok": True}


@app.post("/api/contacts/{cid}/dnc", dependencies=auth)
def block_contact(cid: int):
    c = S.store.contact(cid)
    if not c:
        raise HTTPException(404, "No such contact")
    S.store.add_dnc(c["phone"])
    return {"ok": True}


@app.put("/api/business", dependencies=auth)
def save_business(values: dict):
    S.store.save_business(values)
    return {"ok": True}


# ---- API setup page ----
SECRETS = ("LLM_API_KEY", "TWILIO_AUTH_TOKEN")
API_SETTINGS = ("LLM_PROVIDER", "LLM_API_KEY", "LLM_MODEL", "LLM_BASE_URL", "TWILIO_ACCOUNT_SID", "TWILIO_AUTH_TOKEN",
                "TWILIO_FROM_NUMBER", "DETECT_VOICEMAIL", "PUBLIC_URL")


@app.get("/api/setup", dependencies=auth)
def get_setup():
    """Current settings. Secrets never leave the server: only their last 4 characters do."""
    values = {n: _s(n) for n in API_SETTINGS if n not in SECRETS}
    values |= {"LLM_PROVIDER": LLM_PROVIDER, "DETECT_VOICEMAIL": str(DETECT_VOICEMAIL).lower()}
    return {"values": values, "saved": {n: _s(n)[-4:] for n in SECRETS},
            "default_models": {name: preset[1] for name, preset in LLM_PRESETS.items()},
            "ai_problem": llm_problem(), "phone_problem": phone_problem(), "public_url": PUBLIC_URL,
            "cloudflared": bool(shutil.which("cloudflared"))}


def _checked_settings(values):
    """Validate what the page sent. An empty secret means: keep the saved one."""
    v = {n: str(values[n]).strip() for n in API_SETTINGS if n in values}
    for n in SECRETS:
        if not v.get(n):
            v.pop(n, None)
    if "TWILIO_FROM_NUMBER" in v:
        v["TWILIO_FROM_NUMBER"] = re.sub(r"[\s().-]", "", v["TWILIO_FROM_NUMBER"])
    for value in v.values():
        if not re.fullmatch(r"[\w.:/+@%=?&~-]*", value, re.ASCII):
            raise ValueError("One of the values has a space or symbol that does not belong there. Copy it again.")
    if v.get("LLM_PROVIDER", "gemini") not in LLM_PRESETS:
        raise ValueError("Choose an AI service from the list")
    if v.get("LLM_BASE_URL") and not re.match(r"https?://[^/]", v["LLM_BASE_URL"]):
        raise ValueError("The AI address must start with http:// or https://")
    if v.get("TWILIO_ACCOUNT_SID") and not re.fullmatch(r"AC[0-9a-fA-F]{32}", v["TWILIO_ACCOUNT_SID"]):
        raise ValueError("The Account SID starts with AC and has 34 characters")
    if v.get("TWILIO_FROM_NUMBER") and not re.fullmatch(r"\+[1-9]\d{6,14}", v["TWILIO_FROM_NUMBER"]):
        raise ValueError("Write your Twilio number with + and the country code, such as +12025550123")
    if v.get("PUBLIC_URL") and not re.fullmatch(r"https://[^/?]+/?", v["PUBLIC_URL"]):
        raise ValueError("The public address must look like https://example.com")
    # A key belongs to one service: never send it to another.
    moved = v.get("LLM_PROVIDER", LLM_PROVIDER) != LLM_PROVIDER or v.get("LLM_BASE_URL", _s("LLM_BASE_URL")) != _s("LLM_BASE_URL")
    if moved and "LLM_API_KEY" not in v:
        v["LLM_API_KEY"] = ""
    return v


@app.put("/api/setup", dependencies=auth)
async def save_setup(values: dict):
    async with dial_lock:
        if S.store.active_calls(STALE_CALL) or S.campaign and not S.campaign.done():
            raise HTTPException(409, "Wait until the calls have ended, then save again")
        try:
            save_settings(_checked_settings(values))
        except ValueError as e:
            raise HTTPException(400, str(e)) from None
        except OSError as e:
            raise HTTPException(500, f"Could not write {ENV_FILE}: {e}") from None
    await asyncio.to_thread(ensure_tunnel)
    return {"ok": True}


@app.post("/api/setup/test/{service}", dependencies=auth)
async def test_setup(service: str):
    """Try the saved settings for real. Nobody is called."""
    try:
        if service == "ai":
            began = time.monotonic()
            await S.llm.complete([{"role": "user", "content": "Reply with the word OK."}])
            return {"message": f"{LLM_MODEL} works. It answered in {time.monotonic() - began:.1f} seconds."}
        if service == "phone":
            if not (TWILIO_ACCOUNT_SID and TWILIO_AUTH_TOKEN and TWILIO_FROM_NUMBER):
                raise PhoneError(phone_problem())
            message = await check_twilio()
            return {"message": f"{message} {phone_problem() or ''}".strip()}
    except (LLMError, PhoneError) as e:
        raise HTTPException(502, str(e)) from None
    raise HTTPException(404, "Unknown service")


# ---- calling ----
async def place_call(cid):
    """Check every rule, then dial. Raises HTTPException with the reason if it may not."""
    async with dial_lock:
        problem = _setup_problem() or phone_problem()
        if problem:
            raise HTTPException(400, problem)
        contact = S.store.contact(cid)
        if not contact:
            raise HTTPException(404, "No such contact")
        if S.store.active_calls(STALE_CALL):
            raise HTTPException(409, "Another call is in progress")
        if reason := blocked_reason(S.store, contact):
            raise HTTPException(400, reason)
        token = secrets.token_urlsafe(24)
        call_id = S.store.new_call(contact, token)
        try:
            sid = await dial(contact["phone"], call_id, token)
        except PhoneError as e:
            S.store.end_call(call_id, "failed")
            S.store.run("UPDATE calls SET summary=? WHERE id=?", str(e), call_id)
            raise HTTPException(502, str(e)) from None
        S.store.run("UPDATE calls SET sid=? WHERE id=?", sid, call_id)
        return call_id


@app.post("/api/contacts/{cid}/call", dependencies=auth)
async def call_contact(cid: int):
    return {"call_id": await place_call(cid)}


async def _campaign():
    failures = 0
    S.campaign_note = ""
    tried = set()
    while True:
        while S.store.active_calls(STALE_CALL):
            await asyncio.sleep(1)
        contact = next((c for c in S.store.contacts()
                        if c["id"] not in tried and campaign_ready(S.store, c)), None)
        if not contact:
            S.campaign_note = "Finished: nobody else can be called right now."
            return
        tried.add(contact["id"])
        try:
            await place_call(contact["id"])
            failures = 0
        except HTTPException as e:
            failures += 1
            log.warning("Campaign could not call contact %s: %s", contact["id"], e.detail)
            if failures >= 3 or e.status_code == 400 and phone_problem():
                S.campaign_note = f"Stopped after repeated errors: {e.detail}"
                return
        await asyncio.sleep(2)


@app.post("/api/campaign/start", dependencies=auth)
async def start_campaign():
    if problem := _setup_problem() or phone_problem():
        raise HTTPException(400, problem)
    if not S.campaign or S.campaign.done():
        S.campaign = asyncio.create_task(_campaign())
    return {"ok": True}


@app.post("/api/campaign/stop", dependencies=auth)
async def stop_campaign():
    """Stop dialling, and end the call in progress."""
    if S.campaign and not S.campaign.done():
        S.campaign.cancel()
        S.campaign_note = "Stopped."
    for c in S.store.all("SELECT sid FROM calls WHERE status IN ('dialing','live') AND sid IS NOT NULL"):
        try:
            await hang_up(c["sid"])
        except PhoneError as e:
            raise HTTPException(502, str(e)) from None
    return {"ok": True}


# ---- Twilio webhooks ----
async def _twilio_form(request: Request):
    form = dict(parse_qsl((await request.body()).decode(), keep_blank_values=True))
    if not signature_ok(request.url.path, form, request.headers.get("x-twilio-signature")):
        raise HTTPException(403, "Bad signature")
    return form


@app.post("/twilio/status/{call_id}")
async def twilio_status(call_id: int, form: dict = Depends(_twilio_form)):
    S.store.end_call(call_id, form.get("CallStatus", "completed"))
    return Response(status_code=204)


@app.post("/twilio/machine/{call_id}")
async def twilio_machine(call_id: int, form: dict = Depends(_twilio_form)):
    if form.get("AnsweredBy", "").startswith(("machine", "fax")):
        S.store.run("UPDATE calls SET outcome='voicemail' WHERE id=?", call_id)
        try:
            await hang_up(form["CallSid"])
        except PhoneError as e:
            log.warning("Could not hang up on voicemail: %s", e)
    return Response(status_code=204)


# ---- live audio ----
@app.websocket("/ws/phone")
async def phone_socket(ws: WebSocket):
    await ws.accept()

    async def first():
        while (m := json.loads(await ws.receive_text()))["event"] != "start":
            pass
        return m["start"]
    try:
        start = await asyncio.wait_for(first(), 10)
        token = start["customParameters"]["token"]
    except Exception:
        return await ws.close(1008)
    # The token works once, and only for a call this app placed.
    call = S.store.one("SELECT * FROM calls WHERE token=? AND status='dialing'", token)
    if not call or not S.store.run("UPDATE calls SET status='live' WHERE id=? AND status='dialing'", call["id"]):
        return await ws.close(1008)
    contact = S.store.contact(call["contact_id"]) or {"name": call["contact_name"]}
    t = PhoneTransport(ws, start["streamSid"])
    session = Session(t, S.engine, S.llm, S.store.business(), contact)
    log.info("Call %s connected", call["id"])
    try:
        await session.run(t.receive())
    finally:
        # Save first without the summary: that needs the LLM, which can be slow or down.
        now = S.store.one("SELECT outcome FROM calls WHERE id=?", call["id"])
        if now["outcome"] == "voicemail":
            session.outcome = "voicemail"
        early = {"outcome": session.outcome or "no_outcome", "summary": "", "next_step": ""}
        S.store.save_result(call, early, session.history)
        S.store.end_call(call["id"], "completed")
    result = await session.summarize()
    S.store.save_result(call, result, session.history)
    log.info("Call %s ended: %s", call["id"], result["outcome"])


@app.post("/api/test-token", dependencies=auth)
def test_token():
    if problem := _setup_problem():
        raise HTTPException(400, problem)
    now = time.time()
    S.test_tokens = {t: at for t, at in S.test_tokens.items() if now - at < 60}
    token = secrets.token_urlsafe(24)
    S.test_tokens[token] = now
    return {"token": token}


@app.websocket("/ws/test")
async def test_socket(ws: WebSocket, token: str = "", name: str = ""):
    if time.time() - S.test_tokens.pop(token, 0) > 60:
        return await ws.close(1008)
    await ws.accept()
    t = BrowserTransport(ws)
    contact = {"name": name[:80], "company": "", "notes": ""}
    session = Session(t, S.engine, S.llm, S.store.business(), contact)
    await session.run(t.receive())


# ----------------------------------------------------------------------------
# Start
# ----------------------------------------------------------------------------
def download_models():
    MODELS_DIR.mkdir(parents=True, exist_ok=True)
    for name, url in model_urls().items():
        target = MODELS_DIR / name
        if target.exists():
            continue
        part = MODELS_DIR / (url.rsplit("/", 1)[1] + ".part")

        def progress(n, size, total, name=name):
            print(f"\rDownloading {name}: {min(100, n * size * 100 // max(total, 1))}%", end="", flush=True)
        urllib.request.urlretrieve(url, part, progress)
        print()
        if url.endswith(".tar.bz2"):
            temp = MODELS_DIR / "unpacking"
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


tunnel = None
tunnel_lock = threading.Lock()


def ensure_tunnel():
    """Open a tunnel if phone calls need one and no address is set."""
    global tunnel, TUNNEL_URL
    with tunnel_lock:
        if not TWILIO_ACCOUNT_SID or (PUBLIC_URL and PUBLIC_URL != TUNNEL_URL):
            return
        if tunnel and tunnel.poll() is None and TUNNEL_URL:
            return
        if tunnel:
            tunnel.terminate()
        tunnel, TUNNEL_URL = open_tunnel()
        load_api_settings()


def main():
    if not DASHBOARD_PASSWORD:
        sys.exit("Set DASHBOARD_PASSWORD in .env")
    download_models()
    ensure_tunnel()
    if TWILIO_ACCOUNT_SID:
        print(f"Public address: {PUBLIC_URL}" if PUBLIC_URL else
              "No public address: install cloudflared to make phone calls (see README).")
    address = f"http://localhost:{PORT}"
    print(f"\nDashboard: {address}\nUsername:  admin\nPassword:  {DASHBOARD_PASSWORD}\n")
    if not os.getenv("NO_BROWSER"):
        threading.Thread(target=lambda: (time.sleep(8), webbrowser.open(address)), daemon=True).start()
    try:
        uvicorn.run(app, host="127.0.0.1", port=PORT, log_level="warning")
    except KeyboardInterrupt:
        pass
    finally:
        if tunnel:
            tunnel.terminate()


if __name__ == "__main__":
    main()
