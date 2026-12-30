# Working on Video Studio (android/)

- **Never drop a feature.** Read `android/FEATURES.md` before changing anything. Every update keeps all
  earlier features and adds the new request. `FeatureGuardTest` must pass; if a ledger item truly has
  to change, ask the owner first (AskUserQuestion with options), then change the ledger and the test together.
- New session? MASTER_PROMPT.md has the full handover (branch, signing key restore, routine, current state).
- When a request is unclear, ask with clickable options; otherwise keep the old behaviour and add the new one.
- After each change: add the new feature to `FEATURES.md` and `FeatureGuardTest`, bump `versionName`,
  run `cd android && CENTRAL_MIRROR=1 /opt/gradle/bin/gradle -q :app:testDebugUnitTest :app:assembleRelease`,
  check the signer SHA-256 is `2b18af1117d2e064e5c52e4c4272cb9471658ec4ea3804a4e46432c4f60d6c14`, and send the APK.
- Free first, paid last (owner's order, 3.26): free Gemini keys, then every free AI raced 3 at a time, the paid Gemini key
  only when all free ones failed; scripts must never stop. Script speed is locked (~35-65 s): never add AI rounds, raise
  thinking levels or put a slower model/studio first. Before shipping changes to ai/ or Pipeline, run `LIVE_GEMINI_KEY=<key> LIVE_TOPICS='a|b|c' gradle
  :app:testDebugUnitTest --tests '*LiveScriptSpeedTest.manyTopics'` (key from the owner, never committed).
- Split screen = exact halves (scene on top, 3D stage below). 3D must match what the scene says (Scene3D.pick from its
  words, logo, numbers); never add filler or random 3D shapes.
- Only natural human voices in videos (Gemini voice first, Microsoft Multilingual next); never the phone's robotic
  voice: no natural voice means the video is re-made later by itself. 3D: a relevant shot not used yet in the video;
  the bottom half prefers real 3D-rendered clips (free Pixabay/Pexels, Gemini-checked), cinematic built-in 3D otherwise.
  Every scene a new 3D look (StageLooks: material/camera/stage/entrance, 240-look history). AI examples: newest models only.
  A line naming a subject with an inside view (Explainer3D: data centre, chip, heart...) shows that inside view first (3.33).
- 3D half = Zack D. Films style everywhere (3.34): studio sky, solid materials, Story3D props from
  the line's own words/numbers; never bring back wireframe/neon/tunnel looks for built-in 3D. Top half keeps pictures.
- Free cloud (3.35): every video also goes, encrypted, to the always-on free worker (cloud-worker.yml + worker.py + Vercel
  key opener); keep it zero-setup, keep renders resumable (VideoRenderer pieces, voice reuse); never commit the opener's key.
- Five languages (3.36): Translate.FIVE (hi, bn, es, fr, pt) always first on every video and every YouTube route (Buffer
  too, via Languages.kt); dubs are natural voices only; no platform API takes extra audio tracks, so say so honestly.
- Keys survive reinstall (3.37): SettingsBackup (encrypted file in Download/VideoStudio + Android encrypted backup) and
  RestoreKeysCard; never let a keyless fresh install overwrite the backup.
- One keys file (3.38): KeysFile/KeysFileWriter + RestoreKeysCard import/export every free AI key the app supports;
  keep KeysFile.FIELDS in step with BackupAi.all; never scrape keys, each is created by the signed-in owner.
- Restore takes any key file (3.39): SettingsBackup.restore accepts .vsbak, the keys .txt, or settings JSON; Pollinations
  keyless uses a referrer. There is no unlimited free AI without the owner's own keys — never claim otherwise.
- Free engine, per-minute waits (3.40): GeminiQuotaError.perMinute; scriptReply waits out a per-minute limit and retries
  the free AI (never calls "busy for a minute" "used up"); the wait fires only when fully throttled, so the speed lock holds.
- Keyless free AIs (3.41): OVH, Pollinations, OpenRouter (":free"), Kilo gateway run with no key (needsKey=false under
  keylessBackup, default on); other services need the owner's own free key. Never embed/scrape/share keys (they die fast
  and get accounts banned); no unlimited free AI without the owner's keys. Keep FeatureGuard.fourFreeAisWorkWithNoKeyAtAll
  + the V323 keyless test passing.
- More keyless writers (3.42): BackupProvider.chatPath (Pollinations keyless = text.pollinations.ai/openai; gen host needs a key
  now); AI Horde = no-account keyless writer (token only when keylessBackup on, tried last). Never use reverse-engineered
  scrapers. Keep V21/V338/FeatureGuard.moreKeylessWritersAndRefreshedPollinations passing.
