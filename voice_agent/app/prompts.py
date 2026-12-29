"""What the agent says and how she behaves."""
import json
import re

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
