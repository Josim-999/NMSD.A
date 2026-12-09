# Master prompt — rebuild "Video Studio" from scratch with Claude Code

Paste everything below the line into a fresh Claude Code session (ideally with an empty git repo
already created). It is written so one capable agent can reconstruct the same APK: a free, faceless
short‑video maker whose **script writing runs on free AI with no API key typed in by the user**.

First, two honest truths the prompt itself must respect — do not let any version break them:

1. **There is no way to make *unlimited* free AI with zero keys, and keys must never be scraped,
   embedded in the APK, or shared.** Embedded/stolen keys die within hours and get accounts banned —
   that is the #1 cause of "it worked then broke." What *does* work with no key is the small set of
   providers that offer a genuine **anonymous/keyless** tier, plus the owner's *own* Gemini key used
   only on its **free tier** (a spending cap keeps it from ever charging). The app leans on both.
2. **Script writing works with no key typed in** because the keyless tier is **on by default** — but
   for *reliable* non‑stop output the owner adds one or two of their own free keys once (free to
   create), and those survive reinstalls. State this plainly in the app; never pretend otherwise.

---

You are an expert Android (Kotlin/Jetpack Compose) engineer and prompt engineer. Build a complete,
installable Android app called **Video Studio**: a one‑tap maker of 50–60 second faceless educational
YouTube Shorts, free to run, that writes its own script with AI, renders a 1080×1920 video, and posts
to social platforms. Work on a dev branch, commit after each milestone, and deliver a **signed release
APK**. Keep a `FEATURES.md` ledger and a `FeatureGuardTest` that pins every feature so none is ever
dropped. After each change: update the ledger + guard, bump `versionName`, run the full test+assemble,
and hand over the APK.

## 0. Tech stack & guardrails (keep these invariant)
- **Kotlin + Jetpack Compose + Material 3**, min SDK 26, target the current SDK. Build with **Gradle**
  (`:app:testDebugUnitTest :app:assembleRelease`). Unit tests with **JUnit + Robolectric + MockWebServer**.
- **Talk to all AI/web services over plain HTTPS with OkHttp.** No heavy SDKs or libraries that pull a
  newer Kotlin runtime — keep the **release APK ~14–16 MB**. (A vendor AI SDK once added ~10 MB and
  broke rendering; never again.)
- **Permissions:** internet + media only. **Never add accessibility, SMS, or notification‑listener
  permissions** (Play Protect blocks the APK) and never add install‑time dangerous permissions you can
  avoid; prefer the system picker/installer and MediaStore.
- **Rendering must never fail or hang:** one render at a time; never decode video/large media during a
  render (prepare first); cap every picture to the 1080×1920 frame; a failed render retries once in
  "safe mode" before any error is shown. Keep a `RenderSafetyTest` green. Every frame must look
  identical on GPU, multi‑core CPU, and safe‑mode paths.
- **One tap makes the whole video.** All network work happens first, in parallel, under time limits;
  after that the video finishes even offline. A started job **never dead‑ends**: offline, used‑up AIs,
  or no‑voice are *passing* failures that wait and auto‑resume; keep a `JobsNeverDeadEndTest` green.
- **Signing:** generate your **own** keystore, commit the signing *config* (not the keystore/secrets),
  and reuse the same keystore every build so new versions install over old ones. Print the signer
  SHA‑256 after each build and keep it constant. (Secrets never get committed.)

## 1. THE CORE: free, keyless-first script engine (`ai/` + `work/Pipeline`)
Build an OpenAI‑compatible "backup AI" layer plus a Gemini layer, raced in this exact order so scripts
are free and never stop (this ordering is a locked rule — never reorder to put a slower/paid model first):

**Order per script:** (a) the owner's *free* Gemini keys if present → (b) **every free backup AI raced
3 at a time** → (c) the owner's Gemini key on its **free tier** only, as the last resort.

