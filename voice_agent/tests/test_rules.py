import base64
import hashlib
import hmac
import sys
from datetime import datetime, timezone
from pathlib import Path

import numpy as np
import pytest

sys.path.insert(0, str(Path(__file__).resolve().parent.parent))
import voice_agent as va


def at(*a):
    return datetime(*a, tzinfo=timezone.utc).timestamp()


NOON_LONDON = at(2026, 12, 1, 12)  # a Tuesday


@pytest.fixture
def store(tmp_path):
    s = va.Store(tmp_path / "t.db")
    s.save_contact("Sarah", "+442079460958", consent="web form")
    return s


def test_ulaw_round_trip():
    x = np.sin(np.linspace(0, 200, 8000)).astype(np.float32) * 0.7
    assert np.abs(va.ulaw_decode(va.ulaw_encode(x)) - x).max() < 0.03
    assert va.ulaw_encode(np.array([0.0, 1.0, -1.0])) == b"\xff\x80\x00"  # G.711 reference codes


@pytest.mark.parametrize("raw,ok", [("+44 20 7946 0958", "+442079460958"), ("0044 20 7946 0958", "+442079460958"),
                                    ("+8801712345678", "+8801712345678"), ("020 7946 0958", None), ("+1 555", None),
                                    ("+1 900 234 5678", None), ("", None)])
def test_normalize(raw, ok):
    if ok:
        assert va.normalize(raw) == ok
    else:
        with pytest.raises(ValueError):
            va.normalize(raw)


def test_calling_rules(store):
    c = store.contact(1)
    def why(now=NOON_LONDON, **k):
        return va.blocked_reason(store, {**c, **k}, now)
    assert why() is None
    assert "consent" in why(consent="")
    assert "hours" in why(at(2026, 12, 1, 22))
    assert "Weekend" in why(at(2026, 12, 5, 12))
    assert "Already" in why(attempts=3)
    assert "less than" in why(last_call=NOON_LONDON - 3600)
    store.add_dnc(c["phone"])
    assert "do-not-call" in why()


def test_dnc_survives_delete_and_reimport(store):
    store.add_dnc("+442079460958")
    store.run("DELETE FROM contacts WHERE id=1")
    store.save_contact("Sarah", "+442079460958", consent="yes")
    assert "do-not-call" in va.blocked_reason(store, store.contacts()[0], NOON_LONDON)


@pytest.mark.parametrize("text,want", [
    ("Stop calling me.", True), ("Please don\u2019t call me again", True), ("Never call this number.", True),
    ("Take me off your list", True), ("remove my number from this", True), ("Don't call me tomorrow, call Friday", False),
    ("I'll call you", False), ("We never contact our customers", False)])
def test_wants_no_calls(text, want):
    assert va.wants_no_calls(text) is want


def test_sentences_and_tag_split_across_pieces():
    s, out = va.SentenceStream(), []
    for p in ["Great, Dr. ", "Lee. It costs $1", ".50 a day! ", "Bye *now*. [", "[END:int", "erested]]"]:
        out += s.push(p)
    out += s.finish()
    assert out == ["Great, Dr. Lee.", "It costs $1.50 a day!", "Bye now."]
    assert s.outcome == "interested"


def test_bad_summary_is_safe():
    assert va.parse_summary("nonsense")["outcome"] == "no_outcome"
    assert va.parse_summary('```json\n{"outcome":"callback","next_step":null}\n```')["outcome"] == "callback"


def test_opener_discloses():
    text = va.opener({"agent_name": "Emma", "company": "Acme"}, {"name": "Sarah Lee"})
    assert "Hi Sarah" in text and "AI assistant" in text and "Acme" in text and "transcribed" in text


def test_twilio_signature(monkeypatch):
    monkeypatch.setattr(va, "PUBLIC_URL", "https://x.test")
    monkeypatch.setattr(va, "TWILIO_AUTH_TOKEN", "secret")
    sig = base64.b64encode(hmac.new(b"secret", b"https://x.test/pA1B2", hashlib.sha1).digest()).decode()
    assert va.signature_ok("/p", {"B": "2", "A": "1"}, sig)
    assert not va.signature_ok("/p", {"B": "3", "A": "1"}, sig)
    monkeypatch.setattr(va, "TWILIO_AUTH_TOKEN", "")
    assert not va.signature_ok("/p", {}, "")


def test_removed_provider_is_explained(monkeypatch):
    monkeypatch.setattr(va, "LLM_PROVIDER", "groq")  # an .env file from an older version
    assert "groq is not supported" in va.llm_problem() and "API setup" in va.llm_problem()


def test_settings_file(monkeypatch, tmp_path):
    env = tmp_path / ".env"
    env.write_text("# keep me\nDASHBOARD_PASSWORD=pw\nLLM_API_KEY=old\n")
    monkeypatch.setattr(va, "ENV_FILE", env)
    for name in ("LLM_PROVIDER", "LLM_API_KEY", "LLM_BASE_URL", "LLM_MODEL"):
        monkeypatch.setenv(name, "")
    va.load_api_settings()
    va.save_settings(va._checked_settings({"LLM_API_KEY": "secret-1"}))
    assert env.read_text() == "# keep me\nDASHBOARD_PASSWORD=pw\nLLM_API_KEY=secret-1\n"
    assert va.LLM_API_KEY == "secret-1" and va.llm_problem() is None
    if sys.platform != "win32":
        assert env.stat().st_mode & 0o077 == 0
    assert "LLM_API_KEY" not in va._checked_settings({"LLM_API_KEY": "", "LLM_PROVIDER": "gemini"})  # keeps it
    assert va._checked_settings({"LLM_PROVIDER": "ollama"})["LLM_API_KEY"] == ""  # never sent elsewhere
