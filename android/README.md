# Video Studio (Android)

Turns a topic into a finished vertical Short on the phone: Gemini researches and writes the
script, a Microsoft neural voice reads it, the app animates and renders the video, then posts it.

## What's new in 3.52: live internet research and your own AI server

- When Gemini can't research, the app now reads the live internet itself, free and with no key: today's Google News
  headlines, Wikipedia, Hacker News and the top pages, so scripts use up-to-date facts with their sources.
- Optional: your own AI server (Open WebUI, Harbor, Ollama, LiteLLM) writes every script first; if it is off or slow,
  the free AIs write it as before. Optional SearXNG search server. Setup kit in `server/`. The APK ships no model.

## What's new in 3.51: best of 3 free scripts

When the free AIs write a script, three of them already write at the same time. The app now waits up to 20 seconds for
the other two after the first one finishes and keeps the script with the best playbook score (hook, specifics, pacing,
loop ending, facts), not just the fastest one. Same free AIs, same order, same prompts; if only one answers, that one is
used, so a script never stops.

## What's new in 3.50: the Buffer box never disappears

- With a Buffer key set, the Buffer box always shows, even before any channel is connected, and says what to do.
- Uploads wait for Buffer instead of switching to Upload-Post (which answered 401); a key pasted into the wrong box
  can be moved to Buffer in one tap.

## What's new in 3.49: Buffer for 10-25 videos a day

- Each video is uploaded to Buffer once and handed over with an exact publish time, spread evenly through the day
  (TikTok up to 12 a day, Instagram and Facebook up to 25, YouTube 15). Buffer publishes them even when the phone is off.
- Extra videos wait on the phone, oldest first, and go to Buffer by themselves; nothing is dropped.
- Removing and re-adding a channel in Buffer keeps its waiting videos; an empty or disconnected Buffer shows a clear note.

## What's new in 3.48: every logo, Buffer that keeps posting, no cartoon people

- Every company and AI tool named in a video shows its logo (newest tools like NotebookLM, HeyGen, Manus, Genspark,
  Veo and Flux added, unknown tool names caught too; logos pop in as the voice says each name; works with no keys).
- Buffer: posts are spaced per platform (TikTok blocks bursts for 24 h), new channels such as Instagram are included by
  themselves, waiting or failed posts go out later by themselves, and a "reconnect in Buffer" note shows when needed.
- The 3D half no longer shows cartoon people; it shows the subject of the line.
- The 3.47 free script engine is locked and stays exactly as it is.

## What's new in 3.47: scripts are written with no keys at all

- A live test of a fresh install with no keys failed every script: the free AIs refused the app's long script
  instructions (Pollinations allows at most 16,000 characters).
- No-key AIs now get a compact version of the same playbook (same rules, same format, about 4,600 characters), and
  messy replies are repaired instead of thrown away.
- Live result with no keys: 11 of 11 scripts written, 12-90 s each, scores 77-100 after the improve pass.

## What's new in 3.46: the no-key free AIs keep working after a reinstall

- Live-tested with no keys at all: Pollinations writes a full script in about 6 seconds, and Kilo answers too.
- The app read a short "wait 45 seconds" from a free AI as "used up for the day" and benched it for 12 hours. It now waits
  exactly as long as the AI asks, and waits out short gaps by itself.
- Answers from "thinking" models are no longer thrown away. The free AIs still race three at a time, and a refusal starts the
  next one immediately.
- Honest limit: no-key AIs are shared and rate-limited. Your own free keys (restored, or built into your APK) give the
  steady 7-8 videos an hour.

## What's new in 3.45: keys that survive a reinstall, seven no-key writers, Buffer status

- **Built-in keys:** your own keys can be built into your APK (android/bundled-keys.txt, never committed). After an
  uninstall, or on another phone, they load by themselves on first start; a key typed in the app always wins.
- **Seven AIs need no key at all:** OVHcloud (9 models), Kilo (9 free models), OpenRouter, Pollinations, AI Horde,
  plus LLM7 (its free turbo model) and OpenCode Zen (its "-free" routes). They are tried one after another.
- **AI pictures with no key:** Pollinations' keyless image route fills in when no stock picture fits (still checked).
- **Buffer:** after uploading, every platform shows ✅ uploaded / ❌ not uploaded (with the reason) / ⏳ uploading.
- The restore-keys card is off the front page (still in Settings).

## What's new in 3.44: your three skill libraries + no-key writers fixed

- **Pixel bursts** (after pixelfx, MIT): coins, confetti, fireworks, comic POW, flames, smoke, level-up rings and
  sparkles pop on the spoken words that call for them ("billion", "fire", "record", "90%"...).
- **Shot moves** (after video-shotcraft, Apache-2.0): a slam impact on frame 1, a spotlight sweep over the hook,
  scan brackets landing on each burst.
- **Film looks** (inspired by Lemo-Opuscar's style families; original code): newsreel, risograph, CRT, blueprint,
  halftone or warm film, picked for the topic. Settings → "Pixel bursts + film looks" turns it all off.
- **No-key writers fixed:** Kilo's anonymous route moved back to api.kilo.ai/api/gateway (the old host went quiet),
  OVHcloud now uses its real model names and six models (its no-key limit is per model), OpenRouter's free list
  refreshed. Order unchanged: free Gemini keys → every free AI, 3 at a time → your Gemini key last.

## What's new in 1.7: edited like a pro team (same Gemini cost)

Built from research on what Shorts, Reels and TikTok reward: few swipe-aways in the first
2-3 seconds, completion, rewatches, a visual change every ~2 seconds, and channels that do not
look mass-produced (YouTube will not monetize templated, repetitive content).

- **Hook readable on frame 1** (the feed preview), then it comes alive.
- **A different look for every video** (`Look`): 4 caption styles (chip, colour-pop, boxed,
  glow) x 4 transitions (zoom-push, slide-up, whip-pan, iris) x 3 backgrounds (soft light, grid,
  aurora). Each new video differs from the previous one in all three; "Shuffle look" per video.
- **Your take:** an optional sentence of your own opinion on New video; the script always carries
  one reasoned take or insight (originality protects monetization).
- **Emphasis words:** Gemini marks the key word of each line; it gets a zoom punch, its own
  caption colour and an impact hit.
- **A visual change every ~2 s:** cut-ins inside long scenes; long photo scenes become 2-3 photo
  slideshows (Openverse searches are cached, so this spends no extra quota).
- **Seamless loop:** the last 0.45 s fade into the first frame.
- **Sound design:** pops when items appear, hits on emphasis words and numbers, a riser into the
  final scene; music follows the script's mood (energetic, calm, dramatic, playful) with
  plucked arpeggios for upbeat moods.
- **New scenes:** animated bar charts, timelines, and quote cards with the speaker's photo.
- **Packaging:** titles of 4-6 words with the keyword first, 3-5 hashtags, keyword spoken in the
  first line.
- Fixed: lines of multi-line text could bleed into each other (visible with lower-case text).

## What's new in 1.6: real pictures and logos, no keys needed

- **Pictures matched to the script, free and keyless** (`MediaFinder`): Pexels when a key is set,
  then the Wikipedia image of the named person, place or thing, then Openverse (Creative Commons
  photos from Flickr, Wikimedia and others), then Wikimedia Commons. Prefers large portrait images;
  never repeats a picture in one video. Credits go to `credits.txt` in the project folder.
- **Logos of every brand the video mentions:** Simple Icons vector logos in the brand's own
  colour (3,000+ brands), else Google's 256 px site icon. A new **logo** scene (brand tile with
  glow, light sweep, spring pop, pulsing rings) and a logo badge on any scene naming a brand.
- Gemini (same single call) now marks brands, websites and Wikipedia topics per scene.
- No more emoji fallback when no picture is found: the brand's logo, else clean typography.
- New colour styles: Noir Gold, Aurora, Crimson.
- Wikimedia and Openverse requests identify the app (User-Agent), as their API rules ask.

## What's new in 1.5

- **Gemini quota (HTTP 429) no longer stops a video.** A per-minute limit waits the time Gemini
  asks for and retries. A daily limit (or a model with no free quota) moves to the next model:
  the research model, the script model, then gemini-2.5-flash, gemini-2.5-flash-lite and
  gemini-2.0-flash; models out of quota are skipped until the midnight-Pacific reset. If research
  has no quota anywhere, the script is written without it. Only when every model is out does the
  app stop, with a plain message.
- **Google sign-in no longer hangs after "Continue".** Android froze the app while the browser
  was in front, so its loopback sign-in server never answered. A short foreground service
  (`KeepAliveService`, with a notification) keeps it awake during sign-in, and there is a
  Cancel button.

## What's new in 1.4: better video at the same Gemini cost

Everything below runs on the phone; Gemini is called exactly as before.

