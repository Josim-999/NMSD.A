"""Checks a number must pass before it is dialled."""
import time
from datetime import datetime
from zoneinfo import ZoneInfo

import phonenumbers
from phonenumbers import PhoneNumberType as T
from phonenumbers import timezone as tzinfo

from . import config
from .store import CLOSED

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
    if contact["attempts"] >= config.MAX_ATTEMPTS:
        return f"Already called {contact['attempts']} times"
    if contact["last_call"] and now - contact["last_call"] < config.RETRY_HOURS * 3600:
        return f"Called less than {config.RETRY_HOURS:g} hours ago"
    times = local_times(contact["phone"], now)
    if not times:
        return "Unknown time zone"
    # A US mobile can match several zones: it must be a decent hour in all of them.
    for t in times:
        if not config.CALL_HOUR_START <= t.hour < config.CALL_HOUR_END:
            return f"Outside calling hours ({t:%H:%M} there)"
        if t.weekday() >= 5 and not config.CALL_WEEKENDS:
            return "Weekend there"
    today = store.one("SELECT COUNT(*) n FROM calls WHERE started>?", now - 86400)["n"]
    if today >= config.MAX_CALLS_PER_DAY:
        return f"Daily limit of {config.MAX_CALLS_PER_DAY} calls reached"
    return None


def campaign_ready(store, contact):
    return contact["status"] not in CLOSED and blocked_reason(store, contact) is None
