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
- Never add accessibility, SMS or notification-listener permissions.
- Renders must never fail or hang: keep `RenderSafetyTest` passing, never decode media during rendering, keep pictures
  capped with `MediaLoad.fit`, one render at a time, safe-mode retry before any error.
- Two apps from one code (3.31): flavor `studio` (Video Studio, key above) and `fun` (Fun Video Studio,
  com.funvideostudio.app, own key, signer SHA-256 `08176ac08f93ca02cc5af8387454cef66d85ec9b37c060977f1662f4b8b34122`).
  Tasks are `:app:testStudioDebugUnitTest :app:testFunDebugUnitTest :app:assembleStudioRelease :app:assembleFunRelease`.
  Every feature goes into both; the funny-skit format must keep the Explainer format working.
- Keep the APK light: no heavy SDKs or libraries that pull a newer Kotlin runtime (check the release APK stays ~14-16 MB);
  call AI services over plain HTTPS with OkHttp.