- **Sharper master file:** 12 Mbps at 1080p 30 fps (16 Mbps at 60 fps), H.264 High profile,
  variable bitrate (Android 12+ keeps a minimum quality), BT.709 colour tags. Falls back step by
  step on phones whose encoder refuses a setting.
- **Optional 60 fps** (Settings → Voice and video) for silkier motion.
- **Platform safe zones:** graphics stay in 300-1150 px and captions around 1330 px on the
  1080x1920 frame, clear of TikTok, Reels and Shorts buttons and captions.
- **Motion:** zoom-push transitions between scenes, a slow camera push-in, spring pops on list
  items, captions and buttons, soft text shadows, vignette and fine film grain.
- **Real footage:** with a Pexels key, photo scenes play portrait stock video clips full-screen
  (free Pexels video API), falling back to a photo, then an emoji. Gemini is asked for 2-3
  such scenes when footage is available.
- **Sound:** voice high-pass and compression; music generated on the phone (no licences), about
  16 dB under the voice while speaking and 8 dB in pauses; a whoosh on each scene change;
  loudness about -14 LUFS with a -1 dBFS peak limit; AAC 160 kbps at 48 kHz.

## What's new in 1.3

- Ready for updates: every future version installs over this one and keeps your videos and
  settings (see Updates below). Settings → About shows the installed version and build.

## What's new in 1.2

- **Post to all, with nothing to set up.** One button opens TikTok, Instagram, YouTube and
  Facebook (plus X, Threads, LinkedIn or WhatsApp if ticked) one after another. Each app opens
  with the video attached and the caption on the clipboard (the title, for YouTube). Post there,
  come back, and the next app opens after a 3-second countdown, with Skip, Stop and "open it again".
  No API keys, no accounts to connect, no backend: you are already signed in to those apps.
- The video is saved once to Movies/Video Studio and shared from the gallery, which every app accepts.
- Removed the Upload-Post connection (it needed an account and an API key).
- YouTube direct upload with your own Google Cloud client moved to Settings → Advanced and only
  shows on the video screen once you have signed in there.

## Build

Needs JDK 17 and the Android SDK (platform 35).

```
cd android
./gradlew :app:testDebugUnitTest   # unit, Robolectric, screen and update tests
./gradlew :app:assembleRelease     # app/build/outputs/apk/release/app-release.apk
```

If Maven Central rate-limits downloads on your machine, run Gradle with `CENTRAL_MIRROR=1` to
also use Google's mirror of it.

## Updates

An update installs over the app on the phone only if all three hold:

1. **Same signing key.** Android refuses an update signed with another key. The release key's
   certificate SHA-256 is `2b18af11…d6c14` (`releaseCertSha256` in `app/build.gradle.kts`).
   GitHub Actions reads the key from three repository secrets: `RELEASE_KEYSTORE_BASE64`,
   `RELEASE_KEYSTORE_PASSWORD` and `RELEASE_KEY_ALIAS` (`videostudio`). With
   `REQUIRE_RELEASE_KEY=1`, which the workflow sets, the build stops if the key is missing or
   different, and the workflow checks the finished APK's certificate again. Locally the key is
   read from `android/keystore.properties`, which is never committed:
   `store.file`, `store.password`, `key.alias`, `key.password`.
   Never commit the key: this repository is public.
2. **Higher version code.** `versionCode` comes from the build time (minutes since
   2025-01-01), so a later build is always higher. Builds before that: 1.0 = 1, 1.1 = 2, 1.2 = 3.
   Raise `versionName` by hand for each release.
3. **Readable data.** `Migrations` runs at every start-up. Never rename or remove keys in
   `project.json` or `Settings`; add new ones with defaults. When data has to change shape, bump
   `Migrations.CURRENT` and add a step. `UpdateCompatTest` loads data saved by 1.0 and 1.1.

The application id `com.videostudio.app` must never change either.

## Layout

- `ai/` Gemini client and the research/script prompts
- `voice/` Microsoft Edge neural voice (with word timings) and the phone's own voice as fallback
- `render/` timeline, scene painter (all scene types, captions, transitions), stock media, soundtrack mixer (`AudioMix`) and the H.264/AAC encoder
- `upload/` `PostAll` (the Post to all queue), `Share` (opening each app), `YouTube` (optional direct upload)
- `work/` background jobs, foreground service and the pipeline steps
- `ui/` Compose screens

## 1.8: YouTube rules and monetization

- **YouTube check** on the Video tab, before posting. It checks: audience (made for kids), swearing, clickbait titles, sources, sensitive topics (health, money, news, elections), picture licences, original music, AI disclosure, paid promotion, and whether the video is too close to an earlier one.
- **Made for kids** and **Paid promotion** switches, per video. Direct uploads send both to YouTube (`selfDeclaredMadeForKids`, `paidProductPlacementDetails`).
- **The script writer follows YouTube's rules**: advertiser-friendly language, honest titles, careful health and finance claims, real quotes only. It also flags sensitive topics and child-directed videos.
- **Pictures**: only licences that allow commercial use *and* changes (Openverse `commercial,modification`). Credits go into the YouTube description, and a short version goes into captions.
- **Disclaimers** are added automatically: "not medical/financial advice" and "Includes paid promotion".
- **Settings → Get monetized**: what the YouTube Partner Program asks for.

## 1.9: never stuck, US scheduling, free motion graphics

- **Auto-switch AI models.** The app lists every model the Gemini key can use and tries them in order: newest Gemini Flash, Flash-Lite, Pro, then **Gemma**, which has a much larger free daily quota on the same key. JSON mode and Google Search are only sent to models that support them. If every free model is used up, a background job (JobScheduler, survives restarts) writes the script again after the midnight-Pacific reset and sends a notification. Free tier only, so the cost stays the same.
- **Schedule for US viewers.** Pick a zone (ET, CT, MT, PT), a day and a time; the best US Shorts times are preset. "Schedule on YouTube" (direct upload) sends the video private with `publishAt`, and YouTube makes it public on its own servers, so the phone can be offline at that time. With no connection when you tap, it uploads by itself once online. "Schedule in the YouTube app" opens YouTube with the video and the title copied, and shows the matching time on your phone for Visibility → Schedule. Note: API uploads from unaudited Google Cloud projects stay private until YouTube's free API audit passes.
- **Animated emoji**: Google Noto Animated Emoji (Lottie, CC BY 4.0), cached on the phone.
- **Pop-out photos**: ML Kit subject segmentation on the phone; the headline sits behind the subject.
- **Display fonts** per caption style: Poppins ExtraBold, Anton, Archivo Black, Bebas Neue (OFL, licences in assets/fonts).
- **More free pictures**: NASA Image Library (public domain) and The Met (CC0), chosen through the script's `library` hint. Optional Pixabay key for HD photos and stock video (Pexels has paused new keys).

## 2.0: more free AI for scripts

- **Backup AI chain.** Scripts are written by Gemini first, using every free model on the key. When all of them are out, the app moves on to free OpenAI-compatible services, each with its own optional free key: Groq (about 1,000 requests a day), NVIDIA, Mistral, and OpenRouter (free models only). The last resort is the keyless Pollinations endpoint, which can be turned off. A service that hits its daily limit is rested and skipped; an answer that isn't a usable script moves on to the next model.
- **Fix:** a per-minute Gemini limit used to mark a model as used up for the whole day. It now rests the model for 3 minutes only.
- Research (Google Search) is skipped, not failed, when Gemini can't do it; the script is then written from general knowledge.

## 2.1: never-stop script chain, Liquid glass look

- **Ten free AI services, instant switching.** The order is Z.ai GLM Flash (free Chinese models, the most room), NVIDIA, every free Gemini/Gemma model, Groq, Alibaba Qwen (Singapore free quota), Mistral, OpenRouter free models, SiliconFlow, Cloudflare Workers AI, then Pollinations (new gen.pollinations.ai endpoint, key optional). With backups configured, a Gemini per-minute limit no longer waits: it switches at once. Used-up services rest and come back. If all of them fail, the background retry comes after 20 minutes, then after the daily reset. Settings shows a status for each service.
- **Liquid glass look** (Settings → Video look: Mix / Liquid glass / Classic dark), built from a study of popular AI-tutorial Shorts:
  - Pastel mesh light theme with frosted glass cards; problem, myth and data scenes switch to a midnight-violet dark theme with a radial wipe.
  - Blur-in kinetic captions on a glass pill, with gradient-filled punch words.
  - UI micro-events, each with a click sound: a cursor taps "send" on the hook card and clicks list items as they pop; a toggle flips from MYTH to FACT; percent stats fill a glass progress bar; photos play in a floating phone mock-up; the ending has a notification banner and a comment box.

## 2.2: the script step never fails

