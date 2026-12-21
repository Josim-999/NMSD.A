# Video Studio: master prompt (state at version 3.52)

The full app (every feature up to 3.52) lives in this repository:
**github.com/Josim-999/NMSD.A**, branch **`ccr-48b99180-tgx8af`**.
A prompt alone cannot rebuild the app exactly the same. The code in this branch *is* the app. So the master prompt below
tells a new Claude Code session to continue from this code, with all the rules, so nothing is lost.

## Before you start a new session

1. Open Claude Code on the web (claude.ai/code) with the repository **Josim-999/NMSD.A**.
2. Keep your two signing files somewhere safe: `videostudio-release.jks` and `signing-info.txt`.
   - Without them, a new APK will **not** install over the app on your phone.
   - Never put them in the repository or post them anywhere.
3. In the new session, paste the prompt below, then **attach `videostudio-release.jks`** (and your `VideoStudio-keys.txt` if you want your keys built in) and **type the password from
   `signing-info.txt`** in the same message.

## The master prompt (copy everything in the box)

```text
You are continuing my Android app "Video Studio" exactly from where it stopped (version 3.52). Do not start over.

REPOSITORY AND BRANCH
- Repo: Josim-999/NMSD.A. Check out branch ccr-48b99180-tgx8af (git fetch origin ccr-48b99180-tgx8af) and work on it.
  This branch has every feature up to 3.52. If it was merged into main, continue from the newest commit that contains
  "3.52" in android/app/build.gradle.kts (versionName).
- Read these first, in this order: CLAUDE.md, android/FEATURES.md (the feature ledger), README.md (the history of every
  version, newest first), MASTER_PROMPT.md (this file).

SIGNING (updates must install over my phone's app)
- I attached videostudio-release.jks and typed its password. Save the .jks in your scratchpad (never in the repo) and
  create android/keystore.properties (it is git-ignored) with:
    store.file=<absolute path of the .jks>
    store.password=<password>
    key.alias=videostudio
    key.password=<same password>
- Every release APK's signer SHA-256 must be 2b18af1117d2e064e5c52e4c4272cb9471658ec4ea3804a4e46432c4f60d6c14
  (the build checks this). If I did not attach the key, stop and ask me for it before building any APK.

MY STANDING RULES (never break them)
1. Never drop a feature. Every update keeps everything in FEATURES.md and adds the new request. FeatureGuardTest must pass.
   If a ledger item truly has to change, ask me first with clickable options.
2. When my request is unclear, ask with clickable options; otherwise keep the old behaviour and add the new one.
3. Facts only: no invented numbers, names or claims in scripts. The content gate must stay strict.
4. Keep the cost the same, except paid options I chose (my paid Gemini key; Claude key if I add one).
5. Never add accessibility, SMS or notification-listener permissions.
6. Keep the APK light (about 14-16 MB, now 13.7 MB): no heavy SDKs, no libraries that pull a newer Kotlin runtime;
   call AI services over plain HTTPS with OkHttp.
7. Renders must never fail or hang: keep RenderSafetyTest and ParallelRenderTest passing, never decode media during
   rendering, pictures capped with MediaLoad.fit, one render at a time, safe-mode retry before any error.
8. Never put my API keys in code, the repo or the APK; they go in the app's Settings only.
9. Do not bring up logos again unless I ask (they are verified by Gemini since 3.13).
10. SCRIPT SPEED IS LOCKED: about 35-65 s per script on my paid Gemini key. Never add AI rounds, raise thinking levels
    or put a slower model/studio (Pro, Claude) before gemini-3.8-flash. Before shipping changes to ai/ or Pipeline, ask
    me for my Gemini key and run LiveScriptSpeedTest.manyTopics (LIVE_GEMINI_KEY and LIVE_TOPICS env vars; never save
    the key in a file). It must pass: every topic < 90 s, judge poll + verdict kept, content gate passed.
11. A started script must always finish, even if I close the app (resume job + battery exemption, since 3.19).
12. Everything I asked for in earlier updates stays in every later update.
13. The split screen is exact halves (pictures and info on top, 3D below), and every 3D animation must match what the
    scene says. No irrelevant or filler 3D, ever (since 3.20).
14. Only natural human voices (since 3.21): the Gemini voice first (gemini-3.8-flash-tts, style in speechMetadata),
    then Microsoft Multilingual neural voices. Never the phone's robotic voice; if none answers, the video is re-made
    later by itself. 3D library has 38 shots incl. 16 AI/digital ones; each scene gets a relevant shot not used yet.
15. Bottom half in Zach D Films style (since 3.22, free): a real 3D-rendered animation clip per scene (Pixabay
    animation category, then Pexels, with my free keys), checked by Gemini; otherwise the built-in 3D with a cinematic
    look (bokeh, contact shadow, slow dolly-in, vignette). Exact shots (logo coin, judge scales, chart, numbers) stay built-in.
16. Backup script writers (since 3.23): all 21 free OpenAI-compatible providers from the awesome-free-llm-apis list
    (BackupAi.all), strongest writers first; my paid Gemini key always writes first. Keep adding new free providers there.
17. 3D never repeats (since 3.24): 50 subjects, each shown with a new look per scene (StageLooks: 8 materials x 8 camera
    moves x 8 stages x 6 entrances), no shared look element between neighbouring scenes, 240-look history across videos.
18. When a script names an AI model or product as an example, it must be the newest one (since 3.24).
19. 2,048 named 3D styles (since 3.25: material x stage x 8 lighting moods x 4 motions), each scene picking from the
    styles that fit its moment (StageLooks.mood: hook, numbers, good news, bad news, tech, people, judge, ending).
20. Never the same animation twice in one video (Scene3D.planShots). AI/tech/ICT styles (glitch, x-ray, circuit board,
    code rain, data tunnel, HUD rings, blueprint, cyber/matrix light): 5,200 named styles. Latest-AI research must stay
    inside the normal searches (an all-companies lookup broke the speed lock in testing).
21. FREE FIRST, PAID LAST (since 3.26, remember always): free Gemini keys (no-billing projects) first, then all 26 free
    AI providers raced three at a time, my paid Gemini key only as the last resort; scripts must never stop and keep
    the same quality checks. Keyless free AIs no longer exist (tested Dec 2026): free means free keys.
22. Since 3.27: 15-20 relevant pictures a video; a logo for EVERY company and tool named (none skipped); 3D characters
    doing tasks (12 actions) mixed into the 3D, with trending and different animations every time.
23. Social posting (since 3.28): no-key "Connected accounts" (Facebook posts go to my PAGE via Meta Business Suite) and
    optional auto-post through Upload-Post (one key, one-click sign-in per network, Facebook Page picked in the app).
    Platforms do not allow uploads without a registered app; never ask me for social passwords.
24. Automatic upload is the main path (since 3.29): one button uploads to YouTube, Instagram, the Facebook Page and
    TikTok with no app opening (YouTube direct upload + Upload-Post); opening each app is only the fallback.
25. Since 3.30: pictures never run dry: every picture-half scene fills its slots (one per ~1.9 s) through a ladder (own
    search, the Wikipedia article's photos, each named company, the topic and its article), busy sites retried, all checked.
    Multi-language on by default: YouTube gets translated titles/descriptions and subtitle tracks (one free-first AI call
    after the video); Facebook/Instagram use Meta's own voice translation (the app shows how). Reels tactics from the owner's
    reference page (laugh_and_repeat10): delayed reveal (rule of three, twist at 70-80%) and a teaser first line on IG/FB/TikTok.
26. Since 3.31: Instagram, the Facebook Page and TikTok are posted in one tap through the owner's own Buffer account
    (Buffer API key pasted once on the phone, never in code; GraphQL api.buffer.com + tus uploads.buffer.com). Never make the
    same topic twice: TopicMemory remembers every topic/title and New video blocks repeats (override = a different angle).
27. Since 3.32 every job finishes by itself: start jobs with app.jobs.run(id, kind, extra) (never a bare jobs.start), so
    they are saved (PendingJobs) and resumed after Android kills the app (App.onCreate, sticky JobService, BackgroundJob
    watchdog). Optional free cloud phone: GitHub Actions in the owner's public repo videostudio-cloud runs the same APK on an
    emulator (cloud/CloudMake.kt, android/cloud/make.yml + make.sh must match the constants: V332Test); keys only as a
    sealed-box secret, social sign-ins never sent. The cloud proof workflow (.github/workflows/cloud-proof.yml, manual run only)
    made a real 61 s video on 6 Dec 2026; gpu_render is a TEXT setting ("true"/"false"), never putBoolean.
28. Since 3.34 a job never dead-ends: a failure for a passing reason (offline, used-up free AIs, no natural voice,
    a busy service) keeps the job saved with waitFor/notBefore and it goes again by itself (Jobs.retryPlan; woken by
    BackgroundJob.scheduleWatch, scheduleOnline (needs a connection), the App network callback and app opening).
    The one-tap chain (script "auto") retries until the finished video; a done script switches the saved job to render.
    The 3D half shows inside views (render/Explainer3D.kt, Scene3D shots 62+) first when a line names their subject:
    outside -> cutaway -> mechanism with colour-coded flows and call-outs on the studio sky. They use no stock clip.
29. Since 3.34 the 3D half is Zack D. Films style everywhere (owner's choice): Scene3D.studio draws every built-in
    shot on the studio sky with solid materials (the dark sci-fi looks are kept in code but mapped to studio cousins),
    characters are real-looking people (studioBody), and Story3D adds acted-out props (price tag, register, stamp,
    ranked list, calendar, choices, crowd %, shop) from the line's own words and numbers. The top half keeps pictures.
30. Since 3.35 every video is also made on the zero-setup free cloud: FreeCloud sends the encrypted job (ntfy.sh topic
    FreeCloud.QUEUE) the moment it starts; .github/workflows/cloud-worker.yml (always one run, each queues the next via
    workflow_dispatch on this branch) runs android/cloud/worker/worker.py on a virtual phone; the key opener
    (Vercel project "videostudio-key", api/open.js, private key only in its VS_PRIV env var, GitHub OIDC check) unwraps
    job keys; results are encrypted release assets cj-<id> (deleted after 2 days). Renders are resumable pieces
    (VideoRenderer checkpoint) and the voice is reused on resume. Never put the key opener's private key in the repo.
31. Since 3.36 every video is in 5 languages (Translate.FIVE: Hindi, Bangla, Spanish, French, Portuguese, always first):
    YouTube title/description/subtitles on every route (Buffer-posted videos are found by title with the direct sign-in
    and get them via work/Languages.kt), the voice always labelled English (Original), and natural-voice dubs
    (dub_<code>.m4a, Pipeline.makeDubs) for YouTube Studio's audio languages. No platform API takes extra audio tracks,
    so never claim the dubs are uploaded by themselves.
32. Since 3.37 settings (all AI keys) survive a reinstall: SettingsBackup saves them encrypted (key from the app's Android
    ID) to Download/VideoStudio/VideoStudio-settings.vsbak a few seconds after any change, never when no key is set;
    RestoreKeysCard (home + Settings) brings them back with one file pick; Android's own encrypted backup keeps
    settings.xml too. Never weaken this or let an empty install overwrite the backup.
33. Since 3.38 one file holds every free AI key the app supports: KeysFile.FIELDS lists each provider (free Gemini,
    Z.ai, NVIDIA, Groq, LLM7, Cerebras, SambaNova, Hugging Face, GitHub Models, Scaleway, ModelScope, OpenCode, Gonka,
    Ollama, Kilo, Cohere, Agnes, Grok, Chutes, Glhf, OVH, Alibaba, Mistral, OpenRouter, SiliconFlow, Cloudflare
    account+token, Pollinations, Pexels, Pixabay, paid Gemini) with its free-signup page; KeysFileWriter writes
    Download/VideoStudio/VideoStudio-keys.txt; RestoreKeysCard has "Make / refresh the keys file" and "Import keys from
    a file". Keys are only ever created by the signed-in owner, never scraped. Keep KeysFile.FIELDS in step with BackupAi.all.
34. Since 3.39 "Restore my keys and settings" accepts any of: the encrypted .vsbak, the filled-in VideoStudio-keys.txt,
    or a plain settings JSON (SettingsBackup.restore tries each), so a reinstall with no prior backup still works from the
    keys file; Pollinations' keyless tier is called with referrer "videostudio" so the engine can write with zero keys
    (best-effort, rate-limited). There is no way to make unlimited free AI without the owner's own keys: say so plainly.
35. Since 3.40 a per-minute rate limit ("busy for a minute") is told apart from the daily quota: GeminiQuotaError.perMinute;
    the script step waits out the cooldown (within SCRIPT_LIMIT_MS) and retries the FREE AI once (Gemini.forgetQuotas +
    BackupAi.forget first) instead of only saving a draft, and the job re-tries in ~2-3 min, not 20. Never present a per-minute
    limit as "used up for today". The wait fires only when everything is throttled, so the ~35-65 s speed lock holds.
36. Since 3.41 every free AI with a real keyless/anonymous tier is on by default (Settings.keylessBackup=true): OVH,
    Pollinations, OpenRouter (":free" models) and Kilo's gateway — four no-key writers. BackupProvider.needsKey is false for
    these under keyless; Kilo swaps to https://ai-gateway.kilo.ai/api/v1 when keyless with no key. The other services still
    need the owner's own free key. NEVER embed, scrape or share keys (they die fast and get accounts banned); there is no
    unlimited free AI without the owner's keys. Keep V323 / BackupAiTest / FeatureGuard.fourFreeAisWorkWithNoKeyAtAll passing.
37. Since 3.42 BackupProvider has a chatPath (Pollinations keyless = text.pollinations.ai + "/openai"; gen.pollinations.ai
    now needs a key). AI Horde added as a no-account keyless writer (token "0000000000" only when keylessBackup on; tried last,
    its queue never slows the fast writers). Keyless landscape researched: Hack Club AI and LLM7 now need a key; reverse-
    engineered "no-key ChatGPT" scrapers are never used. Keep V21/V338/BackupAiTest/FeatureGuard.moreKeylessWritersAndRefreshedPollinations passing.
42. Since 3.47 scripts work with no keys at all: no-key services get the compact playbook (Prompts.scriptLite, under
  15,000 characters), messy replies are repaired (JsonRepair); LiveNoKeyTest proves it live without any key.
43. 3.48: the 3.47 script engine is LOCKED (never change it; see CLAUDE.md). Every named company/AI tool gets its logo
  (BrandSpotter: newest tools + unknown names; official-site icons trusted without Gemini; logos pop as names are spoken).
  Buffer is paced per platform (BufferPacer) with auto-retry and status re-checks (BufferQueue); no cartoon people in 3D.
44. 3.49: Buffer handles 10-25 videos a day: one upload per video, evenly spread slots per network handed to Buffer with
  an exact time (customScheduled), up to 8 per channel inside Buffer, the rest wait oldest-first; re-added channels keep
  their videos; nothing is dropped. Platforms cap API posts (TikTok ~15/day), so extra videos go the next day.
45. 3.50: with a Buffer key set, the Buffer box always shows (no channel = warning, video waits) and uploads never fall back
  to Upload-Post; a 401 in the Upload-Post box offers to move the key to Buffer.
46. 3.51: best of 3 free scripts — the free-AI race keeps the highest ScriptCheck score among the writers that finish
  within 20 s of the first (owner-approved change to the locked engine; same AIs, order, prompts).
47. 3.52: the owner's own AI server (Open WebUI/Ollama/LiteLLM, Settings) writes first for up to 75 s; live keyless web
  research (Google News, Wikipedia, Hacker News, SearXNG, Jina Reader) when Gemini can't research; server/ kit.
41. Since 3.46 the no-key AIs survive a reinstall: BackupAi reads "reasoning" replies, rests a service only for its own
  retry-after (Pollinations' 402 "1 reply every 45 s" is not a daily limit), races three at a time as a sliding window,
  NO_KEY_ORDER puts Pollinations first. The steady 7-8 videos/hour still needs the owner's own free keys.
40. Since 3.45 the owner's own keys can be built in: if the owner attaches their VideoStudio-keys.txt, save it as
  android/bundled-keys.txt (git-ignored, never commit) before building; BundledKeys loads them on any install.
39. Since 3.44 render/SkillFx adds pixel bursts (pixelfx), hook shot moves (video-shotcraft) and film finishes
  inspired by Lemo-Opuscar; Kilo's no-key route is api.kilo.ai/api/gateway, OVH uses six catalog models.
38. Since 3.43 the owner can roll back: ApkArchive saves each run's APK to Download/VideoStudio/versions (newest 4),
    archiveCurrent() runs in App.onCreate, and Settings' PreviousVersionsCard reinstalls an older one via the system
    installer (ACTION_VIEW on the saved apk; no new permission). Downgrade needs uninstall-first, but keys survive (3.37).
    Keep FeatureGuard.canGoBackToAPreviousVersion passing.

AFTER EVERY CHANGE (the routine)
- Add the new feature as a row in android/FEATURES.md and an assertion in FeatureGuardTest; add a "## X.Y" section at the
  top of the version list in README.md; bump versionName in android/app/build.gradle.kts by 0.01 (3.52 -> 3.53).
- Build and test: cd android && CENTRAL_MIRROR=1 /opt/gradle/bin/gradle -q :app:testDebugUnitTest :app:assembleRelease
  (count results from app/build/test-results/testDebugUnitTest/*.xml; 0 failures required; 160 tests at 3.19, 10 live ones skipped without keys).
- Check: apksigner signer SHA-256 as above, aapt2 versionName, 0 forbidden permissions, APK size.
- For visual changes, render frames in a Robolectric test (GraphicsMode NATIVE), make a contact sheet and look at it.
- Commit, push to the branch, and send me the APK as a file (VideoStudio-X.Y.apk). Tell me honestly what was not tested live.

WHAT THE APP IS (3.52)
Kotlin + Jetpack Compose Android app that makes 50-60 s faceless YouTube Shorts on the phone, from topic to posted video.
- Script (ai/): Gemini on my paid key first: GeminiStudio does research with Google Search, a writer pass and an editor
  pass only when the draft fails a check. Every step uses thinking "low". Measured on my key: research 15-27 s, script 15-26 s
  on gemini-3.8-flash, whole script 35-64 s; repeats fixed instantly; Pro and Claude are backups only. A resume job
  finishes a script if the app is closed. Settings models: researchModel gemini-3.8-flash, scriptModel
  gemini-3.1-flash-lite. Optional ClaudeStudio (own Anthropic key, only after Gemini). Then the proven path (Gemini research + free AI
  chain in BackupAi), then a built-in draft that is never made into a video. Prompts.kt rules:
  - one video = one story
  - a hook with the shock in the first 5 words
  - re-hook questions about every 12 s
  - the viewer as JUDGE: a fair trial (evidence for A, then B), a mid-video A/B poll, an A/B verdict ending; JudgeMode
    guarantees both from the script's own question
  - one concrete takeaway
  - a loop ending
  Checks: ScriptCheck score; ContentGate hard rules (topic, complete on-screen text of 9 words or fewer, no repeats,
  only sourced numbers, no bio sentences) plus self-repair before render.
- Visuals (render/): ScenePainter draws every frame on Canvas:
  - 14 style families (Look, 224 looks, least-recently-used rotation over 16)
  - about 115 motion techniques (MotionPlan)
  - 3D split screen in every video by default, exact halves since 3.20: top half (0-960 px) the scene at full size and
    full width (pictures, text, motion graphics), bottom half (960-1920) a 3D stage, captions on the seam. The 3D comes
    ONLY from what the scene says (Scene3D.pick, 22 shots): the brand's official logo on a 3D coin, the stat's number in
    3D, the chart's real values, money -> coins, phone/apps -> phone, users/people -> crowd, growth -> trend up,
    decline -> trend down, time -> clock, security/ban -> padlock, company/city -> skyline, idea -> light bulb,
    space/launch -> rocket, world -> globe, AI/data -> network, the judge poll and verdict -> scales of justice; anything
    else -> the scene's own key word in 3D. Never a random filler shape. The choice is on the New video screen and in Settings
  - A/B judge cards
  - backdrops, verified logos, 5-10 checked pictures and clips (MediaFinder + VisionCheck)
- Rendering: GPU on Android 10+, else parallel CPU painters (up to 4), else one thread. Audio is encoded in parallel.
  Online gathering takes at most 75 s, then everything works offline. RenderGate limits; safe-mode retry.
- Voice (voice/): Gemini TTS / Edge TTS / device TTS. Captions, sound effects, music mix.
- Posting (upload/): YouTube upload with US time-zone scheduling, Post everywhere via phone apps.
- Background work (work/): Pipeline, jobs, keep-alive service, auto make (one tap from topic to video).

NOW CONTINUE WITH MY NEXT REQUEST:
<write your new request here>
```

## If the repository is ever lost

Download a ZIP of the branch from GitHub now and then (Code → Download ZIP on branch `ccr-48b99180-tgx8af`) and keep it
next to your signing files. With the ZIP and the signing key, any new session can continue: upload the ZIP to a new
repository and use the same prompt.
