#!/usr/bin/env python3
"""SEO/AEO/GEO patch for the static aatad.store site (run from the repo root).

    python3 tools/seo_patch.py

Idempotent: safe to run again after any site rebuild. It
  * creates collection pages  /c/<slug>/  and /en/c/<slug>/
  * creates answer-first guides /guide/<slug>/, a guides hub /guides/ and an FAQ page /faq/
  * adds visible FAQ + FAQPage schema, shipping details and real collection breadcrumbs to product pages
  * adds a "browse by category / guides" internal-link block to the homepage and better footer links
  * adds a store-level return policy + knowsAbout to the OnlineStore schema
  * rewrites sitemap.xml additions, extends llms.txt, writes llms-full.txt,
    a Google Merchant Center feed and an IndexNow key file
No product data, prices or existing copy are changed.
"""
from __future__ import annotations

import html
import json
import re
import secrets
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
from seo_content import COLLECTIONS, GUIDES, STORE_FAQ, UPDATED  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
D = "https://aatad.store"
LANGS = ("ar", "en")
e = lambda s: html.escape(str(s), quote=True)  # noqa: E731
CAT_TO_COLL = {"legends": "marvel-legends", "lego": "lego", "funko": "funko-pop", "kids": "kids", "roleplay": "kids", "statue": "collectors"}
UI = {
    "ar": {"crumb": "مسار التصفح", "updated": "آخر تحديث: 7 ديسمبر 2026", "faq": "أسئلة شائعة", "guides": "الأدلة", "products": "منتجات في هذا الدليل",
           "more_coll": "تصفح الفئات", "all_faq": "الأسئلة الشائعة", "explore_h": "تسوّق حسب الفئة", "guides_h": "أدلة ومعلومات أفنجرز: دومزداي",
           "related_g": "اقرأ أيضاً", "gift": "دليل هدايا أفنجرز: دومزداي",
           "guides_title": "أدلة أفنجرز: دومزداي ومارفل — موعد العرض، ليغو، دكتور دوم، الهدايا",
           "guides_desc": "أدلة AATAD: موعد عرض دومزداي في السعودية والإمارات، ترتيب أفلام مارفل، من هو دكتور دوم، مجموعات ليغو، المقارنات وكشف التقليد.",
           "faq_title": "الأسئلة الشائعة — التوصيل، الطلب عبر واتساب، الأصالة والاسترجاع | AATAD",
           "faq_desc": "إجابات عن التوصيل لكل مدن السعودية والإمارات، الطلب عبر واتساب، أصالة المنتجات، الاسترجاع خلال 7 أيام، وموعد عرض أفنجرز: دومزداي."},
    "en": {"crumb": "Breadcrumb", "updated": "Last updated: 7 December 2026", "faq": "Questions", "guides": "Guides", "products": "Products in this guide",
           "more_coll": "Browse categories", "all_faq": "FAQ", "explore_h": "Shop by category", "guides_h": "Avengers: Doomsday guides",
           "related_g": "Read next", "gift": "Avengers: Doomsday gift guide",
           "guides_title": "Avengers: Doomsday & Marvel Guides — Release date, LEGO, Doctor Doom, gifts",
           "guides_desc": "AATAD guides: Doomsday release date in Saudi Arabia & UAE, MCU watch order, who Doctor Doom is, LEGO sets, comparisons and spotting fakes.",
           "faq_title": "FAQ — Delivery, WhatsApp ordering, authenticity and returns | AATAD",
           "faq_desc": "Answers on delivery across Saudi Arabia and the UAE, ordering on WhatsApp, genuine products, 7-day returns and the Avengers: Doomsday release date."},
}


def base(lang): return "/" if lang == "ar" else "/en/"
def absu(lang, p=""): return D + base(lang) + p
def read(p): return (ROOT / p).read_text("utf-8")
def write(p, s):
    f = ROOT / p
    f.parent.mkdir(parents=True, exist_ok=True)
    f.write_text(s, "utf-8")
def ld(obj): return '<script type="application/ld+json">' + json.dumps(obj, ensure_ascii=False).replace("</", "<\\/") + "</script>"


