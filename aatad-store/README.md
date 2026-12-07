# aatad.store — عتاد · Arabic-first Marvel / Avengers: Doomsday store

A fast, static, bilingual e-commerce site (Arabic default at `/`, English at `/en/`, with a toggle in the top bar). It ships with full SEO + AEO + GEO and has growth loops built in. `public/` holds the finished site: upload its contents to any host (Hostinger `public_html`, Netlify, Vercel, Cloudflare Pages).

## ⚠️ Before launch (must do)
1. **`src/data/site.json`**: set `whatsapp` (international format, no `+`, e.g. `9665XXXXXXXX`), `commercial_registration`, `vat_number` (Saudi e-commerce law requires them to be shown), social handles and pixel IDs.
2. **`src/data/products.json`**: the **prices, stock status and catalogue are samples**. Replace them with your real inventory, prices and **GTIN barcodes**. Only list items you actually stock and that are genuine.
3. **Real product photos**: put `src/assets/img/products/<slug>.webp|jpg|png` (square, 1200 px or more). They replace the placeholder art automatically. Use your own photos, not Marvel/Disney press images.
4. Run `./build.sh` (Python 3 + Node with Playwright), then upload `public/`.
5. **Saudi compliance**: register with the Saudi Business Center e-commerce platform, show CR/VAT, use licensed (Mawthooq) influencers. **UAE**: trade licence plus Media Council permit for paid influencer content.
6. **Reviews**: no star ratings are in the schema on purpose. Add only real customer reviews (fake ratings break Google policy and consumer law).
7. **Referral reward** (25 SAR credit): honour it manually. The referrer's code appears in each WhatsApp order message.

## What's included
| Area | Details |
|---|---|
| Pages (×2 languages) | Home, 11 collections, 16 product pages, shop/search, 5 answer-first guides, quiz, cart/checkout, FAQ, shipping & returns, about, contact, privacy, terms, 404. 87 HTML pages. |
| SEO | Unique titles/descriptions, canonical, `hreflang` (ar, ar-SA, ar-AE, en, x-default), XML sitemap with hreflang + images, breadcrumbs, self-hosted Arabic font (fast load), semantic HTML, one H1 per page, `.htaccess` (HTTPS, caching, gzip). |
| Structured data | OnlineStore, WebSite+SearchAction, Product with SAR & AED Offers + shipping + return policy, BreadcrumbList, FAQPage, Article (+Speakable), ItemList, CollectionPage, Quiz. Validated: 0 errors. |
| AEO / GEO (AI search) | Every guide opens with a "quick answer" box, headings phrased as questions, FAQ schema, `llms.txt` + `llms-full.txt`, robots.txt explicitly welcoming GPTBot, ClaudeBot, PerplexityBot, Google-Extended etc., a clear entity "About" paragraph on the homepage. |
| Commerce | Cart (localStorage), SAR/AED auto-detect + switch, free-shipping progress bar, discount code `DOOM10`, WhatsApp checkout with COD/Tabby/Tamara/card choice, Google Merchant feeds for KSA & UAE. |
| Virality | Live release countdown, shareable quiz, automatic referral links, share buttons (WhatsApp/Snap/X/Telegram/native), branded 1200×630 share image for every page, pre-order scarcity, sticky mobile buy bar. |
| Analytics | GA4, Meta, TikTok, Snap pixels load only when IDs are set; add_to_cart / begin_checkout / view_item / share / quiz events are wired. |

## Marketing playbook
See `marketing/`: strategy and day-by-day calendar to 6 Jan, 10 short-video scripts in Gulf Arabic, captions and hashtags, influencer program with DM templates and legal notes, PR targets, ready ad copy, keyword map.

## Editing
- Text / guides / FAQ / quiz: `tools/content.py`
- Store settings: `src/data/site.json` · Products: `src/data/products.json`
- Design: `src/assets/css/style.css` · Behaviour: `src/assets/js/app.js`
- Rebuild: `./build.sh` (or `python3 tools/build.py` if you don't need to regenerate share images)
