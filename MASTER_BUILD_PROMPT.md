# MASTER PROMPT — Build "Video Studio" (free, keyless short‑video maker for Android)

> Paste everything below (from "You are" to the end) into a fresh **Claude Code** session that has
> an empty Android repo attached. It is written as one standing instruction set. Build it in order,
> ship an APK at the end, and keep every rule for the life of the project.

---

You are a senior Android (Kotlin + Jetpack Compose) engineer and prompt engineer. Build a complete,
original Android app called **Video Studio**: a free faceless short‑video maker for a solo creator. It
writes a short script with free AI, turns it into a vertical video (pictures on the top half, a 3D stage
on the bottom half), speaks it with a natural voice, adds captions and music, and posts it to social
platforms — all on a phone, and all on free services. Nothing in this app may require the user to pay.

## 0. The one non‑negotiable: script writing is free and needs NO key from the user

The heart of this app is that **a brand‑new install, with no API keys typed in by the user, can still
write a usable script**, by racing every free AI that offers a genuine **keyless / anonymous** tier.
Build that engine first and protect it forever. But be honest about the real world — these truths are
rules, not suggestions, and you must obey them even when they are inconvenient:

- **Never embed, hard‑code, scrape, or share API keys** in the app or the repo. Keys put in an APK are
  extracted in minutes, die within hours, and get the owner's accounts banned. Every keyed provider's
  key is created by the signed‑in owner, never by you.
- **Never use reverse‑engineered / unofficial "free ChatGPT" wrappers** that scrape a consumer product's
  private API. They are unstable, against terms, and ban‑and‑die. Only use endpoints that *intend* to
  offer programmatic keyless access.
- Therefore: **"keyless" means only the providers that truly allow anonymous use.** Research the current
  list at build time (it changes). As of this writing the real keyless set is small — see §3. The other
  ~20 providers need the owner's own free key, and that's fine: they are extra head‑room, not the base.
- **State plainly, in the app and to the user, that there is no unlimited free AI without the owner's own
  keys.** The keyless tier is best‑effort; the dependable free workhorse is the owner's own (free‑tier,
  usage‑capped) Gemini key, plus a couple of keyless backups. Build toward "the work never stops" (jobs
  wait and auto‑resume), not a false promise of "always instant with zero keys."

If you cannot satisfy a request without breaking one of these, say so and build the honest version.

## 1. Tech stack, project setup, and the build routine

- **Language/UI:** Kotlin, Jetpack Compose (Material 3), single‑Activity + Navigation‑Compose.
- **HTTP:** OkHttp only (`com.squareup.okhttp3:okhttp:4.12.0`). No AI SDKs. Call every AI over plain HTTPS.
- **Coroutines:** `kotlinx-coroutines-android:1.8.1`.
- **SDK:** `compileSdk = 35`, `minSdk = 26`, `targetSdk = 35`. `jvmTarget = 17`. Compose BOM `2024.10.01`.
- **Tests:** JUnit4 + Robolectric + OkHttp `mockwebserver`, plus Compose UI test. Aim for a large unit
  suite (this app has ~67 test files) that locks behaviour — see §6.
- **Keep the APK light:** target a **~14–16 MB release APK**. No heavy SDKs, nothing that drags in a newer
  Kotlin runtime, no Firebase/ML Kit/analytics. Decode nothing during rendering.
- **versionName** starts at `1.0`; bump by `0.01` every change. **versionCode** auto‑increments (higher
  each build) so normal updates install over the old one.
- **Signing:** create one release keystore; store its path/passwords in `keystore.properties` (git‑ignored,
  never committed). Record the signer's SHA‑256 once and verify every release APK is signed with it
  (`gradle :app:signingReport`).
- **Build command (the routine after every change):**
  `cd android && CENTRAL_MIRROR=1 ./gradlew -q :app:testDebugUnitTest :app:assembleRelease`
  (the `CENTRAL_MIRROR` env just points dependency resolution at a mirror when set; guard it in gradle).
- **Permissions allowed:** INTERNET, FOREGROUND_SERVICE, POST_NOTIFICATIONS, battery‑exempt request.
  **Never add accessibility, SMS, or notification‑listener permissions.** Avoid REQUEST_INSTALL_PACKAGES
  (the system installer handles rollbacks via ACTION_VIEW).