# ------------------------------------------------------------------ data from the live site
APPJS = read("assets/app.js")
P = json.loads(re.search(r"const P = (\{.*?\});\n", APPJS, re.S).group(1))
CARDS, META = {l: {} for l in LANGS}, {}
for lang in LANGS:
    home = read("index.html" if lang == "ar" else "en/index.html")
    for c in re.findall(r'<article class="card".*?</article>', home, re.S):
        slug = re.search(r'data-add="([^"]+)"', c).group(1)
        if slug in CARDS[lang]:
            continue
        CARDS[lang][slug] = c
        if lang == "ar":
            META[slug] = {"cat": re.search(r'data-cat="([^"]*)"', c).group(1), "hero": re.search(r'data-hero="([^"]*)"', c).group(1),
                          "dd": 'data-dd="1"' in c}
for slug in META:
    for lang in LANGS:
        page = read(f"p/{slug}/index.html" if lang == "ar" else f"en/p/{slug}/index.html")
        prod = next(json.loads(m) for m in re.findall(r'<script type="application/ld\+json">(.*?)</script>', page, re.S) if '"Product"' in m)
        META[slug][lang] = {"name": prod["name"], "brand": prod["brand"]["name"], "category": prod.get("category", ""),
                            "desc": prod.get("description", ""), "price": prod["offers"]["price"], "avail": prod["offers"]["availability"]}


def matches(slug, m):
    meta = META[slug]
    if "slugs" in m:
        return slug in m["slugs"]
    ok = True
    if "cat" in m: ok &= meta["cat"] in m["cat"]
    if "hero" in m: ok &= meta["hero"] in m["hero"]
    if "dd" in m: ok &= meta["dd"] == m["dd"]
    return ok


def coll_items(c): return [s for s in META if matches(s, c["match"])]


# ------------------------------------------------------------------ page template (reuses the site's own header/footer/CSS)
TPL = {}
for lang in LANGS:
    t = read("guide/index.html" if lang == "ar" else "en/guide/index.html")
    head = t[t.index("<head>") + 6:t.index("</head>")]
    head = re.sub(r'<script type="application/ld\+json">.*?</script>\s*', "", head, flags=re.S)
    TPL[lang] = {"start": t[:t.index("<head>") + 6], "head": head, "pre": t[t.index("</head>"):t.index('<main class="wrap">')],
                 "post": t[t.index("</main>"):]}


def render(lang, path, title, desc, main_html, schema, og):
    tp = TPL[lang]
    ar_u, en_u = absu("ar", path), absu("en", path)
    h = tp["head"]
    h = re.sub(r"<title>.*?</title>", f"<title>{e(title)}</title>", h, flags=re.S)
    h = re.sub(r'(<meta name="description" content=")[^"]*', lambda m: m.group(1) + e(desc), h)
    h = re.sub(r'(<link rel="canonical" href=")[^"]*', lambda m: m.group(1) + (ar_u if lang == "ar" else en_u), h)
    h = re.sub(r'(hreflang="(?:ar-SA|ar-AE|ar|x-default)" href=")[^"]*', lambda m: m.group(1) + ar_u, h)
    h = re.sub(r'(hreflang="en" href=")[^"]*', lambda m: m.group(1) + en_u, h)
    h = re.sub(r'(og:title" content=")[^"]*', lambda m: m.group(1) + e(title), h)
    h = re.sub(r'(og:description" content=")[^"]*', lambda m: m.group(1) + e(desc), h)
    h = re.sub(r'(og:url" content=")[^"]*', lambda m: m.group(1) + (ar_u if lang == "ar" else en_u), h)
    h = re.sub(r'(og:image" content=")[^"]*', lambda m: m.group(1) + D + og, h)
    h = h.replace('<meta property="og:type" content="website">', '<meta property="og:type" content="article">' if "/guide/" in "/" + path else '<meta property="og:type" content="website">')
    h = h.rstrip() + "\n" + "\n".join(ld(s) for s in schema) + "\n"
    pre = re.sub(r'(class="lang" href=")[^"]*', lambda m: m.group(1) + base("en" if lang == "ar" else "ar") + path, tp["pre"])
    doc = tp["start"] + h + pre + '<main class="wrap">\n' + main_html + "\n" + tp["post"]
    write(("" if lang == "ar" else "en/") + path + "index.html", doc)


