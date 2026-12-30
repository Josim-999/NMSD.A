"""Whole calls against the real app and real speech models, with a fake Twilio and a fake LLM.

A synthetic client speaks in real time through 8 kHz phone audio. Needs the models that voice_agent.py
downloads, plus the 'amy' voice for the client; skipped without them.
"""
import asyncio
import base64
import hashlib
import hmac
import json
import os
import re
import socket
import subprocess
import sys
import threading
import time
from pathlib import Path

import httpx
import numpy as np
import pytest
import soxr
import uvicorn
import websockets
from fastapi import FastAPI, Request
from fastapi.responses import JSONResponse, StreamingResponse

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT))
os.environ["VOICE"] = "amy"  # the client's voice in this process; the app process uses jenny
import voice_agent as va
from voice_agent import ulaw_decode, ulaw_encode

need = [va.STT_DIR, va.VOICES["amy"], va.VOICES["jenny"], "silero_vad.onnx"]
pytestmark = pytest.mark.skipif(not all((va.MODELS_DIR / n).exists() for n in need), reason="models missing")
PUBLIC = "https://agent.test"


def free_port():
    with socket.socket() as s:
        s.bind(("127.0.0.1", 0))
        return s.getsockname()[1]


def serve(app, port):
    server = uvicorn.Server(uvicorn.Config(app, port=port, log_level="error"))
    threading.Thread(target=server.run, daemon=True).start()
    return server


@pytest.fixture(scope="module")
def world(tmp_path_factory):
    fake, seen = FastAPI(), {"dials": [], "hangups": [], "prompts": []}

    @fake.post("/v1/chat/completions")
    async def llm(r: Request):
        body = await r.json()
        seen["prompts"].append(body["messages"])
        if not body["stream"]:
            return {"choices": [{"message": {"content": '{"outcome":"no_outcome","summary":"They talked.","next_step":"Email her."}'}}]}
        last = body["messages"][-1]["content"].lower()
        if "broken" in last:
            return JSONResponse({"error": "down"}, 401)
        if "tell me" in last:
            text = ("We build fast websites for small shops. " + "They load quickly and bring more visitors to your door. " * 8)
        elif "wait" in last:
            text = "Of course, go ahead."
        elif "book" in last:
            text = "Wonderful, you are booked for Tuesday. Goodbye. [[END:interested]]"
        else:
            text = "Great. How do customers find you today?"

        async def gen():
            for w in re.findall(r"\S+\s*", text):
                yield "data: " + json.dumps({"choices": [{"delta": {"content": w}}]}) + "\n\n"
                await asyncio.sleep(0.004)
            yield "data: [DONE]\n\n"
        return StreamingResponse(gen(), media_type="text/event-stream")

    @fake.post("/2010-04-01/Accounts/AC1/Calls.json")
    async def dial(r: Request):
        seen["dials"].append(dict(await r.form()))
        return JSONResponse({"sid": f"CA{len(seen['dials'])}"}, 201)

    @fake.post("/2010-04-01/Accounts/AC1/Calls/{sid}.json")
    async def end(sid: str):
        seen["hangups"].append(sid)
        return {"sid": sid}

    @fake.get("/2010-04-01/Accounts/AC1.json")
    async def account():
        return {"type": "Trial"}

    @fake.get("/2010-04-01/Accounts/AC1/IncomingPhoneNumbers.json")
    async def numbers(PhoneNumber: str):
        return {"incoming_phone_numbers": [{"capabilities": {"voice": True}}] if PhoneNumber == "+12025550123" else []}

    fp, ap = free_port(), free_port()
    serve(fake, fp)
    env = {**os.environ, "DATA_DIR": str(tmp_path_factory.mktemp("d")), "ENV_FILE": str(tmp_path_factory.mktemp("e") / ".env"), "DASHBOARD_PASSWORD": "pw", "VOICE": "jenny",
           "LLM_PROVIDER": "custom", "LLM_BASE_URL": f"http://127.0.0.1:{fp}/v1", "LLM_MODEL": "fake", "LLM_API_KEY": "",
           "TWILIO_ACCOUNT_SID": "AC1", "TWILIO_AUTH_TOKEN": "tok", "TWILIO_FROM_NUMBER": "+12025550123",
           "TWILIO_API_BASE": f"http://127.0.0.1:{fp}", "PUBLIC_URL": PUBLIC, "CALL_HOUR_START": "0",
           "CALL_HOUR_END": "24", "CALL_WEEKENDS": "true", "NO_PROXY": "*"}
    p = subprocess.Popen([sys.executable, "-m", "uvicorn", "voice_agent:app", "--port", str(ap), "--log-level", "warning"], cwd=ROOT, env=env)
    api = httpx.Client(base_url=f"http://127.0.0.1:{ap}", auth=("admin", "pw"), headers={"x-dashboard": "1"}, trust_env=False)
    for _ in range(150):
        try:
            if api.get("/api/state").status_code == 200:
                break
        except httpx.HTTPError:
            time.sleep(0.2)
    else:
        p.kill()
        raise RuntimeError("app did not start")
    api.put("/api/business", json={"company": "Bright Web", "services": "Websites for small shops"}).raise_for_status()
    engine = va.SpeechEngine()
    yield api, seen, engine, ap
    p.terminate()
    p.wait(10)


