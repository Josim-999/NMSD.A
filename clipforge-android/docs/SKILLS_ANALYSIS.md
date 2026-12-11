# Analysis of the referenced skills/repos and what ClipForge uses from each

| Source | What it is | What ClipForge took |
|---|---|---|
| **danielmiessler/Fabric** | Library of 200+ LLM prompt "patterns" (e.g. `create_video_chapters`, `extract_wisdom`, `youtube_summary`) | Strict output contracts (JSON schema, "no prose"), section-based prompt structure, treating input as data. |
| **adityaarsharma/youtube-marketing-skills** | Claude skills for YouTube marketing (`shorts-from-long`, `hook`, `shorts-playbook`, `repurpose`) | The 5 Shorts clip types (result reveal, pro tip, before/after, common mistake, quick win), "hook in first 1–3 s, no intro", self-contained clips, 25–55 s sweet spot, title < 60 chars, `#shorts` metadata, CTA in last seconds. |
| **agricidaniel/claude-youtube** | Similar YouTube strategy skill set (shorts playbook, 5 hook variants) | Captions "essential", visual change every ~3 s (→ zoom cadence), hook variants (shock, curiosity gap, story-open, problem-agitation, social proof) in the hook-title prompt. |
| **kirbah/mcp-youtube** | Token-efficient YouTube Data API MCP server (TypeScript) | Lean YouTube Data API usage: minimal `part=` fields, quota-aware error messages, only the endpoints needed (`channels.mine`, resumable `videos.insert`). |
| **shipshitdev/library** | Developer-workflow skills (issue → execute → check → PR) | Not video-related; its standards (single-responsibility modules, tests for logic, CI build) shaped the project layout and the GitHub Action. |
| **mcpmarket "youtube-video-analyst"** | Skill that turns a YouTube video/transcript into structured insights | Whole-video analysis first, then per-segment extraction with reasons; summary + content-type classification shown per project. |
| **Anil-matcha/AI-Youtube-Shorts-Generator** | Python: yt-dlp → Whisper → GPT highlight picker → face-centred 9:16 crop → subtitles | Ported virality-criteria ranking (hooks, emotional peaks, opinion bombs, revelations, conflict, quotables, story peaks, practical value), `hook_sentence` + `virality_reason`, 0–100 score, overlap suppression, long-video chunking with overlap, untrusted-transcript guard. |
| **guillaumegay13/youtube-to-viral-clips** | Python/Flask: sliding-window scoring (humor, emotion, surprise, quotability), min score, subtitles | Scoring dimensions, minimum-length/maximum-length validation, keep-best-N after scoring, burned-in word subtitles. |
| **ClipsAI/clipsai** | Python lib: TextTiling topic segmentation for clip boundaries + face/speaker-aware resizer | "Never cut mid-thought / align to topic boundaries" rule; smart reframe with face detection, segment-stable crops (dead-zone + persistence before moving) instead of jittery per-frame tracking. |

## Why the Android app works differently from the Python repos
- The Python tools run Whisper + an LLM over a **text transcript**. ClipForge sends the **video itself** to Gemini
  (free tier), so the AI also sees visual moments (reactions, reveals, demos) — and needs no server.
- FFmpeg/MoviePy rendering is replaced by **Media3 Transformer** with GPU effects + hardware H.264 encoding on the phone.
- PyTorch FaceNet/MediaPipe is replaced by **ML Kit face detection** (on-device, free).
- Captions are drawn with Android's text engine so Arabic/Hindi/CJK shape correctly (ASS/libass not needed).