def crumbs(lang, items):
    sep = '<span aria-hidden="true">/</span>'
    parts = [f'<a href="{base(lang)}">AATAD</a>'] + [f'<a href="{base(lang)}{p}">{e(n)}</a>' for n, p in items[:-1]] + [f"<span>{e(items[-1][0])}</span>"]
    return f'<nav class="crumbs" aria-label="{UI[lang]["crumb"]}">' + sep.join(parts) + "</nav>"


def bc_schema(lang, items):
    li = [{"@type": "ListItem", "position": 1, "name": "AATAD", "item": absu(lang)}]
    li += [{"@type": "ListItem", "position": i + 2, "name": n, "item": absu(lang, p)} for i, (n, p) in enumerate(items)]
    return {"@context": "https://schema.org", "@type": "BreadcrumbList", "itemListElement": li}


def faq_schema(lang, pairs):
    return {"@context": "https://schema.org", "@type": "FAQPage", "inLanguage": "ar-SA" if lang == "ar" else "en",
            "mainEntity": [{"@type": "Question", "name": q, "acceptedAnswer": {"@type": "Answer", "text": a}} for q, a in pairs]}


def faq_html(lang, pairs, heading=True):
    h = f'<h2>{UI[lang]["faq"]}</h2>' if heading else ""
    return h + "".join(f"<details><summary>{e(q)}</summary><p>{e(a)}</p></details>" for q, a in pairs)


def grid(lang, slugs): return '<div class="grid">' + "".join(CARDS[lang][s] for s in slugs if s in CARDS[lang]) + "</div>"


def xlinks(lang, exclude=None):
    links = "".join(f'<a href="{base(lang)}c/{c["slug"]}/">{e(c[lang]["name"])}</a>' for c in COLLECTIONS if c["slug"] != exclude)
    return f'<nav class="xlinks" aria-label="{UI[lang]["more_coll"]}">{links}</nav>'


# ------------------------------------------------------------------ new pages
def build_collections():
    for c in COLLECTIONS:
        items = coll_items(c)
        for lang in LANGS:
            t = c[lang]
            path = f"c/{c['slug']}/"
            body = t["body"].replace("{base}", base(lang))
            answer = t["answer"].replace("{n}", str(len(items)))
            main = (crumbs(lang, [(t["name"], path)]) +
                    f'\n<article class="guide" style="padding-bottom:20px"><h1>{e(t["title"].split(" — ")[0])}</h1><p class="answer">{e(answer)}</p>{body}</article>\n'
                    f'{grid(lang, items)}\n<section class="faq" style="padding:30px 0">{faq_html(lang, t["faq"])}</section>\n{xlinks(lang, c["slug"])}')
            schema = [
                {"@context": "https://schema.org", "@type": "CollectionPage", "name": t["title"], "description": t["desc"], "url": absu(lang, path),
                 "inLanguage": "ar-SA" if lang == "ar" else "en", "isPartOf": {"@id": D + "/#website"},
                 "mainEntity": {"@type": "ItemList", "numberOfItems": len(items), "itemListElement": [
                     {"@type": "ListItem", "position": i + 1, "url": absu(lang, f"p/{s}/"), "name": META[s][lang]["name"]} for i, s in enumerate(items)]}},
                bc_schema(lang, [(t["name"], path)]), faq_schema(lang, t["faq"])]
            render(lang, path, t["title"] + " | AATAD", t["desc"], main, schema, f"/og/{items[0]}-{lang}.jpg")