- Take back an update (3.43): ApkArchive keeps each run's APK in Download/VideoStudio/versions (newest 4); SettingsScreen's
  PreviousVersionsCard reinstalls an older one (system installer, no new permission); keys survive the downgrade (3.37).
  Keep FeatureGuard.canGoBackToAPreviousVersion passing.
- Skill libraries (3.44): render/SkillFx draws pixelfx-style bursts, shotcraft hook moves and Opuscar-inspired film
  finishes (top half only when split, tiles made in code, Settings.skillFx); never copy Opuscar's CC BY-NC docs into the app.
  Kilo keyless = api.kilo.ai/api/gateway. Keep FeatureGuard.skillLibrariesAndRefreshedNoKeyWriters + SkillFxTest passing.
- Built-in keys (3.45, owner's request): the owner's OWN keys may be packed into the owner's APK from android/bundled-keys.txt
  (git-ignored) or BUNDLED_KEYS_BASE64; BundledKeys.apply fills only empty settings. Never commit that file, never put anyone
  else's or scraped keys in it, and tell the owner to keep such an APK private. No-key writers: OVH, Kilo, OpenRouter,
  Pollinations, AI Horde, LLM7 (gpt-oss:20b), OpenCode Zen (-free). Never use gpt4free/DDG-chat style scrapers or
  lists of strangers' open Ollama servers. Keep V345Test + FeatureGuard.builtInKeysSevenNoKeyWritersAndBufferStatus passing.
- No-key AIs after a reinstall (3.46): BackupAi reads "reasoning" replies, rests a service only as long as its own
  retry-after (402/"quota" ≠ 12 h), waits out ≤50 s gaps, races 3 at a time as a sliding window, order NO_KEY_ORDER
  (Pollinations first: ~6 s live). Keep V346Test + FeatureGuard.noKeyFreeAisKeepRunningAfterReinstall passing.
- Scripts with no keys (3.47): no-key services get Prompts.scriptLite (same playbook + JSON, request ≤ LITE_MAX_CHARS
  15,000; Pollinations refuses >16,000 with 413); keyed/Gemini keep the full prompt; 413 retries compact; extractJson uses
  JsonRepair. Prove it with `LIVE_NOKEY_TOPICS='a|b|c' gradle :app:testDebugUnitTest --tests '*LiveNoKeyTest'` (no key needed).
  Keep V347Test + FeatureGuard.scriptsWithNoKeysUseTheCompactPlaybook passing.
- Jobs never dead-end (3.33): passing failures (offline, used-up AIs, no voice) wait and resume by themselves; keep V333Test passing.
- Never add accessibility, SMS or notification-listener permissions.
- Renders must never fail or hang: keep `RenderSafetyTest` passing, never decode media during rendering, keep pictures
  capped with `MediaLoad.fit`, one render at a time, safe-mode retry before any error.
- Keep the APK light: no heavy SDKs or libraries that pull a newer Kotlin runtime (check the release APK stays ~14-16 MB);
  call AI services over plain HTTPS with OkHttp.
- **LOCKED script engine (3.47), owner's order (3.48): "always use this way for script generation… don't change it, my engine
  will break otherwise."** Never change how scripts are generated: free Gemini keys → BackupAi(compact = lite).race(prompt,
  isScript) 3 at a time (NO_KEY_ORDER, Pollinations first; no-key services get Prompts.scriptLite ≤ 15,000 chars; 413 → compact
  retry; JsonRepair) → paid Gemini last. No new rounds, models, prompt rewrites or order changes in that path; only an owner-
  approved fix for a proven live failure (prove with LiveNoKeyTest). Keep FeatureGuard.scriptEngineIsLocked passing.
- Logos, Buffer, no cartoon people (3.48): BrandSpotter marks every company/tool named (newest AI tools + unknown CamelCase /
  "X AI" names, logo only from an exact or website-confirmed source; BrandSpotter.trusted lets official-site icons through
  without Gemini); logos pop when their name is spoken. Buffer posts are paced per platform (BufferPacer: TikTok ≥4 h / 3 a
  day…), new channels auto-included, status re-checked and retried by BufferQueue, reconnect notices shown. The 3D half never
  shows cartoon people (Scene3D.CARTOON_PEOPLE never picked; Story3D uses faceless user icons). Keep V348Test passing.
- Buffer at volume (3.49, owner: 10-25 videos a day, "last time I face this"): one upload per video, BufferPacer.reserve books
  an evenly spread slot per network (TikTok 12/day, Instagram/Facebook 25/day, YouTube 15/day) and Buffer gets it as
  customScheduled + dueAt (posts go out with the phone off); ≤ SCHEDULE_AHEAD (8) timed posts per channel in Buffer, the rest
  wait oldest-first; syncChannels remaps re-added channels (new ids) and never drops a waiting video; no platform allows
  truly unlimited API posting, so never claim it. Keep V349Test + FeatureGuard.bufferHandlesTwentyFiveVideosADay passing.