- **Built-in writer** (`ai/BuiltInWriter.kt`): no AI, no key, no quota. It looks the topic up on Wikipedia (REST search + summary, keyless), falling back to DuckDuckGo instant answers, and builds a full script with the usual beats: hook, promise, facts as stat/photo/list/statement scenes, the creator's take, payoff and comment question, plus titles, hashtags and sources. Offline it writes a grammatical, structured script from the topic alone.
- It runs automatically whenever every free AI fails (quota, bad key, no internet), so writing a script never ends in an error. The Script tab says when the built-in writer was used; tap Rewrite later for an AI version.
- Free research: when Gemini's search research is used up, Wikipedia facts become the research notes for the AI writers.

## 2.3: more pro looks, tier lists, 60-second default

- **Paper sketch look** (whiteboard and stick-figure explainer style): cream ruled paper with a red margin, Permanent Marker lettering (Apache 2.0), yellow highlighter captions with red punch words, hand-drawn stat circles, wavy underlines and wobbly sketched cards.
- **Kinetic type look**: on a dark screen, the spoken words of statement, question and emoji scenes stack up huge, each one slamming in as it is said. Punch words get their own line in colour, and older lines scroll up.
- **Tier list scene** (`"type":"tier"`, items like `S: name`) in every look: S/A/B/C/D rows, with each item popping in along with a sound.
- Settings → Video look: Mix / Liquid glass / Paper sketch / Kinetic type / Classic dark.
- **60 seconds is the default length.** Scripts under 85% of the word target are lengthened once. If the recorded voice is more than about 5 s off the target, it is re-recorded slightly slower or faster (at most ±12 points).

## 2.4: hook intro (first ~5 seconds)

Every look now opens the way top Shorts do:
- Frame 1 stays clean and readable (the feed preview), on a vivid rotating colour sunburst.
- From the second frame: an impact flash, RGB-split glitch and screen shake, with a boom sound.
- A colourful confetti burst and a shockwave ring come out of the hook.
- The hook's key word slams in as a tilted colour sticker when it is spoken, with a second shockwave and shake.
- Three bright diagonal stripes wipe across the cut to the second scene, with a whoosh.
- The colour fades out gradually by 5 s. Colours rotate per video.

## 2.5: captions and hashtags for every app, typed in automatically

- **A caption made for each app** (`upload/Captions.kt`), from the script with no extra AI call:
  - TikTok and Instagram: 5 hashtags at most (their new limit), with #fyp / #reels
  - Facebook: a short version with 3 tags
  - YouTube app: the title plus #shorts within 100 characters
  - X: fits 280 characters; Threads: 1 tag
  - Disclaimers, picture credits and the AI label are included where there is room.
- The Post-to-all card shows every app's caption with a Copy button. Each app's caption is on the clipboard when that app opens.

## 2.6: installable again

- Removed the accessibility "auto-fill captions" helper added in 2.5. Google Play Protect blocks sideloaded APKs that ask for accessibility access, so 2.5 could not be installed. The per-app captions and hashtags stay: each app's caption is copied as it opens.
- Rule for future versions: no accessibility, SMS or notification-listener permissions; Play Protect blocks those in sideloaded apps.

## 2.7: top-class scripts (playbook + quality gate)

- **Script playbook in every AI request:**
  - 10 proven hook formulas; the AI writes 5 hook options with different formulas, scores them and uses the best
  - hook rules: 5-10 words, keyword, a number or named tool, no "Hey guys" or "Did you know"
  - a timed 60 s structure: hook, promise/stakes, setup, a re-hook every ~12 s, escalating concrete beats, payoff with one action for today, comment trigger, loop line
  - language rules: sentences of 4-12 words, "you", at least 3 numbers or names
  - a banned-cliché list (unlock, delve, game-changer...)
- **Quality gate** (`ai/ScriptCheck.kt`): scores every script 0-100 on the phone. Below 80, one targeted rewrite fixes the listed issues, and it is kept only if it scores higher.
- **Hook picker:** the other hook options appear on the Script tab; tap Use to swap.
- **Best free writers first:** Kimi K2 and DeepSeek on NVIDIA and Groq, GLM on Z.ai, DeepSeek/Kimi first on OpenRouter.
- **Built-in writer:** bold-claim hooks from numeric facts, plus a re-hook line.

## 2.8: verified logos, relevant pictures

- **Logos are verified, never guessed** (`MediaFinder.logo`):
  1. Simple Icons only on an exact name match, and the icon's own source site must be the brand's official domain ("Gemini" on gemini.google.com becomes Google Gemini, never the Gemini crypto exchange).
  2. Otherwise the logo from the brand's Wikidata entry (Wikimedia Commons), only if that entry's official website matches the domain. A Wikipedia title from the script picks the exact entry.
  3. Otherwise the site icon of the official domain, only when that domain is confirmed to be the brand's.
  4. Otherwise no logo: the scene shows the brand name in clean type.
- Removed the guesses that caused wrong logos: first word of the brand, start of the domain, and invented "brand.com" domains.
- **The script must give** the exact official brand name and product domain, plus a Wikipedia title for logo scenes, and leave brands out when unsure.
- **Photos must match the scene:** Openverse, Commons and Pixabay results are kept only if their title or tags contain the search words (at least half of them for longer searches), and the closest match wins.

## 2.9: every video is 50-60 seconds

- Length choices are 50 / 55 / 60 s (default 60); older 30/45 s projects are lifted to 50.
- The AI gets a hard word range inside 50-60 s (150-174 words, about 2.9 words per second), with a scene count, and is told that fewer words means a failed script.
- The quality check fails scripts under the range (or over 60 s) and asks for a rewrite.
- **Guarantee:** if a script is still short, the AI is asked once more. Then keyless Wikipedia fact scenes are added before the ending, and finally a short recap scene.
- The voice is re-recorded slower or faster (at most ±12 points) when it lands outside 50-60 s. A video just under 50 s holds its ending (comment question on screen, music playing) for up to 4.5 s.

## 3.43: take back an update — go back to a previous version
- Every version you install now quietly saves its own APK into Download/VideoStudio/versions (the newest four; the
  folder survives a reinstall).
- Settings has a new card, "⏪ Go back to a previous version", listing the earlier builds. Tap one and Android puts
  it back. Because it is older, Android asks you to uninstall the current one first — that is normal; your keys are
  backed up, so afterwards just tap "Restore my keys and settings" and nothing is lost.
- No new permission: the system installer does the install; the first time, Android asks you to allow installing apps
  from Video Studio.

## 3.42: more no-key writers + fixed the one that went quiet
- Your Pollinations (a main no-key writer) likely went quiet because it was pointed at gen.pollinations.ai, which now
  wants a key. 3.42 points the no-key tier back at the route that still answers anonymously (text.pollinations.ai/openai).
- Added AI Horde, a no-account free writer (public anonymous token, no signup), tried last so its slower queue never
  holds up the faster free AIs.
- I deep-researched the current keyless landscape. Honest results: Hack Club AI and LLM7 now need a free key, and the
  "no-key ChatGPT" projects on GitHub are reverse-engineered scrapers that get banned fast — I did NOT use those.
- When every free AI is briefly down, the job now says so clearly and finishes itself when one frees up (it is not a
  dead failure). There is still no unlimited free AI without your own keys; this gets the most from the keyless ones.

## 3.41: four free AIs run with no key at all
- You told me you only ever set the premium Gemini key — everything else was my setup. The truth: what was writing
  your scripts for free was your Gemini key on its FREE tier (your cap stops any paid spend), plus two keyless helpers
  (Pollinations, OVHcloud). The other ~25 services sat idle because they need a key, and no key was ever embedded.
- 3.41 turns on EVERY free AI that has a real keyless/anonymous tier, by default, no setup: OVHcloud, Pollinations,
  OpenRouter (its ":free" models) and Kilo's gateway — four no-key writers behind your Gemini free tier.
- Honest limit kept: the other services each still need their own free key (created by you when signed in). Keys are
  never scraped, baked into the app or shared — those die within hours and get accounts banned, which is exactly the
  breakage you lived through. So there is still no unlimited free AI without your own keys; 3.41 gets the most from the
  free-and-keyless ones plus your capped Gemini key.

## 3.40: runs on free — waits out per-minute limits instead of failing
- The "Failed … every free AI used up for today" you saw was usually wrong: the log showed every model "busy for a
  minute", which is a per-minute rate limit, not the daily quota. The app gave up too early and asked you to wait hours.
- Now, when everything is only busy-for-a-minute, the engine waits out the short cooldown (within its 150 s budget) and
  tries the FREE AI again — so one free-tier Gemini key really writes the script, with no paid AI. If it still can't, it
  retries itself in ~2-3 minutes (not 20), and the message says "busy for a minute", not "used up".
- This only waits when everything is throttled, so normal (working) scripts stay as fast as before.