def new_call(api, seen, phone):
    api.post("/api/contacts", json={"name": "Sarah Lee", "phone": phone, "consent": "web form"}).raise_for_status()
    cid = next(c["id"] for c in api.get("/api/state").json()["contacts"] if c["phone"] == phone)
    r = api.post(f"/api/contacts/{cid}/call")
    assert r.status_code == 200, r.text
    d = seen["dials"][-1]
    assert d["To"] == phone and 'url="wss://agent.test/ws/phone"' in d["Twiml"]
    return cid, r.json()["call_id"], re.search(r'name="token" value="([^"]+)"', d["Twiml"]).group(1)


class Client:
    """A phone: plays what arrives in real time, empties on clear, always sends audio."""

    def __init__(self, engine, port, token):
        self.engine, self.port, self.token = engine, port, token
        self.out, self.buffer, self.heard, self.clears = bytearray(), bytearray(), bytearray(), 0
        self.closed = asyncio.Event()

    async def __aenter__(self):
        self.ws = await websockets.connect(f"ws://127.0.0.1:{self.port}/ws/phone", proxy=None)
        await self.ws.send(json.dumps({"event": "connected"}))
        await self.ws.send(json.dumps({"event": "start", "start": {"streamSid": "MZ1", "customParameters": {"token": self.token}}}))
        self.tasks = [asyncio.create_task(self._line()), asyncio.create_task(self._read())]
        return self

    async def __aexit__(self, *a):
        for t in self.tasks:
            t.cancel()
        await self.ws.close()

    async def _line(self):
        rng, due = np.random.default_rng(0), time.monotonic()
        while not self.closed.is_set():
            chunk = bytes(self.out[:160])
            del self.out[:160]
            noise = rng.normal(0, 0.002, 160).astype(np.float32)
            x = ulaw_decode(chunk.ljust(160, b"\xff")) + noise
            try:
                await self.ws.send(json.dumps({"event": "media", "media": {"payload": base64.b64encode(ulaw_encode(x)).decode()}}))
            except websockets.ConnectionClosed:
                return
            self.heard += self.buffer[:160]
            del self.buffer[:160]
            due += 0.02
            await asyncio.sleep(max(0, due - time.monotonic()))

    async def _read(self):
        async for m in self.ws:
            m = json.loads(m)
            if m["event"] == "media":
                self.buffer += base64.b64decode(m["media"]["payload"])
            elif m["event"] == "clear":
                self.buffer.clear()
                self.clears += 1
        self.closed.set()

    async def say(self, text):
        x = await self.engine.speak(text)
        self.out += ulaw_encode(soxr.resample(x, 16000, 8000))
        while self.out:
            await asyncio.sleep(0.02)

    async def hear(self, timeout=15):
        """Wait until the agent has spoken and stopped. Returns (her words, delay before she began)."""
        t0 = time.monotonic()
        while not self.buffer:
            assert time.monotonic() - t0 < timeout, "the agent stayed silent"
            await asyncio.sleep(0.01)
        delay = time.monotonic() - t0
        quiet = 0
        while quiet < 25:
            quiet = 0 if self.buffer else quiet + 1
            await asyncio.sleep(0.02)
        x = soxr.resample(ulaw_decode(bytes(self.heard)), 8000, 16000)
        self.heard.clear()
        return (await self.engine.transcribe(x)).lower(), delay


def result(api, call_id):
    for _ in range(50):
        c = next(c for c in api.get("/api/state").json()["calls"] if c["id"] == call_id)
        if c["status"] not in ("dialing", "live") and (c["summary"] or c["outcome"] == "error" or c["status"] != "completed"):
            return c
        time.sleep(0.1)
    raise AssertionError("the call never ended")


