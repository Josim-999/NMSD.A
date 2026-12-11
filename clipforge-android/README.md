# ClipForge AI — viral Shorts clipper for Android

Paste a YouTube link (or upload a video) → AI watches the whole video → finds the **10–20 moments most likely to go viral** →
cuts them into ≤60 s vertical clips with **animated word-by-word captions in 30+ languages** (English, Hindi, Arabic, Urdu,
Spanish, Bengali, Chinese, …) and **motion graphics** → upload each clip to **your YouTube channel** one by one (or all at once),
or hand it to TikTok / Instagram / Facebook / X / Snapchat / WhatsApp / Moj / Josh in one tap.

## Install
1. Download `app-arm64-v8a-release.apk` (almost every phone from 2017+) — or `armeabi-v7a` for very old phones.
2. Open it on the phone → allow "Install unknown apps" for your browser/files app → Install.
3. Android 9 (API 28) or newer.

## One-time setup (all free)
| What | Where | Why |
|---|---|---|
| **Gemini API key** (required) | https://aistudio.google.com/apikey → *Settings* tab in the app | The AI that watches the video, ranks viral moments, writes titles/hashtags, transcribes & translates captions |
| Groq API key (optional) | https://console.groq.com/keys → *Settings* | Whisper-large-v3 word timestamps for frame-perfect karaoke captions |
| **YouTube Client ID + Client secret** | Google Cloud Console → *Accounts* tab | Upload clips to your channel |

### Getting the YouTube Client ID & secret
1. https://console.cloud.google.com → create a project.
2. *APIs & Services → Library* → enable **YouTube Data API v3**.
3. *OAuth consent screen* → External → add your Gmail under **Test users** (or publish the app).
4. *Credentials → Create credentials → OAuth client ID →* Application type **Desktop app**.
5. Paste the Client ID + secret in the app's **Accounts** tab → *Connect YouTube channel* → sign in → allow.

Desktop-app clients allow the secure `127.0.0.1` loopback redirect the app uses (PKCE + Chrome Custom Tab).
Default YouTube quota on a new project is 10,000 units/day ≈ **6 uploads/day**; request more quota in Google Cloud if you need it.
Keys and tokens are stored only on the phone, encrypted with the Android Keystore.

## How it works
```
YouTube link ──► yt-dlp info ──► Gemini watches the video by URL (low media-res, windows for >1h videos)
     │                                  │  viral criteria + 5 Shorts clip types + hook rules → JSON
     └──► yt-dlp download (≤1080p H.264) │
                                        ▼
                     validate · clamp 20–60 s · dedupe overlaps · rank by score
                                        ▼
  per clip: audio cut ─► captions (Groq Whisper words or Gemini) + translation + emphasis words + emoji moments
            ML Kit face tracking ─► smooth 9:16 reframe (dead-zone, glide)
            Media3 Transformer: crop + zoom punches + motion-graphics overlay ─► H.264 1080×1920 ~10 Mbps
                                        ▼
            YouTube Data API resumable upload (#Shorts) · share hand-off to other apps · save to gallery
```
Uploaded files go to the Gemini Files API instead of the URL (also the fallback for private/unlisted links).

### Motion graphics & caption styles
8 caption presets (Bold Pop, Hype Box, Money Green, Karaoke Sweep, Neon Glow, Fire, Clean Minimal, Classic) with
active-word highlight, word pop, emphasis-word colouring, stroke/glow; plus hook title card (first 3 s), emoji pops,
zoom punches on emphasis words + 3-second push-in cadence, progress bar, end call-to-action, watermark.
Text is laid out with Android `StaticLayout`, so RTL scripts (Arabic, Urdu, Persian, Hebrew) and complex scripts
(Devanagari, Bengali, Tamil, Thai, CJK) shape correctly. Every clip can be re-rendered in another style.

## Build from source
```
cd clipforge-android
./gradlew :app:testReleaseUnitTest assembleRelease
# APKs: app/build/outputs/apk/release/
```
Or run the **ClipForge Android APK** GitHub Action (Actions tab → Run workflow) and download the artifact.
The repo ships a shared *sideload* signing key (`keystore/`) so builds from any machine update the same install —
replace it with your own private key before publishing on Google Play.

## Notes & limits
- Only clip videos you own or have permission to reuse. Downloading from YouTube uses yt-dlp; if a link stops working,
  tap *Settings → Update yt-dlp*, or download the video yourself and use *Upload video*.
- Gemini free tier: roughly 8 hours of YouTube video/day by URL and ~10 requests/min — the app paces itself and retries.
- TikTok/Instagram/Facebook don't offer self-serve posting APIs for personal apps, so those use the system share sheet
  (caption copied to clipboard).
- Rendering 15 clips takes ~5–15 minutes depending on the phone; it runs as a background job with a notification.

See `docs/SKILLS_ANALYSIS.md` for what was taken from each analysed repository.
