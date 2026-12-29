"""Twilio: place and end calls, check webhooks, carry call audio."""
import asyncio
import base64
import hashlib
import hmac
import json
from xml.sax.saxutils import quoteattr

import httpx
import numpy as np
import soxr

from . import config
from .audio import ulaw_decode, ulaw_encode
from .speech import RATE


class PhoneError(Exception):
    pass


async def _post(path, data):
    url = f"{config.TWILIO_API_BASE}/2010-04-01/Accounts/{config.TWILIO_ACCOUNT_SID}/{path}"
    try:
        async with httpx.AsyncClient(timeout=15) as c:
            r = await c.post(url, data=data, auth=(config.TWILIO_ACCOUNT_SID, config.TWILIO_AUTH_TOKEN))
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
    ws = "wss://" + config.PUBLIC_URL.removeprefix("https://") + "/ws/phone"
    data = {
        "To": phone, "From": config.TWILIO_FROM_NUMBER, "Timeout": "30",
        "TimeLimit": str(config.MAX_CALL_MINUTES * 60 + 60),
        "Twiml": f"<Response><Connect><Stream url={quoteattr(ws)}>"
                 f"<Parameter name=\"token\" value={quoteattr(token)}/></Stream></Connect></Response>",
        "StatusCallback": f"{config.PUBLIC_URL}/twilio/status/{call_id}",
        "StatusCallbackEvent": "completed",
    }
    if config.DETECT_VOICEMAIL:
        data |= {"MachineDetection": "Enable", "AsyncAmd": "true",
                 "AsyncAmdStatusCallback": f"{config.PUBLIC_URL}/twilio/machine/{call_id}"}
    return (await _post("Calls.json", data))["sid"]


async def hang_up(sid):
    await _post(f"Calls/{sid}.json", {"Status": "completed"})


def signature_ok(path, form, signature):
    """Only Twilio, which knows the auth token, can sign a request."""
    text = config.PUBLIC_URL + path + "".join(k + form[k] for k in sorted(form))
    want = base64.b64encode(hmac.new(config.TWILIO_AUTH_TOKEN.encode(), text.encode(), hashlib.sha1).digest())
    return bool(config.TWILIO_AUTH_TOKEN) and hmac.compare_digest(want, (signature or "").encode())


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