def test_sale(world):
    api, seen, engine, port = world
    cid, call_id, token = new_call(api, seen, "+442079460958")

    async def go():
        async with Client(engine, port, token) as c:
            await c.say("Hello?")
            opener, _ = await c.hear()
            await c.say("Yes, I have a minute.")
            question, delay = await c.hear()
            await c.say("Mostly by word of mouth. Please book me in.")
            bye, _ = await c.hear()
            await asyncio.wait_for(c.closed.wait(), 5)
            return opener, question, delay, bye
    opener, question, delay, bye = asyncio.run(go())
    print("\n", opener, "|", question, "|", bye, f"| reply after {delay:.2f}s")
    assert "assistant" in opener and "brightweb" in opener.replace(" ", "") and "transcribed" in opener
    assert "customers" in question and "tuesday" in bye
    assert delay < 2.0
    call = result(api, call_id)
    assert call["outcome"] == "interested" and call["next_step"] == "Email her."
    assert [m["role"] for m in call["transcript"]] == ["user", "assistant"] * 3
    assert "END" not in json.dumps(call["transcript"])
    assert "do-not" not in (r := api.post(f"/api/contacts/{cid}/call")).text and r.status_code == 400  # too soon


def test_interruption(world):
    api, seen, engine, port = world
    _, call_id, token = new_call(api, seen, "+442079460959")

    async def go():
        async with Client(engine, port, token) as c:
            opener, _ = await c.hear()  # says nothing: she starts by herself
            await c.say("Yes. Tell me what you do.")
            while not c.buffer:
                await asyncio.sleep(0.01)
            await asyncio.sleep(3)
            c.clears = 0
            t = time.monotonic()
            asyncio.create_task(c.say("Wait, wait a second please."))
            while not c.clears:
                assert time.monotonic() - t < 3, "she did not stop"
                await asyncio.sleep(0.01)
            stop = time.monotonic() - t
            c.heard.clear()
            answer, _ = await c.hear()
            return opener, stop, answer
    opener, stop, answer = asyncio.run(go())
    print(f"\n stopped after {stop:.2f}s | {answer}")
    assert "assistant" in opener and "go ahead" in answer and stop < 1.2
    said = [m["content"] for m in result(api, call_id)["transcript"] if m["role"] == "assistant"][1]
    assert said.endswith("[interrupted]") and said.count("They load") < 4  # remembers only what was heard


def test_do_not_call(world):
    api, seen, engine, port = world
    cid, call_id, token = new_call(api, seen, "+442079460960")

    async def go():
        async with Client(engine, port, token) as c:
            await c.say("Hello?")
            while not c.buffer:
                await asyncio.sleep(0.01)
            await asyncio.sleep(1)  # during the introduction
            await c.say("Stop calling me.")
            words, _ = await c.hear()
            await asyncio.wait_for(c.closed.wait(), 8)
            return words
    assert "won't call again" in asyncio.run(go()).replace("\u2019", "'")
    assert result(api, call_id)["outcome"] == "do_not_call"
    assert "do-not-call" in api.post(f"/api/contacts/{cid}/call").json()["detail"]


def test_llm_failure_ends_politely(world):
    api, seen, engine, port = world
    _, call_id, token = new_call(api, seen, "+442079460961")

    async def go():
        async with Client(engine, port, token) as c:
            await c.hear()
            await c.say("My website is broken.")
            words, _ = await c.hear()
            await asyncio.wait_for(c.closed.wait(), 5)
            return words
    assert "technical problem" in asyncio.run(go())
    assert result(api, call_id)["outcome"] == "error"


def test_doors_are_locked(world):
    api, seen, engine, port = world
    base = f"http://127.0.0.1:{port}"
    kw = {"trust_env": False}
    assert httpx.get(base + "/api/state", **kw).status_code == 401
    assert httpx.post(base + "/api/campaign/start", auth=("admin", "pw"), **kw).status_code == 403
    _, call_id, token = new_call(api, seen, "+442079460962")
    path, form = f"/twilio/status/{call_id}", {"CallStatus": "no-answer", "CallSid": "CA9"}
    assert httpx.post(base + path, data=form, **kw).status_code == 403

    def sign(path, form):
        text = PUBLIC + path + "".join(k + form[k] for k in sorted(form))
        return {"x-twilio-signature": base64.b64encode(hmac.new(b"tok", text.encode(), hashlib.sha1).digest()).decode()}
    machine = {"AnsweredBy": "machine_start", "CallSid": "CA9"}
    path2 = f"/twilio/machine/{call_id}"
    assert httpx.post(base + path2, data=machine, headers=sign(path2, machine), **kw).status_code == 204
    assert "CA9" in seen["hangups"]
    assert httpx.post(base + path, data=form, headers=sign(path, form), **kw).status_code == 204
    assert result(api, call_id)["status"] == "no-answer"

    async def bad(token):
        async with websockets.connect(f"ws://127.0.0.1:{port}/ws/phone", proxy=None) as ws:
            await ws.send(json.dumps({"event": "start", "start": {"streamSid": "x", "customParameters": {"token": token}}}))
            with pytest.raises(websockets.ConnectionClosed):
                await asyncio.wait_for(ws.recv(), 5)
    asyncio.run(bad("guess"))
    asyncio.run(bad(token))  # the call is over, so its token is dead