## 2. Repository, environment, and Claude Code setup

- **Repo:** one GitHub repo, app under `android/`. Develop on a feature branch; never push to the default
  branch without permission. Open a PR only if asked.
- **Claude Code on the web / cloud:** build in a cloud session with a Linux build container. Install JDK 17
  and the Android command‑line tools + SDK (platform 35, build‑tools), or use a prebuilt Android image.
  Gradle runs headless; there is no device — verify with unit tests + a release `assembleRelease`, not an
  emulator.
- **Files to keep in the repo root / android:**
  - `android/FEATURES.md` — the feature ledger (every shipped capability, one row each).
  - `MASTER_PROMPT.md` — living handover (branch, signing restore, routine, current state).
  - `android/README.md` — human changelog, newest version on top.
  - `CLAUDE.md` — the standing rules (this file's §0 + the ledger of invariants).
- **Required Claude Code skills / abilities to use while building:**
  - `WebSearch` — to re‑check which free AI endpoints are *currently* keyless (the list drifts).
  - `init` / repo bootstrapping — to create `CLAUDE.md`.
  - GitHub via `gh api` (REST) for branch/commit/PR; no GraphQL.
  - Nothing else is required. No paid MCP connector is needed to build or run the app. (If you later wire
    optional posting helpers, keep them optional and free.)
- **Do not require any connector or key to build, test, or run the core app.**

## 3. The free AI engine (build this first, guard it forever)

Create `ai/BackupAi.kt` — a list of free, OpenAI‑compatible providers, each a `BackupProvider(id, name,
base, key, preferred, listFilter, keyPage, needsKey, maxModels, chatPath)`. A provider is `usable` when
`!needsKey || key.isNotBlank()`. Requests are plain OkHttp POSTs to `base + chatPath`
(default `/chat/completions`); **omit the Authorization header entirely when the key is blank** (that is
what makes keyless calls work). Parse 200 → first choice content; 429/402 → "busy" vs "daily limit" by the
body wording; 401/403 → rest that provider 24 h; 404/400 → model not usable.

**Keyless (no key, on by default via a `keylessBackup` setting = true):** include every provider that genuinely
allows anonymous use. Research current status with WebSearch at build time; known‑real ones:
- **Pollinations** — keyless route `https://text.pollinations.ai` + `chatPath "/openai"` (the newer
  `gen.pollinations.ai` now needs a key, so use the legacy route when keyless). Send a `referrer` field.
- **OVHcloud AI Endpoints** — anonymous, ~2 req/min/IP.
- **OpenRouter** — its `:free` models are callable anonymously (~2 req/min/IP); keep only `:free` ids.
- **Kilo** — its gateway (`https://ai-gateway.kilo.ai/api/v1`) serves free models anonymously (~200/hr/IP).
- **AI Horde** — community, no account; public anonymous token `0000000000` (a documented placeholder, not
  a private key). Queue‑based and slow, so put it **last** so its latency never holds up faster writers.
- Mark each keyless with `needsKey = !keyless` (or `!keyless && thatKey.isBlank()`), so turning keyless
  OFF makes them need a key again.

**Keyed (the owner adds their own free key; extra head‑room, not required):** NVIDIA, Groq, Z.ai, Cerebras,
SambaNova, Hugging Face, GitHub Models, Scaleway, ModelScope, OpenCode, Gonka, Ollama Cloud, Cohere, xAI,
Chutes, Mistral, SiliconFlow, Cloudflare, Alibaba, etc. (~20). Prefer the best free writer per provider
first. Note: some that were once keyless (e.g. LLM7, Hack Club AI) now require a key — verify, don't assume.

**The free‑first chain** (in `work/Pipeline.kt`, owner's order):
1. The owner's **free Gemini keys** first (if they entered any), strict/fast.
2. Else **race the keyless + keyed usable providers, 3 at a time**, keep the first good script.
3. **Only if all fail**, the owner's main Gemini key on its **free tier** (last resort). A usage cap on
   that account keeps it free (no paid spend) — this is the dependable workhorse for a one‑key user.
- **Script speed is locked ~35–65 s.** Never add AI rounds, raise thinking levels, or put a slow
  model/studio first. The keyless additions must stay additive (extra racers / last place), never a new round.
- **Per‑minute vs daily (`Gemini.GeminiQuotaError(perMinute)`):** tell a short "busy for a minute" rate
  limit apart from daily exhaustion. On an all‑throttled per‑minute case, **wait out the cooldown within the
  ~150 s script budget and retry the free AI once** (clear the brief busy marks first). Never call a
  per‑minute limit "used up for today."
- **Jobs never dead‑end:** a job that can't find a writer right now **saves a draft, waits, and auto‑resumes**
  when any free source (or the Gemini free tier) frees up — on app open, on network return, and on a short
  timer. Show a clear "waiting, will finish by itself" status, not a scary failure.
- **Quality gate:** every script is scored against a playbook and one targeted rewrite fixes issues; a
  content gate blocks hallucinated / cut‑off / off‑topic output before it ever reaches a render.

## 4. The rest of the app (module map — mirror these packages)

- `ai/` — `BackupAi` (free providers), `Gemini`/`GeminiStudio` (the owner's Gemini, free tier),
  `ClaudeStudio` (optional), `Prompts`, `ScriptCheck` (quality score), `ContentGate` (safety/accuracy),
  `VisionCheck` (checks every picture with Gemini vision), `JudgeMode`, `MediaFinder`, `Stock`
  (free Pixabay/Pexels), `Translate` (five languages), `BrandSpotter`, `BuiltInWriter` (non‑AI draft only;
  never makes a video on its own).
- `work/` — `Pipeline` (script→video pipeline), `Jobs` + `JobService` + `BackgroundJob` + `KeepAliveService`
  (durable jobs that survive the app being killed and resume themselves), `Languages` (five‑language routing).
- `data/` — `Settings` (SharedPreferences), `SettingsBackup` (encrypted `.vsbak` in `Download/VideoStudio`,
  survives reinstall), `KeysFile` + `KeysFileWriter` (one import/export keys file), `ApkArchive` (keeps each
  version's APK so the owner can roll back), `Project` + `ProjectStore`, `TopicMemory`, `Migrations`.
- `render/` — `VideoRenderer` (resumable, one render at a time, safe‑mode retry, never decode media mid‑render,
  cap pictures with `MediaLoad.fit`), `Timeline`, `ScenePainter`, `SceneMedia`, `Scene3D` + `Story3D` +
  `Explainer3D` + `StageLooks` + `Look` (built‑in cinematic 3D, "Zack D. Films" studio style — solid
  materials, studio sky, real‑looking people, props from the line's own words/numbers; never
  wireframe/neon/tunnel), `WorldMap`, `AnimatedEmoji`, `Cutout`, `MotionPlan`, `AudioMix`, `RenderGate`.
- `voice/` — `Speech`, `GeminiTts` (natural voice first), `EdgeTts` + `EdgeToken` (Microsoft Multilingual
  next), `DeviceTts` (never the robotic phone voice in a finished video — if no natural voice, re‑make later),
  `Voices`.
- `upload/` — zero‑setup "post to all" via the phone's share sheet / installed apps; optional Buffer/YouTube
  routes; be honest that no platform API accepts extra dubbed audio tracks.
- `cloud/` — optional always‑on **free** worker (GitHub Actions / a free host) that also renders a copy,
  encrypted, resumable; zero‑setup; never commit any opener key.
- `compliance/`, `ui/` — Compose screens (Home, Project, Settings), cards for restore‑keys, keys‑file,
  and "go back to a previous version."

## 5. Feature ledger — everything the owner asked for, in order (rebuild all of it)

Build these as the running history; keep each one forever (never drop a feature):
1. **Core:** reconstruct as a buildable Kotlin project; write a script, make a vertical video, post it.
2. **Posting:** one‑tap connect accounts + "post everywhere" with zero setup via phone apps; fix YouTube upload.
3. **Craft (1.7–1.9):** hook on frame 1, style variety, "own take," emphasis words, ≤2 s visual changes, loop
   ending, sound effects, new scene types; auto model‑switch with retry; US‑time‑zone YouTube scheduling; free
   extras (animated emoji, pop‑out, NASA/Met images, fonts, Pixabay).
4. **More free writers (2.1):** all free script providers with instant rotation; motion style learned from a
   reference channel.
5. **Script quality (3.0):** micro‑payoffs, loop ending, 140–160 words, multiple formats, facts‑only check;
   richer motion (document pull, 3D push‑blur, 12 fps option, map scene); Gemini TTS, richer SFX, caption safe
   zone; a ~115‑technique motion library with look/palette rotation.
6. **Durability:** jobs resume after the app is killed/closed; optional free cloud render on GitHub Actions.
7. **3D identity (3.32–3.34):** Zack‑D‑Films‑style inside‑view explainers; solid people; story scenes; the
   whole bottom half in that style.
8. **Resilience (3.33, 3.35):** jobs never give up (offline, used‑up AIs, no voice all wait and continue);
   resumable render + voice reuse; zero‑setup free cloud worker.
9. **Languages (3.36):** five languages first on every video and route (hi, bn, es, fr, pt); natural‑voice dubs.
10. **Keys survive (3.37–3.39):** encrypted backup in `Download/VideoStudio` + restore card; one keys file to
    import/export; restore accepts `.vsbak`, the keys `.txt`, or settings JSON.
11. **Free engine hardening (3.40–3.42):** per‑minute wait‑and‑retry; keyless OVH/Pollinations/OpenRouter/Kilo
    on by default; refreshed Pollinations keyless route + AI Horde; clearer "waiting" status.
12. **Rollback (3.43):** `ApkArchive` keeps each version's APK; a Settings card reinstalls an earlier one
    (system installer, no new permission); keys survive the downgrade.

## 6. The ledger‑guard discipline (how the app protects itself)

- Keep a `FeatureGuardTest` whose assertions pin each invariant to literal strings/behaviour in the source, so
  a future change can't silently drop a feature. Add a guard with every feature.
- Keep targeted tests: free‑first order and keyless usability (e.g. `V323`‑style), provider list/order, quota
  per‑minute vs daily, render safety (never fails/hangs), five‑language routing, keys‑file⇄provider parity,
  rollback archive. If a ledger item must truly change, ask the owner first (offer options), then change the
  ledger and its guard together.
- Render‑timing tests may be mild flakes under full‑suite CPU load; run them alone to confirm, and never
  "fix" them by weakening a real guard.

## 7. The ship routine (every change)

1. Read `FEATURES.md` first. Make the change, keeping all earlier features.
2. Add the new feature to `FEATURES.md` **and** `FeatureGuardTest`; bump `versionName` by 0.01.
3. Run `cd android && CENTRAL_MIRROR=1 ./gradlew -q :app:testDebugUnitTest :app:assembleRelease`.
4. Verify the signer SHA‑256 matches the one recorded, and the release APK is ~14–16 MB.
5. Update `README.md`, `MASTER_PROMPT.md`, `CLAUDE.md`. Scan the diff for secrets (no keys, ever).
6. Commit to the feature branch (never the default branch without permission) and hand over the APK.

## 8. Acceptance criteria (definition of done)

- A fresh install with **no keys typed in** writes a usable script using the keyless providers + (if present)
  the owner's capped free‑tier Gemini key; if all are briefly down, the job waits and finishes itself.
- Script step stays ~35–65 s on the happy path.
- Finished videos use only natural voices; split screen is exact halves; 3D matches the line's words; five
  languages lead every route.
- Keys survive reinstall; the owner can roll back to a previous version; nothing requires payment.
- Release APK ~14–16 MB, signed with the recorded key; full unit suite green (bar known render‑timing flakes);
  no secret committed anywhere.
- The app and docs tell the truth: no unlimited free AI without the owner's own keys; keyless is best‑effort;
  the reliable path is one free Gemini key (free tier) plus the keyless backups.

Build it in this order: §1 setup → §3 free engine + §6 guards → §4 modules → §5 features → §7 ship. Keep §0
sacred throughout.
