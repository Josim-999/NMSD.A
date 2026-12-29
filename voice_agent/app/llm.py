"""Streaming client for any OpenAI-compatible chat API."""
import asyncio
import json

import httpx

from . import config


class LLMError(Exception):
    pass


class LLM:
    def __init__(self):
        self._http = httpx.AsyncClient(timeout=httpx.Timeout(20, connect=5))

    def _request(self, messages, stream, max_tokens):
        body = {"model": config.LLM_MODEL, "messages": messages, "stream": stream,
                "max_tokens": max_tokens, "temperature": 0.6}
        if "gpt-oss" in config.LLM_MODEL:
            body["reasoning_effort"] = "low"  # it thinks before talking: keep that short
        elif config.LLM_PROVIDER in ("gemini", "ollama"):
            body["reasoning_effort"] = "low" if config.LLM_PROVIDER == "gemini" else "none"
        headers = {"Authorization": f"Bearer {config.LLM_API_KEY}"} if config.LLM_API_KEY else {}
        return self._http.build_request("POST", f"{config.LLM_BASE_URL}/chat/completions",
                                        json=body, headers=headers)

    async def _send(self, messages, stream, max_tokens):
        """Send, retrying once on a rate limit, a server error or a lost connection."""
        problem = config.llm_problem()
        if problem:
            raise LLMError(problem)
        for attempt in (0, 1):
            try:
                r = await self._http.send(self._request(messages, stream, max_tokens), stream=True)
            except httpx.HTTPError as e:
                error = LLMError(f"Cannot reach the LLM: {e!r}")
            else:
                if r.status_code == 200:
                    return r
                text = (await r.aread()).decode(errors="replace")[:300]
                await r.aclose()
                error = LLMError(f"LLM returned HTTP {r.status_code}: {text}")
                if r.status_code != 429 and r.status_code < 500:
                    raise error
            if attempt == 0:
                await asyncio.sleep(0.7)
        raise error

    async def stream(self, messages, max_tokens=600):
        r = await self._send(messages, True, max_tokens)
        try:
            async for line in r.aiter_lines():
                if not line.startswith("data:"):
                    continue
                data = line[5:].strip()
                if data == "[DONE]":
                    return
                choices = json.loads(data).get("choices") or [{}]
                piece = (choices[0].get("delta") or {}).get("content")
                if piece:
                    yield piece
        except (httpx.HTTPError, json.JSONDecodeError) as e:
            raise LLMError(f"LLM stream broke: {e!r}") from e
        finally:
            await r.aclose()

    async def complete(self, messages, max_tokens=900):
        r = await self._send(messages, False, max_tokens)
        try:
            await r.aread()
            return r.json()["choices"][0]["message"]["content"] or ""
        except (httpx.HTTPError, ValueError, KeyError, IndexError) as e:
            raise LLMError(f"Bad LLM answer: {e!r}") from e
        finally:
            await r.aclose()
