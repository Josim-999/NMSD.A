"""Web server: dashboard, API, phone webhooks and audio sockets."""
import asyncio
import csv
import io
import json
import logging
import secrets
import time
from contextlib import asynccontextmanager
from pathlib import Path
from urllib.parse import parse_qsl

from fastapi import Depends, FastAPI, HTTPException, Request, Response, WebSocket
from fastapi.responses import FileResponse
from fastapi.security import HTTPBasic, HTTPBasicCredentials
from pydantic import BaseModel

from . import config, rules, telephony
from .llm import LLM
from .session import Session
from .speech import SpeechEngine
from .store import Store

logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(message)s")
logging.getLogger("httpx").setLevel(logging.WARNING)
log = logging.getLogger("agent")
STALE_CALL = config.MAX_CALL_MINUTES * 60 + 180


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
    if not config.DASHBOARD_PASSWORD:
        raise SystemExit("Set DASHBOARD_PASSWORD in .env, or start with: python start.py")
    config.DATA_DIR.mkdir(parents=True, exist_ok=True)
    S.store, S.llm = Store(config.DATA_DIR / "agent.db"), LLM()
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
            and secrets.compare_digest(c.password.encode(), config.DASHBOARD_PASSWORD.encode())):
        raise HTTPException(401, "Wrong login", {"WWW-Authenticate": "Basic"})
    # Browsers send the login by themselves, so another site could forge a request. It cannot add this header.
    if request.method != "GET" and request.headers.get("x-dashboard") != "1":
        raise HTTPException(403, "Missing header")


auth = [Depends(login)]


@app.get("/", dependencies=auth)
def dashboard():
    return FileResponse(Path(__file__).parent / "dashboard.html")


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
    return config.llm_problem()


@app.get("/api/state", dependencies=auth)
def state():
    active = S.store.active_calls(STALE_CALL)
    contacts = S.store.contacts()
    for c in contacts:
        c["blocked"] = rules.blocked_reason(S.store, c)
        times = rules.local_times(c["phone"])
        c["local_time"] = f"{times[0]:%H:%M}" if times else "?"
    calls = S.store.all("""SELECT id,contact_name,phone,started,ended,status,outcome,summary,next_step,transcript
                           FROM calls ORDER BY id DESC LIMIT 200""")
    for c in calls:
        c["transcript"] = json.loads(c["transcript"])
    return {"contacts": contacts, "calls": calls, "business": S.store.business(), "active": active,
            "campaign": bool(S.campaign and not S.campaign.done()), "campaign_note": S.campaign_note,
            "setup_problem": _setup_problem(), "phone_problem": config.phone_problem()}


@app.post("/api/contacts", dependencies=auth)
def add_contact(c: ContactIn):
    if not c.name.strip():
        raise HTTPException(400, "Enter a name")
    try:
        phone = rules.normalize(c.phone)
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
            v["phone"] = rules.normalize(v["phone"])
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


# ---- calling ----
async def place_call(cid):
    """Check every rule, then dial. Raises HTTPException with the reason if it may not."""
    async with dial_lock:
        problem = _setup_problem() or config.phone_problem()
        if problem:
            raise HTTPException(400, problem)
        contact = S.store.contact(cid)
        if not contact:
            raise HTTPException(404, "No such contact")
        if S.store.active_calls(STALE_CALL):
            raise HTTPException(409, "Another call is in progress")
        if reason := rules.blocked_reason(S.store, contact):
            raise HTTPException(400, reason)
        token = secrets.token_urlsafe(24)
        call_id = S.store.new_call(contact, token)
        try:
            sid = await telephony.dial(contact["phone"], call_id, token)
        except telephony.PhoneError as e:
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
                        if c["id"] not in tried and rules.campaign_ready(S.store, c)), None)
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
            if failures >= 3 or e.status_code == 400 and config.phone_problem():
                S.campaign_note = f"Stopped after repeated errors: {e.detail}"
                return
        await asyncio.sleep(2)


@app.post("/api/campaign/start", dependencies=auth)
async def start_campaign():
    if problem := _setup_problem() or config.phone_problem():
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
            await telephony.hang_up(c["sid"])
        except telephony.PhoneError as e:
            raise HTTPException(502, str(e)) from None
    return {"ok": True}


# ---- Twilio webhooks ----
async def _twilio_form(request: Request):
    form = dict(parse_qsl((await request.body()).decode(), keep_blank_values=True))
    if not telephony.signature_ok(request.url.path, form, request.headers.get("x-twilio-signature")):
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
            await telephony.hang_up(form["CallSid"])
        except telephony.PhoneError as e:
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
    t = telephony.PhoneTransport(ws, start["streamSid"])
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
    t = telephony.BrowserTransport(ws)
    contact = {"name": name[:80], "company": "", "notes": ""}
    session = Session(t, S.engine, S.llm, S.store.business(), contact)
    await session.run(t.receive())