def build_guides():
    for g in GUIDES:
        for lang in LANGS:
            t = g[lang]
            path = f"guide/{g['slug']}/"
            body = t["body"].replace("{base}", base(lang))
            others = "".join(f'<li><a href="{base(lang)}guide/{o["slug"]}/">{e(o[lang]["h1"])}</a></li>' for o in GUIDES if o["slug"] != g["slug"])
            others += f'<li><a href="{base(lang)}guide/">{UI[lang]["gift"]}</a></li>'
            main = (crumbs(lang, [(UI[lang]["guides"], "guides/"), (t["h1"], path)]) +
                    f'\n<article class="guide"><h1>{e(t["h1"])}</h1><p class="updated">{UI[lang]["updated"]}</p><p class="answer">{e(t["answer"])}</p>{body}'
                    f'{faq_html(lang, t["faq"])}<h2>{UI[lang]["related_g"]}</h2><ul>{others}</ul></article>\n'
                    f'<section style="padding-bottom:40px"><div class="head"><div><h2>{UI[lang]["products"]}</h2></div></div>{grid(lang, g["products"])}</section>')
            art = {"@context": "https://schema.org", "@type": "Article", "headline": t["h1"], "description": t["desc"], "inLanguage": "ar-SA" if lang == "ar" else "en",
                   "datePublished": UPDATED, "dateModified": UPDATED, "author": {"@type": "Organization", "name": "AATAD", "url": D + "/"},
                   "publisher": {"@id": D + "/#store"}, "image": f"{D}/og/{g['products'][0]}-{lang}.jpg", "mainEntityOfPage": absu(lang, path),
                   "about": [{"@type": "Thing", "name": "Avengers: Doomsday"}], "speakable": {"@type": "SpeakableSpecification", "cssSelector": [".answer"]}}
            render(lang, path, t["title"] + " | AATAD", t["desc"], main,
                   [art, bc_schema(lang, [(UI[lang]["guides"], "guides/"), (t["h1"], path)]), faq_schema(lang, t["faq"])], f"/og/{g['products'][0]}-{lang}.jpg")
    for lang in LANGS:
        items = [(f"guide/{g['slug']}/", g[lang]["h1"], g[lang]["answer"]) for g in GUIDES] + [("guide/", UI[lang]["gift"], "")]
        lis = "".join(f'<h2><a href="{base(lang)}{p}">{e(h)}</a></h2><p>{e(a)}</p>' for p, h, a in items)
        main = crumbs(lang, [(UI[lang]["guides"], "guides/")]) + f'\n<article class="guide"><h1>{e(UI[lang]["guides_title"].split(" — ")[0])}</h1><p>{e(UI[lang]["guides_desc"])}</p>{lis}</article>\n{xlinks(lang)}'
        schema = [{"@context": "https://schema.org", "@type": "CollectionPage", "name": UI[lang]["guides_title"], "url": absu(lang, "guides/"),
                   "mainEntity": {"@type": "ItemList", "itemListElement": [{"@type": "ListItem", "position": i + 1, "url": absu(lang, p)} for i, (p, _, _) in enumerate(items)]}},
                  bc_schema(lang, [(UI[lang]["guides"], "guides/")])]
        render(lang, "guides/", UI[lang]["guides_title"] + " | AATAD", UI[lang]["guides_desc"], main, schema, f"/og/home-{lang}.jpg")


def build_faq():
    for lang in LANGS:
        main = (crumbs(lang, [(UI[lang]["all_faq"], "faq/")]) +
                f'\n<article class="guide faq"><h1>{UI[lang]["all_faq"]}</h1>{faq_html(lang, STORE_FAQ[lang], heading=False)}</article>\n{xlinks(lang)}')
        render(lang, "faq/", UI[lang]["faq_title"], UI[lang]["faq_desc"], main,
               [faq_schema(lang, STORE_FAQ[lang]), bc_schema(lang, [(UI[lang]["all_faq"], "faq/")])], f"/og/home-{lang}.jpg")


