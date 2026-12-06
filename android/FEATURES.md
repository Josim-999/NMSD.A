# Video Studio: feature ledger (never drop a feature)

Every feature the owner asked for, by version. **A new version keeps all of them and adds the new
request.** `FeatureGuardTest` checks the key ones on every build. If something here truly has to
change, ask the owner first (with options), then update this file and the test in the same commit.

## Owner's standing rules
- Every update continues the previous one: keep all earlier features, add the new one.
- When in doubt, ask the owner with clickable options; otherwise keep both the old and the new behaviour.
- Same cost: free tiers by default; paid only where the owner chose it (premium script studio, own key).
- Target: YouTube monetization, US audience, 50-60 s faceless educational Shorts.
- Facts only: every number and claim is true and sourced. Nothing hallucinated ever reaches the audience: the content gate blocks any script that breaks the rules.
- Never add accessibility, SMS or notification-listener permissions (Play Protect blocks the APK).
- Ship as a signed APK in the chat, same signing key (installs over the last version).
- "Make the video" must never fail or hang, and should finish in about 1-3 minutes without lowering quality (1080p, 30/60 fps stay).
- Keep the app light: no heavy SDKs or libraries that change the Kotlin runtime (the 3.2 Claude SDK added ~10 MB and broke renders). Talk to AI services over plain HTTPS.
- Never decode video or large media while rendering; prepare it before. Pictures are capped to the 1080x1920 frame.
- One render at a time; a failed render retries itself once in safe mode before showing an error.
- One tap makes the whole video. All internet work happens first, in parallel, with time limits; after that the video finishes even offline.
- Speed target: script within ~1 min (see the locked rule below), downloads within 75 s, render on the graphics chip or every CPU core; never lower the quality to go faster.
- FREE FIRST, PAID LAST (3.26, the owner's order; remember always): research and writing use free Gemini keys first, then every free AI raced three at a time, and the paid Gemini key only when all free ones failed, so scripts never stop and credit is barely used. Quality checks are the same for every writer.
- SCRIPT SPEED IS LOCKED (3.19, the owner's order; 3.26: kept by racing the free AIs): on the paid Gemini key a script takes ~35-65 s (measured live on 6 topics). No update may add an AI round, raise a thinking level, lengthen prompts much, or put a slower model or studio (Pro, Claude) in front of gemini-3.8-flash. Before shipping any change to ai/ or Pipeline, run LiveScriptSpeedTest with a key (every topic < 90 s, judge poll + verdict kept, gate passed).
- A started script always finishes: switching apps, locking the phone or swiping the app away never loses it.
- Every frame must look exactly the same whichever way it is rendered (GPU, parallel CPU, safe mode).

## Script
| Feature | Since | Where |
|---|---|---|
| Gemini research with Google Search, then script | 1.0 | `work/Pipeline.writeScript`, `ai/Prompts.research` |
| Gemini model auto-switch (Flash, Flash-Lite, Pro, Gemma), daily reset retry job | 1.5 / 1.9 | `ai/Gemini.kt` |
| 10 free backup AIs with instant switching (Z.ai, NVIDIA, Groq, Alibaba, Mistral, OpenRouter, SiliconFlow, Cloudflare, Pollinations) | 2.0 / 2.1 | `ai/BackupAi.kt` |
| Built-in writer (no AI): saves a draft only, NEVER made into a video (owner decision 3.9: "use Gemini premium"); the AI retries by itself | 2.2 / 3.9 | `ai/BuiltInWriter.kt`, Pipeline |
| Playbook: hook formulas, 5 hook options scored, re-hooks, banned clichés, comment trigger | 2.7 | `ai/Prompts.kt` |
| Quality gate 0-100 with one targeted rewrite | 2.7 | `ai/ScriptCheck.kt` |
| 50-60 s (50/55/60, default 60), 140-160 words, AI lengthening + ending hold (no pasted Wikipedia sentences since 3.9) | 2.9 / 3.9 | `Prompts.wordRange`, `Pipeline.ensureLength` |
| Micro-payoffs, loop ending (a complete last sentence that leads back to the hook since 3.9), format templates, FACTS ONLY with on-phone number check | 3.0 | `Prompts`, `ScriptCheck` |
| Your own take, emphasis words, titles of 4-6 words, 3-5 hashtags | 1.7 | `Prompts` |
| YouTube rules: advertiser-friendly, honest titles, careful health/finance, disclaimers | 1.8 | `Prompts`, YouTube check |
| Premium script studio: Claude Opus 5.5 (or Sonnet 5.5) live web research, writer, editor and fact-checker | 3.2 | `ai/ClaudeStudio.kt` |

## Visuals and motion
| Feature | Since | Where |
|---|---|---|
| Hook readable on frame 1, then hook intro effects for 5 s (sunburst, flash, glitch, confetti, sticker, stripe wipe) | 1.7 / 2.4 | `ScenePainter.hookBackdrop/hookOverlay` |
| 14 style families (soft light, grid, aurora, liquid glass, paper sketch, kinetic type + 3.14: blueprint, synthwave, newsprint, chalkboard, cinema, minimal light, comic pop, tech HUD) x 4 captions x 4 transitions = 224 looks | 1.7-2.3 / 3.14 | `render/Look.kt`, `ScenePainter.styleBackground` |
| 8+ palettes, "Auto" palette rotation | 1.6 / 3.1 | `Palettes` |
| Look rotation: every family in 14 videos (least recently used first), no look repeated in 16 | 3.1 / 3.14 | `Look.pickFresh`, Settings `styleHistory` |
| Motion library: 115 techniques (20 entrances, 21 transitions, 15 hits, 12 motifs, 11 overlays, 10 cameras, 8 caption styles, 12 data graphics), no back-to-back repeats | 3.1 | `render/MotionPlan.kt` |
| Scenes: hook, stat, list, steps, compare, emoji, question, photo, logo, chart (bars/donut/line), timeline, quote, tier, document, map, outro, kinetic | 1.0-3.1 | `ScenePainter` |
| Visual change every ~2 s, cut-ins, slideshows, seamless loop | 1.7 | `ScenePainter` |
| Safe zones (graphics 300-1150 px, captions clear of the right-side buttons) | 1.4 / 3.0 | `ScenePainter` constants |
| 12 fps handmade option (always on in paper sketch), 60 fps option | 3.0 / 1.4 | Settings |
| Animated emoji (Lottie), pop-out photos (ML Kit), display fonts | 1.9 | `render/*` |

## Pictures, clips and logos
| Feature | Since | Where |
|---|---|---|
| Pictures matched to the script: Pexels/Pixabay video, Wikipedia, Openverse, Commons, NASA, The Met; relevance filter; credits | 1.6 / 2.8 | `ai/MediaFinder.kt`, `ai/Stock.kt` |
| Verified logos only (Simple Icons, Wikidata, confirmed site icon), logo scenes and logo badges | 1.6 / 2.8 | `MediaFinder.logo` |
| Brand spotter: brand names the script forgot still get their logo | 3.3 | `ai/BrandSpotter.kt` |
| Matching picture or clip behind every talking scene (toned into the look) | 3.3 | `ScenePainter.backdrop`, Settings `backdrops` |
| Bigger logo badge; overlays never cover it | 3.3 | `ScenePainter.badge` |

## Voice and sound
| Feature | Since | Where |
|---|---|---|
| Edge TTS (default rate +0%), length-fit re-record within 50-60 s, ending hold | 2.3 / 2.9 | `voice/*`, Pipeline |
| Gemini voice (on by default since 3.21). The device TTS fallback was removed in 3.21 at the owner's request ("never robotic"): when no natural voice answers, the video is re-made by itself later | 3.0 / 3.21 | `voice/GeminiTts.kt` |
| Music on the phone by mood, ducking, SFX (pops, hits, risers, whooshes, clicks, paper, drops, heartbeat), -14 LUFS | 1.4-3.0 | `render/AudioMix.kt` |

## Posting
| Feature | Since | Where |
|---|---|---|
| Post to all apps one after another (TikTok, Instagram, YouTube, Facebook, X, Threads, LinkedIn, WhatsApp) | 1.2 | upload |
| Per-app captions and hashtags (5 max on TikTok/Instagram), copied as each app opens | 2.5 | `upload/Captions.kt` |
| YouTube direct upload, made-for-kids and paid-promotion flags, YouTube check, monetization guide | 1.2 / 1.8 | upload, Settings |
| US time-zone scheduling (publishAt, works with the phone offline) | 1.9 | upload |

## Speed
| Feature | Since | Where |
|---|---|---|
| Frame drawing ~2.5x faster (half-size smooth backgrounds, baked vignette and grain, no offscreen layer for opaque scenes) | 3.3 | `ScenePainter` |
| Drawing and encoding run on two threads at once | 3.3 | `render/VideoRenderer.kt` |
| Pictures, clips and logos download in parallel (6 at once) | 3.3 | `work/Pipeline.kt` |
| Clips are decoded once, before rendering and in parallel, into JPEG frames (never during drawing); frame timeout 240 s with the frame number | 3.4 | `SceneMedia.Clip.prepare`, `VideoRenderer` |
| One render at a time across the phone (others wait in line and keep preparing); at most 2 clips decoded at once | 3.5 | `render/RenderGate.kt`, Pipeline |
| Clips: smallest file that is sharp enough (~540 px), frames read in one pass on Android 9+, 3 s ping-pong | 3.5 | `ai/Stock.kt`, `MediaFinder.pixabayVideo`, `SceneMedia.Clip` |
| Clips must match the scene's words (Pixabay tags, Pexels page name), like photos | 3.5 | `Stock.pexelsVideo`, `MediaFinder.pixabayVideo` |
| Claude premium studio over plain HTTPS (SDK removed: app back to ~14 MB, Kotlin runtime back to 1.9) | 3.6 | `ai/ClaudeStudio.kt` |
| Memory-safe renders: largeHeap, pictures capped to the frame (`MediaLoad.fit`), 2 frame buffers, reused canvases | 3.6 | `render/MediaLoad.kt`, `VideoRenderer` |
| Automatic safe-mode retry (fresh painter, one thread, same quality) before any render error | 3.6 | `Pipeline.render` |
| Every build renders a full 60 s video frame by frame on two threads (classic and glass) and checks frame times | 3.6 | `RenderSafetyTest` |
| Total making time shown in the log ("whole video 1 min 52 s") | 3.6 | `Pipeline.render` |
| One tap: New video goes from script straight to the finished video (Settings toggle, on) | 3.7 | `NewVideoScreen`, Settings `autoMake` |
| Online step first, all in parallel with a 75 s limit (voice + pictures + clips + logos + animated emoji); then everything works offline | 3.7 | `Pipeline.render`, `GATHER_LIMIT_MS` |
| Script step time limit 150 s; slow AI services skipped and rested 20 min; then the built-in writer | 3.7 | `Pipeline.scriptReply`, `BackupAi` |
| GPU rendering (Android 10+): hardware canvas into a texture, exact 1/fps timestamps, content check, automatic CPU fallback | 3.7 | `VideoRenderer.GpuFrames`, `RenderMode` |
| Network call limits: free AIs 55 s, Gemini 100 s, pictures 30 s, stock clips 45 s; pop-out cutouts 15 s | 3.7 | ai/*, `Cutout` |
| Crash guard: a GPU render that never finished switches that phone to CPU rendering automatically | 3.7 | Settings `gpuAttempt`, Pipeline |
| Parallel CPU rendering: up to 4 painters (one per two cores, by memory), frame i on painter i % n, pixel-identical frames, ~3x faster | 3.8 | `VideoRenderer` PARALLEL, `Pipeline.parallelWorkers`, `ParallelRenderTest` |
| Shared pictures counted per painter: freed only when no painter needs them | 3.8 | `SceneMedia.Lazy` |
| Audio mix + AAC encoding run alongside the frames (video waits in memory until the audio track is ready) | 3.8 | `VideoRenderer.render/startMuxer` |
| Encoder unpaced (KEY_PRIORITY non-realtime + KEY_OPERATING_RATE), with its own fallback level so quality settings stay | 3.8 | `VideoRenderer.videoFormat` |
| Live render speed: "about 40 s left" on the progress line | 3.8 | `Pipeline.render` |
| Gemini premium studio: best Gemini Pro on the key (Flash backup), live Google Search research, writer, editor/fact-checker | 3.9 | `ai/GeminiStudio.kt`, Settings `geminiPremium` |
| Content gate before every render: no built-in script, no cut-off cards (questions and sentences count as complete), complete last line, no repeats, never off-topic (stems + title; softer drift is editor advice), no encyclopedia/company-bio sentences, only sourced numbers | 3.9 / 3.10 | `ai/ContentGate.kt`, Pipeline |
| Stricter writing rules in every prompt (topic, story, grammar, complete phrases, no repeats, stat only for quantities, filmable query) | 3.9 | `Prompts`, `ClaudeStudio` |
| Pictures: the script's own filmable search, else (3.13) the video's main topic checked by Gemini; never words guessed from a line; Gemini looks at every picture and clip and rejects unrelated ones | 3.9 | `MediaFinder.isAbstract`, `ai/VisionCheck.kt` |
| Years never count up on screen; every text colour checked for WCAG 4.5:1 contrast | 3.9 | `ScenePainter.stat/readable` |
| Acronyms spelled for the voice (RLHF -> R-L-H-F) | 3.9 | `voice/Speech.kt` |
| Self-repair: "Make the video" fixes a failing script by itself (premium editor, then any AI with quota) before rendering | 3.10 | `Pipeline.fixScript`, `Pipeline.render` |
| Gemini key tier detection: a free-tier quota error explains billing (a Gemini Advanced subscription does not cover the API) in the log and Settings | 3.10 | `Gemini.quotaInfo/keyOnFreeTier/BILLING_HELP` |
| Premium chain ranks newer Gemini families (e.g. omni) above numbered ones | 3.10 | `Gemini.premiumChain` |
| Settings → "Test my Gemini key": one request to the best Pro model; shows the model, or Google's exact reason, free-tier status and the key's project number | 3.11 | `Gemini.test/quotaDetail`, `SettingsScreen` |
| Gemini premium quality: research 0.2, writer 0.75, editor 0.35 temperature; a new key clears old quota marks | 3.11 | `GeminiStudio`, `Settings.geminiKey` |
| Gemini model order like the original app: the Settings models first (gemini-3.8-flash with Google Search), then (3.25, owner's choice for the speed lock) fast Flash models before any Pro, newest generation first within each, named preview families last | 3.12 / 3.25 | `Gemini.premiumChain`, `GeminiStudio(preferred)` |
| Logos: every candidate (Simple Icons, Wikidata, site icon) is looked at by Gemini and must be the brand's official logo; rejected ones move to the next source; offline only exact Simple Icons or website-confirmed Wikidata pass; no blurry icons (site icons >=128 px, Wikidata >=200 px) | 3.13 | `MediaFinder.logo(verify)`, `VisionCheck.isOfficialLogo` |
| Brand spotter: everyday-word brands (Apple, Amazon, Meta...) only when the topic is about them | 3.13 | `BrandSpotter.mark(context)` |
| More relevant pictures (aim 5-10): 3-5 photo scenes of the main topic's real subjects with Wikipedia titles; talking scenes without a search get a checked picture of the main topic; long scenes get a second picture; the outro gets a background too | 3.13 | `Prompts`, `Pipeline`, `ScenePainter.BACKDROP_TYPES` |
| Script step: the proven path (Gemini research + free AI chain, as before 3.9) always gets its own full time; a key known to be free-tier skips the premium studio | 3.14 | `Pipeline.writeScript` |
| One video = one story: story arc, the viewer as judge mid-video, one concrete takeaway; new "judge" format (both sides, evidence, you decide) | 3.15 | `Prompts` |
| Verdict ending: the closing question with two opposite A/B answer cards and "Comment A or B" | 3.15 | `Prompts` verdict, `Pipeline.applyScript`, `ScenePainter.verdictOutro` |
| 3D split screen: info card (pictures, text, motion graphics) on top, live 3D animation below (11 shots since 3.16: globe, network, coins, DNA, 3D bars, blocks, torus, crystal, orbit cubes, gyroscope), picked from each scene's words; Canvas engine, no library | 3.15 | `render/Scene3D.kt`, `ScenePainter.split3dPanel`, Settings `split3dMode` (always by default since 3.16 / mix / off) |
| Faster script: Gemini Flash (Settings model) answers first with backups ready, and the premium editor pass runs only when the draft fails a check | 3.15 | `Pipeline.scriptReply/studioScript` |
| Fast script step: Gemini thinking set per step (all steps "low" since 3.18: measured 17-19 s vs 34-90 s at the default and 61 s at "medium", same quality; Gemini 3+ thinkingLevel, 2.5 Flash budget, automatic retry without it); one editor pass only for real problems (score < 80 or a hard rule), soft advice rides along; one fix round at most; Claude research/editor at medium effort; time per step in the log | 3.16 | `Gemini.thinkingConfig`, `GeminiStudio`, `Pipeline.studioScript` |
| 3D in every video by default (old "every other" setting moved once), 3D choice on the New video screen, bigger 3D half | 3.16 | Settings `split3dMode`, `NewVideoScreen`, `ScenePainter.SPLIT_*` |
| 3D text shot: the hook's key word, the stat's number and "?" extruded in 3D, swinging with orbiting cubes | 3.16 | `Scene3D` shot 10, `ScenePainter.label3d` |
| Mid-video judge poll: a question scene with two answers shows A/B cards ("You be the judge"); hook, re-hook and comment-question rules in the prompt | 3.16 | `ScenePainter.abCards`, `Prompts` |
| Audience is the judge in EVERY video: the prompt requires the mid-video A/B poll, the verdict and a fair-trial structure (evidence for A, then B); if the AI leaves one out, the app builds it from the script's own question (A/B from "X or Y?", else Yes/No; picture, logo and data scenes never change); editors are told what is missing | 3.17 | `ai/JudgeMode.kt`, `Pipeline.applyScript`, `ContentGate.advice`, `Prompts` |
| Speed measured on the owner's paid key with the app's real prompts: research 19 s + script 17 s on gemini-3.8-flash (was up to 90 s + 61 s); Pro (39-46 s) stays a backup only | 3.18 | `Gemini.thinkingConfig`, `GeminiStudio` |
| Script speed locked (35-64 s live on 6 topics): repeats removed instantly (no AI round), within 10% of the length is enough, editor only for hard rules, a missing judge poll/verdict or a weak draft inside 60 s, 60 s per Gemini call then the next model, lighter research sheet, Gemini studio before Claude; `LiveScriptSpeedTest` (needs LIVE_GEMINI_KEY) fails above 90 s or without the judge structure | 3.19 | `ContentGate.dropRepeats`, `Pipeline`, `Gemini(callTimeoutSec)`, `LiveScriptSpeedTest` |
| Script finishes when the app is closed: a resume job (Android JobScheduler, ~90 s) finishes a script whose app was swiped away or killed, with the same rules, and notifies; one-tap "Allow background work" (battery saver exemption) on New video | 3.19 | `BackgroundJob.scheduleResume`, `Jobs.start`, `BackgroundWorkCard` |
| Split screen in exact halves: top half the scene at full size and full width (pictures, text, motion graphics), bottom half a 3D stage clear of YouTube's buttons, captions on the seam; the logo badge moves onto the 3D logo coin | 3.20 | `ScenePainter.SPLIT_*`, `split3dPanel` |
| Relevant 3D only (owner's rule): each scene's shot comes from its own words, logo and numbers: official logo on a 3D coin, 3D number, real chart values, coins, phone, crowd, trend up/down, clock, padlock, skyline, light bulb, rocket, globe, network, scales of justice for the judge poll and verdict; otherwise the scene's key word in 3D. Torus, gyroscope, crystal and orbit cubes only when the words name them; never filler. Subject shots never repeat back to back | 3.20 | `Scene3D.pick/matches`, shots 11-21 |
| Natural human voices only (owner's rule): the Gemini voice is on by default (newest gemini-3.8-flash-tts first, style passed as speechMetadata so the text is read word for word, WAV replies unwrapped), and there are 22 narrator voices from Gemini's voice library (storytellers, podcasters, radio hosts; the earlier 8 kept). Then Microsoft's Multilingual neural voices, then the chosen one, each twice. Never the phone's robotic voice: no natural voice means the video is recorded again by itself after 5, 10, 20... minutes (background job, even with the app closed) | 3.21 | `voice/GeminiTts.kt`, `Voices.natural`, `Pipeline`, `BackgroundJob.KIND_VIDEO` |
| AI and digital 3D library (16 more shots): neural network, AI chip, server racks, cloud, robot, chat, laptop with code, signal, blockchain, vision eye, VR headset, battery, search, gears, quantum Bloch sphere, data stream; each from its own words. Plain "AI" lines rotate through the AI family from a per-video start; every scene takes a relevant shot not used yet in the video | 3.21 | `Scene3D` shots 22-37, `Scene3D.pickFresh` |
| Zach D Films-style bottom half (free): a real 3D-rendered animation clip per scene, searched from the planned shot's subject (Pixabay animation category, then Pexels "3d animation", free keys), checked by Gemini against the line, decoded before rendering (960 px cap, 36 frames), cover-cropped with a slow push-in and a cinematic grade; exact shots (logo coin, judge scales, chart values, list blocks, numbers) keep the built-in 3D. Without a good clip: the built-in 3D with bokeh, a contact shadow, a slow dolly-in and a vignette. Settings toggle (on) | 3.22 | `Scene3D.planShots/STAGE_SEARCH`, `Pipeline` stage clips, `ScenePainter.split3dPanel(stage)`, Settings `stageClips` |
| Every OpenAI-compatible free provider from awesome-free-llm-apis (freellm.net, Nov 2026) as a backup script writer: 12 more (LLM7.io and OVHcloud keyless, ModelScope, OpenCode Zen, Gonka, Ollama Cloud, Kilo Code, Cohere, Agnes, Grok, Chutes, Glhf), 21 in all; newer best models on the old ones (Kimi K2.6, GLM-5.3, Nemotron 3 Ultra, DeepSeek V4.1); strongest writers first; key rows in Settings. The paid Gemini key still writes first (speed lock) | 3.23 | `BackupAi.all`, Settings keys, `SettingsScreen` |
| 3D variety engine: every scene's 3D gets its own material (solid, glass, wireframe, chrome, clay, hologram, toon, neon), camera move (orbit, dolly, crane, Dutch tilt, whip zoom, parallax, top-down, macro), stage (grid, studio, starfield, light rays, pedestal, dust, mirror floor, hex) and entrance (rise, pop, spin, drop, slide, materialize): 3,072 looks per subject; consecutive scenes share none of the four; the last 240 looks across videos are never reused. 12 new subjects (brain, heart, car, airplane, house, trophy, pie chart from real numbers, hourglass, shield-check, target, envelope, map pin): 50 in all, each from its own words | 3.24 | `render/StageLooks.kt`, `Scene3D.material` + shots 38-49, `ScenePainter.stageBackdrop/stageCamera/stageEntrance`, Settings `stageHistory` |
| Latest AI as examples (owner's rule): research lists the newest model/product of each AI company in the topic (with date and source); writers must name the newest version, older ones only for a past moment with its date | 3.24 | `Prompts.research/script`, `ClaudeStudio` |
| 2,048 named 3D styles used at the right moment: + 8 lighting moods (neutral, golden hour, moonlight, magenta neon, sunset, emerald, noir, fire) and 4 motions (steady, float, breathe, sway) on top of material and stage; each scene's moment (hook, numbers, good news, bad news, AI/tech, people/nature, judge, ending) picks from the styles that fit it (hook bold, numbers clean, good news warm, bad news noir, AI hologram...); neighbours never share material, camera, stage, entrance or light; 98,304 looks per subject | 3.25 | `StageLooks.mood/plan`, `ScenePainter.stageLight/stageMotion` |
| Never the same animation twice in a video: a scene whose best shot is already used takes the next most relevant unused one (related shots, the AI family, the video's topic, then any unused shot); judge poll keeps the scales, the ending gets a target or trophy; a second brand keeps its official logo badge on top | 3.25 | `Scene3D.planShots/alternatives/FALLBACK` |
| AI, tech and ICT styles: glitch and x-ray materials; circuit board, code rain, data tunnel, HUD rings and blueprint stages; cyber cyan and matrix green light; AI/tech scenes pick these first: 5,200 named styles in all | 3.25 | `StageLooks`, `Scene3D` materials 8-9, `ScenePainter.stageBackdrop` 8-12 |
| Latest-AI research stays fast: only for an AI company the topic names, at most two, inside the searches already made (an all-companies version made research 100+ s) | 3.25 | `Prompts.research`, `ClaudeStudio` |
| Free first, paid last (owner's rule): free Gemini keys (projects without billing; same models and Google Search; several keys rotate, each tracked apart from the paid key) for research and writing; then all free AIs raced three at a time (first usable script wins, so not slower), each rotating through up to 6-10 of its models; the paid Gemini key only as the last resort; paid studios and editors only when "Free AIs first" is off | 3.26 | `Pipeline.freeGemini/scriptReply/fixScript`, `BackupAi.race`, `Gemini(scope)`, Settings `geminiFreeKeys`, `freeFirst` |
| 5 more free providers (Cerebras, SambaNova, Hugging Face, GitHub Models, Scaleway): 26 in all, hundreds of free models in rotation; LLM7 and Pollinations now need their free key (tested: keyless access ended) | 3.26 | `BackupAi.all` |
| The ending's question card never repeats the mid-video poll card (it asks for the final verdict instead), so the content gate passes first time | 3.26 | `JudgeMode.distinctEnding`, `Pipeline.applyScript` |
| 3D character doing a task (the trending character-led explainer style): a clean mannequin with real limbs and 12 actions (walking, running, typing at a desk, thinking, presenting a chart, lifting a box, celebrating, phone, waving, shrugging, reading, detective), each from the scene's words, with a small priority boost; works with every material, camera and stage | 3.27 | `Scene3D.character`, shots 50-61 |
| A logo for every company and tool: every brand a line names is found (not just the first), the script lists them all ("brands"), ~60 more AI/tech tools known, AI tool names that are everyday words (Claude, Gemini, Copilot...) count in tech videos even at the start of a sentence; extra logos pop in as a row of logo tiles; the logo badge now shows in the split screen (it was above the frame) | 3.27 | `BrandSpotter.mark/findAll`, `Scene.brands`, `Pipeline` logo task, `ScenePainter.badge/logoRow` |
| 15-20 relevant pictures a video: the hook gets a picture, timeline and tier scenes get backdrops, a new picture about every 1.5-2 s (talking scenes up to 3, photo scenes up to 4), 5-8 photo scenes in the script; picture and logo checks use the free Gemini keys first | 3.27 | `Pipeline` pictures, `VisionCheck(freeKeys)`, `Prompts` |
| Connected accounts (no keys): Sign in / Install buttons for Instagram, the Facebook Page and TikTok, "I'm signed in" marks, the owner's Page and account names; Facebook posts go to the PAGE through Meta Business Suite (page picked there), with the option to post Instagram from the Page too; posting hints name the Page and accounts | 3.28 | `Share` facebook_page / `mainFor` / `hintFor` / `openApp`, `SettingsScreen` |
| Auto-post like posting services (owner's choice): Upload-Post is the approved app, so no developer account; one key, Connect accounts opens its one-click sign-in page for Instagram, Facebook and TikTok, Check shows what is connected and lists the Facebook Pages to choose from, and "Upload directly" sends the finished video file to the chosen networks (Page id included) as a background job | 3.28 | `upload/AutoPost.kt`, Settings auto-post, `ProjectScreen` Upload directly |
| Automatic upload first (owner: "like YouTube, no app opens"): the video screen starts with "Upload automatically": before setup, the one-time Upload-Post setup right there (account, key, one-click Connect accounts, Check, Facebook Page, networks); after it, one button uploads to YouTube (direct upload when signed in, else Upload-Post), Instagram, the Facebook Page and TikTok as a background job, results shown per network; "Or post in each app yourself" stays below | 3.29 | `ProjectScreen` automatic upload + `AutoPostSetup`, `AutoPost.PLATFORMS` with YouTube |
| 15-20 pictures for real (3.30): every picture-half scene fills its slots (one per ~1.9 s) through a ladder (own search, Wikipedia article photos via media-list, each named company, topic, topic article), 429 retry, 8 downloads at once, picture check kept, optional Pollinations illustration for idea scenes only | 3.30 | `Pipeline` gather `fill`/`slots`, `MediaFinder.articleImages`/`gallery`/`findArticle`/`illustration` |
| Multi-language (3.30, on by default): YouTube localizations (translated title + description, 8 languages by default, chosen in Settings) and subtitle tracks viewers pick (English + 5), one free-first AI call after the video; Meta AI voice translation tip for Facebook/Instagram | 3.30 | `ai/Translate`, `YouTube.upload(localizations)`/`addCaption`, `Pipeline.translations`/`addSubtitles`, Settings multi-language |
| Reels tactics from the owner's reference page (3.30): delayed reveal (rule of three, twist at 70-80%, reaction line) and a teaser first line on Instagram/Facebook/TikTok | 3.30 | `Prompts` DELAYED REVEAL + `teaser`, `Project.teaser`, `Captions.forPlatform` |
| Pictures that really differ (3.31 fix for "only 1-2 pictures"): the Pexels search took result 0 every time, so a 4-picture scene showed the SAME photo 4 times; now 30 results, a photo already used is skipped, and a byte-level check (MD5) never lets any source repeat a picture; the colour wash over background pictures lightened (was 65-90 % opaque) so pictures actually show | 3.31 | `Stock.pexelsPhoto(claim)`, `MediaFinder`, `Pipeline.seenPictures/pictureKey`, `ScenePainter.BACKDROP_SCRIM` |
| Fun Video Studio (3.31): a second app (own name, id com.funvideostudio.app, own signing key) built from the same code with every Video Studio feature and every free AI tool; Video Studio is unchanged (same id, key and updates) | 3.31 | `build.gradle.kts` flavors studio/fun, `BuildConfig.FUN/APP_NAME/APP_SCHEME` |
| Funny skit format from the owner's reference reels (Laugh & Repeat): type a topic only; 2-3 characters in one everyday place, a stop-scrolling first line, setup, ONE twist at 60-75 %, reaction, laughing ending; white header banner with 😂😂, word captions, "Moments later..." card; teaser caption + #ComedySketch #FunnyReels + country tags; clean jokes; the writer's answer is repaired, never fails; picker "Funny skit 😂 / Explainer" on the New video screen (Explainer keeps everything as before) | 3.31 | `ai/FunSkit`, `Pipeline.writeFunScript`, `NewVideoScreen` format, `Project.format/cast/header` |
| 3D cartoon characters acting the skit in the bottom half (round white heads, bold outlines, shirts, 13 poses, talking mouths, blinking, tears, laughing ending) in a 3D room that matches the place; matching pictures (15-20) in the top half | 3.31 (in funny skits replaced by the full-screen 2D cartoon in 3.32, owner's request; the code stays) | `Scene3D.skit/toon`, `ScenePainter.skitRoom/headerBanner/momentsLater/laughTop` |
| Every character has their own natural voice (Microsoft neural voices, different per character, kids and older people get fitting voices); never the robotic voice | 3.31 | `voice/CastVoices` |
| Dubbed languages viewers can switch (owner: "like the Facebook page"): after the video, each language in Settings → Languages is spoken by the same characters' multilingual voices with the same music; one video with an audio track per language, plus each language's soundtrack and subtitles to add in YouTube Studio / Meta Business Suite; Dub button on the video screen | 3.31 | `work/Dub`, `VideoRenderer.addAudioTracks/decodeAudio`, `Pipeline.dub`, `ProjectScreen.LanguagesSection`, Settings `dubAudio` |
| Funny skits are one full-screen 2D cartoon (owner: "full screen, 2D, characters talking, exactly like the reference reels; forget the pictures and the 3D section"): an everyday place in bold outlines (all 18 places drawn), round white-headed characters with hair, faces, dot eyes, brows and flat clothes, kids and older people; no picture search, logo search or 3D stage for skits (faster) | 3.32 | `render/Toon2D`, `ScenePainter.drawSkit`, `Pipeline` (fun skips pictures/logos/3D) |
| Character animation from the owner's three skills (Lemo-Opuscar rigs, PixelFX acting, Video Shotcraft shots), re-made for Android: spring-damped poses (forearms lag and overshoot), anticipation and landing on a jump, breathing and sway per character, lip-sync from the voice's word timings, blinking, eyes and bodies turned to whoever speaks, a hand beat and nod on each word, 16 poses; listeners react (lean back, smile) | 3.32 | `Toon2D.livePose/mouthOpen/facing/POSES` |
| Comedy camera and marks: wide two-shot setup, close-ups on punch lines and reactions, a crash zoom with a 3-frame impact frame and a decaying shake on the twist, a shaking wide shot on the laughing ending; !, ?, sweat drops, anger vein, tears, sparkles, music notes, HA HA pops; header banner, Moments-later card and yellow word captions on the floor | 3.32 | `Toon2D.camera/shake/impactFrame/marks/haPops`, `ScenePainter.FUN_CAPTION_Y` |
| Styles from the owner's two Facebook pages (read from their public page data; the videos themselves could not be opened here): Stickman Laughs (English: curiosity-question titles, everyday/strange situations with a silly reason, a prison series, #StickmanComedy tags) and SHOTS pro (desi Hindi: husband-wife, in-laws, boss and leave, school, neta; Hinglish titles with 😁🫣, "Tag your friends") | 3.33 | `FunSkit.ENGLISH/DESI`, `Project.isDesi` |
| Desi Hindi skits: "Skit language: English / Desi Hindi" on the New video screen; lines in Devanagari read by natural Hindi voices (Madhur, Swara, then multilingual voices), Hindi captions, Hinglish titles | 3.33 | `NewVideoScreen`, Settings `skitLanguage`, `CastVoices` MALE_HI/FEMALE_HI, `EdgeTts` xml:lang from the voice |
| Stickman look (like Stickman Laughs): "Characters: Cartoon / Stickman"; new places: a jail cell with bars in front of the prisoner, and a desi wedding (mandap, marigolds, fairy lights) | 3.33 | `Toon2D(stick)`, `Toon2D.jailBars`, Settings `skitLook`, `Project.toon` |
| Comedy sound effects made by the app (no one else's recordings): record scratch + hit on the twist, cartoon boing on a shock, sad "wah wah wah" after a facepalm or tears, pops on ? and sparkles, an audience laughing on the ending, a whoosh only on the time jump; the same in every dubbed language | 3.33 | `AudioMix.addBoing/addScratch/addWah/addLaughs`, `Toon2D.sounds`, `Pipeline`, `Dub` |
