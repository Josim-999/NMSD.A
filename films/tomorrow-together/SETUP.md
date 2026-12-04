# Setting up flow-mcp (once, on your own computer)

flow-mcp (https://github.com/GTAI-1/flow-mcp) drives Google Flow through a real Chrome window, so it must run
on your own Mac or Windows PC, which needs to be awake with its screen on. It can't run in a cloud session.

You need: **Node.js 22+**, **Google Chrome**, a **Google account** (50 free Flow credits a day), and
optionally **FFmpeg** for joining clips and mixing music (Mac: `brew install ffmpeg`, Windows:
`winget install Gyan.FFmpeg`).

```bash
# Mac: keep it out of ~/Desktop, ~/Documents and ~/Downloads. Windows: keep it out of OneDrive folders.
cd ~
git clone https://github.com/GTAI-1/flow-mcp.git
cd flow-mcp
npm install
npm run build
npm run login        # sign into Google in the Chrome window that opens, open a Flow project, leave it open
```

Connect it to Claude Code:

```bash
claude mcp add --scope user flow -- node ~/flow-mcp/dist/index.js
```

(Claude Desktop: add `{ "mcpServers": { "flow": { "command": "node", "args": ["/full/path/to/flow-mcp/dist/index.js"] } } }`
to `claude_desktop_config.json`.)

Restart Claude, then follow `FILM.md` from Step 1.

No AI assistant? Run `npm run studio` and open http://127.0.0.1:8787. The Cast, Frames, Shots, Voice and
Cut tabs do the same steps by hand, using the prompts in `FILM.md`.