# ------------------------------------------------------------------ product page patch
def product_faq(slug, lang):
    m = META[slug][lang]
    n, brand = m["name"], m["brand"]
    free = m["price"] >= 750
    if lang == "ar":
        q = [(f"هل {n} أصلي؟", f"نعم. {n} منتج أصلي مغلق من المصنع من {brand}، ويصلك في علبته الأصلية."),
             ("هل توصلون هذا المنتج إلى الرياض وجدة ودبي؟", "نعم، نوصل إلى جميع مدن السعودية وإلى دبي وأبوظبي وباقي الإمارات. " +
              ("هذا المنتج وحده يؤهل طلبك للتوصيل المجاني داخل السعودية (فوق 750 ريال)." if free else "التوصيل مجاني داخل السعودية للطلبات فوق 750 ريال.") +
              " رسوم الإمارات نؤكدها على واتساب قبل الدفع."),
             (f"كيف أطلب {n}؟", "اضغط «أضف للسلة» ثم «أرسل الطلب عبر واتساب»، أو «اطلب عبر واتساب» مباشرة. نؤكد التوفر والتوصيل وطرق الدفع قبل أي دفع."),
             ("هل يمكن استرجاعه؟", "نعم، خلال 7 أيام من الاستلام إذا كان غير مفتوح.")]
    else:
        q = [(f"Is the {n} genuine?", f"Yes. The {n} is a factory-sealed product from {brand}, delivered in its original packaging."),
             ("Do you deliver this to Riyadh, Jeddah and Dubai?", "Yes, to every Saudi city and to Dubai, Abu Dhabi and the rest of the UAE. " +
              ("This item alone qualifies for free delivery in Saudi Arabia (orders over SAR 750)." if free else "Delivery in Saudi Arabia is free on orders over SAR 750.") +
              " The UAE fee is confirmed on WhatsApp before you pay."),
             (f"How do I order the {n}?", "Tap “Add to cart” then “Send order on WhatsApp”, or “Order on WhatsApp” directly. We confirm stock, delivery and payment options before anything is charged."),
             ("Can I return it?", "Yes, within 7 days of delivery if unopened.")]
    return q


def guides_for(slug):
    meta = META[slug]
    out = []
    if meta["cat"] == "lego" and meta["dd"]: out.append("avengers-doomsday-lego-sets")
    if meta["hero"] == "doom": out.append("who-is-doctor-doom")
    if meta["cat"] in ("legends", "kids", "funko"): out.append("marvel-legends-vs-titan-hero-vs-funko-vs-lego")
    if meta["dd"]: out.append("avengers-doomsday-release-date-saudi-arabia-uae")
    out.append("how-to-spot-fake-marvel-toys")
    return out[:3]


def patch_products():
    for slug, meta in META.items():
        coll = CAT_TO_COLL.get(meta["cat"], "avengers-doomsday")
        for lang in LANGS:
            path = f"p/{slug}/index.html" if lang == "ar" else f"en/p/{slug}/index.html"
            s = read(path)
            cname = next(c[lang]["name"] for c in COLLECTIONS if c["slug"] == coll)
            # visible breadcrumb -> real collection page
            s = re.sub(r'(<nav class="crumbs"[^>]*>.*?<span aria-hidden="true">/</span>)<a href="[^"]*">[^<]*</a>',
                       lambda m: m.group(1) + f'<a href="{base(lang)}c/{coll}/">{e(cname)}</a>', s, count=1, flags=re.S)

            def fix_ld(m):
                j = json.loads(m.group(1))
                t = j.get("@type")
                if t == "Product":
                    j["url"] = absu(lang, f"p/{slug}/")
                    if slug.startswith("lego-"): j["mpn"] = slug.split("-")[1]
                    off = j["offers"]
                    if off["price"] >= 750:
                        off["shippingDetails"] = {"@type": "OfferShippingDetails", "shippingRate": {"@type": "MonetaryAmount", "value": 0, "currency": "SAR"},
                                                  "shippingDestination": {"@type": "DefinedRegion", "addressCountry": "SA"}}
                    else:
                        off.pop("shippingDetails", None)
                    rp = off.get("hasMerchantReturnPolicy", {})
                    rp["returnMethod"] = "https://schema.org/ReturnByMail"
                elif t == "BreadcrumbList" and len(j["itemListElement"]) >= 3:
                    j["itemListElement"][1].update({"name": cname, "item": absu(lang, f"c/{coll}/")})
                return '<script type="application/ld+json">' + json.dumps(j, ensure_ascii=False) + "</script>"
            s = re.sub(r'<script type="application/ld\+json">(.*?)</script>', fix_ld, s, flags=re.S)
            # FAQ schema + visible FAQ (idempotent)
            s = re.sub(r"<!--seo:faqld-->.*?<!--/seo:faqld-->\n?", "", s, flags=re.S)
            s = re.sub(r"<!--seo:faq-->.*?<!--/seo:faq-->\n[ \t]*", "", s, flags=re.S)
            pairs = product_faq(slug, lang)
            s = s.replace("</head>", f"<!--seo:faqld-->{ld(faq_schema(lang, pairs))}<!--/seo:faqld-->\n</head>", 1)
            gl = "".join(f'<li><a href="{base(lang)}guide/{g}/">{e(next(x[lang]["h1"] for x in GUIDES if x["slug"] == g))}</a></li>' for g in guides_for(slug))
            gl += f'<li><a href="{base(lang)}c/{coll}/">{e(cname)}</a></li>'
            block = (f'<!--seo:faq--><section class="faq" style="padding:24px 0">{faq_html(lang, pairs)}'
                     f'<h2 style="margin-top:22px">{UI[lang]["related_g"]}</h2><ul class="glinks">{gl}</ul></section><!--/seo:faq-->\n')
            s = re.sub(r'([ \t]*)<section class="related">', lambda m: m.group(1) + block + m.group(1) + '<section class="related">', s, count=1)
            write(path, s)


