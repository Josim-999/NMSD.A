"""SQLite storage: contacts, calls, the do-not-call list and the business profile."""
import json
import sqlite3
import threading
import time

from .prompts import DEFAULT_BUSINESS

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
