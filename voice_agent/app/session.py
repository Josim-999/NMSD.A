"""One live conversation: hear, think, speak, and stop talking when interrupted.

It does not know whether audio comes from a phone line or a browser. The transport has
`rate`, `send(samples)`, `clear()`, `close()` and `event(dict)`.
"""
import asyncio
import logging
import time

import numpy as np
import soxr

from . import config, prompts
from .llm import LLMError
from .speech import RATE

log = logging.getLogger("agent")
WINDOW = 512  # samples the voice detector wants at once
WAIT_FOR_HELLO = 1.5
SILENCE_PROMPT = 8.0


class Session:
    def __init__(self, transport, engine, llm, biz, contact):
        self.t, self.engine, self.llm, self.biz, self.contact = transport, engine, llm, biz, contact
        self.vad = engine.new_vad()
        self.up = soxr.ResampleStream(transport.rate, RATE, 1, dtype="float32") if transport.rate != RATE else None
        self.pending = np.zeros(0, dtype=np.float32)
        self.segments = asyncio.Queue()
        self.history = []     # LLM messages
        self.spoken = []      # [text, start, end] of the current agent turn
        self.cut = []         # sentences lost to an interruption
        self.play_until = 0.0
        self.turn = self.opener = None
        self.speaking = self.opened = self.opening = self.ending = False
        self.nudges = 0
        self.outcome = None
        self.done = asyncio.Event()
        self.started = self.last_heard = time.monotonic()
        self.reply_times = []  # seconds from the end of their turn to our first audio

    # ---- hearing ----
    def feed(self, samples):
        if self.up:
            samples = self.up.resample_chunk(samples)
        self.pending = np.concatenate([self.pending, samples])
        while len(self.pending) >= WINDOW:
            self.vad.accept_waveform(self.pending[:WINDOW])
            self.pending = self.pending[WINDOW:]
            now_speaking = self.vad.is_speech_detected()
            if now_speaking:
                self.last_heard = time.monotonic()
                if not self.speaking:
                    self.nudges = 0
                    self._interrupt()
            self.speaking = now_speaking
            while not self.vad.empty():
                self.segments.put_nowait((np.array(self.vad.front.samples, dtype=np.float32), time.monotonic()))
                self.vad.pop()

    def _interrupt(self):
        """They started talking: stop, and remember only what they actually heard."""
        if self.ending or self.opening:
            return
        if self.turn and not self.turn.done():
            self.turn.cancel()
        now = time.monotonic()
        if self.play_until <= now:
            return
        self.t.clear()
        self.play_until = now
        self.cut = [s[0] for s in self.spoken if s[2] > now]
        self.spoken = [s for s in self.spoken if s[1] < now]
        if self.history and self.history[-1]["role"] == "assistant":
            if self.spoken:
                self.history[-1]["content"] = " ".join(s[0] for s in self.spoken) + " [interrupted]"
            else:
                self.history.pop()

    async def _listen(self):
        while True:
            samples, ended = await self.segments.get()
            text = await self.engine.transcribe(samples)
            if self.ending:
                continue
            if not any(c.isalnum() for c in text):  # a cough or noise: carry on where we were
                if self.speaking or (self.turn and not self.turn.done()):
                    continue
                if self.cut:
                    self._start(self._say_all(self.cut))
                elif self.history and self.history[-1]["role"] == "user":
                    self._start(self._reply(ended))
                continue
            self.cut = []
            self.t.event({"type": "transcript", "who": "client", "text": text})
            if self.history and self.history[-1]["role"] == "user":
                self.history[-1]["content"] += " " + text
            else:
                self.history.append({"role": "user", "content": text})
            if prompts.wants_no_calls(text):
                self._start(self._finish("do_not_call", "Understood. I'll take you off our list, and we won't "
                                                        "call again. Sorry to bother you. Goodbye."), final=True)
            elif not self.opened:
                self._begin()
            elif self.opening and prompts.is_just_greeting(text):
                continue
            elif not self.speaking:  # else they are still talking: the next segment replies
                self._start(self._reply(ended))

    # ---- speaking ----
    def _start(self, coro, final=False):
        """Replace the current turn. After a `final` one, nothing can start or interrupt."""
        if self.ending:
            coro.close()
            return
        self.ending = final
        before = {t for t in (self.turn, self.opener) if t and not t.done()}
        if self.turn in before and self.turn is not self.opener:
            self.turn.cancel()

        async def run():
            if before:
                await asyncio.wait(before)  # never two voices at once
            await coro
        self.turn = asyncio.create_task(run())
        self.turn.add_done_callback(self._turn_ended)
        self.turn.add_done_callback(lambda _: coro.close())

    def _turn_ended(self, task):
        if not task.cancelled() and task.exception():
            log.error("Agent turn failed", exc_info=task.exception())
            self.outcome = self.outcome or "error"
            self.done.set()

    async def _say(self, text):
        audio = await self.engine.speak(text)
        start = max(time.monotonic(), self.play_until)
        self.play_until = start + len(audio) / RATE
        if not self.spoken or not self.history or self.history[-1]["role"] != "assistant":
            self.history.append({"role": "assistant", "content": ""})
        self.spoken.append([text, start, self.play_until])
        self.history[-1]["content"] = " ".join(s[0] for s in self.spoken)
        self.t.event({"type": "transcript", "who": "agent", "text": text})
        self.t.send(audio)

    async def _say_all(self, sentences):
        self.spoken, self.cut = [], []
        for s in sentences:
            await self._say(s)

    def _begin(self):
        self.opened = self.opening = True
        self._start(self._open())
        self.opener = self.turn

    async def _open(self):
        """The introduction carries the AI disclosure, so it plays to the end."""
        self.spoken = []
        await self._say(prompts.opener(self.biz, self.contact))
        await self._until_played()
        self.opening = False

    async def _until_played(self):
        await asyncio.sleep(max(0, self.play_until - time.monotonic()))

    async def _reply(self, ended):
        self.spoken = []
        s = prompts.SentenceStream()
        first = True
        messages = [{"role": "system", "content": prompts.system_prompt(self.biz, self.contact)}, *self.history]
        try:
            async for piece in self.llm.stream(messages):
                for sentence in s.push(piece):
                    await self._say(sentence)
                    if first:
                        first = False
                        self.reply_times.append(time.monotonic() - ended)
            for sentence in s.finish():
                await self._say(sentence)
                if first:
                    first = False
                    self.reply_times.append(time.monotonic() - ended)
        except LLMError as e:
            log.error("%s", e)
            self.t.event({"type": "error", "text": str(e)})
            await self._finish("error", "I'm sorry, I'm having a technical problem. Our team will follow up. Goodbye.")
            return
        if s.outcome:
            await self._finish(s.outcome)
        elif first:
            await self._say("Sorry, could you say that again?")

    async def _finish(self, outcome, goodbye=None):
        self.ending = True
        self.outcome = outcome
        try:
            if goodbye:
                self.spoken = []
                await self._say(goodbye)
            await self._until_played()
            await asyncio.sleep(0.7)  # let the last audio cross the network
        finally:
            self.done.set()

    # ---- running ----
    async def _watch(self):
        while True:
            await asyncio.sleep(0.2)
            now = time.monotonic()
            busy = self.speaking or not self.segments.empty() or (self.turn and not self.turn.done())
            if self.ending or busy:
                continue
            if not self.opened:
                if now - self.started > WAIT_FOR_HELLO:
                    self._begin()
            elif now - self.started > config.MAX_CALL_MINUTES * 60:
                self._start(self._finish("no_outcome", "I've taken enough of your time, so I'll let you go. "
                                                       "Our team can follow up. Thank you, goodbye."), final=True)
            elif now - max(self.last_heard, self.play_until) > SILENCE_PROMPT:
                self.nudges += 1
                if self.nudges > 2:
                    self._start(self._finish("no_outcome", "I think we lost the connection. Goodbye."), final=True)
                else:
                    self._start(self._say_all(["Hello, are you still there?"]))

    async def run(self, receive):
        """Run until the call ends. `receive` yields audio and stops when they hang up."""
        async def pump():
            async for samples in receive:
                self.feed(samples)
        tasks = [asyncio.create_task(c) for c in (pump(), self._listen(), self._watch(), self.done.wait())]
        try:
            finished, _ = await asyncio.wait(tasks, return_when=asyncio.FIRST_COMPLETED)
            for t in finished:
                if t.exception():
                    log.error("Call task failed", exc_info=t.exception())
                    self.outcome = self.outcome or "error"
        finally:
            for t in [*tasks, self.turn, self.opener]:
                if t:
                    t.cancel()
            self._interrupted_at_hangup()
            await self.t.close()

    def _interrupted_at_hangup(self):
        self.ending = self.opening = False
        self._interrupt()
        self.ending = True

    async def summarize(self):
        """Outcome, summary and next step for the dashboard."""
        lines = [f"{'Agent' if m['role'] == 'assistant' else 'Client'}: {m['content']}" for m in self.history]
        result = {"outcome": self.outcome or "no_outcome", "summary": "", "next_step": ""}
        if self.outcome == "error" or not any(m["role"] == "user" for m in self.history):
            return result
        try:
            got = prompts.parse_summary(await self.llm.complete([
                {"role": "system", "content": prompts.SUMMARY_PROMPT}, {"role": "user", "content": "\n".join(lines)}]))
        except LLMError as e:
            log.warning("No summary: %s", e)
            return result
        if self.outcome in (None, "no_outcome"):
            result["outcome"] = got["outcome"]
        return {**result, "summary": got["summary"], "next_step": got["next_step"]}