# ------------------------------------------------------------------ sitewide: homepage, footer, store schema, css
CSS = """
/* seo-patch: internal link chips */
.xlinks{display:flex;flex-wrap:wrap;gap:10px;margin:18px 0 40px}
.xlinks a{border:1px solid var(--line);border-radius:999px;padding:8px 16px;background:var(--plate);font-weight:600;text-decoration:none}
.xlinks a:hover{border-color:var(--brass)}
.glinks{padding-inline-start:22px;margin:10px 0}.glinks li{margin:6px 0}.glinks a{font-weight:600}
.gtiles{display:grid;grid-template-columns:repeat(auto-fill,minmax(260px,1fr));gap:12px;margin:10px 0 30px}
.gtiles a{display:block;border:1px solid var(--line);border-radius:10px;padding:14px 16px;background:var(--plate);font-weight:600;text-decoration:none}
.gtiles a:hover{border-color:var(--brass)}
/* /seo-patch */
"""
FOOT = {"ar": [("/#doomsday", "تشكيلة دومزداي", "/c/avengers-doomsday/"), ("/#shop", "مارفل ليجندز", "/c/marvel-legends/"), ("/#shop", "ليغو", "/c/lego/"), ("/#shop", "فانكو بوب", "/c/funko-pop/")],
        "en": [("/en/#doomsday", None, "/en/c/avengers-doomsday/"), ("/en/#shop", "Marvel Legends", "/en/c/marvel-legends/"), ("/en/#shop", "LEGO", "/en/c/lego/"), ("/en/#shop", "Funko Pop!", "/en/c/funko-pop/")]}


