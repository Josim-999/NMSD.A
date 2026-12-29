"""Settings, read from voice_agent/.env."""
import os
from pathlib import Path

from dotenv import load_dotenv

ROOT = Path(__file__).resolve().parent.parent
load_dotenv(ROOT / ".env")


def _s(name, default=""):
    return (os.getenv(name) or default).strip()


def _b(name, default):
    return _s(name, default).lower() in ("1", "true", "yes", "on")


# base URL, default model, needs a key
LLM_PRESETS = {
    "groq": ("https://api.groq.com/openai/v1", "openai/gpt-oss-20b", True),
    "gemini": ("https://generativelanguage.googleapis.com/v1beta/openai", "gemini-flash-latest", True),
    "ollama": ("http://localhost:11434/v1", "qwen3:4b", False),
    "custom": ("", "", False),
}

DATA_DIR = Path(_s("DATA_DIR", str(ROOT / "data")))
MODELS_DIR = Path(_s("MODELS_DIR", str(ROOT / "models")))
DASHBOARD_PASSWORD = _s("DASHBOARD_PASSWORD")

LLM_PROVIDER = _s("LLM_PROVIDER", "groq").lower()
_base, _model, LLM_NEEDS_KEY = LLM_PRESETS.get(LLM_PROVIDER, LLM_PRESETS["custom"])
LLM_BASE_URL = _s("LLM_BASE_URL", _base).rstrip("/") if LLM_PROVIDER in ("custom", "ollama") else _base
LLM_MODEL = _s("LLM_MODEL", _model)
LLM_API_KEY = _s("LLM_API_KEY")

TWILIO_ACCOUNT_SID = _s("TWILIO_ACCOUNT_SID")
TWILIO_AUTH_TOKEN = _s("TWILIO_AUTH_TOKEN")
TWILIO_FROM_NUMBER = _s("TWILIO_FROM_NUMBER")
TWILIO_API_BASE = _s("TWILIO_API_BASE", "https://api.twilio.com").rstrip("/")
DETECT_VOICEMAIL = _b("DETECT_VOICEMAIL", "true")
PUBLIC_URL = _s("PUBLIC_URL").rstrip("/")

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
    if not LLM_BASE_URL or not LLM_MODEL:
        return "Set LLM_BASE_URL and LLM_MODEL in .env."
    if LLM_NEEDS_KEY and not LLM_API_KEY:
        return f"Add your free {LLM_PROVIDER} key as LLM_API_KEY in .env."
    return None


def phone_problem():
    missing = [n for n in ("TWILIO_ACCOUNT_SID", "TWILIO_AUTH_TOKEN", "TWILIO_FROM_NUMBER") if not globals()[n]]
    if missing:
        return "Add " + ", ".join(missing) + " in .env."
    if not PUBLIC_URL.startswith("https://"):
        return "No public https address. Install cloudflared or set PUBLIC_URL in .env."
    return None
