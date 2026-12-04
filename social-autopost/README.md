# One-click "Post to all": YouTube + Facebook + Instagram + TikTok (free, self-hosted)

## How VideoStudio 3.27 does it (from the APK)
- `com.videostudio.app.upload.YouTube`: Google Sign-In, scope `youtube.upload`, resumable upload to
  `googleapis.com/upload/youtube/v3/videos`. The app has its own Google client ID.
- `upload.PostAll` / `ShareTarget`: an **n8n / Zapier webhook** target. The app POSTs the video to a webhook URL,
  and the workflow behind that URL does the posting.

This folder copies that design:

```
Android app ── one POST (video + caption) ──▶ your n8n server ──┬─▶ YouTube
                                                                ├─▶ Facebook Page
                                                                ├─▶ Instagram Reel
                                                                └─▶ TikTok
```
The app holds no platform tokens. They stay on your server.

## Costs: all free
| Piece | Free option |
|---|---|
| n8n | Self-hosted Community Edition (Docker). Free for your own use under n8n's Sustainable Use License |
| Server | Your own PC, or an Oracle Cloud "Always Free" VM |
| HTTPS (required for sign-in redirects) | Cloudflare Tunnel (free) |
| Platform APIs | Free. You only need your own free developer app on each platform |

## No way to skip developer apps
Every platform only lets *registered apps* post (VideoStudio uses its own registered app too). Registering is
free, and you do it once:

1. **Google Cloud Console**: create a project, enable *YouTube Data API v3*, create an OAuth client (Web), and add
   the redirect URL n8n shows you. In n8n, add a *YouTube OAuth2* credential and click "Sign in with Google".
2. **Meta for Developers** (covers Facebook and Instagram): create an app and add *Facebook Login*. Your Instagram must be
   a Business/Creator account linked to your Facebook Page. Use Graph API Explorer to get a token with
   `pages_show_list, pages_read_engagement, pages_manage_posts, instagram_basic, instagram_content_publish`,
   exchange it for a long-lived token, then read `/me/accounts` for the Page ID and **Page token**, and
   `/{page-id}?fields=instagram_business_account` for the IG user ID. Your own accounts work in development
   mode, with no app review needed.
3. **TikTok for Developers**: create an app, add *Content Posting API* (`video.publish`), do the OAuth login once,
   and keep the `refresh_token` (valid for 1 year).

## Real limits you should know
- **YouTube**: 10,000 free quota units a day, and one upload costs about 1,600, so **about 6 uploads a day**. Uploads from an
  unverified API project are **locked to private** until you pass Google's free API audit.
- **TikTok**: an un-audited app can only post **private (SELF_ONLY)**. Apply for the audit to post publicly, then
  change `privacy_level` in the workflow.
- **Instagram**: about 50 API posts per 24 hours. Reels must be 3–90 seconds for the feed.
- **Facebook**: a long-lived Page token from a long-lived user token doesn't expire. If you change your password, make a new one.
- TikTok may send back a new refresh_token. If TikTok stops working, log in again and paste the new one.

## Setup steps
1. Run n8n: `docker run -it --rm -p 5678:5678 -v n8n_data:/home/node/.n8n n8nio/n8n`, and put it behind a Cloudflare Tunnel
   so it has an `https://` address.
2. In n8n, go to **Import from file** and choose `n8n-post-all-workflow.json`.
3. Open the **Prepare** node and fill in `CONFIG` (secret, Page ID and token, IG ID, TikTok keys).
4. Open **Upload to YouTube** and pick your YouTube credential.
5. **Activate** the workflow. Your URL is `https://<your-n8n>/webhook/post-all`.
6. In the Android app, add `android/PostAllUploader.kt`, put in the URL and the same secret, and call `postToAll(...)` from your button.
7. Test with a short MP4 (9:16, under 60 MB). Check n8n's **Executions** tab to see each platform's result.

Note: I couldn't test this workflow against live accounts from here. If a node shows a red warning
after import (n8n node versions differ a bit), open it and re-select the same options.
