# Websites

| Folder | Domain | Business |
|---|---|---|
| `orthoautomate.online/` | orthoautomate.online | Ortho Automate — AI automation agency (draft only: the live site is the Lovable `dental-revenue-accelerator` project on Vercel, kept as is) |
| `aatad.store/` | aatad.store | AATAD — e-commerce store (domain stays on Shopify; use `shopify/sections/aatad-home.liquid`) |

Each site is a single self-contained `index.html` (no build step, no external assets).
Deploy the folder to any static host (Netlify, Vercel, Hostinger, Cloudflare Pages) and point the domain's DNS at it.

## Before going live
- **Ortho Automate:** the contact form opens the visitor's email app addressed to `hello@orthoautomate.online`, so create that mailbox (or change the address). Check the prices in the Pricing section.
- **AATAD:** the 8 products are placeholders. Replace `PRODUCTS` in the script with your real catalogue.
  Checkout isn't connected yet: set `CHECKOUT_URL` (e.g. your Shopify store) or embed Shopify Buy Buttons.
  The newsletter form only shows a thank-you message for now; connect it to your email tool.
  Create `support@aatad.store`, and add real Privacy policy and Terms pages.

## Installing the AATAD design in Shopify
1. Shopify admin → Online Store → Themes → **⋯ → Duplicate** your live theme (safe copy).
2. On the copy: **Edit code → Sections → Add a new section** named `aatad-home`, paste `aatad.store/shopify/sections/aatad-home.liquid`, save.
3. **Customize → Home page → Add section → AATAD homepage**. Pick a collection for the product grid and link each category tile to a collection.
4. Preview, then **Publish** the copy.

## Live hosting (Dec 2026)
- **orthoautomate.online** → Vercel project `orthoautomate` (Lovable site). Nameservers moved from webhostbd to Namecheap BasicDNS; records: `A @ 76.76.21.21`, `CNAME www cname.vercel-dns.com`.
- **aatad.store** → Vercel project `aatad-store` (this folder's `index.html`). Records: `A @ 76.76.21.21`, `CNAME www cname.vercel-dns.com`.
  To go back to Shopify: replace them with `A @ 23.227.38.65` and `CNAME www shops.myshopify.com`.