def test_import(world):
    api, *_ = world
    csv = "\ufeffName,Phone,Consent\nAnna,+4930901820,event\nBob,12345,\n"
    d = api.post("/api/contacts/import", content=csv.encode()).json()
    assert d["added"] == 1 and "Line 3" in d["errors"][0]


def test_campaign_calls_one_at_a_time_and_skips_blocked(world):
    api, seen, *_ = world
    people = {"+442079460970": "form", "+442079460971": "form", "+442079460972": ""}  # the last gave no consent
    for phone, consent in people.items():
        api.post("/api/contacts", json={"name": "P", "phone": phone, "consent": consent}).raise_for_status()
    before = len(seen["dials"])
    api.post("/api/campaign/start").raise_for_status()
    for _ in range(200):
        s = api.get("/api/state").json()
        if not s["campaign"]:
            break
        assert s["active"] <= 1
        live = next((c for c in s["calls"] if c["status"] == "dialing"), None)
        if live:
            path, form = f"/twilio/status/{live['id']}", {"CallStatus": "no-answer"}
            text = PUBLIC + path + "CallStatusno-answer"
            sig = base64.b64encode(hmac.new(b"tok", text.encode(), hashlib.sha1).digest()).decode()
            api.post(path, data=form, headers={"x-twilio-signature": sig}).raise_for_status()
        time.sleep(0.1)
    assert "Finished" in s["campaign_note"]
    dialled = [d["To"] for d in seen["dials"][before:]]
    assert {"+442079460970", "+442079460971"} <= set(dialled) and "+442079460972" not in dialled
    assert len(dialled) == len(set(dialled))


def test_first_word_is_not_clipped():
    """A lost "Stop" turns an opt-out into nonsense. Runs faster than real time."""
    engine = va.SpeechEngine()

    class Line:
        rate = 8000

        def clear(self):
            pass

    async def heard(n):
        s = va.Session(Line(), engine, None, {}, {})
        speech = soxr.resample(await engine.speak("Stop calling me."), 16000, 8000)
        rng = np.random.default_rng(n)
        for part in (np.zeros(9000 + 37 * n), speech, np.zeros(9000), speech, np.zeros(9000)):
            line = ulaw_decode(ulaw_encode(part + rng.normal(0, 0.002, len(part))))
            for i in range(0, len(line), 160):
                s.feed(line[i:i + 160])
        return [await engine.transcribe(s.segments.get_nowait()[0]) for _ in range(s.segments.qsize())]

    for n in range(10):
        texts = asyncio.run(heard(n))
        assert len(texts) == 2 and all(va.wants_no_calls(t) for t in texts), texts


def test_api_setup_page(world):
    api, seen, engine, port = world
    test = lambda what: api.post(f"/api/setup/test/{what}")  # noqa: E731
    assert "works" in test("ai").json()["message"]
    assert "trial" in test("phone").json()["message"]
    api.put("/api/setup", json={"TWILIO_FROM_NUMBER": "+1 (202) 555-0199", "TWILIO_AUTH_TOKEN": ""}).raise_for_status()
    assert "+12025550199 is not a number" in test("phone").json()["detail"]
    api.put("/api/setup", json={"TWILIO_FROM_NUMBER": "+12025550123", "TWILIO_AUTH_TOKEN": "tok"}).raise_for_status()
    assert "tok" not in json.dumps(api.get("/api/setup").json()["values"])
    for bad in ({"LLM_MODEL": "a\nDASHBOARD_PASSWORD=x"}, {"TWILIO_ACCOUNT_SID": "123"}, {"PUBLIC_URL": "http://x.test"},
                {"LLM_PROVIDER": "nope"}, {"LLM_BASE_URL": "ftp://x"}):
        assert api.put("/api/setup", json=bad).status_code == 400, bad
    assert httpx.get(f"http://127.0.0.1:{port}/api/setup", trust_env=False).status_code == 401