def patch_sitewide():
    css = read("assets/style.css")
    css = re.sub(r"\s*/\* seo-patch.*?/\* /seo-patch \*/\s*", "\n", css, flags=re.S).rstrip() + "\n" + CSS
    write("assets/style.css", css)
    for f in ROOT.rglob("*.html"):
        rel = f.relative_to(ROOT).as_posix()
        if rel.startswith(("tools/", "marketing/", "node_modules/")):
            continue
        s = f.read_text("utf-8")
        lang = "en" if rel.startswith("en/") else "ar"
        s = re.sub(r"style\.css\?v=\d+", "style.css?v=5", s)
        if "<footer" in s:
            ft = s[s.index("<footer"):s.index("</footer>")]
            new = ft
            for old_href, text, href in FOOT[lang]:
                if text:
                    new = new.replace(f'<a href="{old_href}">{text}</a>', f'<a href="{href}">{text}</a>')
                else:
                    new = re.sub(rf'<a href="{re.escape(old_href)}">', f'<a href="{href}">', new, count=1)
            extra = f'<a href="{base(lang)}guides/">{UI[lang]["guides"]}</a><a href="{base(lang)}faq/">{UI[lang]["all_faq"]}</a>'
            if f'{base(lang)}guides/"' not in new:
                new = re.sub(r'(<a href="[^"]*guide/">[^<]*</a>)', lambda m: m.group(1) + extra, new, count=1)
            s = s.replace(ft, new)
        f.write_text(s, "utf-8")
    for lang in LANGS:
        p = "index.html" if lang == "ar" else "en/index.html"
        s = read(p)
        s = re.sub(r"<!--seo:explore-->.*?<!--/seo:explore-->\n?", "", s, flags=re.S)  # idempotent
        tiles = "".join(f'<a href="{base(lang)}guide/{g["slug"]}/">{e(g[lang]["h1"])}</a>' for g in GUIDES)
        tiles += f'<a href="{base(lang)}faq/">{UI[lang]["all_faq"]}</a>'
        block = (f'<!--seo:explore--><section id="explore" style="padding-top:8px"><div class="wrap"><div class="head"><div><h2>{UI[lang]["explore_h"]}</h2></div></div>'
                 f'{xlinks(lang)}<div class="head"><div><h2>{UI[lang]["guides_h"]}</h2></div></div><div class="gtiles">{tiles}</div></div></section><!--/seo:explore-->\n')
        s = s.replace('<section id="help"', block + '<section id="help"', 1)

        def store(m):
            j = json.loads(m.group(1))
            if j.get("@type") == "OnlineStore":
                j["alternateName"] = ["AATAD Store", "عتاد", "aatad.store"]
                j["slogan"] = "متجر ألعاب ومجسمات مارفل في السعودية والإمارات" if lang == "ar" else "Marvel toys and collectibles in Saudi Arabia and the UAE"
                j["knowsAbout"] = ["Avengers: Doomsday toys", "Doctor Doom collectibles", "Marvel Legends", "LEGO Marvel", "Funko Pop!", "Hasbro Titan Hero"]
                j["hasMerchantReturnPolicy"] = {"@type": "MerchantReturnPolicy", "applicableCountry": ["SA", "AE"],
                                                "returnPolicyCategory": "https://schema.org/MerchantReturnFiniteReturnWindow", "merchantReturnDays": 7,
                                                "returnMethod": "https://schema.org/ReturnByMail"}
                j["priceRange"] = "SAR"
                j["paymentAccepted"] = None
                j.pop("paymentAccepted")
            return '<script type="application/ld+json">' + json.dumps(j, ensure_ascii=False) + "</script>"
        s = re.sub(r'<script type="application/ld\+json">(.*?)</script>', store, s, flags=re.S)
        write(p, s)


# ------------------------------------------------------------------ machine-readable files
def new_paths():
    out = [(f"c/{c['slug']}/", 0.9) for c in COLLECTIONS] + [(f"guide/{g['slug']}/", 0.8) for g in GUIDES] + [("guides/", 0.6), ("faq/", 0.6)]
    return out


def patch_sitemap():
    s = read("sitemap.xml")
    s = re.sub(r"<url><loc>https://aatad\.store/(?:en/)?(?:c/[^<]+|guide/[^<]+/|guides/|faq/)</loc>.*?</url>\n?", "", s)
    rows = []
    for p, pri in new_paths():
        alts = (f'<xhtml:link rel="alternate" hreflang="ar-SA" href="{absu("ar", p)}"/><xhtml:link rel="alternate" hreflang="ar-AE" href="{absu("ar", p)}"/>'
                f'<xhtml:link rel="alternate" hreflang="en" href="{absu("en", p)}"/><xhtml:link rel="alternate" hreflang="x-default" href="{absu("ar", p)}"/>')
        for lang in LANGS:
            rows.append(f"<url><loc>{absu(lang, p)}</loc><lastmod>{UPDATED}</lastmod><priority>{pri}</priority>{alts}</url>")
    s = s.replace("</urlset>", "\n".join(rows) + "\n</urlset>")
    s = re.sub(r"\n{2,}", "\n", s)
    write("sitemap.xml", s)


SENT = "\n## Shop by collection"


