# Websites

| Folder | Domain | Business |
|---|---|---|
| `orthoautomate.online/` | orthoautomate.online | Ortho Automate — AI automation agency |
| `aatad.store/` | aatad.store | AATAD — e-commerce store |

Each site is a single self-contained `index.html` (no build step, no external assets).
Deploy the folder to any static host (Netlify, Vercel, Hostinger, Cloudflare Pages) and point the domain's DNS at it.

## Before going live
- **Ortho Automate:** the contact form opens the visitor's email app addressed to `hello@orthoautomate.online`, so create that mailbox (or change the address). Check the prices in the Pricing section.
- **AATAD:** the 8 products are placeholders. Replace `PRODUCTS` in the script with your real catalogue.
  Checkout isn't connected yet: set `CHECKOUT_URL` (e.g. your Shopify store) or embed Shopify Buy Buttons.
  The newsletter form only shows a thank-you message for now; connect it to your email tool.
  Create `support@aatad.store`, and add real Privacy policy and Terms pages.
