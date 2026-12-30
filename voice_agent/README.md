# AI voice sales agent

A female AI voice agent that phones your clients, talks with them live, presents your services,
answers objections and books the next step. Everything is in one Python script, `voice_agent.py`, and you run it
from a dashboard in your browser.

## Start (about 10 minutes the first time)

1. Install [Python 3.10 or newer](https://www.python.org/downloads/). On Windows, tick "Add Python to PATH".
2. Put `voice_agent.py` in its own folder and run `python voice_agent.py` there (`python3` on Mac and Linux).
   The first run installs what it needs, downloads about 550 MB of voice models and creates the settings file
   `.env`. It then prints your dashboard address and password.
3. Get a free key at <https://aistudio.google.com/apikey>. Open `.env` in this folder, paste it after `LLM_API_KEY=`,
   save, and start the program again.
4. In the dashboard, fill in **My business**, then open **Test call** and talk to her. This is free.

Plan for 4 GB of free memory and a reasonably modern computer.

## Turn on real phone calls

1. Create an account at [Twilio](https://www.twilio.com), buy a voice number and copy the Account SID and Auth Token.
2. In Twilio, open **Voice > Settings > Geo permissions** and allow the countries you will call.
3. Install [cloudflared](https://developers.cloudflare.com/cloudflare-one/connections/connect-networks/downloads/).
   It gives Twilio a free way to reach your computer. No account is needed.
4. Fill in the three `TWILIO_` lines in `.env` and restart.
5. Add yourself as a client and call your own phone first.

Your computer must stay on during calls.

## What is free

| Part | Runs on | Cost |
|---|---|---|
| Her voice (Piper), her hearing (Parakeet), turn-taking (Silero) | Your computer | Free, no limits |
| Her brain | Google Gemini free plan | Free, with daily limits |
| Her brain, alternative | Your computer, with [Ollama](https://ollama.com) (`LLM_PROVIDER=ollama`, `ollama pull qwen3:4b`) | Free, no limits, slower without a graphics card |
| Phone line | Twilio | Paid per minute, by country |

Each thing she says uses one LLM request, plus one per call for the summary: roughly 10 per call.
Free limits change, so check yours in Google AI Studio. On Gemini's free plan, Google may use the conversations to
improve its products. If that is a problem for your clients, use Ollama or a paid Gemini plan.

## What she does by herself

- Stops talking when the client interrupts, and remembers only what they heard.
- Hangs up on voicemail, ends silent calls, and records the outcome, summary and next step.
- Refuses to dial anyone without recorded consent, anyone on the do-not-call list, or outside 9:00 to 19:00 on
  weekdays in the client's own time zone. She stops after 3 attempts, 24 hours apart. Change hours and limits in `.env`.
- Blocks a number for good when the client asks for no more calls.

## The law

Sales calls with an AI voice are regulated, and the rules follow the country you call. In the US, the FCC treats AI
voices as artificial voices, so sales calls need the person's written consent beforehand, and penalties apply per
call. Many countries also have do-not-call registers, which this program does **not** check. She always opens by
saying that she is an AI, who she calls for and that the call is transcribed. Keep that sentence. Check the rules for
each country before you call, and record how each client agreed.

## Good to know

- She speaks English only.
- Voices: `VOICE=jenny` (British, default), `amy` (American) or `kokoro` (most natural, but needs a fast computer).
  The Jenny voice asks for credit: "Jenny (Dioco)". Check the voice licences before commercial use.
- The dashboard opens only on your computer, apart from the tunnel, where it is behind the password.
- Clients and transcripts are stored in `data/agent.db`. Keep `.env` and `data/` private.

## For developers

`voice_agent.py` is split into titled sections: her script is under "What the agent says and how she behaves".
Run the tests with `.venv/bin/pip install pytest`, then `.venv/bin/pytest`. The call tests also need the `amy` voice
in `models/`; they are skipped without it.