## 3.39: Restore accepts the keys file; keyless engine
- The "Restore my keys and settings" button used to accept only the encrypted .vsbak backup, so picking the keys file
  (or having no backup from the old install) showed "not a backup from this phone". It now accepts the .vsbak, the
  filled-in VideoStudio-keys.txt, or a plain settings JSON — whichever you pick.
- Pollinations' free keyless tier is now called with a referrer, so the engine can still write scripts with no keys at
  all (best-effort and rate-limited). For reliable free use, one free Gemini key (one link) is still the real answer.

## 3.38: one file for all your free AI keys
- "Make / refresh the keys file" (home and Settings) writes Download/VideoStudio/VideoStudio-keys.txt. It lists every
  free AI the app can use — free Gemini, Z.ai, NVIDIA, Groq, LLM7, Cerebras, SambaNova, Hugging Face, GitHub Models,
  Scaleway, ModelScope, OpenCode, Gonka, Ollama, Kilo, Cohere, Agnes, Grok, Chutes, Glhf, OVH, Alibaba, Mistral,
  OpenRouter, SiliconFlow, Cloudflare, Pollinations, plus Pexels and Pixabay for pictures — each with the page where you
  make your own free key and an empty slot to paste it into.
- Fill in the keys you want (you do not need all of them), then "Import keys from a file" loads them all in one tap.
- Keys are always created by you, signed in to each service. The app never collects keys from the internet.

## 3.37: your AI keys survive a reinstall (the "no AI could write" error)
- Why it happened: uninstalling an Android app deletes all its settings. After the reinstall only the Gemini key you
  typed in again was there; every free key (free Gemini keys, Z.ai, NVIDIA, Groq...) was gone, so each script fell
  through to that one key, which was used up, and only a draft was saved.
- Now the settings are saved by themselves, encrypted, in Download/VideoStudio/VideoStudio-settings.vsbak (Android keeps
  that folder after an uninstall). After a reinstall the home screen shows "Restore my keys and settings": tap it and
  pick that file. Android's own backup keeps them too (only when encrypted).
- The paid key's last try always asks at least once (before, earlier "used up" marks made it give up with "0 tried"),
  and a short "busy" limit no longer counts as used up for the whole day.

## 3.36: every video in 5 languages (Hindi, Bangla, Spanish, French, Portuguese)
- Why translations seemed broken: they were only added on the direct YouTube upload, so videos posted through Buffer
  got none. Now, with the YouTube sign-in in Settings, the app finds the Buffer-posted video on your channel and adds
  the title, description and subtitles in the 5 languages (and the rest you picked); it keeps trying for 2 days.
- The 5 are always on and first. YouTube shows each viewer their language and remembers it for their next video.
- The voice is labelled English (Original) on every upload, so YouTube's own automatic dubbing works on your videos.
- The voice in all 5 languages: natural voices (Gemini, then Microsoft neural), same music and sound effects, fitted to
  the video. On the video's page, "Voice languages" saves them and opens YouTube Studio → Languages → Add dub
  (YouTube lets only Studio add audio tracks; no app can).
- Facebook and Instagram: turn on "Translate your voice with Meta AI" once (Meta does the voices; apps cannot).

## 3.35: videos finish even when the phone is offline or the app is closed

- **Zero-setup free cloud.** Nothing to set up and no token. The moment a video starts, it is also sent through the free ntfy.sh relay to an always-on free worker: GitHub Actions in the owner's public repository, running a virtual Android phone with this same app. Each job is encrypted with its own key. The worker writes, voices and renders the whole video. Each worker queues the next, so one is always online.
- **The result comes home by itself.** The finished video is left as an encrypted download that only the phone can open. The phone brings it home without being opened: a background Android job runs every few minutes and the moment the connection is back, and it also runs when the app opens. If the phone finished first, it tells the cloud to stop.
- **Keys stay private.** A small Vercel "key opener" unwraps job keys only for the owner's own workflow, proved with GitHub's signed OIDC token. The relay, the logs and the download see only encrypted bytes. Social sign-ins are never sent.
- **Rendering never goes back to 0 %.** The video is made in pieces cut at scene starts and kept on disk. A job that Android cut off keeps its recorded voice and goes on from the last finished piece. The pieces are joined with the sound, without encoding again.
- **Pause the cloud** with Settings → Free cloud, add `android/cloud/worker.off`, or disable the "Cloud worker" workflow.

## 3.34: the whole 3D half in the Zack D. Films style

- **No more wireframe people in neon tunnels (owner: "avoid this disgusting thing", chose "Zack style everywhere"; the top
  half keeps its pictures).** Every built-in 3D scene now stands in the bright studio sky (sky blue, white studio, sunrise,
  mint; space for the globe and the rocket) with solid, softly lit surfaces. Each scene still gets its own look (camera,
  entrance, motion, sky, a soft light tint), but wireframe, hologram, neon, glitch and x-ray become clay, glass, chrome
  or solid, and the dark tunnel, code-rain and circuit stages are no longer drawn behind built-in 3D.
- **Real-looking people.** The 12 character actions (walking, typing, thinking, celebrating...) show a solid person:
  a coloured T-shirt with sleeves, jeans, shoes, a shaded head with ears, short, bun or long hair, eyes, brows and a
  smile; bigger in the frame, with a different outfit, skin tone and hair in each scene.
- **Acted-out story scenes from his shorts** (studied from the five videos the owner sent): a price tag that swings and
  drops from the line's first price to its second ("$50 ... $40"), a cash register counting the TOTAL (or $0.00 when
  people spend less), a rubber stamp slamming FIRED / TRANSFER / APPROVED... on a folder, a ranked list where the line's
  subject climbs to the top (transplant list, waiting list, top 10), a calendar tearing pages up to "30 days", a table of
  24 jars that shrinks to 6 with one picked up, a top-down crowd where the line's 3% turn green, a shop front with its
  name and a SALE sign, and the kidney inside view (blood in, filters, clean blood out, urine). They use the line's own
  words and numbers, and come before the icon-style shots (after the inside views).

## 3.33: inside-view 3D explainers, and a headline is all it takes

- **3D that shows how things work (owner: "if you speak about a data center, show the data center inside").** I studied the
  claude-animation-skills "zach-d-films" skill and two of Zack D. Films' most-viewed shorts shot by shot (the gas pump,
  88 M views, and the blood vessels, 158 M views). They share one formula: a plain bright sky-blue studio, the outside of
  the thing first with a fast push-in, then the camera goes through it (cutaway, x-ray, exploded view), the mechanism
  working inside with colour-coded flows (blue = normal / cool / in, red-amber = changed / hot / out), a close-up on the
  part that matters, shots of 2-4 s on each sentence.
  - The 3D half now has 15 inside views built that way: data centre (cold air up through the floor into the racks, hot
    air out to the cooler), chip (lid lifts off, transistors switching), heart (four chambers, blue and red blood),
    brain (neurons firing), battery (lithium ions crossing), electric car (battery pack, motor, energy to the wheels),
    phone (exploded layers), lungs, undersea cable (cross-section with light in the fibres), rocket (fuel, oxidiser,
    thrust), virus and cell, solar power, AI model (tokens through layers to the next word), bank (deposits, loans,
    interest) and the Earth's layers.
  - Whenever a line names one of these, its inside view comes first; parts are named one by one with call-outs (English
    videos), the key moment gets the red force ripple and a small shake, and the camera pushes in on the mechanism.
  - Every scene still gets its own look: the studio sky changes (sky blue, white studio, sunrise, mint; space and
    underwater where they belong) along with the camera, entrance and light. The rule "never the same animation twice in
    a video" stays.
- **Put the headline and walk away (owner: "even offline; if the free AIs are used up it must continue by itself").**
  3.32 restarted jobs Android killed, but a job that FAILED was over: offline, used-up free AIs or no natural voice
  meant a message and a tap. Now nothing is a dead end:
  - Offline: the job waits and goes on the moment the phone is online (an Android job that needs a connection, plus a
    connection listener while the app is alive, plus opening the app).
  - Free AIs used up: it tries again by itself every 10, 20, 40, then 60 minutes (other free AIs come back sooner than
    the daily reset); no natural voice: 5 to 80 minutes; anything else: 2 to 60 minutes, 12 times.
  - The one-tap New video chain goes all the way to the finished video: a draft written without AI is written again
    later, and once the script is done a retry only makes the video (no second script, no extra AI calls).
  - Jobs are kept for 7 days (was 36 hours); opening the app finishes right away what can be finished now.

## 3.32: every video finishes by itself, plus a free cloud phone

