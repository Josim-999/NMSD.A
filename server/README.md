# Your own free AI + search server for Video Studio (optional)

The app works without any server: it already writes with free AIs and, since 3.52, researches the live
internet by itself (Google News, Wikipedia, Hacker News, page reader — no key, no account).
This folder is only for owners who want their own AI writer and their own search engine.

## What runs here
- **Ollama**: free open models on your own computer (no limits except your hardware).
- **Open WebUI**: a chat app and an OpenAI-compatible API in front of Ollama.
- **SearXNG**: your own private metasearch engine (the engine behind Perplexica).

## Start (a PC or laptop with Docker, 8 GB RAM or more)
1. `docker compose up -d` in this folder.
2. `docker compose exec ollama ollama pull qwen3:8b` (or `gemma3:4b` on weaker PCs).
3. Open http://localhost:3000, make the admin account, then Settings → Account → create an **API key**.
4. Put the server on the internet for your phone, free and with **no sign-up**:
   `cloudflared tunnel --url http://localhost:3000` prints an https://….trycloudflare.com address
   (the address changes each time it starts). Do the same for SearXNG on port 8888.
5. In the app: Settings → **Live research and your own AI server**: paste the Open WebUI address, the API key
   and `qwen3:8b`, and the SearXNG address.

## Honest limits
- There is no free server that needs no account. Free options all need a sign-up:
  Oracle Cloud Always Free (4 ARM cores, 24 GB RAM, asks for a card), Hugging Face Spaces (free CPU, sleeps when idle).
- On a CPU without a GPU, Ollama needs minutes per script; the app waits 75 s, then uses the free AIs, so it never gets stuck.
- Your server works only while the PC is on. Keep the API key private; never share the tunnel address publicly.