- Buffer box never disappears (3.50): a set Buffer key always routes uploads through Buffer and keeps its box on screen (no
  channel = warning + the video waits as "post|id|any"); Upload-Post only when the Buffer key is empty; a 401 in the
  Upload-Post box offers to move the key to Buffer. Keep FeatureGuard.bufferBoxNeverDisappears passing.
- Best of 3 (3.51, owner's choice, the one approved change to the locked engine): in the free-AI race the writers already
  running get BackupAi.BEST_OF_GRACE_MS (20 s) after the first script and the highest ScriptCheck score wins (pickBest; a lone
  answer is always used, no new writer starts). Same AIs, order and prompts. Scripts ~35-85 s. Keep V351Test +
  FeatureGuard.bestOfThreeFreeScripts passing; no further rounds without the owner's say.
- Own AI server + live research (3.52, owner's order): MyServer (any OpenAI-compatible server: Open WebUI, Harbor, Ollama,
  LiteLLM) writes FIRST when Settings has its address, for at most MyServer.WAIT_MS (75 s), full prompt; then the locked
  engine runs unchanged. When Gemini can't research, WebResearch (keyless: Google News RSS, Wikipedia, Hacker News, the owner's
  optional SearXNG, top pages via r.jina.ai) fills researchNotes in ≤ BUDGET_MS (15 s), no AI round. Optional server kit in
  server/ (docker-compose, no secrets). No free server needs no account: never claim one. Keep V352Test +
  FeatureGuard.ownAiServerFirstAndLiveResearchWithNoKey passing.
- No dead ends (3.53): "Make the video" on a built-in (no-AI) draft first has the locked engine write it (Jobs.needsAiScript),
  waiting by itself if every AI is busy; after MAX_RESUMES background kills a job rests (REST_AFTER_KILLS_MS) and goes on,
  only a week-old job ends. Keep FeatureGuard.noAiDraftIsWrittenByAiBeforeTheVideoAndKilledJobsRest passing.
- Gemini Hydrogen (3.54, owner's order): Gemini.MAIN_MODEL = gemini-4-hydrogen is the main research/script/translate model,
  gemini-3.8-flash (PREVIOUS_MAIN) right behind it; named fast families rank with Flash (isFast), never with Pro; no
  Gemini 2.x in any list. Engine order, prompts and voice unchanged. Keep FeatureGuard.geminiHydrogenIsTheMainModel passing.
- Card help (3.55): CardHelp decides waiting (yellow) vs stuck (red), the Bangla reason and the one fix button; never let that
  button post or re-make a finished video. Keep V355Test passing.
- Small slips (3.56): ContentGate.tidy (no AI) runs at the end of applyScript and before the gate in render; it never invents
  words and never loosens the gate; dropUnsourced removes unproven number scenes only after the AI fixes failed. Keep V356Test passing.
- Video Studio 2 (3.56): the owner could not find the original signing key, so `-PsideBySide=true` builds a separate app
  (com.videostudio.app.two, alias videostudio2, own key sent to the owner in chat, never committed; signer SHA-256
  cc73da50521b511c801de93b7d239ae531c3cdead639a744a85d3b378705e056). Updates of it need that key.
- One topic per video (3.57, owner's order; "the AI works, don't touch it"): ai/TopicFocus filters WebResearch to the topic and cuts side
  stories from the finished script, word matching only, outside the locked engine. Picture searches match whole words
  (MediaFinder.relevance) and Pexels photos are checked too. Keep V357Test + FeatureGuard.oneVideoOneTopic passing.
- Videos in Bangla (3.58, owner's order: "only the language should be changed"): ai/Bangla.kt holds everything Bangla (prompt language note, script
  check, digits, labels, hints, brand names); default language Bangla + Pradeep once (Migrations.toBangla, also after an old backup is restored), English still selectable
  and unchanged. The locked prompt differs only in the language value, word count and words per second (V358Test proves it). Voice order: Gemini (free
  keys, paid) → BanglaVoice (Edge, one take per sentence, joined on MP3 frame borders) → one whole take; never the phone's voice. Every new on-screen
  word goes through tr() with a Bangla.LABELS entry. The free cloud gets Bangla only when its branch is ≥ 3.58. Look at build/frames_bn after render
  changes. Keep V358Test + BanglaFramesTest + FeatureGuard.videosInBangla passing.