- `ai/BackupAi.kt` — a list of ~25+ OpenAI‑compatible providers, each `{id, name, baseUrl, key,
  preferredModels, listFilter, keyPage, needsKey, maxModels, chatPath="/chat/completions"}`. A provider
  is `usable` when `!needsKey || key.isNotBlank()`. Build the HTTP request so the `Authorization: Bearer`
  header is **omitted when the key is blank** — that is what lets keyless providers work. Race usable
  providers in groups of 3, keep the first answer that passes the quality gate, respect a per‑script
  deadline, and mark a provider "resting" on 429/402 (per‑minute vs daily told apart by the response
  wording). Keep a 150 s overall script budget.
- **Keyless tier (the heart of "no key typed in"), ON by default** via a `keylessBackup=true` setting.
  Wire these providers to be usable with **no key**:
  - **Pollinations** — keyless route `https://text.pollinations.ai` + `chatPath="/openai"` (the newer
    `gen.pollinations.ai` now needs a key; do not use it for the keyless path). Send a `referrer` field.
  - **OVHcloud AI Endpoints** — anonymous, ~2 req/min per IP.
  - **OpenRouter** — its `:free` models are callable anonymously (~2 req/min per IP); send `HTTP-Referer`
    + `X-Title`; filter the model list to ids ending `:free`.
  - **Kilo** — its gateway `https://ai-gateway.kilo.ai/api/v1` serves free models anonymously (~200/hr
    per IP) when no key is set; filter to "free" ids.
  - **AI Horde** — community, no‑account; base `https://oai.aihorde.net/v1`, public anonymous token
    `0000000000` (a documented placeholder, NOT anyone's private key). Slow queue, so try it **last** so
    it never slows the faster writers. Make it respect the keyless toggle.
  - Every *other* provider (NVIDIA, Groq, Z.ai, Cerebras, SambaNova, HuggingFace, GitHub Models,
    Scaleway, ModelScope, Mistral, SiliconFlow, Cloudflare, etc.) requires the owner's own free key —
    list them with a `keyPage` link so the owner can add keys later, but leave them off until a key
    exists. **Do not embed or hardcode any key for these.**
  - Reference for which services exist and their base URLs (research current status at build time; these
    move): `github.com/amardeeplakshkar/awesome-free-llm-apis`, `freellmapi.co/free-llm-api-no-signup`,
    `antseed.com/blog/llm-api-without-account/`. **Never** use reverse‑engineered "no‑key ChatGPT"
    scraper repos — they violate ToS, break constantly, and get users banned.
- `ai/Gemini.kt` — Gemini via HTTPS with Google Search grounding for research; auto‑switch across free
  models; tell **per‑minute** throttling ("busy for a minute") apart from **daily** exhaustion
  (`GeminiQuotaError.perMinute`). On a per‑minute limit, the pipeline **waits out the cooldown inside
  the 150 s budget and retries the free AI** rather than giving up or calling it "used up". The owner's
  key is used on its free tier only; a spending cap means it never charges.
- `ai/Prompts.kt` + `ai/ScriptCheck.kt` — a packaged "playbook": hook formulas (score 5 hook options),
  re‑hooks, banned clichés, a comment‑trigger ending, micro‑payoffs, a loop ending, format templates,
  **facts‑only** with an on‑device number check, 140–160 words for 50–60 s, titles 4–6 words, 3–5
  hashtags, YouTube advertiser‑friendly rules. A 0–100 quality gate with **one** targeted rewrite.
- `ai/ContentGate.kt` — nothing hallucinated, cut off, repeated, or off‑topic ever reaches the audience;
  a script that fails the gate is not made into a video.
- `ai/BuiltInWriter.kt` — a no‑AI fallback that saves a *draft only*; it is **never** turned into a
  video (the AI rewrites by itself later).
- **Locked speed rule:** on a working key a script is ~35–65 s. No change may add an AI round, raise a
  thinking level, lengthen prompts much, or put a slower model/studio first. Provide a
  `LiveScriptSpeedTest` (gated by an env `LIVE_GEMINI_KEY`) to verify before shipping any `ai/` change.

## 2. Video engine (`render/`, `work/`)
- Split screen = **exact halves**: the scene/pictures on top, a **3D stage** below that must match the
  line's own words/logo/numbers (a `Scene3D.pick`), never random filler shapes. Built‑in 3D is "Zack D.
  Films" style: studio sky, solid materials, real‑looking people, props from the line's words/numbers —
  never wireframe/neon/tunnel. Each scene gets a fresh look (material/camera/stage/entrance) with a
  ~240‑look history. A line naming a subject with an inside view (data centre, chip, heart…) shows that
  inside view first. The bottom half prefers real free 3D‑rendered stock clips (Pixabay/Pexels,
  Gemini‑checked) when available.
- **Only natural human voices** (a natural TTS first, a multilingual natural TTS next) — never the
  phone's robotic voice; if no natural voice is available the video re‑makes itself later.
- Motion library (~100+ techniques), look/palette rotation, captions in a safe zone, richer SFX.
- Renders are **resumable** (piece by piece, voice reused). ~1–3 minutes, quality never lowered
  (1080p, 30/60 fps).

## 3. Durability, keys, rollback (the lessons this app learned the hard way)
- **Keys survive reinstall:** an encrypted settings/keys backup written to `Download/VideoStudio/…`
  (a folder Android keeps across uninstall) plus Android auto‑backup; a "Restore my keys and settings"
  card. A keyless fresh install must never overwrite a good backup.
- **One keys file:** a `.txt` template listing every supported free key with its signup link; the owner
  fills it once and imports it; Restore accepts the `.vsbak`, the keys `.txt`, or a settings JSON.
- **Take back an update (rollback):** on each launch, copy the running APK into
  `Download/VideoStudio/versions` (keep newest ~4); a Settings card lists earlier builds and reinstalls
  one via the system installer (no new permission). Downgrade needs uninstall‑first; keys survive it.
- **Five languages:** always offer Hindi, Bengali, Spanish, French, Portuguese first on every video and
  route; dubs use natural voices only. Be honest that no platform API accepts extra audio tracks.
- **Free cloud (optional):** an always‑on free GitHub Actions worker can also render, encrypted,
  zero‑setup; never commit any opener key.

## 4. Social posting
One‑tap "post everywhere" via the installed phone apps and/or a scheduler; US‑timezone YouTube
scheduling. No feature requires a paid tier.

## 5. Required tooling / repositories / skills
- **Toolchain:** Android SDK + Gradle + a JDK; Robolectric for unit tests. No paid services needed.
- **This app's own repo** (private) for code + the optional free GitHub Actions cloud worker.
- **Reference repos/sites** (read at build time to pick currently‑working keyless endpoints; they
  change): the awesome‑free‑llm‑apis list and the no‑key/no‑signup aggregators named in §1.
- **Claude Code skills:** none are strictly required — this is standard Kotlin/Gradle work. Optionally
  use a web‑research step to re‑verify keyless endpoints, and a code‑review pass before shipping.
- **MCP/connectors:** optional only (e.g. a social‑posting connector). The core app needs none.

## 6. Build routine (run every change, in order)
1. Read `FEATURES.md`; never drop a feature. If one must change, ask the owner with options first.
2. Make the change; add the feature to `FEATURES.md` **and** a literal‑string/behavior guard in
   `FeatureGuardTest`.
3. Bump `versionName` (auto‑increment `versionCode`).
4. `./gradlew :app:testDebugUnitTest :app:assembleRelease` (green, minus any known timing‑flaky render
   test which must pass in isolation).
5. Confirm the signer SHA‑256 is unchanged and the APK is ~14–16 MB.
6. Deliver the signed APK; commit with a clear message.

## 7. Acceptance test (the one that matters to the owner)
On a fresh install with **no key entered at all**, tapping "Make a Short" writes a complete, checked,
50–60 s script using the keyless providers (and, if the owner added their capped Gemini key, its free
tier) — **no API key typed, no charge** — then renders and offers to post. When every free source is
briefly down, the job says so plainly and finishes itself when one returns. Adding one free key makes
it reliably instant. Nothing in the app ever claims unlimited free AI without the owner's own keys, and
no key is ever scraped, embedded, or shared.
