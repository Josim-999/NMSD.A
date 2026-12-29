import base64, hashlib, hmac, sys
from datetime import datetime, timezone
from pathlib import Path

import numpy as np
import pytest

sys.path.insert(0, str(Path(__file__).resolve().parent.parent))
from app import audio, config, prompts, rules, telephony
from app.store import Store


def at(*a):
    return datetime(*a, tzinfo=timezone.utc).timestamp()


NOON_LONDON = at(2026, 12, 1, 12)  # a Tuesday


@pytest.fixture
def store(tmp_path):
    s = Store(tmp_path / "t.db")
    s.save_contact("Sarah", "+442079460958", consent="web form")
    return s


def test_ulaw_round_trip():
    x = np.sin(np.linspace(0, 200, 8000)).astype(np.float32) * 0.7
    assert np.abs(audio.ulaw_decode(audio.ulaw_encode(x)) - x).max() < 0.03
    assert audio.ulaw_encode(np.array([0.0, 1.0, -1.0])) == b"\xff\x80\x00"  # G.711 reference codes


@pytest.mark.parametrize("raw,ok", [("+44 20 7946 0958", "+442079460958"), ("0044 20 7946 0958", "+442079460958"),
                                    ("+8801712345678", "+8801712345678"), ("020 7946 0958", None), ("+1 555", None),
                                    ("+1 900 234 5678", None), ("", None)])
def test_normalize(raw, ok):
    if ok:
        assert rules.normalize(raw) == ok
    else:
        with pytest.raises(ValueError):
            rules.normalize(raw)


def test_calling_rules(store):
    c = store.contact(1)
    why = lambda now=NOON_LONDON, **k: rules.blocked_reason(store, {**c, **k}, now)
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
    assert "do-not-call" in rules.blocked_reason(store, store.contacts()[0], NOON_LONDON)


@pytest.mark.parametrize("text,want", [
    ("Stop calling me.", True), ("Please don\u2019t call me again", True), ("Never call this number.", True),
    ("Take me off your list", True), ("remove my number from this", True), ("Don't call me tomorrow, call Friday", False),
    ("I'll call you", False), ("We never contact our customers", False)])
def test_wants_no_calls(text, want):
    assert prompts.wants_no_calls(text) is want


def test_sentences_and_tag_split_across_pieces():
    s, out = prompts.SentenceStream(), []
    for p in ["Great, Dr. ", "Lee. It costs $1", ".50 a day! ", "Bye *now*. [", "[END:int", "erested]]"]:
        out += s.push(p)
    out += s.finish()
    assert out == ["Great, Dr. Lee.", "It costs $1.50 a day!", "Bye now."]
    assert s.outcome == "interested"


def test_bad_summary_is_safe():
    assert prompts.parse_summary("nonsense")["outcome"] == "no_outcome"
    assert prompts.parse_summary('```json\n{"outcome":"callback","next_step":null}\n```')["outcome"] == "callback"


def test_opener_discloses():
    text = prompts.opener({"agent_name": "Emma", "company": "Acme"}, {"name": "Sarah Lee"})
    assert "Hi Sarah" in text and "AI assistant" in text and "Acme" in text and "transcribed" in text


def test_twilio_signature(monkeypatch):
    monkeypatch.setattr(config, "PUBLIC_URL", "https://x.test")
    monkeypatch.setattr(config, "TWILIO_AUTH_TOKEN", "secret")
    sig = base64.b64encode(hmac.new(b"secret", b"https://x.test/pA1B2", hashlib.sha1).digest()).decode()
    assert telephony.signature_ok("/p", {"B": "2", "A": "1"}, sig)
    assert not telephony.signature_ok("/p", {"B": "3", "A": "1"}, sig)
    monkeypatch.setattr(config, "TWILIO_AUTH_TOKEN", "")
    assert not telephony.signature_ok("/p", {}, "")