- **Root cause (owner: "I minimise or close the app and the video is not finished").** Only new scripts could resume. Renders, uploads and auto-posts lived only in the app's memory, and Android kills apps in the background: swiped away, battery saver, low memory, phone makers' task killers (Xiaomi, OnePlus, some Samsung phones even stop foreground services), and Android 15's 6-hour daily limit for background services.
- **Fix on the phone (always on):**
  - Every job (script, video, upload, auto-post) is written to disk the moment it starts and removed only when it ends.
  - A job Android cut off starts again by itself:
    - on every app start;
    - from the background service, which Android restarts after a kill;
    - from a watchdog Android runs every few minutes while anything is unfinished, even with the app closed and after a phone restart.
  - Auto-post never posts twice: networks already posted to are skipped.
  - A notification says when a video is ready while the app is not on screen.
  - The app asks once to be allowed to work in the background (Android's own one-tap question; also in Settings).
  - On Android 15 the service uses the separate "media processing" budget and lets go politely at the limit, so the watchdog keeps going.
- **Free cloud phone (optional, about 1 minute to set up):** Settings → Cloud → Get my GitHub token → paste → Set up.
  - The app creates a public repository `videostudio-cloud` in the owner's GitHub. Public repositories get unlimited free GitHub Actions minutes on 4-CPU machines that can run a hardware-accelerated Android emulator.
  - Every video is then also made there, on a virtual Android phone running the very same app version (uploaded once per version).
  - Whichever finishes first wins. If the phone stopped the app, the cloud video comes back by itself (watchdog, app start, or "Check the cloud now").
  - AI and voice keys go only as an encrypted GitHub Actions secret: libsodium sealed box, written in Kotlin and checked byte for byte against libsodium. YouTube, Buffer and Upload-Post sign-ins never leave the phone; posting stays on the phone.
  - Why GitHub: the free servers we looked at either need a payment card (Oracle Always Free), sleep when idle, or are too small to render video. Only GitHub Actions gives free, unlimited, 24/7 machines that can run Android itself.
  - Proven live (6 Dec 2026): the cloud script ran this app on a free GitHub virtual phone and made a full video from a saved script: 61 s, 1080x1920, 30 fps, voice and sound, split screen, in about 9 minutes from start to finish (including building the app). The first try showed one bug (the cloud phone saved the GPU setting with the wrong type and stopped at the voice); it was fixed and the test now checks it. The proof workflow (.github/workflows/cloud-proof.yml) now only runs when started by hand.

## 3.31: one-tap Instagram, Facebook and TikTok with Buffer, never the same topic twice

- **One tap to every network (owner: "like YouTube now").** The owner's Buffer account already has Instagram, the Facebook Page and TikTok connected, and Buffer is an approved app on each network, so no developer account is needed.
  - One-time setup on the video screen: "Open Buffer → Settings → API", create a key (all permissions), paste it, tap Check. The connected channels appear, all ticked.
  - "Upload to all automatically" uploads the video to Buffer once, then publishes right away: a Reel on Instagram (also shown in the feed), a Reel on the Facebook Page, a video on TikTok, each with its own caption and the AI label. YouTube keeps the direct upload (or a YouTube channel ticked in Buffer).
  - It runs as a background job; results are shown per network. Upload-Post stays available as the alternative.
  - The key lives only on the phone (never in the app or the repository).
  - Checked live on the owner's account with the app's own code: upload of a 5 MB video in about 1 s, a draft on TikTok, the Facebook Page and Instagram, each deleted again.
- **Never the same topic twice.** Every topic and finished title is remembered, even after a project is deleted. New video spots the same subject in other words ("How Nvidia became worth 4 trillion" = "Nvidia's 4 trillion valuation explained", but not "Apple's 4 trillion valuation"), shows what was already made and blocks "Write the script". Ticking "completely different angle" allows it, and the AI is then told the titles already made so it takes a new angle, hook and facts.

## 3.30: 15-20 pictures for real, multi-language, Reels tactics

- **Pictures (owner: recent videos had only 0-2).** The free photo sites (Openverse, Wikimedia Commons) refuse busy connections with "too many requests", and each scene stopped after its first miss. Now:
  - Every scene in the picture half fills all its picture slots (one per ~1.9 s, the slideshow pace).
  - Each scene works down a ladder until its slots are full: its own search, its Wikipedia article's photos (10-30 per company, product or person, no key needed), each company it names, then the video's main topic and the topic's own article.
  - A busy site gets one short wait and a second try. 8 downloads run at once. Every picture still passes the picture check.
  - With a free Pollinations key, a scene about an idea (no named person or company) can get a made-to-measure illustration as the last step.
- **Multi-language (on by default).**
  - YouTube shows each viewer the title and description in their own language, with 8 languages by default, picked in Settings.
  - Viewers can pick subtitles in their language from the CC menu: English plus 5 languages by default.
  - All of this is one free AI call per upload, after the video is made, so script speed is unchanged.
  - Facebook and Instagram: the app shows how to turn on Meta's "Translate your voice with Meta AI". Viewers then hear the voice in their language. Only Meta can switch that on.
- **Tactics from the owner's reference Reels page** (78.9K followers; reels with 3.6M, 582K and 217K plays):
  - A delayed reveal: three quick escalating beats, then the twist at 70-80% and a short reaction line.
  - A teaser first line on Instagram, Facebook and TikTok ("X happened. Then Y. 😳") instead of the plain title.
- YouTube sign-in now also asks to manage captions. An account signed in before 3.30 signs in once more to get subtitle tracks.

## 3.29: automatic upload first, no app opens

- The video screen now starts with **Upload automatically**.
  - **Before setup:** the one-time setup is right there (free Upload-Post account, key, Connect accounts, Check, Facebook Page). There's no need to go to Settings.
  - **After setup:** one button uploads to YouTube, Instagram, your Facebook Page and TikTok by itself, with results shown per network. YouTube uses your direct YouTube upload when it's signed in.
- "Or post in each app yourself" (the old Post to all) stays below as a fallback.

## 3.28: post to your Facebook Page, Instagram and TikTok

- **Connected accounts (no keys):** Sign in or Install buttons for Instagram, your Facebook Page and TikTok, plus your Page and account names.
  - Facebook videos go to your **Page**, not your personal profile, through Meta Business Suite. You pick the Page there once, and can post Instagram from the Page too.
  - Post to all then opens each app with the video and caption, and you tap Post.
- **Auto-post (optional, like Buffer or Metricool):** Upload-Post is already approved by Meta and TikTok, so you need no developer account.
  1. Paste one Upload-Post key.
  2. Tap Connect accounts, then sign in to Instagram, Facebook and TikTok with one click each.
  3. Tap Check, and pick your Facebook Page from the list.
  4. "Upload directly" sends the video to all of them by itself.

  The free plan covers 10 uploads a month; TikTok may need a paid plan.

## 3.27: 3D characters, a logo for every tool, 15-20 pictures

- **3D characters doing tasks.** Character-led 3D explainers are what's trending, so a clean 3D mannequin now acts out the line. It has 12 actions: walking, running, typing at a desk, thinking, presenting a chart, lifting a box, celebrating, scrolling a phone, waving, shrugging, reading and detective. Each is chosen from the scene's words, with a small boost so characters show up often, and still never twice in a video.
- **Every company and tool gets its logo:**
  - every brand in a line, not just the first, and the script now lists them all
  - about 60 more AI and tech tools known
  - Claude, Gemini, Copilot and similar names count in tech videos, even at the start of a sentence
  - extra logos pop in as a row of logo tiles
  - the logo badge now shows in the split screen (it was above the frame before)
- **15-20 pictures a video:**
  - the hook gets a picture
  - more scene types get backdrops
  - a new picture about every 1.5-2 s
  - 5-8 photo scenes

  Every picture is still checked, with the free Gemini keys first.

## 3.26: free first, paid last, and scripts never stop

- **Order:**
  1. Free Gemini keys: projects without billing, so the same models, Google Search and quality at no cost. You can add several, and they rotate.
  2. Every free AI, raced three at a time: the first usable script wins, so it isn't slower.
  3. The paid Gemini key, only when all of the free ones fail.

  The same order applies to research, writing and fixes.
- **Free AIs:** 5 more providers (Cerebras, SambaNova, Hugging Face, GitHub Models, Scaleway), 26 in all. Each one now rotates through up to 6–10 of its models, so hundreds of free models are in play.
- **Tested live on 3 Dec 2026:** LLM7 and Pollinations stopped working without a key, and OVHcloud's anonymous tier was rate-limited. Free means free keys; the app links to each one.
- **No repeated judge card:** the ending no longer repeats the mid-video poll question (seen in a live test). It asks "Your final verdict?" with the same A/B answers.
- **Built-in draft card:** it now says plainly that the draft is never made into a video, and how to avoid it.

## 3.25: 2,048 3D styles, each at the right moment

- **Two new style dimensions:**
  - lighting moods: neutral, golden hour, moonlight, magenta neon, sunset, emerald, noir and fire glow
  - motions: steady, float, breathe and sway

  With the 8 materials and 8 stages, that's 2,048 named styles, each with 8 camera moves and 6 entrances: 98,304 looks per subject.
- **The right style at the right moment.** Each scene's moment picks from the styles that fit it:
  - hook: bold (neon or chrome, whip zoom, pop)
  - numbers: clean (studio, solid or chrome, dolly push-in)
  - good news: warm golden or sunset light
  - bad news: noir or moonlight, Dutch tilt
  - AI and tech: hologram, wireframe or neon on hex tech
  - people and nature: clay or glass in floating dust
  - judge question: dramatic light rays
  - ending: mirror floor or pedestal

  Neighbouring scenes never share a material, camera, stage, entrance or light.

- **Never twice in a video:** every scene gets a different animation. When the best one is already used, the next most relevant unused one is picked. The judge poll keeps the scales, the ending gets a target or trophy, and a second brand shows its official logo badge on top.
- **AI, tech and ICT styles:**
  - materials: glitch (RGB-split) and X-ray
  - stages: circuit board with pulses, code rain, data tunnel, HUD rings and blueprint grid
  - lights: cyber cyan and matrix green

  AI and tech scenes pick these first. That's 5,200 named styles in all.
- **Fast latest-AI research:** newest models are looked up only for an AI company the topic names (at most two, inside the normal searches). In testing, looking up every company made research take over 100 s.
- **Faster backup model order:** if gemini-3.8-flash briefly doesn't answer, the other fast Flash models (3.7, 3.6...) go next and Pro only after them. In one live test, the old Pro-first order made a script take 347 s.

## 3.24: thousands of different 3D looks, and the latest AI in examples

- **12 new 3D subjects:** brain, heart, car, airplane, house, trophy, a pie chart (from the scene's real numbers), hourglass, shield with check, target, envelope and map pin. That makes 50, each picked from the scene's words.
- **A new look for every scene.** Each scene gets four things:
  - a material: solid, glass, wireframe, chrome, clay, hologram, toon or neon
  - a camera move: orbit, dolly, crane, Dutch tilt, whip zoom, parallax, top-down or macro
  - a stage: floor grid, studio, starfield, light rays, glowing pedestal, floating dust, mirror floor or hex tech
  - an entrance: rise, pop, spin-in, drop bounce, slide-in or materialize

  That gives 3,072 looks per subject (153,600 in all). Neighbouring scenes share none of the four, and the last 240 looks used across videos are never reused.
- **Latest AI:** when a script uses an AI model or product as an example, the research finds the newest one and the script must name it. Older versions are allowed only when the story is about that moment, with its date.

## 3.23: every free AI from the awesome-free-llm-apis list

- 12 more free script writers, 21 in all:
  - **No key needed:** LLM7.io (DeepSeek V4 Pro, GLM-5.3) and OVHcloud (Qwen3.8).
  - **Free key:** ModelScope, OpenCode Zen (Mistral Large 4), Gonka Broker, Ollama Cloud, Kilo Code, Cohere, Agnes AI, Grok, Chutes.ai, Glhf.chat.
- The 9 existing ones now try the newest best free models first (Kimi K2.6, GLM-5.3, Nemotron 3 Ultra, DeepSeek V4.1).
- The order puts the strongest writers first. The paid Gemini key still writes first, so the script speed is unchanged. The backups take over when Gemini can't answer, and each scripted line is still checked by the same quality gate.
- Settings → Backup AI has a "Get a free key" button for each one.

## 3.22: Zach D Films-style bottom half (free)

- **Real 3D clips:** for each scene, the app looks for a real 3D-rendered animation clip of what that scene is about, for free:
  - First Pixabay's animation category (3D renders, not camera footage), then Pexels with "3d animation".
  - Search words come from the scene's planned 3D subject (e.g. neural network, microchip, server room).
  - Gemini looks at a frame of each clip and keeps only clips that match what the scene says.
  - Clips are prepared before rendering (no decoding during the render, memory capped), then fill the bottom half with a slow push-in and a cinematic vignette.
- **Stays built-in:** the official logo coin, the judge scales, real chart values and numbers keep the built-in 3D.
- **Cinematic built-in 3D:** scenes without a good clip get the built-in 3D with soft bokeh, a floor shadow, a slow dolly-in and a vignette.
- **Needs keys:** the free Pexels or Pixabay key in Settings. Settings → "Real 3D animation clips" turns it off.

## 3.21: natural human voices only, and a 3D library for AI and digital topics

- **Voice:** only natural, human-sounding narrators.
  - The Gemini voice is on by default and uses Google's newest voice model, gemini-3.8-flash-tts (tested live on the owner's key).
  - The style ("warm storyteller talking to one friend") is sent separately, so the script is read word for word.
  - There are 22 narrator voices from Gemini's voice library (storytellers, podcasters, radio hosts).
  - Next come Microsoft's most natural Multilingual voices.
  - The phone's robotic voice is never used: if no natural voice answers, the video is recorded again by itself a few minutes later, even with the app closed.
- **3D:** 16 new AI and digital animations: neural network, AI chip, server racks, cloud, robot, chat bubbles, laptop with code, signal, blockchain, vision eye, VR headset, battery, search, gears, quantum sphere, and a data stream. Each comes from the scene's own words. Lines that just say "AI" rotate through the AI family, and every scene gets a relevant 3D shot not used yet in that video.

## 3.20: exact half/half split, and only relevant 3D

- **Layout:** the top half (0–960 px) holds the scene at full size and full width (pictures, text, motion graphics). The bottom half (960–1920) is a 3D stage, centred clear of YouTube's title and buttons. Captions sit on the seam.
- **Relevant 3D only:** every 3D animation comes from what that scene says:
  - the brand's official logo on a turning 3D coin
  - the stat's number in 3D, and 3D bars from the chart's real values
  - money becomes coins, phone/apps a phone, users/households a crowd of people
  - growth becomes a rising trend arrow, a decline a falling one
  - time becomes a clock with racing hands, a ban or password a padlock snapping shut
  - a company or city becomes a skyline, an idea a light bulb, a launch a rocket
  - the world becomes a globe, AI/data a network
  - the judge poll and the verdict get scales of justice tipping between A and B
  - anything else shows the scene's own key word in 3D
- No random filler shapes. A subject shot never repeats back to back.

## 3.19: script speed locked, and scripts finish when the app is closed

- These were measured live on the owner's paid key with the app's real code, on 6 topics: **35–64 s per script** (before: 33–75 s). The changes:
  - A repeated scene is removed instantly (it used to cost a 22 s AI round).
  - A script 3 words short no longer gets rewritten.
  - The editor runs only for real problems.
  - Each Gemini call has 60 s, then the next model answers.
  - Research asks for less text.
  - The paid Gemini key goes before Claude.
- The speed is a locked rule (FEATURES.md, CLAUDE.md, MASTER_PROMPT.md). `LiveScriptSpeedTest` fails if any script takes over 90 s, loses the judge poll or verdict, or fails the content gate.
- Scripts finish even if the app is swiped away: Android runs a resume job about 90 s later and finishes it with the same rules. A one-tap "Allow background work" card stops the battery saver from pausing scripts.

## 3.18: scripts in about 40 seconds

These numbers were measured on the owner's paid Gemini key with the app's real prompts (gemini-3.8-flash):

| Step | Default thinking | "medium" | "low" |
|---|---|---|---|
| Research + Google Search | 90 s | – | 19 s |
| Script | 34 s | 61 s | 17 s |

The quality at "low" was the same: one story, the judge question, sourced numbers, and the loop ending. So every step now uses "low". Pro models answer in 39–46 s and stay a backup only.

## 3.17: the audience is the judge in every video

- The script must make the viewer the judge. It presents the case like a fair trial (the evidence for A, then for B) and never gives the verdict itself.
- There's a guaranteed "You be the judge" A/B poll in the middle and an A/B verdict at the end ("Comment A or B 👇"). If the AI forgets one, the app builds it from the script's own question ("Smart move or big mistake?" becomes A Smart move / B Big mistake, otherwise Yes / No). Nothing is invented.

## 3.16: fast scripts, 3D in every video, judge poll

- **Script speed:** newer Gemini models think at "high" by default, which made every step slow. Research and checks now think "low" (Google Search does the work) and the writer thinks "medium". The editor runs once, only when the draft has a real problem, and there's at most one fix round. The log shows the time each step took.
- **3D:** on for every video by default. The choice is now also on the New video screen. The 3D half is bigger, and there's a new 3D text shot (the hook word, the stat number, or "?").
- **Audience:** a mid-video "You be the judge" A/B poll. Stronger hook rules (the shock in the first 5 words) and specific re-hook questions.

## 3.15: one story, viewer as judge, 3D split screen, faster scripts

- **Story:** every script tells ONE story: hook, stakes, real case, twist, payoff. Mid-video the viewer is asked to judge, and the video gives one concrete takeaway. There's a new "judge" format that lays out both sides with evidence.
- **Verdict ending:** the last scene asks the question with two A/B answer cards and "Comment A or B 👇", so viewers comment.
- **3D split screen:** pictures, text and motion graphics sit in the top card, with a live 3D animation below. There are 10 shots, picked from each scene's words. It's a built-in Canvas 3D engine, so no library is added and the APK stays the same size. Settings → 3D split screen: Every other video (default), Every video, or Off.
- **Faster script:** Gemini Flash (the original app's model) answers first, and the premium editor pass runs only when the draft fails a check.

## 3.14: scripts work like before, 14 style families

- **Script fix:** the Gemini premium studio (3.9) ran first, and on a free-tier key its failed attempts used up the whole 150 s script time limit. So the proven path (Gemini research + the free AI chain, the one that always worked) found no time left and stopped with "too slow".
  - The proven path now always gets its own full time limit.
  - A key known to be on the free tier skips the premium studio.
  - With a paid key, the premium studio still writes first.
- **Styles:** 8 new, clearly different style families (14 in total): blueprint, synthwave, newsprint, chalkboard, cinema, minimal light, comic pop and tech HUD, alongside soft light, grid, aurora, liquid glass, paper sketch and kinetic type.
  - The least recently used family comes next, so every 14 videos use all 14.
  - With 8 caption styles, 21 transitions, 12 motifs and 8 palettes on top, no two videos look alike.
  - Light families automatically use dark text.

## 3.13: checked logos, more pictures

- **Logos:**
  - Every candidate (Simple Icons, Wikidata, the official site icon) must already match the brand's official website. Now Gemini also looks at each one and must confirm "this is the official logo of <brand> (<website>)".
  - Wrong, generic, fan-made, very old or blurry logos are rejected and the next source is tried. If none passes, the scene shows the brand name in clean type.
  - Without Gemini (offline or no quota), only an exact Simple Icons match or a Wikidata logo confirmed by the official website is used.
  - Minimum sizes: site icons 128 px, Wikidata logos 200 px.
- **Brand spotter:** names that are also everyday words (Apple, Amazon, Meta, Gemini...) get a logo only when the video's topic is about that brand.
- **Pictures (aim 5-10 per video):**
  - the script asks for 3-5 photo scenes of the main topic's real subjects, with Wikipedia titles
  - talking scenes without their own picture search get a picture of the main topic, checked by Gemini against what the scene says
  - long scenes get a second picture
  - the outro gets a background too
  - with a free Pixabay (or Pexels) key, many of these play as short real video clips
  - the log counts the pictures and clips in each video

## 3.12: the same Gemini models as the original app

- The owner's original app (the APK shared at the start) researched and wrote with `gemini-3.8-flash` (Google Search for research), with `gemini-3.1-flash-lite` and `gemini-2.5-flash` as backups.
- 3.9-3.11 put "Pro" models first, so `gemini-2.5-pro`, an older generation, was tried before 3.8, and 3.10 even ranked the omni previews higher.
- **Now:**
  - the models chosen in Settings (the original's `gemini-3.8-flash`) come first
  - then the newest generation (a 3.x Pro would come before 3.8 Flash)
  - named preview families last
  - the three passes (research with Google Search, writer, editor/fact-checker) and the content gate stay
- "Test my Gemini key" tests the same first model.

## 3.11: use the paid Gemini credit

- Billing is per **project**. A key only uses the paid credit if it was created inside the billed project (for the owner, "Gemini Project"); a key from any other project stays on the free tier. The app's help text now says exactly this.
- **Settings → "Test my Gemini key":** one tiny request to the best Gemini Pro model on the key. It shows "Gemini premium works: <model>", or Google's exact reason, with the quota name, the limit and the key's project number, so it can be matched with the billed project.
- **Quality per pass:** research and the fact-checking editor run at a low temperature (precise), the writer at 0.75 (lively, still on the facts).
- Changing the key clears old quota marks, so a new paid key works at once.

## 3.10: no false stops, self-repair, clear Gemini key help

- **Fairer check:**
  - an on-screen question or sentence ("What AI tools do you pay for?") is complete, whatever its last word
  - the topic is matched by word stems and the title ("subscriptions" counts for "subscription")
  - only a script that never mentions its topic is blocked; softer drift goes to the editor as advice
- **Self-repair:** if the check finds anything, "Make the video" has the AI fix it (premium editor first, then any AI with quota left), re-checks it and goes on, instead of stopping.
- **Gemini key help:** Google's quota error says whether the key is on the free tier. If it is, the log and Settings say so plainly: a Gemini Advanced / Google One AI Premium subscription does not cover the API, and billing must be set up for the key in AI Studio to use Gemini Pro for every script.
- The premium order ranks newer Gemini families (e.g. "omni") above the numbered ones.

## 3.9: reputation first (the specialist's audit)

- **Gemini premium writes the scripts** (owner's choice). The best Gemini Pro model on the key, with Flash as the backup, does three passes: live Google Search research into a dated fact sheet, the writer, then an editor and fact-checker. The Claude studio is still used first when its key is set.
- **The built-in (non-AI) writer never makes a video again.** It caused the stitched Wikipedia script, the off-topic Scale AI bio, the cut-off fact cards, the repeated hook line, "behind AI agent" and the dangling "And that is exactly why". It now only saves a draft marked not for posting, and the AI writes the script again by itself.
- **Content gate before every render.** A script is never made into a video if it:
  - came from the built-in writer
  - has cut-off on-screen text or items
  - has on-screen text over 9 words
  - has a last line that is not a complete sentence
  - repeats a line or card
  - drifts off the topic (fewer than 40% of scenes on it, or an off-topic ending)
  - contains encyclopedia or company-profile sentences
  - has numbers that are not in the research or sources

  The editor gets the list and fixes it (up to twice). Otherwise the video is stopped with the reasons.
- **Stricter writing rules** in every prompt: the exact topic in every scene, a real example told as a story, correct grammar and plurals, complete 2-6 word on-screen phrases, no repeats, "stat" only for quantities (not years), a complete last sentence, and a filmable picture search per scene.
- **Pictures:**
  - only the script's own filmable search (no more words guessed from a line, which brought in the guitar, sarcophagus and trail sign)
  - abstract searches get no picture
  - Gemini looks at every picture and clip and rejects anything that does not show the scene's subject; the next candidate is tried
- **Screen fixes:** years appear as they are (no more "1926" counting up to 2010), and every text colour is checked for WCAG 4.5:1 contrast, so the outro question is always readable.
- **Voice:** acronyms are spelled out (RLHF -> R-L-H-F); the captions keep the written words.
- No more pasted Wikipedia sentences to pad the length.

## 3.8: rendering on every core

- **Parallel CPU rendering:** up to 4 painters draw at the same time, one per CPU core (as many as the phone's memory allows). Painter k draws frames k, k+4, k+8… and the encoder takes them in order. The test checks every 7th frame, pixel for pixel, against a single painter: identical in the classic, glass and paper looks, about 3x faster.
- **Order of methods:** graphics chip first (Android 10+), then all CPU cores, then the safe single thread.
- **Audio alongside the video:** the voice/music mix and its AAC encoding (5-15 s on a phone) used to happen before the first frame. Now they run during the frames; encoded video waits in memory until the audio track is ready.
- **Encoder unpaced:** it's told this is not a live stream (non-real-time priority, high operating rate), so it encodes as fast as the chip allows. It has its own fallback level, so variable bitrate and colour tags are never lost.
- **Time left:** the progress line shows "about 40 s left" while rendering, so it never looks stuck.

## 3.7: one tap, online first, then offline and fast

- **Where the time went** (10-60 min):
  - free AI services were allowed up to 3-5 min each, and the chain tries about 10, so when they were overloaded the script alone could take 30+ min
  - each picture download could wait 45-60 s
  - the voice and the pictures happened one after another
  - every frame was drawn on the CPU
- **One tap:** on New video, the script is followed straight away by the voice, pictures and the finished video (Settings → "Make the video right after the script").
- **Online step, then offline:** the voice, pictures, clips, logos and animated emoji all download at the same time, with a 75 s limit. After "Downloads done… works offline", the planning and rendering need no internet, so you can go offline.
- **Script time limit:** free AIs get 150 s in total and 55 s each. A slow service is rested for 20 min, so the next script doesn't wait on it. Then the built-in writer finishes at once.
- **GPU rendering (Android 10+):** frames are drawn by the graphics chip into a texture, then encoded with exact 1/30 s timestamps, so the bitrate and quality are the same as before. A content check catches any phone where this doesn't work, and the render switches automatically to the CPU (two threads, then one).

## 3.6: renders never stall, app light again

- **Cause of "frame ... did not finish drawing":** memory. Background photos were decoded at up to 2160x3840 (~33 MB each), with slideshows of three, clip frames and three frame buffers. One render could need ~250+ MB, over a phone's limit, so the phone spent minutes freeing memory on a single frame.
- **Fix:**
  - Every picture is scaled to just cover the 1080x1920 frame (~8-10 MB at most; quality unchanged, since the video can't show more).
  - The app asks Android for its large memory allowance.
  - Two frame buffers instead of three, and canvases are reused.
- **Never fails on the first problem:** if a render fails, the app frees memory and renders again in safe mode (one thread, same quality) before it shows any error.
- **Claude SDK removed:** the premium studio now talks to Claude over plain HTTPS like the other 10 AI services. Same models, same live web search, same passes. The APK is back to about 14 MB, and the Kotlin runtime is back to the 1.9 the app was built and tested with.
- **New rules, enforced by tests:**
  - every build renders a full 60 s video frame by frame on two threads (classic and glass looks), with a limit on frame time
  - pictures stay capped to the frame
  - no heavy SDKs
  - one render at a time, with a safe-mode retry
- The log shows the total making time.

## 3.5: faster renders and clips, clips that match

- **One render at a time.** Three videos rendering at once shared one hardware encoder and the CPU, so each ran about 3x slower. Now the next video waits in line ("Waiting for the video before it to finish rendering") while it still prepares its voice, pictures and clips, and starts the moment the first one is done. You can stop a waiting video.
- **Faster clips:**
  - The smallest stock file that is sharp enough is downloaded (about 540 px instead of full HD), so downloads are about 4x smaller.
  - Frames are read in one pass on Android 9+, instead of seeking for every frame.
  - Clips are 3 s that play forward and back, and at most 2 are decoded at once.
- **Clips that match:** a Pixabay clip's tags, or a Pexels clip's page name, must contain the scene's search words (the same rule as photos). Otherwise the next match is tried, then a matching photo.

## 3.4: fix "drawing a frame took too long"

- Cause: in 3.3, the new background clips were decoded inside the render, frame by frame (up to 48 slow seeks per clip). On a phone one frame could take over a minute, so the 60 s safety stop fired.
- Fix: every clip is decoded once in the download step, in parallel, into small JPEG frames. While rendering, a scene only reads those back, which takes a fraction of a second. This also makes rendering faster for every video with clips.
- The safety stop now allows 240 s and names the frame if it ever fires.

## 3.3: logos always, pictures behind every talking scene, ~2x faster

- **Logos are back on every brand.** The live check found correct logos for 26 of 26 popular brands, so the lookup itself was fine. The gap was scripts that named a brand without marking it. `BrandSpotter` now finds 200+ well-known brands in what is said and marks them with their official domain. Names that are also ordinary words (Apple, Amazon, Tesla...) count only mid-sentence. The badge is bigger (124 px), and no overlay covers it.
- **Matching picture or clip behind every talking scene** (statement, question, stat, emoji, list, steps, compare). The script gives a filmable `query` per scene (a keyword fallback covers scripts without one). The picture is toned into the look so the text stays readable. You can turn it off in Settings.
- **Faster:**
  - Frame drawing went from 35 ms to about 13 ms (desktop measurement): half-size smooth backgrounds, vignette and grain baked into one picture, and no offscreen layer for opaque scenes.
  - Drawing and encoding run on two threads at once.
  - Pictures, clips and logos download 6 at a time.
- **Never drop a feature:** `FEATURES.md` lists every requested feature by version, `FeatureGuardTest` checks them on every build, and `CLAUDE.md` makes this the rule for every future update.

## 3.2: premium script studio (Claude with live web research)

Settings has a new **Premium script studio** section. With the user's own Anthropic API key (paid per use), every script goes through three passes (`ai/ClaudeStudio.kt`, official `anthropic-java` SDK):

1. **Live research.** Claude Opus 5.5 (or Sonnet 5.5) uses web search (`web_search_20260209`, US location, up to 8 searches) and returns a dated fact sheet. It contains the angle, what is new, a real named story, 8-12 facts in the form `FACT | as-of date | source | URL`, comparisons, myths and 5 hook seeds.
2. **Writer.** The usual playbook prompt plus studio standards. The writer drafts five hooks privately and keeps the best, then follows a story spine (hook, stakes, real moment, data reveal, twist, payoff, loop). Every number must be sourced.
3. **Editor and fact-checker.** Every claim is checked against the fact sheet and unsupported ones are cut. The draft is scored on 7 craft points and everything under 9/10 is rewritten.

Other details:
- Refusals use server-side fallbacks, and `pause_turn` is resumed automatically.
- If the studio fails (no key, no credit, network), the free chain runs exactly as before.
- Estimated cost: about US$0.45 a script with Opus 5.5 and $0.25 with Sonnet 5.5, including searches.

## 3.1: motion library and style rotation (every video looks different)

**Motion library (`render/MotionPlan.kt`), about 115 named techniques**, picked per video by a planner:

| Group | Count | Examples |
|---|---|---|
| Text entrances (per line) | 20 | slide up/down/left/right, slam, giant zoom-out, pop, typewriter, mask reveals, split-open, 3D flips, elastic, bounce drop, glitch-in, tracking-in, rotate-in |
| Transitions between scenes | 21 | 3D push-blur, slide-up, whip-pan, iris, swipes, zoom-blur, dip-to-black, white flash, doors (2), blinds, clock wipe, diagonal wipe, corner circle, glitch cut, cube rotate, card flip, slide-over, spin-zoom, ink drop |
| Emphasis hits (on key words) | 15 | zoom punch, shake, colour flash, glow pulse, sparkle burst, shine sweep, jelly, wiggle, ring burst, speed lines, starburst, mini confetti, screen bounce, RGB flash, letterbox slam |
| Background motifs (per video) | 12 | starfield, drifting particles, bokeh, moving stripes, halftone, pulse rings, topographic lines, light sweep, wave lines, floating shapes, scanlines, light leaks |
| Scene overlays | 11 | corner brackets, sparkles, lens flare, floating shapes, timer ring, arrow pointer, highlight ring, light-leak flash, scan band, orbiting dots, confetti |
| Camera moves | 10 | push-in, pull-out, pans, dutch tilt, handheld, orbit sway, crash zoom, float bob, rotate-settle |
| Caption styles | 8 | chip, colour pop, boxed, glow, karaoke fill, bounce word, glass, marker |
| Data graphics | 12 | bars, donut (shares ~100%), line graph (years), counter, progress ring, list, steps, myth vs fact, timeline, tier list, map, document |
| Background families | 6 | soft light, grid, aurora, liquid glass, paper sketch, kinetic type |

**Rules**
- Scene 1 is always still and readable on its first frame (the feed preview).
- No technique repeats on two scenes in a row, and inside a video the least-used option is picked first.
- Every third cut uses the look's signature transition.
- Busy scenes (charts, maps, documents, photos) get no overlay, and data scenes keep their own motion.
- Every emphasis word gets a different hit (all 14 rotate before one comes back).
- Across videos, the background motif and caption style rotate least-recently-used (`motion_history`).
- Look rotation: the background family is least-recently-used, so every 6 videos use all 6 families. No look repeats within the last 12, and the caption style and transition always change from the previous video.
- Palette "Auto" (the new default) rotates through all 8 palettes before one repeats.

## 3.0: playbook upgrade (script, motion, voice, sound)

- **Script:**
  - nested loops (a micro-payoff every 5-8 s that opens a deeper question)
  - no verbal sign-off: the last line breaks off mid-thought and runs into the hook; the comment question is on screen only
  - 140-160 words at a clearer pace (2.7 words/s, default voice rate +0%)
  - format templates (what_if, myth_vs_fact, tutorial, ranking, explainer, story)
  - FACTS ONLY rules, plus an on-phone check that flags any number not found in the research or sources (sent back for a rewrite)
  - facts added from Wikipedia carry their source
- **Motion:**
  - "document" scene: a tilted article card with a drop shadow and a marker stroke sweeping across the key words
  - "map" scene: Natural Earth countries (public domain asset); zooms from the world to the country, lights it up, drops a pin
  - transition 0 is now a 3D push with motion-blur trails
  - 12 fps handmade graphics option (always on in Paper sketch)
- **Voice and sound:**
  - optional expressive Gemini voice (8 voices; word timings estimated from the speech and pauses; falls back to the Microsoft voice)
  - new SFX at -18 to -24 dB: UI clicks, paper rustles, a sub-bass drop on the payoff, a heartbeat under the hook
- **Captions** stay clear of the right-side like/comment buttons (centred at x=492, max width 780).