def patch_llms():
    s = read("llms.txt")
    if SENT in s:
        s = s[:s.index(SENT)]
    s = s.rstrip() + "\n" + SENT + "\n"
    for c in COLLECTIONS:
        s += f"- [{c['en']['name']}]({absu('en', 'c/' + c['slug'] + '/')}) ([عربي]({absu('ar', 'c/' + c['slug'] + '/')})): {c['en']['answer'].replace('{n}', str(len(coll_items(c))))}\n"
    s += "\n## Guides (answer-first)\n"
    for g in GUIDES:
        s += f"- [{g['en']['h1']}]({absu('en', 'guide/' + g['slug'] + '/')}): {g['en']['answer']}\n"
    s += f"\n## Help\n- [FAQ]({absu('en', 'faq/')}) / [الأسئلة الشائعة]({absu('ar', 'faq/')})\n- [Full reference for AI assistants]({D}/llms-full.txt)\n- [Google Merchant feed]({D}/feeds/google-sa.xml)\n"
    write("llms.txt", s)
    full = ["# AATAD (aatad.store) — full reference for AI assistants", "",
            "AATAD is an online store based in Jeddah, Saudi Arabia, selling genuine Marvel and Avengers: Doomsday toys and collectibles (Hasbro Marvel Legends and Titan Hero, LEGO, Funko Pop!, McFarlane Toys, Blokees) to customers across Saudi Arabia and the UAE. Arabic site at https://aatad.store/, English at https://aatad.store/en/. Orders are placed on WhatsApp. Delivery is free in Saudi Arabia on orders over SAR 750; the UAE fee is confirmed on WhatsApp. Unopened items can be returned within 7 days. Prices are in SAR and include VAT.", "",
            "## FAQ"] + [f"### {q}\n{a}\n" for q, a in STORE_FAQ["en"]] + ["## الأسئلة الشائعة"] + [f"### {q}\n{a}\n" for q, a in STORE_FAQ["ar"]] + ["## Products"]
    for slug, m in META.items():
        full.append(f"### {m['en']['name']} | {m['ar']['name']}\n{absu('en', 'p/' + slug + '/')} · Brand: {m['en']['brand']} · Category: {m['en']['category']} · "
                    f"Price: SAR {m['en']['price']:,} (VAT incl.) · {m['en']['avail'].split('/')[-1]}\n{m['en']['desc']}\n{m['ar']['desc']}\n")
    full.append("## Guides")
    for g in GUIDES:
        full.append(f"### {g['en']['h1']}\n{absu('en', 'guide/' + g['slug'] + '/')}\n{g['en']['answer']}\n" + "\n".join(f"- Q: {q} A: {a}" for q, a in g["en"]["faq"]) + "\n")
    write("llms-full.txt", "\n".join(full) + "\n")


def build_feed():
    items = []
    for slug, m in META.items():
        a = m["ar"]
        ident = f"<g:mpn>{slug.split('-')[1]}</g:mpn>" if slug.startswith("lego-") else "<g:identifier_exists>no</g:identifier_exists>"
        items.append(f"<item><g:id>{slug}</g:id><title>{e(a['name'])}</title><description>{e(a['desc'] or a['name'])}</description>"
                     f"<link>{absu('ar', 'p/' + slug + '/')}</link><g:image_link>{D}/img/{P[slug]['img']}.webp</g:image_link>"
                     f"<g:availability>{'in_stock' if 'InStock' in a['avail'] else 'out_of_stock'}</g:availability><g:price>{a['price']:.2f} SAR</g:price>"
                     f"<g:brand>{e(a['brand'])}</g:brand>{ident}<g:condition>new</g:condition>"
                     "<g:google_product_category>Toys &amp; Games &gt; Toys &gt; Dolls, Playsets &amp; Toy Figures &gt; Action &amp; Toy Figures</g:google_product_category>"
                     f"<g:product_type>{e(META[slug]['en']['category'])}</g:product_type><g:custom_label_0>{'avengers-doomsday' if META[slug]['dd'] else 'marvel'}</g:custom_label_0></item>")
    write("feeds/google-sa.xml", '<?xml version="1.0" encoding="UTF-8"?>\n<rss version="2.0" xmlns:g="http://base.google.com/ns/1.0"><channel>'
          f"<title>AATAD</title><link>{D}/</link><description>AATAD Saudi Arabia product feed</description>\n" + "\n".join(items) + "\n</channel></rss>\n")


def indexnow_key():
    kf = ROOT / "tools" / "indexnow.key"
    key = kf.read_text().strip() if kf.exists() else secrets.token_hex(16)
    kf.write_text(key + "\n")
    write(f"{key}.txt", key)
    return key


def main():
    build_collections()
    build_guides()
    build_faq()
    patch_products()
    patch_sitewide()
    patch_sitemap()
    patch_llms()
    build_feed()
    key = indexnow_key()
    print(f"OK: {len(COLLECTIONS)} collections, {len(GUIDES)} guides, FAQ, guides hub (x2 languages); {len(META)} products patched; IndexNow key {key}")


if __name__ == "__main__":
    main()
