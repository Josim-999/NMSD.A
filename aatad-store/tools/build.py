#!/usr/bin/env python3
"""Static site generator for aatad.store (Arabic default, English at /en/).

Usage:  python3 tools/build.py          -> writes ./public
No third-party dependencies. Edit src/data/*.json and tools/content.py, then rebuild.
"""
from __future__ import annotations

import html
import json
import os
import shutil
import sys
from datetime import date
from pathlib import Path
from urllib.parse import quote

sys.path.insert(0, str(Path(__file__).parent))
from content import (CHARACTER_LABEL, COLLECTIONS, GUIDES, LINE_LABEL,  # noqa: E402
                     NAV_COLLECTIONS, QUIZ, STORE_FAQ, UPDATED)

ROOT = Path(__file__).resolve().parent.parent
SRC = ROOT / "src"
OUT = ROOT / "public"
SITE = json.loads((SRC / "data" / "site.json").read_text("utf-8"))
PRODUCTS = json.loads((SRC / "data" / "products.json").read_text("utf-8"))
DOMAIN = SITE["domain"].rstrip("/")
LANGS = ("ar", "en")
TODAY = date.today().isoformat()
PRICE_VALID_UNTIL = "2027-12-31"

for p in PRODUCTS:
    p.setdefault("price_aed", round(p["price_sar"] * 0.98))
BY_SLUG = {p["slug"]: p for p in PRODUCTS}

# ------------------------------------------------------------------ UI strings
UI = {
    "ar": {
        "dir": "rtl", "arr": "←", "locale": "ar_SA", "other": "en", "other_label": "English", "other_short": "EN",
        "cur_sar": "ر.س", "cur_aed": "د.إ",
        "home": "الرئيسية", "shop": "كل المنتجات", "guides": "الأدلة", "quiz": "اختبار: أي بطل أنت؟",
        "cart": "السلة", "menu": "القائمة", "search_ph": "ابحث عن دوم، ليغو، فانكو…",
        "announce": "🚚 شحن مجاني فوق {fs} ر.س / د.إ · 💳 تابي وتمارا · 💵 الدفع عند الاستلام",
        "countdown_lbl": "باقي على عرض دومزداي:",
        "add": "أضف للسلة", "preorder_btn": "احجز الآن (طلب مسبق)", "buy_wa": "اطلب فوراً عبر واتساب",
        "in_stock": "متوفر", "preorder": "طلب مسبق", "authentic": "أصلي 100%",
        "tabby": "أو 4 دفعات بقيمة {x} بدون فوائد مع تابي / تمارا",
        "vat": "السعر شامل ضريبة القيمة المضافة",
        "features": "المميزات", "description": "الوصف", "delivery": "التوصيل والاسترجاع",
        "faq": "الأسئلة الشائعة", "related": "منتجات قد تعجبك", "share": "شارك",
        "view": "عرض المنتج", "all": "الكل", "sort": "ترتيب", "sort_feat": "المميزة", "sort_low": "السعر: من الأقل",
        "sort_high": "السعر: من الأعلى", "read_more": "اقرأ الدليل", "updated": "آخر تحديث",
        "trust": [("✅", "أصلي 100%", "ضمان استرداد كامل"), ("🚚", "توصيل 1–4 أيام", "لكل مدن السعودية والإمارات"),
                  ("💳", "تابي وتمارا", "قسّمها على 4 بدون فوائد"), ("💵", "الدفع عند الاستلام", "ادفع لما توصلك")],
        "hero_kicker": "أفنجرز: دومزداي — في الصالات {date}",
        "hero_h1": "ألعاب أفنجرز دومزداي ومارفل الأصلية في السعودية والإمارات",
        "hero_p": "عتاد الأبطال: دكتور دوم مارفل ليجندز، ليغو، فانكو بوب وكل أبطال MCU. أصلية 100%، توصيل سريع للرياض وجدة ودبي وأبوظبي، وتقسيط تابي وتمارا.",
        "cta_shop": "تسوق تشكيلة دومزداي", "cta_quiz": "أي بطل أنت؟ 🎯",
        "launch_h": "عرض أسبوع العرض 🔥", "launch_p": "خصم {pct}% على طلبك الأول بكود",
        "copy": "نسخ", "copied": "تم النسخ ✓",
        "feat_doom": "الأكثر طلباً من دومزداي", "feat_mcu": "أبطال MCU", "by_char": "تسوق حسب الشخصية",
        "quiz_h": "أي شخصية من دومزداي أنت؟", "quiz_p": "5 أسئلة، نتيجة تشاركها مع الشلة على سناب وواتساب. التحدي بدأ!",
        "quiz_btn": "ابدأ الاختبار",
        "ref_h": "شارك عتاد واكسب 🎁", "ref_p": "أرسل رابطك الخاص لأصحابك: هم ياخذون خصم {pct}% وأنت تاخذ {r} ر.س رصيد على كل طلب يتم من رابطك.",
        "ref_btn": "انسخ رابطي", "ref_code": "كودك:",
        "guides_h": "أدلة مارفل ودومزداي", "faq_h": "أسئلة يسألها عملاؤنا",
        "about_h": "عن عتاد", "about_p": "عتاد (Aatad) متجر إلكتروني متخصص في ألعاب ومجسمات مارفل الأصلية، وخصوصاً تشكيلة Avengers: Doomsday، يخدم عملاءه في المملكة العربية السعودية والإمارات العربية المتحدة. نبيع منتجات أصلية من Hasbro و LEGO و Funko و Mattel، مع توصيل خلال 1–4 أيام، وتقسيط عبر تابي وتمارا، والدفع عند الاستلام، وإرجاع خلال 14 يوماً.",
        "footer_shop": "تسوق", "footer_help": "المساعدة", "footer_follow": "تابعنا",
        "shipping": "الشحن والاسترجاع", "about": "من نحن", "contact": "تواصل معنا", "privacy": "الخصوصية", "terms": "الشروط والأحكام",
        "cr": "السجل التجاري", "vatno": "الرقم الضريبي",
        "disclaimer": "عتاد متجر مستقل. Marvel و Avengers وأسماء الشخصيات علامات تجارية مملوكة لأصحابها (Marvel/Disney)، والمنتجات المعروضة منتجات أصلية مرخصة من الشركات المصنعة.",
        "pay": "طرق الدفع: مدى · فيزا · ماستركارد · Apple Pay · تابي · تمارا · الدفع عند الاستلام",
        "crumb_collections": "التشكيلات", "crumb_products": "المنتجات",
        "cart_h": "سلة التسوق", "checkout_h": "إتمام الطلب",
        "sa": "السعودية", "ae": "الإمارات",
        "del_sa": "السعودية: {a}–{b} أيام عمل لكل المدن (الرياض، جدة، الدمام، مكة، المدينة…)",
        "del_ae": "الإمارات: {a}–{b} أيام عمل (دبي، أبوظبي، الشارقة…)",
        "del_free": "شحن مجاني فوق {fs} — وإلا {fee} فقط",
        "del_ret": "إرجاع خلال {d} يوماً واستبدال مجاني للتالف",
        "breadcrumb": "مسار التنقل", "notfound": "الصفحة غير موجودة",
        "sticky_add": "أضف للسلة",
        "shop_title": "كل منتجات عتاد — ألعاب مارفل وأفنجرز دومزداي الأصلية",
        "shop_desc": "تصفح كل ألعاب ومجسمات مارفل الأصلية في عتاد: دومزداي، مارفل ليجندز، فانكو، ليغو. توصيل للسعودية والإمارات.",
        "guides_title": "أدلة مارفل وأفنجرز دومزداي — مواعيد العرض، ترتيب الأفلام، الهدايا",
        "guides_desc": "أدلة عتاد: موعد عرض دومزداي في السعودية والإمارات، ترتيب أفلام مارفل، أفضل الهدايا، وكيف تكشف التقليد.",
    },
    "en": {
        "dir": "ltr", "arr": "→", "locale": "en_AE", "other": "ar", "other_label": "العربية", "other_short": "ع",
        "cur_sar": "SAR", "cur_aed": "AED",
        "home": "Home", "shop": "All products", "guides": "Guides", "quiz": "Quiz: which hero are you?",
        "cart": "Cart", "menu": "Menu", "search_ph": "Search Doom, LEGO, Funko…",
        "announce": "🚚 Free shipping over {fs} SAR / AED · 💳 Tabby & Tamara · 💵 Cash on delivery",
        "countdown_lbl": "Doomsday hits cinemas in:",
        "add": "Add to cart", "preorder_btn": "Pre-order now", "buy_wa": "Order instantly on WhatsApp",
        "in_stock": "In stock", "preorder": "Pre-order", "authentic": "100% authentic",
        "tabby": "or 4 interest-free payments of {x} with Tabby / Tamara",
        "vat": "Price includes VAT",
        "features": "Features", "description": "Description", "delivery": "Delivery & returns",
        "faq": "FAQ", "related": "You may also like", "share": "Share",
        "view": "View product", "all": "All", "sort": "Sort", "sort_feat": "Featured", "sort_low": "Price: low to high",
        "sort_high": "Price: high to low", "read_more": "Read the guide", "updated": "Last updated",
        "trust": [("✅", "100% authentic", "Full-refund guarantee"), ("🚚", "1–4 day delivery", "Across Saudi Arabia & UAE"),
                  ("💳", "Tabby & Tamara", "Split in 4, interest-free"), ("💵", "Cash on delivery", "Pay when it arrives")],
        "hero_kicker": "Avengers: Doomsday — in cinemas {date}",
        "hero_h1": "Authentic Avengers: Doomsday & Marvel Toys in Saudi Arabia & the UAE",
        "hero_p": "Gear for heroes: Marvel Legends Doctor Doom, LEGO, Funko Pop! and every MCU hero. 100% authentic, fast delivery to Riyadh, Jeddah, Dubai and Abu Dhabi, with Tabby and Tamara instalments.",
        "cta_shop": "Shop the Doomsday range", "cta_quiz": "Which hero are you? 🎯",
        "launch_h": "Release-week offer 🔥", "launch_p": "{pct}% off your first order with code",
        "copy": "Copy", "copied": "Copied ✓",
        "feat_doom": "Doomsday best-sellers", "feat_mcu": "MCU heroes", "by_char": "Shop by character",
        "quiz_h": "Which Doomsday character are you?", "quiz_p": "5 questions, one result to share with your squad on Snapchat and WhatsApp. Challenge on!",
        "quiz_btn": "Start the quiz",
        "ref_h": "Share Aatad & earn 🎁", "ref_p": "Send your personal link to friends: they get {pct}% off and you get {r} SAR credit for every order placed through your link.",
        "ref_btn": "Copy my link", "ref_code": "Your code:",
        "guides_h": "Marvel & Doomsday guides", "faq_h": "Questions our customers ask",
        "about_h": "About Aatad", "about_p": "Aatad (عتاد) is an online store specialising in authentic Marvel toys and figures — especially the Avengers: Doomsday range — serving customers in Saudi Arabia and the United Arab Emirates. We sell genuine Hasbro, LEGO, Funko and Mattel products with 1–4 day delivery, Tabby and Tamara instalments, cash on delivery and 14-day returns.",
        "footer_shop": "Shop", "footer_help": "Help", "footer_follow": "Follow us",
        "shipping": "Shipping & returns", "about": "About us", "contact": "Contact", "privacy": "Privacy", "terms": "Terms",
        "cr": "Commercial registration", "vatno": "VAT number",
        "disclaimer": "Aatad is an independent retailer. Marvel, Avengers and character names are trademarks of their respective owners (Marvel/Disney); products shown are genuine licensed products from their manufacturers.",
        "pay": "Payment: Mada · Visa · Mastercard · Apple Pay · Tabby · Tamara · Cash on delivery",
        "crumb_collections": "Collections", "crumb_products": "Products",
        "cart_h": "Shopping cart", "checkout_h": "Checkout",
        "sa": "Saudi Arabia", "ae": "UAE",
        "del_sa": "Saudi Arabia: {a}–{b} business days to every city (Riyadh, Jeddah, Dammam, Makkah, Madinah…)",
        "del_ae": "UAE: {a}–{b} business days (Dubai, Abu Dhabi, Sharjah…)",
        "del_free": "Free shipping over {fs} — otherwise just {fee}",
        "del_ret": "{d}-day returns and free replacement of damaged items",
        "breadcrumb": "Breadcrumb", "notfound": "Page not found",
        "sticky_add": "Add to cart",
        "shop_title": "All Aatad products — Authentic Marvel & Avengers: Doomsday toys",
        "shop_desc": "Browse every authentic Marvel toy at Aatad: Doomsday, Marvel Legends, Funko, LEGO. Delivered in Saudi Arabia & UAE.",
        "guides_title": "Marvel & Avengers: Doomsday Guides — Release dates, watch order, gifts",
        "guides_desc": "Aatad guides: Doomsday release date in Saudi Arabia & UAE, MCU watch order, best gifts and how to spot fakes.",
    },
}

# Strings consumed by assets/app.js
JS_STRINGS = {
    "ar": {"add": "أضف للسلة", "added": "أُضيف للسلة ✓", "empty": "سلتك فاضية — يلا نعبيها بالأبطال!", "subtotal": "المجموع الفرعي",
           "shipping": "الشحن", "free": "مجاني", "discount": "الخصم", "total": "الإجمالي", "checkout": "إتمام الطلب",
           "remove": "حذف", "d": "يوم", "h": "ساعة", "m": "دقيقة", "s": "ثانية", "released": "دومزداي الآن في الصالات! 🎬",
           "copied": "تم النسخ ✓", "code_ok": "تم تفعيل الكود ✓", "code_bad": "الكود غير صحيح", "to_free": "باقي {x} للشحن المجاني",
           "free_ok": "🎉 طلبك مؤهل للشحن المجاني", "order_title": "طلب جديد من عتاد", "name": "الاسم", "phone": "الجوال",
           "country": "الدولة", "city": "المدينة", "address": "العنوان", "payment": "طريقة الدفع", "notes": "ملاحظات",
           "ref": "كود الإحالة", "code": "كود الخصم", "fill": "فضلاً عبّئ الاسم والجوال والمدينة", "your_result": "نتيجتي",
           "share_quiz": "طلعت {r} في اختبار أفنجرز دومزداي من عتاد! جرّب وشوف أنت مين 👇", "share_product": "شوف هذا من عتاد 👇",
           "q_of": "سؤال {i} من {n}", "retake": "أعد الاختبار", "shop_result": "تسوق مجسم {r}", "noresult": "ما لقينا نتائج"},
    "en": {"add": "Add to cart", "added": "Added to cart ✓", "empty": "Your cart is empty — let's fill it with heroes!", "subtotal": "Subtotal",
           "shipping": "Shipping", "free": "Free", "discount": "Discount", "total": "Total", "checkout": "Checkout",
           "remove": "Remove", "d": "days", "h": "hrs", "m": "min", "s": "sec", "released": "Doomsday is in cinemas now! 🎬",
           "copied": "Copied ✓", "code_ok": "Code applied ✓", "code_bad": "Invalid code", "to_free": "{x} away from free shipping",
           "free_ok": "🎉 Your order ships free", "order_title": "New Aatad order", "name": "Name", "phone": "Phone",
           "country": "Country", "city": "City", "address": "Address", "payment": "Payment", "notes": "Notes",
           "ref": "Referral code", "code": "Discount code", "fill": "Please fill in name, phone and city", "your_result": "My result",
           "share_quiz": "I got {r} in the Aatad Avengers: Doomsday quiz! Find out yours 👇", "share_product": "Check this out at Aatad 👇",
           "q_of": "Question {i} of {n}", "retake": "Retake quiz", "shop_result": "Shop the {r} figure", "noresult": "No results"},
}

# ------------------------------------------------------------------ helpers
e = lambda s: html.escape(str(s), quote=True)  # noqa: E731


def base(lang: str) -> str:
    return "/" if lang == "ar" else "/en/"


def url(lang: str, path: str = "") -> str:
    return base(lang) + path


def absu(lang: str, path: str = "") -> str:
    return DOMAIN + url(lang, path)


def price_html(p: dict, lang: str, cls: str = "price") -> str:
    u = UI[lang]
    return (f'<span class="{cls}" data-sar="{p["price_sar"]}" data-aed="{p["price_aed"]}">'
            f'{p["price_sar"]} {u["cur_sar"]}</span>')


def product_img(slug: str) -> str:
    for ext in ("webp", "jpg", "jpeg", "png"):
        if (SRC / "assets" / "img" / "products" / f"{slug}.{ext}").exists():
            return f"/assets/img/products/{slug}.{ext}"
    return f"/assets/img/products/{slug}.svg"


def og_img(key: str) -> str:
    return f"/assets/og/{key}.jpg"


def jsonld(obj) -> str:
    return '<script type="application/ld+json">' + json.dumps(obj, ensure_ascii=False, separators=(",", ":")).replace("</", "<\\/") + "</script>"


def write(lang: str | None, path: str, content: str) -> None:
    prefix = "" if lang in (None, "ar") else "en/"
    target = OUT / prefix / path
    if not path or path.endswith("/"):
        target = target / "index.html"
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(content, "utf-8")


OG_JOBS: list[dict] = []
SITEMAP: list[tuple[str, str, float]] = []  # (path, lastmod, priority)


# ------------------------------------------------------------------ schema blocks
def org_schema() -> dict:
    same = [SITE[k] for k in ("instagram", "tiktok", "snapchat", "x") if SITE.get(k)]
    org = {
        "@type": "OnlineStore", "@id": DOMAIN + "/#org",
        "name": SITE["brand"]["en"], "alternateName": [SITE["brand"]["ar"], "Aatad Store", "عتاد ستور", "aatad.store"],
        "url": DOMAIN + "/", "logo": DOMAIN + "/assets/img/logo-512.png",
        "description": UI["en"]["about_p"], "email": SITE["email"], "sameAs": same,
        "areaServed": [{"@type": "Country", "name": "Saudi Arabia"}, {"@type": "Country", "name": "United Arab Emirates"}],
        "knowsAbout": ["Avengers: Doomsday toys", "Marvel Legends", "Funko Pop!", "LEGO Marvel", "Doctor Doom collectibles", "MCU collectibles"],
        "currenciesAccepted": "SAR, AED",
        "paymentAccepted": "Mada, Visa, Mastercard, Apple Pay, Tabby, Tamara, Cash on delivery",
        "hasMerchantReturnPolicy": return_policy("SA"),
    }
    if not SITE["whatsapp"].startswith("TODO"):
        org["contactPoint"] = {"@type": "ContactPoint", "contactType": "customer service", "telephone": "+" + SITE["whatsapp"],
                               "availableLanguage": ["Arabic", "English"], "areaServed": ["SA", "AE"]}
    return org


def return_policy(country: str) -> dict:
    return {"@type": "MerchantReturnPolicy", "applicableCountry": country,
            "returnPolicyCategory": "https://schema.org/MerchantReturnFiniteReturnWindow",
            "merchantReturnDays": SITE["return_days"], "returnMethod": "https://schema.org/ReturnByMail",
            "returnFees": "https://schema.org/FreeReturn"}


def shipping_details(country: str, currency: str, fee: int) -> dict:
    lo, hi = SITE["delivery_days"][country]
    return {"@type": "OfferShippingDetails",
            "shippingRate": {"@type": "MonetaryAmount", "value": fee, "currency": currency},
            "shippingDestination": {"@type": "DefinedRegion", "addressCountry": country},
            "deliveryTime": {"@type": "ShippingDeliveryTime",
                             "handlingTime": {"@type": "QuantitativeValue", "minValue": 0, "maxValue": 1, "unitCode": "DAY"},
                             "transitTime": {"@type": "QuantitativeValue", "minValue": lo, "maxValue": hi, "unitCode": "DAY"}}}


def website_schema(lang: str) -> dict:
    return {"@type": "WebSite", "@id": DOMAIN + url(lang) + "#website", "url": absu(lang), "name": SITE["brand"][lang],
            "alternateName": SITE["brand"]["en" if lang == "ar" else "ar"], "inLanguage": lang, "publisher": {"@id": DOMAIN + "/#org"},
            "potentialAction": {"@type": "SearchAction", "target": {"@type": "EntryPoint", "urlTemplate": absu(lang, "shop/") + "?q={search_term_string}"},
                                "query-input": "required name=search_term_string"}}


def breadcrumb_schema(lang: str, items: list[tuple[str, str]]) -> dict:
    return {"@type": "BreadcrumbList", "itemListElement": [
        {"@type": "ListItem", "position": i + 1, "name": n, "item": absu(lang, p)} for i, (n, p) in enumerate(items)]}


def faq_schema(pairs) -> dict:
    return {"@type": "FAQPage", "mainEntity": [
        {"@type": "Question", "name": q, "acceptedAnswer": {"@type": "Answer", "text": a}} for q, a in pairs]}


def product_schema(p: dict, lang: str) -> dict:
    avail = "https://schema.org/PreOrder" if p["stock"] == "preorder" else "https://schema.org/InStock"
    page = absu(lang, f"products/{p['slug']}/")
    offers = []
    for country, cur, price, fee in (("SA", "SAR", p["price_sar"], SITE["shipping_fee_sar"]), ("AE", "AED", p["price_aed"], SITE["shipping_fee_aed"])):
        fs = SITE["free_shipping_sar"] if cur == "SAR" else SITE["free_shipping_aed"]
        offers.append({"@type": "Offer", "url": page, "price": price, "priceCurrency": cur, "availability": avail,
                       "itemCondition": "https://schema.org/NewCondition", "priceValidUntil": PRICE_VALID_UNTIL,
                       "eligibleRegion": {"@type": "Country", "name": country}, "seller": {"@id": DOMAIN + "/#org"},
                       "shippingDetails": shipping_details(country, cur, 0 if price >= fs else fee),
                       "hasMerchantReturnPolicy": return_policy(country)})
    obj = {"@type": "Product", "@id": page + "#product", "name": p["name"][lang], "description": p["desc"][lang],
           "image": [DOMAIN + og_img(p["slug"])], "sku": p["slug"], "mpn": p["slug"],
           "brand": {"@type": "Brand", "name": p["brand"]}, "category": LINE_LABEL[p["line"]]["en"],
           "audience": {"@type": "PeopleAudience", "suggestedMinAge": int(p["age"].rstrip("+"))},
           "inLanguage": lang, "offers": offers}
    if p.get("gtin"):
        obj["gtin"] = p["gtin"]
    # NOTE: no aggregateRating/review on purpose — add only real, verifiable customer reviews.
    return obj


# ------------------------------------------------------------------ layout
def analytics_head() -> str:
    a = SITE["analytics"]
    out = []
    if a.get("google_site_verification"):
        out.append(f'<meta name="google-site-verification" content="{e(a["google_site_verification"])}">')
    if a.get("bing_site_verification"):
        out.append(f'<meta name="msvalidate.01" content="{e(a["bing_site_verification"])}">')
    if a.get("ga4"):
        out.append(f'<script async src="https://www.googletagmanager.com/gtag/js?id={e(a["ga4"])}"></script>'
                   f"<script>window.dataLayer=window.dataLayer||[];function gtag(){{dataLayer.push(arguments)}}gtag('js',new Date());gtag('config','{e(a['ga4'])}');</script>")
    if a.get("meta_pixel"):
        out.append("<script>!function(f,b,e,v,n,t,s){if(f.fbq)return;n=f.fbq=function(){n.callMethod?n.callMethod.apply(n,arguments):n.queue.push(arguments)};"
                   "if(!f._fbq)f._fbq=n;n.push=n;n.loaded=!0;n.version='2.0';n.queue=[];t=b.createElement(e);t.async=!0;t.src=v;s=b.getElementsByTagName(e)[0];"
                   f"s.parentNode.insertBefore(t,s)}}(window,document,'script','https://connect.facebook.net/en_US/fbevents.js');fbq('init','{e(a['meta_pixel'])}');fbq('track','PageView');</script>")
    if a.get("tiktok_pixel"):
        out.append("<script>!function(w,d,t){w.TiktokAnalyticsObject=t;var ttq=w[t]=w[t]||[];ttq.methods=['page','track','identify','instances','debug','on','off','once','ready','alias','group','enableCookie','disableCookie'];"
                   "ttq.setAndDefer=function(t,e){t[e]=function(){t.push([e].concat(Array.prototype.slice.call(arguments,0)))}};for(var i=0;i<ttq.methods.length;i++)ttq.setAndDefer(ttq,ttq.methods[i]);"
                   "ttq.load=function(e){var i='https://analytics.tiktok.com/i18n/pixel/events.js';var o=d.createElement('script');o.async=!0;o.src=i+'?sdkid='+e+'&lib='+t;var a=d.getElementsByTagName('script')[0];a.parentNode.insertBefore(o,a)};"
                   f"ttq.load('{e(a['tiktok_pixel'])}');ttq.page()}}(window,document,'ttq');</script>")
    if a.get("snap_pixel"):
        out.append("<script>(function(e,t,n){if(e.snaptr)return;var a=e.snaptr=function(){a.handleRequest?a.handleRequest.apply(a,arguments):a.queue.push(arguments)};a.queue=[];"
                   "var s='script';var r=t.createElement(s);r.async=!0;r.src=n;var u=t.getElementsByTagName(s)[0];u.parentNode.insertBefore(r,u)})(window,document,'https://sc-static.net/scevent.min.js');"
                   f"snaptr('init','{e(a['snap_pixel'])}');snaptr('track','PAGE_VIEW');</script>")
    return "\n".join(out)


def page(lang: str, path: str, title: str, desc: str, body: str, schema: list | None = None,
         og_key: str = "home", og_type: str = "website", priority: float = 0.6, noindex: bool = False) -> None:
    u = UI[lang]
    other = u["other"]
    canonical = absu(lang, path)
    graph = [org_schema(), website_schema(lang)] + (schema or [])
    title_full = title if SITE["brand"][lang] in title else f"{title} | {SITE['brand'][lang]}"
    ar_u, en_u = absu("ar", path), absu("en", path)
    head_alt = (f'<link rel="alternate" hreflang="ar" href="{ar_u}"><link rel="alternate" hreflang="ar-SA" href="{ar_u}">'
                f'<link rel="alternate" hreflang="ar-AE" href="{ar_u}"><link rel="alternate" hreflang="en" href="{en_u}">'
                f'<link rel="alternate" hreflang="x-default" href="{ar_u}">')
    nav_items = "".join(f'<li><a href="{url(lang, f"collections/{c}/")}">{e(COLLECTIONS[c][lang]["name"])}</a></li>' for c in NAV_COLLECTIONS)
    nav_items += f'<li><a href="{url(lang, "guides/")}">{u["guides"]}</a></li><li><a class="nav-quiz" href="{url(lang, "quiz/")}">{u["quiz"]}</a></li>'
    switch_href = url(other, path)
    cfg = {"lang": lang, "base": base(lang), "wa": "" if SITE["whatsapp"].startswith("TODO") else SITE["whatsapp"],
           "target": SITE["release"]["countdown_target"], "fsSar": SITE["free_shipping_sar"], "fsAed": SITE["free_shipping_aed"],
           "feeSar": SITE["shipping_fee_sar"], "feeAed": SITE["shipping_fee_aed"], "code": SITE["launch_code"],
           "pct": SITE["launch_code_percent"], "cur": {"SAR": u["cur_sar"], "AED": u["cur_aed"]}, "t": JS_STRINGS[lang],
           "domain": DOMAIN}
    vat_line = ""
    if not SITE["commercial_registration"].startswith("TODO"):
        vat_line += f'<span>{u["cr"]}: {e(SITE["commercial_registration"])}</span> '
    if not SITE["vat_number"].startswith("TODO"):
        vat_line += f'<span>{u["vatno"]}: {e(SITE["vat_number"])}</span>'
    socials = "".join(f'<a href="{e(SITE[k])}" rel="noopener" target="_blank">{lbl}</a>'
                      for k, lbl in (("instagram", "Instagram"), ("tiktok", "TikTok"), ("snapchat", "Snapchat"), ("x", "X")) if SITE.get(k))
    doc = f"""<!DOCTYPE html>
<html lang="{lang}" dir="{u['dir']}">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">
<title>{e(title_full)}</title>
<meta name="description" content="{e(desc)}">
<link rel="canonical" href="{canonical}">
{head_alt}
<meta name="robots" content="{'noindex,follow' if noindex else 'index,follow,max-image-preview:large,max-snippet:-1'}">
<meta name="theme-color" content="#0b1410">
<meta property="og:type" content="{og_type}">
<meta property="og:site_name" content="{e(SITE['brand'][lang])} | {e(SITE['brand'][other])}">
<meta property="og:title" content="{e(title)}">
<meta property="og:description" content="{e(desc)}">
<meta property="og:url" content="{canonical}">
<meta property="og:image" content="{DOMAIN}{og_img(og_key)}">
<meta property="og:image:width" content="1200"><meta property="og:image:height" content="630">
<meta property="og:locale" content="{u['locale']}"><meta property="og:locale:alternate" content="{UI[other]['locale']}">
<meta name="twitter:card" content="summary_large_image">
<meta name="twitter:title" content="{e(title)}"><meta name="twitter:description" content="{e(desc)}">
<meta name="twitter:image" content="{DOMAIN}{og_img(og_key)}">
<link rel="preload" href="/assets/fonts/cairo-{'arabic' if lang == 'ar' else 'latin'}.woff2" as="font" type="font/woff2" crossorigin>
<link rel="stylesheet" href="/assets/css/style.css?v={TODAY}">
<link rel="icon" href="/favicon.svg" type="image/svg+xml"><link rel="icon" href="/favicon.ico" sizes="32x32">
<link rel="apple-touch-icon" href="/assets/img/logo-180.png">
<link rel="manifest" href="/manifest.webmanifest">
<link rel="alternate" type="text/plain" title="LLM summary" href="/llms.txt">
{analytics_head()}
{jsonld({"@context": "https://schema.org", "@graph": graph})}
</head>
<body>
<a class="skip" href="#main">{'تخطَّ إلى المحتوى' if lang == 'ar' else 'Skip to content'}</a>
<div class="topbar">
  <div class="wrap topbar-in">
    <p class="announce">{u['announce'].format(fs=SITE['free_shipping_sar'])}</p>
    <p class="mini-cd" data-countdown-mini><span>{u['countdown_lbl']}</span> <b data-cd-text>—</b></p>
    <div class="top-actions">
      <label class="cur-sel"><span class="sr">Currency</span><select data-currency aria-label="Currency"><option value="SAR">🇸🇦 SAR</option><option value="AED">🇦🇪 AED</option></select></label>
      <a class="lang-switch" href="{switch_href}" hreflang="{other}" lang="{other}" data-lang-switch="{other}">🌐 {u['other_label']}</a>
    </div>
  </div>
</div>
<header class="site-header">
  <div class="wrap header-in">
    <details class="mnav"><summary aria-label="{u['menu']}">☰</summary><nav class="mnav-panel"><ul>{nav_items}<li><a href="{url(lang, 'shop/')}">{u['shop']}</a></li></ul></nav></details>
    <a class="logo" href="{url(lang)}" aria-label="{e(SITE['brand'][lang])}"><img src="/favicon.svg" width="36" height="36" alt=""><span class="logo-ar">عتاد</span><span class="logo-en">AATAD</span></a>
    <nav class="dnav" aria-label="main"><ul>{nav_items}</ul></nav>
    <form class="hsearch" action="{url(lang, 'shop/')}" role="search"><input type="search" name="q" placeholder="{u['search_ph']}" aria-label="{u['search_ph']}"></form>
    <button class="cart-btn" type="button" data-cart-open aria-label="{u['cart']}">🛒 <span data-cart-count>0</span></button>
  </div>
</header>
<main id="main">
{body}
</main>
<footer class="site-footer">
  <div class="wrap footer-grid">
    <div><a class="logo" href="{url(lang)}"><img src="/favicon.svg" width="36" height="36" alt=""><span class="logo-ar">عتاد</span><span class="logo-en">AATAD</span></a>
      <p class="muted">{e(SITE['tagline'][lang])}</p><p class="muted small">{u['pay']}</p></div>
    <div><h3>{u['footer_shop']}</h3><ul>{''.join(f'<li><a href="{url(lang, f"collections/{c}/")}">{e(COLLECTIONS[c][lang]["name"])}</a></li>' for c in NAV_COLLECTIONS)}<li><a href="{url(lang, 'shop/')}">{u['shop']}</a></li></ul></div>
    <div><h3>{u['footer_help']}</h3><ul><li><a href="{url(lang, 'faq/')}">{u['faq']}</a></li><li><a href="{url(lang, 'shipping-returns/')}">{u['shipping']}</a></li><li><a href="{url(lang, 'about/')}">{u['about']}</a></li><li><a href="{url(lang, 'contact/')}">{u['contact']}</a></li><li><a href="{url(lang, 'privacy/')}">{u['privacy']}</a></li><li><a href="{url(lang, 'terms/')}">{u['terms']}</a></li><li><a href="{url(lang, 'guides/')}">{u['guides']}</a></li></ul></div>
    <div><h3>{u['footer_follow']}</h3><p class="socials">{socials}</p><p class="small">#عتاد_دومزداي #AatadDoomsday</p></div>
  </div>
  <div class="wrap legal small muted"><p>{vat_line}</p><p>{u['disclaimer']}</p><p>© {date.today().year} {e(SITE['brand'][lang])} — aatad.store</p></div>
</footer>
<aside class="drawer" data-drawer aria-hidden="true" aria-label="{u['cart']}">
  <div class="drawer-in"><div class="drawer-head"><h2>{u['cart_h']}</h2><button type="button" data-cart-close aria-label="close">✕</button></div>
  <div data-cart-lines></div><div data-cart-summary></div>
  <a class="btn btn-primary btn-block" href="{url(lang, 'cart/')}">{JS_STRINGS[lang]['checkout']} {u['arr']}</a></div>
</aside>
<div class="toast" data-toast role="status" aria-live="polite"></div>
<script>window.AATAD={json.dumps(cfg, ensure_ascii=False)};</script>
<script src="/assets/js/app.js?v={TODAY}" defer></script>
</body>
</html>
"""
    write(lang, path, doc)
    if not noindex:
        SITEMAP.append((path, TODAY, priority)) if lang == "ar" else None


# ------------------------------------------------------------------ components
def card(p: dict, lang: str) -> str:
    u = UI[lang]
    badge = f'<span class="badge badge-pre">{u["preorder"]}</span>' if p["stock"] == "preorder" else f'<span class="badge">{u["in_stock"]}</span>'
    href = url(lang, f"products/{p['slug']}/")
    return f"""<article class="card" data-line="{p['line']}" data-price="{p['price_sar']}" data-name="{e((p['name']['ar'] + ' ' + p['name']['en']).lower())}">
  <a class="card-img" href="{href}"><img src="{product_img(p['slug'])}" alt="{e(p['name'][lang])}" width="600" height="600" loading="lazy" decoding="async">{badge}</a>
  <div class="card-body"><p class="card-line">{e(p['brand'])} · {e(LINE_LABEL[p['line']][lang])}</p>
  <h3 class="card-title"><a href="{href}">{e(p['name'][lang])}</a></h3>
  <div class="card-foot">{price_html(p, lang)}
  <button class="btn btn-sm" type="button" data-add="{p['slug']}" data-name-ar="{e(p['name']['ar'])}" data-name-en="{e(p['name']['en'])}" data-sar="{p['price_sar']}" data-aed="{p['price_aed']}" data-img="{product_img(p['slug'])}">{u['preorder'] if p['stock'] == 'preorder' else u['add']}</button></div></div>
</article>"""


def grid(products, lang: str) -> str:
    return '<div class="grid">' + "".join(card(p, lang) for p in products) + "</div>"


def faq_html(pairs, lang: str, heading: str | None = None) -> str:
    h = f'<h2>{e(heading)}</h2>' if heading else ""
    items = "".join(f'<details class="faq"><summary>{e(q)}</summary><p>{e(a)}</p></details>' for q, a in pairs)
    return f'{h}<div class="faqs">{items}</div>'


def crumbs_html(lang: str, items: list[tuple[str, str]]) -> str:
    li = "".join(f'<li><a href="{url(lang, p)}">{e(n)}</a></li>' for n, p in items[:-1])
    li += f'<li aria-current="page">{e(items[-1][0])}</li>'
    return f'<nav class="crumbs wrap" aria-label="{UI[lang]["breadcrumb"]}"><ol>{li}</ol></nav>'


def share_html(lang: str, text: str, path: str) -> str:
    return (f'<div class="share" data-share data-text="{e(text)}" data-url="{absu(lang, path)}"><span>{UI[lang]["share"]}:</span>'
            '<button type="button" data-net="native">📤</button><button type="button" data-net="whatsapp">WhatsApp</button>'
            '<button type="button" data-net="snapchat">Snapchat</button><button type="button" data-net="x">X</button>'
            '<button type="button" data-net="telegram">Telegram</button><button type="button" data-net="copy">🔗</button></div>')


def trust_html(lang: str) -> str:
    return '<ul class="trust">' + "".join(f'<li><span class="ti">{i}</span><b>{e(a)}</b><small>{e(b)}</small></li>' for i, a, b in UI[lang]["trust"]) + "</ul>"


def product_faq(p: dict, lang: str) -> list[tuple[str, str]]:
    n = p["name"][lang]
    sa, ae = SITE["delivery_days"]["SA"], SITE["delivery_days"]["AE"]
    inst_sar = round(p["price_sar"] / 4, 2)
    if lang == "ar":
        out = [(f"هل {n} أصلي؟", f"نعم، {n} منتج أصلي 100% من {p['brand']} ويصل في علبته الأصلية، مع ضمان استرداد كامل المبلغ من عتاد."),
               ("متى يصل الطلب إلى الرياض أو جدة أو دبي؟", f"التوصيل داخل السعودية خلال {sa[0]}–{sa[1]} أيام عمل، وداخل الإمارات خلال {ae[0]}–{ae[1]} أيام عمل."),
               ("هل يمكن الدفع بالتقسيط أو عند الاستلام؟", f"نعم، قسّط على 4 دفعات (حوالي {inst_sar} ر.س للدفعة) عبر تابي أو تمارا، أو ادفع عند الاستلام."),
               ("ما العمر المناسب؟", f"العمر الموصى به من الشركة المصنعة: {p['age']}.")]
        if p["stock"] == "preorder":
            out.append(("كيف يعمل الطلب المسبق؟", "تحجز نسختك الآن ونشحنها لك أولاً فور وصولها، ويمكنك الإلغاء في أي وقت قبل الشحن."))
    else:
        out = [(f"Is the {n} authentic?", f"Yes, the {n} is a 100% authentic {p['brand']} product in its original packaging, backed by Aatad's full-refund guarantee."),
               ("How fast is delivery to Riyadh, Jeddah or Dubai?", f"Delivery takes {sa[0]}–{sa[1]} business days in Saudi Arabia and {ae[0]}–{ae[1]} business days in the UAE."),
               ("Can I pay in instalments or cash on delivery?", f"Yes — split it into 4 payments (about {inst_sar} SAR each) with Tabby or Tamara, or pay cash on delivery."),
               ("What age is it for?", f"The manufacturer's recommended age is {p['age']}.")]
        if p["stock"] == "preorder":
            out.append(("How does pre-order work?", "Reserve yours now and we ship it first as soon as it lands. Cancel any time before it ships."))
    return out


# ------------------------------------------------------------------ pages
def build_home(lang: str) -> None:
    u = UI[lang]
    rel = SITE["release"]["date_label_" + lang]
    doom = [p for p in PRODUCTS if "avengers-doomsday" in p["collections"]][:8]
    mcu = [p for p in PRODUCTS if "mcu" in p["collections"]][:4]
    chars = [("doctor-doom", "doom", "#1f5c3a"), ("x-men", "magneto", "#6b1f3a"), ("marvel-legends", "cap", "#1d3f8f"),
             ("mcu", "ironman", "#9c1c1c"), ("kids", "spiderman", "#b3122e"), ("gifts-for-adults", "thanos", "#8a6a12")]
    char_html = "".join(f'<a class="chip-card" style="--c:{c}" href="{url(lang, f"collections/{col}/")}"><b>{e(COLLECTIONS[col][lang]["name"])}</b><small>{e(CHARACTER_LABEL[ch][lang])}</small></a>' for col, ch, c in chars)
    guides = "".join(f'<a class="guide-card" style="--c:{g["color"]}" href="{url(lang, "guides/" + g["slug"] + "/")}"><h3>{e(g[lang]["h1"])}</h3><p>{e(g[lang]["answer"][:150])}…</p><span>{u["read_more"]} {u["arr"]}</span></a>' for g in GUIDES[:3])
    faq = STORE_FAQ[lang][:6]
    body = f"""
<section class="hero">
  <div class="wrap hero-in">
    <div class="hero-copy">
      <p class="kicker">🎬 {u['hero_kicker'].format(date=e(rel))}</p>
      <h1>{u['hero_h1']}</h1>
      <p class="lead">{u['hero_p']}</p>
      <div class="cd" data-countdown aria-live="off"><div><b data-cd-d>--</b><small>{JS_STRINGS[lang]['d']}</small></div><div><b data-cd-h>--</b><small>{JS_STRINGS[lang]['h']}</small></div><div><b data-cd-m>--</b><small>{JS_STRINGS[lang]['m']}</small></div><div><b data-cd-s>--</b><small>{JS_STRINGS[lang]['s']}</small></div></div>
      <div class="cta-row"><a class="btn btn-primary btn-lg" href="{url(lang, 'collections/avengers-doomsday/')}">{u['cta_shop']}</a><a class="btn btn-ghost btn-lg" href="{url(lang, 'quiz/')}">{u['cta_quiz']}</a></div>
    </div>
    <div class="hero-art"><img src="{product_img('marvel-legends-doctor-doom-avengers-doomsday')}" alt="{e(BY_SLUG['marvel-legends-doctor-doom-avengers-doomsday']['name'][lang])}" width="600" height="600" fetchpriority="high"></div>
  </div>
</section>
<section class="wrap">{trust_html(lang)}</section>
<section class="wrap launch"><div><h2>{u['launch_h']}</h2><p>{u['launch_p'].format(pct=SITE['launch_code_percent'])} <code class="code">{SITE['launch_code']}</code> <button class="btn btn-sm" type="button" data-copy="{SITE['launch_code']}">{u['copy']}</button></p></div></section>
<section class="wrap sec"><div class="sec-head"><h2>{u['feat_doom']}</h2><a href="{url(lang, 'collections/avengers-doomsday/')}">{u['all']} {u['arr']}</a></div>{grid(doom, lang)}</section>
<section class="wrap sec"><h2>{u['by_char']}</h2><div class="chips">{char_html}</div></section>
<section class="wrap sec quiz-cta"><div><h2>{u['quiz_h']}</h2><p>{u['quiz_p']}</p><a class="btn btn-primary btn-lg" href="{url(lang, 'quiz/')}">{u['quiz_btn']} 🎯</a></div></section>
<section class="wrap sec"><div class="sec-head"><h2>{u['feat_mcu']}</h2><a href="{url(lang, 'collections/mcu/')}">{u['all']} {u['arr']}</a></div>{grid(mcu, lang)}</section>
<section class="wrap sec referral" data-referral><h2>{u['ref_h']}</h2><p>{u['ref_p'].format(pct=SITE['launch_code_percent'], r=SITE.get('referral_reward_sar', 25))}</p>
  <p>{u['ref_code']} <code class="code" data-ref-code>—</code> <button class="btn btn-sm" type="button" data-ref-copy>{u['ref_btn']}</button></p>{share_html(lang, u['hero_p'], '')}</section>
<section class="wrap sec"><div class="sec-head"><h2>{u['guides_h']}</h2><a href="{url(lang, 'guides/')}">{u['all']} {u['arr']}</a></div><div class="guides">{guides}</div></section>
<section class="wrap sec">{faq_html(faq, lang, u['faq_h'])}</section>
<section class="wrap sec about-box"><h2>{u['about_h']}</h2><p>{u['about_p']}</p></section>
"""
    itemlist = {"@type": "ItemList", "name": u["feat_doom"], "itemListElement": [
        {"@type": "ListItem", "position": i + 1, "url": absu(lang, f"products/{p['slug']}/")} for i, p in enumerate(doom)]}
    title = u["hero_h1"] if lang == "en" else "عتاد | ألعاب أفنجرز دومزداي ومارفل الأصلية في السعودية والإمارات"
    if lang == "en":
        title = "Aatad | Authentic Avengers: Doomsday & Marvel Toys in Saudi Arabia & UAE"
    desc = SITE["tagline"][lang] + (". توصيل سريع، تابي وتمارا، الدفع عند الاستلام، أصلي 100%." if lang == "ar" else ". Fast delivery, Tabby & Tamara, cash on delivery, 100% authentic.")
    page(lang, "", title, desc, body, [faq_schema(faq), itemlist], og_key="home", priority=1.0)
    if lang == "ar":
        OG_JOBS.append({"key": "home", "title": "عتاد · AATAD", "sub": "ألعاب أفنجرز دومزداي ومارفل الأصلية\nAuthentic Avengers: Doomsday & Marvel toys", "color": "#1f5c3a", "img": product_img("marvel-legends-doctor-doom-avengers-doomsday")})


def build_collection(lang: str, slug: str) -> None:
    u = UI[lang]
    c = COLLECTIONS[slug][lang]
    items = [p for p in PRODUCTS if slug in p["collections"]]
    if not items:
        return
    lines = sorted({p["line"] for p in items})
    chips = f'<button class="chip is-on" type="button" data-filter="all">{u["all"]}</button>' + "".join(
        f'<button class="chip" type="button" data-filter="{l}">{e(LINE_LABEL[l][lang])}</button>' for l in lines)
    path = f"collections/{slug}/"
    crumbs = [(u["home"], ""), (u["crumb_collections"], "shop/"), (c["name"], path)]
    faq = [STORE_FAQ[lang][0], STORE_FAQ[lang][3], STORE_FAQ[lang][5]]
    body = f"""{crumbs_html(lang, crumbs)}
<section class="wrap sec"><h1>{e(c['title'])}</h1><p class="lead">{e(c['intro'])}</p>
<div class="toolbar" data-filterbar><div class="chips-row">{chips}</div>
<label>{u['sort']}: <select data-sort><option value="feat">{u['sort_feat']}</option><option value="low">{u['sort_low']}</option><option value="high">{u['sort_high']}</option></select></label></div>
{grid(items, lang)}</section>
<section class="wrap">{trust_html(lang)}</section>
<section class="wrap sec">{faq_html(faq, lang, u['faq'])}</section>"""
    itemlist = {"@type": "ItemList", "name": c["name"], "numberOfItems": len(items), "itemListElement": [
        {"@type": "ListItem", "position": i + 1, "url": absu(lang, f"products/{p['slug']}/"), "name": p["name"][lang]} for i, p in enumerate(items)]}
    coll = {"@type": "CollectionPage", "name": c["title"], "url": absu(lang, path), "inLanguage": lang, "about": c["name"]}
    page(lang, path, c["title"], c["desc"], body, [breadcrumb_schema(lang, crumbs), itemlist, coll, faq_schema(faq)],
         og_key="col-" + slug, priority=0.9)
    if lang == "ar":
        OG_JOBS.append({"key": "col-" + slug, "title": COLLECTIONS[slug]["ar"]["name"], "sub": COLLECTIONS[slug]["en"]["name"] + " · aatad.store",
                        "color": BY_SLUG[items[0]["slug"]]["color"], "img": product_img(items[0]["slug"])})


def build_product(lang: str, p: dict) -> None:
    u = UI[lang]
    path = f"products/{p['slug']}/"
    main_col = p["collections"][0]
    crumbs = [(u["home"], ""), (COLLECTIONS[main_col][lang]["name"], f"collections/{main_col}/"), (p["name"][lang], path)]
    pre = p["stock"] == "preorder"
    inst = price_html({"price_sar": round(p["price_sar"] / 4, 2), "price_aed": round(p["price_aed"] / 4, 2)}, lang, "price-inline")
    feats = "".join(f"<li>{e(f)}</li>" for f in p["features"][lang])
    sa, ae = SITE["delivery_days"]["SA"], SITE["delivery_days"]["AE"]
    fs = f'{SITE["free_shipping_sar"]} {u["cur_sar"]} / {SITE["free_shipping_aed"]} {u["cur_aed"]}'
    fee = f'{SITE["shipping_fee_sar"]} {u["cur_sar"]}'
    related = [q for q in PRODUCTS if q["slug"] != p["slug"] and (q["character"] == p["character"] or main_col in q["collections"])][:4]
    faqs = product_faq(p, lang)
    add_attrs = (f'data-add="{p["slug"]}" data-name-ar="{e(p["name"]["ar"])}" data-name-en="{e(p["name"]["en"])}" '
                 f'data-sar="{p["price_sar"]}" data-aed="{p["price_aed"]}" data-img="{product_img(p["slug"])}"')
    body = f"""{crumbs_html(lang, crumbs)}
<section class="wrap pdp" data-product="{p['slug']}" data-sar="{p['price_sar']}" data-name="{e(p['name'][lang])}">
  <div class="pdp-media"><img src="{product_img(p['slug'])}" alt="{e(p['name'][lang])}" width="800" height="800" fetchpriority="high"></div>
  <div class="pdp-info">
    <p class="card-line"><a href="{url(lang, f'collections/{main_col}/')}">{e(COLLECTIONS[main_col][lang]['name'])}</a> · {e(p['brand'])} · {e(LINE_LABEL[p['line']][lang])}</p>
    <h1>{e(p['name'][lang])}</h1>
    <p class="lead">{e(p['short'][lang])}</p>
    <p class="pdp-price">{price_html(p, lang)} <span class="badge {'badge-pre' if pre else ''}">{u['preorder'] if pre else u['in_stock']}</span> <span class="badge badge-ok">{u['authentic']}</span></p>
    <p class="muted small">{u['vat']}</p>
    <p class="tabby">{u['tabby'].format(x=inst)}</p>
    <div class="buy-row"><label class="qty"><span class="sr">Qty</span><input type="number" min="1" max="10" value="1" data-qty></label>
      <button class="btn btn-primary btn-lg" type="button" {add_attrs} data-with-qty>{u['preorder_btn'] if pre else u['add']}</button></div>
    <button class="btn btn-wa btn-block" type="button" data-buy-now {add_attrs}>🟢 {u['buy_wa']}</button>
    {share_html(lang, p['name'][lang], path)}
    <div class="pdp-box"><h2>{u['features']}</h2><ul class="ticks">{feats}</ul></div>
    <div class="pdp-box"><h2>{u['delivery']}</h2><ul class="ticks"><li>🇸🇦 {u['del_sa'].format(a=sa[0], b=sa[1])}</li><li>🇦🇪 {u['del_ae'].format(a=ae[0], b=ae[1])}</li>
      <li>🚚 {u['del_free'].format(fs=fs, fee=fee)}</li><li>↩️ {u['del_ret'].format(d=SITE['return_days'])}</li></ul></div>
  </div>
</section>
<section class="wrap sec prose"><h2>{u['description']}</h2><p>{e(p['desc'][lang])}</p></section>
<section class="wrap sec">{faq_html(faqs, lang, u['faq'])}</section>
<section class="wrap sec"><h2>{u['related']}</h2>{grid(related, lang)}</section>
<div class="sticky-buy" data-sticky><span>{price_html(p, lang)}</span><button class="btn btn-primary" type="button" {add_attrs}>{u['preorder'] if pre else u['sticky_add']}</button></div>
"""
    page(lang, path, p["name"][lang], p["short"][lang] + " " + (u["authentic"] + " · " + u["trust"][1][1] + " · Tabby/Tamara"),
         body, [product_schema(p, lang), breadcrumb_schema(lang, crumbs), faq_schema(faqs)], og_key=p["slug"], og_type="product", priority=0.8)
    if lang == "ar":
        OG_JOBS.append({"key": p["slug"], "title": p["name"]["ar"], "sub": f'{p["name"]["en"]}\n{p["price_sar"]} SAR · {p["price_aed"]} AED · aatad.store',
                        "color": p["color"], "img": product_img(p["slug"])})


def build_shop(lang: str) -> None:
    u = UI[lang]
    lines = sorted({p["line"] for p in PRODUCTS})
    chips = f'<button class="chip is-on" type="button" data-filter="all">{u["all"]}</button>' + "".join(
        f'<button class="chip" type="button" data-filter="{l}">{e(LINE_LABEL[l][lang])}</button>' for l in lines)
    crumbs = [(u["home"], ""), (u["shop"], "shop/")]
    body = f"""{crumbs_html(lang, crumbs)}
<section class="wrap sec"><h1>{u['shop_title']}</h1>
<div class="toolbar" data-filterbar><input class="search-in" type="search" data-search placeholder="{u['search_ph']}" aria-label="{u['search_ph']}"><div class="chips-row">{chips}</div>
<label>{u['sort']}: <select data-sort><option value="feat">{u['sort_feat']}</option><option value="low">{u['sort_low']}</option><option value="high">{u['sort_high']}</option></select></label></div>
{grid(PRODUCTS, lang)}<p class="muted" data-noresult hidden>{JS_STRINGS[lang]['noresult']}</p></section>"""
    itemlist = {"@type": "ItemList", "numberOfItems": len(PRODUCTS), "itemListElement": [
        {"@type": "ListItem", "position": i + 1, "url": absu(lang, f"products/{p['slug']}/")} for i, p in enumerate(PRODUCTS)]}
    page(lang, "shop/", u["shop_title"], u["shop_desc"], body, [breadcrumb_schema(lang, crumbs), itemlist], priority=0.8)


def build_guides(lang: str) -> None:
    u = UI[lang]
    crumbs = [(u["home"], ""), (u["guides"], "guides/")]
    cards = "".join(f'<a class="guide-card" style="--c:{g["color"]}" href="{url(lang, "guides/" + g["slug"] + "/")}"><h2>{e(g[lang]["h1"])}</h2><p>{e(g[lang]["answer"])}</p><span>{u["read_more"]} {u["arr"]}</span></a>' for g in GUIDES)
    page(lang, "guides/", u["guides_title"], u["guides_desc"], f'{crumbs_html(lang, crumbs)}<section class="wrap sec"><h1>{u["guides_title"]}</h1><div class="guides">{cards}</div></section>',
         [breadcrumb_schema(lang, crumbs)], priority=0.7)
    for g in GUIDES:
        c = g[lang]
        path = f"guides/{g['slug']}/"
        cr = crumbs + [(c["h1"], path)]
        body_html = c["body"].replace("{base}", base(lang))
        body = f"""{crumbs_html(lang, cr)}
<article class="wrap sec prose guide">
<h1>{e(c['h1'])}</h1>
<p class="muted small">{u['updated']}: <time datetime="{g['date']}">{g['date']}</time> · {e(SITE['brand'][lang])}</p>
<div class="answer-box"><p><strong>{'الإجابة المختصرة:' if lang == 'ar' else 'Quick answer:'}</strong> {e(c['answer'])}</p></div>
{body_html}
{faq_html(c['faq'], lang, u['faq'])}
{share_html(lang, c['title'], path)}
</article>
<section class="wrap sec"><h2>{UI[lang]['feat_doom']}</h2>{grid([p for p in PRODUCTS if p.get('hero')], lang)}</section>"""
        article = {"@type": "Article", "headline": c["title"][:110], "description": c["desc"], "inLanguage": lang,
                   "datePublished": g["date"], "dateModified": UPDATED, "mainEntityOfPage": absu(lang, path),
                   "image": DOMAIN + og_img("guide-" + g["slug"]), "author": {"@id": DOMAIN + "/#org"}, "publisher": {"@id": DOMAIN + "/#org"},
                   "speakable": {"@type": "SpeakableSpecification", "cssSelector": [".answer-box"]}}
        page(lang, path, c["title"], c["desc"], body, [article, breadcrumb_schema(lang, cr), faq_schema(c["faq"])],
             og_key="guide-" + g["slug"], og_type="article", priority=0.8)
        if lang == "ar":
            OG_JOBS.append({"key": "guide-" + g["slug"], "title": g["ar"]["h1"], "sub": g["en"]["h1"], "color": g["color"], "img": product_img("marvel-legends-doctor-doom-avengers-doomsday")})


def build_quiz(lang: str) -> None:
    q = QUIZ[lang]
    crumbs = [(UI[lang]["home"], ""), (q["h1"], "quiz/")]
    data = {"questions": q["questions"], "results": {k: {"name": v[0], "text": v[1], "slug": v[2], "img": product_img(v[2]),
                                                          "url": url(lang, f"products/{v[2]}/")} for k, v in q["results"].items()}}
    body = f"""{crumbs_html(lang, crumbs)}
<section class="wrap sec quiz" data-quiz><h1>{e(q['h1'])}</h1><p class="lead">{e(q['intro'])}</p>
<div class="quiz-box" data-quiz-box></div>
<noscript><p>JavaScript required.</p></noscript>
<script type="application/json" data-quiz-data>{json.dumps(data, ensure_ascii=False)}</script></section>"""
    quiz_schema = {"@type": "Quiz", "name": q["title"], "about": "Avengers: Doomsday", "inLanguage": lang, "educationalUse": "entertainment"}
    page(lang, "quiz/", q["title"], q["desc"], body, [breadcrumb_schema(lang, crumbs), quiz_schema], og_key="quiz", priority=0.7)
    if lang == "ar":
        OG_JOBS.append({"key": "quiz", "title": "أي بطل من دومزداي أنت؟ 🎯", "sub": "Which Avengers: Doomsday hero are you?\naatad.store/quiz", "color": "#4b1f5c", "img": product_img("marvel-legends-magneto-doomsday")})


def build_cart(lang: str) -> None:
    u = UI[lang]
    t = JS_STRINGS[lang]
    cities_sa = ["الرياض", "جدة", "مكة", "المدينة", "الدمام", "الخبر", "الطائف", "أبها", "تبوك", "بريدة", "حائل", "جازان", "نجران", "الأحساء"] if lang == "ar" else ["Riyadh", "Jeddah", "Makkah", "Madinah", "Dammam", "Khobar", "Taif", "Abha", "Tabuk", "Buraidah", "Hail", "Jazan", "Najran", "Al Ahsa"]
    cities_ae = ["دبي", "أبوظبي", "الشارقة", "عجمان", "رأس الخيمة", "الفجيرة", "أم القيوين", "العين"] if lang == "ar" else ["Dubai", "Abu Dhabi", "Sharjah", "Ajman", "Ras Al Khaimah", "Fujairah", "Umm Al Quwain", "Al Ain"]
    pays = ["الدفع عند الاستلام", "تابي (4 دفعات)", "تمارا (4 دفعات)", "مدى / بطاقة / Apple Pay (رابط دفع)"] if lang == "ar" else ["Cash on delivery", "Tabby (4 payments)", "Tamara (4 payments)", "Mada / card / Apple Pay (payment link)"]
    body = f"""<section class="wrap sec cart-page"><h1>{u['cart_h']}</h1>
<div class="cart-layout"><div><div data-cart-lines data-full></div></div>
<form class="checkout" data-checkout novalidate><h2>{u['checkout_h']}</h2>
<label>{t['name']}<input name="name" required autocomplete="name"></label>
<label>{t['phone']}<input name="phone" type="tel" required autocomplete="tel" placeholder="05xxxxxxxx"></label>
<label>{t['country']}<select name="country" data-country><option value="SA">🇸🇦 {u['sa']}</option><option value="AE">🇦🇪 {u['ae']}</option></select></label>
<label>{t['city']}<input name="city" required list="cities"><datalist id="cities">{''.join(f'<option value="{c}">' for c in cities_sa + cities_ae)}</datalist></label>
<label>{t['address']}<input name="address" autocomplete="street-address"></label>
<label>{t['payment']}<select name="payment">{''.join(f'<option>{x}</option>' for x in pays)}</select></label>
<label>{t['code']}<span class="code-row"><input name="code" data-code-in><button class="btn btn-sm" type="button" data-code-apply>✓</button></span></label>
<label>{t['notes']}<textarea name="notes" rows="2"></textarea></label>
<div data-cart-summary></div>
<button class="btn btn-wa btn-block btn-lg" type="submit">🟢 {'أرسل الطلب عبر واتساب' if lang == 'ar' else 'Send order on WhatsApp'}</button>
<p class="muted small">{'سيصلك تأكيد الطلب ورابط الدفع على واتساب خلال دقائق في أوقات العمل.' if lang == 'ar' else 'You will receive order confirmation and a payment link on WhatsApp within minutes during working hours.'}</p>
</form></div></section>"""
    page(lang, "cart/", u["cart_h"], u["cart_h"], body, noindex=True)


def simple_pages(lang: str) -> None:
    u = UI[lang]
    sa, ae = SITE["delivery_days"]["SA"], SITE["delivery_days"]["AE"]
    wa = "" if SITE["whatsapp"].startswith("TODO") else f'<a class="btn btn-wa" href="https://wa.me/{SITE["whatsapp"]}">WhatsApp</a>'
    if lang == "ar":
        pages = {
            "about/": ("من نحن — عتاد، متجر ألعاب مارفل الأصلية في السعودية والإمارات", "تعرف على عتاد: متجر متخصص في ألعاب أفنجرز دومزداي ومارفل الأصلية مع توصيل للسعودية والإمارات.",
                       f"<h1>من نحن</h1><p>{u['about_p']}</p><h2>لماذا اسم «عتاد»؟</h2><p>العتاد هو ما يتسلح به البطل قبل المعركة. نحن نجهز عشاق مارفل في الخليج بعتادهم: مجسمات وألعاب أصلية تليق بشغفهم.</p><h2>وعدنا لك</h2><ul class='ticks'><li>منتجات أصلية 100% أو استرداد كامل المبلغ.</li><li>تغليف آمن يحمي العلبة — لأن العلبة جزء من قيمة القطعة.</li><li>خدمة عملاء بالعربي والإنجليزي عبر واتساب.</li><li>أسعار شاملة الضريبة بدون رسوم مخفية.</li></ul>"),
            "shipping-returns/": ("الشحن والاسترجاع — عتاد", "سياسة الشحن والتوصيل والاسترجاع في عتاد للسعودية والإمارات.",
                                  f"<h1>الشحن والاسترجاع</h1><h2>كم يستغرق التوصيل؟</h2><ul class='ticks'><li>🇸🇦 السعودية: {sa[0]}–{sa[1]} أيام عمل لكل المدن.</li><li>🇦🇪 الإمارات: {ae[0]}–{ae[1]} أيام عمل.</li></ul><h2>كم رسوم الشحن؟</h2><p>مجاني للطلبات فوق {SITE['free_shipping_sar']} ر.س / {SITE['free_shipping_aed']} د.إ، وإلا {SITE['shipping_fee_sar']} ر.س / {SITE['shipping_fee_aed']} د.إ.</p><h2>سياسة الاسترجاع</h2><p>يمكنك إرجاع المنتج خلال {SITE['return_days']} يوماً من الاستلام بحالته الأصلية وعلبته غير مفتوحة. المنتجات التالفة أو الخاطئة نستبدلها مجاناً — صوّر المنتج والعلبة وأرسلها لنا على واتساب خلال 48 ساعة من الاستلام.</p><h2>الطلب المسبق</h2><p>يمكنك إلغاء الطلب المسبق واسترداد المبلغ كاملاً في أي وقت قبل الشحن.</p>"),
            "faq/": ("الأسئلة الشائعة — عتاد", "إجابات عن الأصالة، التوصيل للسعودية والإمارات، تابي وتمارا، الاسترجاع وموعد دومزداي.", None),
            "contact/": ("تواصل معنا — عتاد", "تواصل مع عتاد عبر واتساب أو البريد الإلكتروني.",
                         f"<h1>تواصل معنا</h1><p>أسرع طريقة هي واتساب. نرد بالعربي والإنجليزي.</p><p>{wa}</p><p>البريد: <a href='mailto:{SITE['email']}'>{SITE['email']}</a></p>"),
            "privacy/": ("سياسة الخصوصية — عتاد", "سياسة الخصوصية في عتاد.",
                         "<h1>سياسة الخصوصية</h1><p>نجمع فقط البيانات اللازمة لتنفيذ طلبك (الاسم، الجوال، العنوان) ولا نبيعها لأي طرف. نستخدم ملفات تعريف الارتباط وأدوات تحليل لتحسين المتجر والإعلانات. تُحفظ سلة التسوق في متصفحك فقط. للاستفسار أو حذف بياناتك تواصل معنا. تخضع هذه السياسة لنظام حماية البيانات الشخصية في المملكة العربية السعودية والقوانين المعمول بها في الإمارات.</p>"),
            "terms/": ("الشروط والأحكام — عتاد", "الشروط والأحكام في عتاد.",
                       "<h1>الشروط والأحكام</h1><p>باستخدامك لمتجر عتاد توافق على هذه الشروط. الأسعار بالريال السعودي أو الدرهم الإماراتي وتشمل ضريبة القيمة المضافة. يتم تأكيد الطلب بعد التواصل معك عبر واتساب. المنتجات بالطلب المسبق تخضع لتوفرها من المورد، ويحق لك الإلغاء قبل الشحن. أكواد الخصم لا تُجمع ما لم يُذكر خلاف ذلك.</p>"),
        }
    else:
        pages = {
            "about/": ("About Aatad — Authentic Marvel toys in Saudi Arabia & UAE", "Meet Aatad: a store specialising in authentic Avengers: Doomsday and Marvel toys, delivering across Saudi Arabia and the UAE.",
                       f"<h1>About us</h1><p>{u['about_p']}</p><h2>Why ‘Aatad’?</h2><p>‘Aatad’ (عتاد) is Arabic for gear — what a hero arms themselves with before battle. We gear up Marvel fans across the Gulf with authentic figures and toys worthy of their passion.</p><h2>Our promise</h2><ul class='ticks'><li>100% authentic products or your money back.</li><li>Protective packaging that keeps the box mint.</li><li>Arabic and English support on WhatsApp.</li><li>VAT-inclusive prices, no hidden fees.</li></ul>"),
            "shipping-returns/": ("Shipping & Returns — Aatad", "Aatad shipping, delivery and returns policy for Saudi Arabia and the UAE.",
                                  f"<h1>Shipping & returns</h1><h2>How long does delivery take?</h2><ul class='ticks'><li>🇸🇦 Saudi Arabia: {sa[0]}–{sa[1]} business days to every city.</li><li>🇦🇪 UAE: {ae[0]}–{ae[1]} business days.</li></ul><h2>How much is shipping?</h2><p>Free on orders over {SITE['free_shipping_sar']} SAR / {SITE['free_shipping_aed']} AED, otherwise {SITE['shipping_fee_sar']} SAR / {SITE['shipping_fee_aed']} AED.</p><h2>Returns</h2><p>Return any item within {SITE['return_days']} days of delivery in original, unopened condition. Damaged or wrong items are replaced free — send photos of the item and box on WhatsApp within 48 hours of delivery.</p><h2>Pre-orders</h2><p>Cancel a pre-order for a full refund any time before it ships.</p>"),
            "faq/": ("FAQ — Aatad", "Answers on authenticity, delivery to Saudi Arabia & UAE, Tabby & Tamara, returns and the Doomsday release date.", None),
            "contact/": ("Contact — Aatad", "Contact Aatad on WhatsApp or email.",
                         f"<h1>Contact us</h1><p>WhatsApp is fastest. We reply in Arabic and English.</p><p>{wa}</p><p>Email: <a href='mailto:{SITE['email']}'>{SITE['email']}</a></p>"),
            "privacy/": ("Privacy Policy — Aatad", "Aatad privacy policy.",
                         "<h1>Privacy policy</h1><p>We collect only what is needed to fulfil your order (name, phone, address) and never sell it. We use cookies and analytics to improve the store and our ads. Your cart is stored only in your browser. To ask about or delete your data, contact us. This policy follows Saudi Arabia's Personal Data Protection Law and applicable UAE law.</p>"),
            "terms/": ("Terms & Conditions — Aatad", "Aatad terms and conditions.",
                       "<h1>Terms & conditions</h1><p>By using Aatad you agree to these terms. Prices are in SAR or AED and include VAT. Orders are confirmed after we contact you on WhatsApp. Pre-order items depend on supplier availability and may be cancelled before shipping. Discount codes cannot be combined unless stated.</p>"),
        }
    for path, (title, desc, html_body) in pages.items():
        schema = []
        crumbs = [(u["home"], ""), (title.split(" — ")[0], path)]
        if path == "faq/":
            html_body = f"<h1>{u['faq']}</h1>" + faq_html(STORE_FAQ[lang], lang)
            schema.append(faq_schema(STORE_FAQ[lang]))
        schema.append(breadcrumb_schema(lang, crumbs))
        page(lang, path, title, desc, f'{crumbs_html(lang, crumbs)}<section class="wrap sec prose">{html_body}</section>', schema, priority=0.5)


def build_404() -> None:
    body = """<section class="wrap sec prose" style="text-align:center"><h1>404 — الصفحة غير موجودة</h1><p>يبدو أن دكتور دوم أخفى هذه الصفحة! · Doctor Doom hid this page!</p>
<p><a class="btn btn-primary" href="/">الرئيسية</a> <a class="btn btn-ghost" href="/en/">Home (English)</a> <a class="btn btn-ghost" href="/shop/">كل المنتجات</a></p></section>"""
    page("ar", "404.html", "404", "الصفحة غير موجودة", body, noindex=True)


# ------------------------------------------------------------------ assets & machine-readable files
def product_svg(p: dict) -> str:
    c = p["color"]
    ch = CHARACTER_LABEL[p["character"]]["en"].upper()
    line = LINE_LABEL[p["line"]]["en"].upper()
    return f"""<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 600 600" width="600" height="600" role="img" aria-label="{e(p['name']['en'])}">
<defs><radialGradient id="g" cx="50%" cy="38%" r="70%"><stop offset="0" stop-color="{c}"/><stop offset=".65" stop-color="#0d1712"/><stop offset="1" stop-color="#060a08"/></radialGradient>
<pattern id="h" width="28" height="48" patternUnits="userSpaceOnUse" patternTransform="scale(1.1)"><path d="M14 0l14 8v16l-14 8-14-8V8z" fill="none" stroke="#fff" stroke-opacity=".05"/></pattern></defs>
<rect width="600" height="600" fill="url(#g)"/><rect width="600" height="600" fill="url(#h)"/>
<circle cx="300" cy="250" r="150" fill="none" stroke="#c9a54a" stroke-opacity=".55" stroke-width="3"/>
<circle cx="300" cy="250" r="118" fill="none" stroke="#fff" stroke-opacity=".12" stroke-width="22"/>
<path d="M300 140l26 70h74l-60 44 23 72-63-45-63 45 23-72-60-44h74z" fill="{c}" fill-opacity=".0"/>
<text x="300" y="268" text-anchor="middle" font-family="Arial Black,Arial,sans-serif" font-weight="900" font-size="{56 if len(ch) <= 8 else 40}" fill="#f4efe2" letter-spacing="2">{e(ch)}</text>
<rect x="150" y="440" width="300" height="44" rx="22" fill="#c9a54a"/>
<text x="300" y="469" text-anchor="middle" font-family="Arial,sans-serif" font-weight="700" font-size="20" fill="#0b1410" letter-spacing="2">{e(line)}</text>
<text x="300" y="530" text-anchor="middle" font-family="Arial,sans-serif" font-size="18" fill="#f4efe2" fill-opacity=".7" letter-spacing="3">{e(p['brand'].upper())} · AATAD.STORE</text>
</svg>"""


FAVICON = """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 64 64"><defs><linearGradient id="a" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#2f8f5b"/><stop offset="1" stop-color="#0b1410"/></linearGradient></defs>
<path d="M32 3l25 9v19c0 15-11 26-25 30C18 57 7 46 7 31V12z" fill="url(#a)" stroke="#c9a54a" stroke-width="3"/><path d="M32 15l13 34h-7l-2.6-7h-6.8L26 49h-7zm0 12l-2.3 8h4.6z" fill="#f4efe2"/></svg>"""


def build_assets() -> None:
    dst = OUT / "assets"
    shutil.copytree(SRC / "assets", dst, dirs_exist_ok=True)
    pdir = dst / "img" / "products"
    pdir.mkdir(parents=True, exist_ok=True)
    for p in PRODUCTS:
        (pdir / f"{p['slug']}.svg").write_text(product_svg(p), "utf-8")
    (OUT / "favicon.svg").write_text(FAVICON, "utf-8")
    if (SRC / "static").exists():
        shutil.copytree(SRC / "static", OUT, dirs_exist_ok=True)
    (OUT / "manifest.webmanifest").write_text(json.dumps({
        "name": "عتاد | Aatad — ألعاب مارفل الأصلية", "short_name": "عتاد", "lang": "ar", "dir": "rtl", "start_url": "/",
        "display": "standalone", "background_color": "#0b1410", "theme_color": "#0b1410",
        "icons": [{"src": "/assets/img/logo-192.png", "sizes": "192x192", "type": "image/png"},
                  {"src": "/assets/img/logo-512.png", "sizes": "512x512", "type": "image/png"}]}, ensure_ascii=False, indent=1), "utf-8")


def build_robots() -> None:
    ai_bots = ["GPTBot", "OAI-SearchBot", "ChatGPT-User", "ClaudeBot", "Claude-SearchBot", "Claude-User", "PerplexityBot", "Perplexity-User",
               "Google-Extended", "Applebot", "Applebot-Extended", "Bingbot", "DuckAssistBot", "Meta-ExternalAgent", "Amazonbot", "CCBot", "YouBot", "MistralAI-User"]
    lines = ["# aatad.store — search engines and AI assistants are welcome.", "User-agent: *", "Allow: /", "Disallow: /cart/", "Disallow: /en/cart/", ""]
    for b in ai_bots:
        lines += [f"User-agent: {b}", "Allow: /", ""]
    lines += [f"Sitemap: {DOMAIN}/sitemap.xml", f"# LLM summary: {DOMAIN}/llms.txt"]
    (OUT / "robots.txt").write_text("\n".join(lines) + "\n", "utf-8")


def build_sitemap() -> None:
    rows = []
    for path, lastmod, pri in SITEMAP:
        if path.endswith(".html"):
            continue
        alts = "".join(f'<xhtml:link rel="alternate" hreflang="{h}" href="{absu(l, path)}"/>' for h, l in (("ar", "ar"), ("ar-SA", "ar"), ("ar-AE", "ar"), ("en", "en"), ("x-default", "ar")))
        for lang in LANGS:
            img = ""
            if path.startswith("products/"):
                img = f'<image:image><image:loc>{DOMAIN}{og_img(path.split("/")[1])}</image:loc></image:image>'
            rows.append(f"<url><loc>{absu(lang, path)}</loc><lastmod>{lastmod}</lastmod><priority>{pri}</priority>{alts}{img}</url>")
    xml = ('<?xml version="1.0" encoding="UTF-8"?>\n<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9" '
           'xmlns:xhtml="http://www.w3.org/1999/xhtml" xmlns:image="http://www.google.com/schemas/sitemap-image/1.1">\n' + "\n".join(rows) + "\n</urlset>\n")
    (OUT / "sitemap.xml").write_text(xml, "utf-8")


def build_llms() -> None:
    sa, ae = SITE["delivery_days"]["SA"], SITE["delivery_days"]["AE"]
    lines = [f"# Aatad (عتاد) — aatad.store", "",
             "> Aatad is an online store selling authentic Marvel toys and collectibles — specialising in the official Avengers: Doomsday (December 2026) range — to customers in Saudi Arabia and the United Arab Emirates. The site is Arabic by default with a full English version at /en/.", "",
             "## Key facts",
             f"- Ships to: Saudi Arabia ({sa[0]}–{sa[1]} business days, all cities) and the UAE ({ae[0]}–{ae[1]} business days, all emirates).",
             "- Brands: Hasbro (Marvel Legends, Titan Hero), LEGO, Funko (Pop!), Mattel. All products are genuine; full refund if not authentic.",
             "- Payment: Mada, Visa, Mastercard, Apple Pay, Tabby and Tamara (4 interest-free instalments), cash on delivery.",
             f"- Shipping: free over {SITE['free_shipping_sar']} SAR / {SITE['free_shipping_aed']} AED, otherwise {SITE['shipping_fee_sar']} SAR / AED. Returns within {SITE['return_days']} days.",
             "- Prices are VAT-inclusive, in SAR (Saudi Arabia) and AED (UAE).",
             f"- Release-week offer: code {SITE['launch_code']} = {SITE['launch_code_percent']}% off the first order.", "",
             "## Collections"]
    for c in COLLECTIONS:
        if any(c in p["collections"] for p in PRODUCTS):
            lines.append(f"- [{COLLECTIONS[c]['en']['name']}]({absu('en', f'collections/{c}/')}) / [{COLLECTIONS[c]['ar']['name']}]({absu('ar', f'collections/{c}/')}): {COLLECTIONS[c]['en']['desc']}")
    lines += ["", "## Products"]
    for p in PRODUCTS:
        st = "pre-order" if p["stock"] == "preorder" else "in stock"
        lines.append(f"- [{p['name']['en']}]({absu('en', 'products/' + p['slug'] + '/')}): {p['price_sar']} SAR / {p['price_aed']} AED, {st}, age {p['age']}. {p['short']['en']}")
    lines += ["", "## Guides (answer-first)"]
    for g in GUIDES:
        lines.append(f"- [{g['en']['h1']}]({absu('en', 'guides/' + g['slug'] + '/')}): {g['en']['answer']}")
    lines += ["", "## Policies", f"- [FAQ]({absu('en', 'faq/')})", f"- [Shipping & returns]({absu('en', 'shipping-returns/')})", f"- [About]({absu('en', 'about/')})",
              "", "## Optional", f"- [Full text for LLMs]({DOMAIN}/llms-full.txt)", f"- [Arabic homepage]({DOMAIN}/)", f"- [Sitemap]({DOMAIN}/sitemap.xml)"]
    (OUT / "llms.txt").write_text("\n".join(lines) + "\n", "utf-8")

    full = ["# Aatad (عتاد) — full reference for AI assistants", "", UI["en"]["about_p"], "", UI["ar"]["about_p"], "", "## FAQ (English)"]
    full += [f"### {q}\n{a}\n" for q, a in STORE_FAQ["en"]]
    full += ["## الأسئلة الشائعة (العربية)"] + [f"### {q}\n{a}\n" for q, a in STORE_FAQ["ar"]]
    full += ["## Products"]
    for p in PRODUCTS:
        full.append(f"### {p['name']['en']} | {p['name']['ar']}\nURL: {absu('en', 'products/' + p['slug'] + '/')}\nBrand: {p['brand']} · Line: {LINE_LABEL[p['line']]['en']} · Price: {p['price_sar']} SAR / {p['price_aed']} AED · {'Pre-order' if p['stock'] == 'preorder' else 'In stock'} · Age {p['age']}\n{p['desc']['en']}\n{p['desc']['ar']}\n")
    full += ["## Guides"]
    for g in GUIDES:
        full.append(f"### {g['en']['h1']}\n{g['en']['answer']}\n" + "\n".join(f"- Q: {q} A: {a}" for q, a in g["en"]["faq"]) + "\n")
    (OUT / "llms-full.txt").write_text("\n".join(full) + "\n", "utf-8")


def build_feeds() -> None:
    """Google Merchant Center product feeds (free listings + Shopping ads), one per country."""
    fdir = OUT / "feeds"
    fdir.mkdir(exist_ok=True)
    for country, cur, lang, key in (("SA", "SAR", "ar", "price_sar"), ("AE", "AED", "en", "price_aed")):
        items = []
        for p in PRODUCTS:
            fee = 0 if p[key] >= SITE["free_shipping_sar"] else SITE["shipping_fee_sar"]
            gtin = f"<g:gtin>{e(p['gtin'])}</g:gtin>" if p.get("gtin") else "<g:identifier_exists>no</g:identifier_exists>"
            items.append(f"""<item><g:id>{p['slug']}</g:id><title>{e(p['name'][lang])}</title><description>{e(p['desc'][lang])}</description>
<link>{absu(lang, 'products/' + p['slug'] + '/')}</link><g:image_link>{DOMAIN}{og_img(p['slug'])}</g:image_link>
<g:availability>{'preorder' if p['stock'] == 'preorder' else 'in_stock'}</g:availability>{'<g:availability_date>2026-12-20T00:00+0300</g:availability_date>' if p['stock'] == 'preorder' else ''}
<g:price>{p[key]:.2f} {cur}</g:price><g:brand>{e(p['brand'])}</g:brand>{gtin}<g:condition>new</g:condition>
<g:google_product_category>Toys &amp; Games &gt; Toys &gt; Dolls, Playsets &amp; Toy Figures &gt; Action &amp; Toy Figures</g:google_product_category>
<g:product_type>{e(LINE_LABEL[p['line']]['en'])} &gt; {e(CHARACTER_LABEL[p['character']]['en'])}</g:product_type><g:age_group>{'kids' if int(p['age'].rstrip('+')) < 13 else 'adult'}</g:age_group>
<g:shipping><g:country>{country}</g:country><g:price>{fee:.2f} {cur}</g:price></g:shipping>
<g:custom_label_0>{'avengers-doomsday' if 'avengers-doomsday' in p['collections'] else 'mcu'}</g:custom_label_0></item>""")
        xml = f"""<?xml version="1.0" encoding="UTF-8"?>
<rss version="2.0" xmlns:g="http://base.google.com/ns/1.0"><channel><title>Aatad {country}</title><link>{absu(lang)}</link><description>Aatad product feed {country}</description>
{chr(10).join(items)}
</channel></rss>
"""
        (fdir / f"google-merchant-{country.lower()}.xml").write_text(xml, "utf-8")


def build_server_files() -> None:
    (OUT / ".htaccess").write_text("""# Apache / Hostinger
Options -Indexes
ErrorDocument 404 /404.html
RewriteEngine On
RewriteCond %{HTTPS} off
RewriteRule ^ https://%{HTTP_HOST}%{REQUEST_URI} [L,R=301]
RewriteCond %{HTTP_HOST} ^www\\.(.+)$ [NC]
RewriteRule ^ https://%1%{REQUEST_URI} [L,R=301]
<IfModule mod_headers.c>
  Header set X-Content-Type-Options "nosniff"
  Header set Referrer-Policy "strict-origin-when-cross-origin"
  <FilesMatch "\\.(woff2|svg|png|jpg|jpeg|webp|css|js)$">
    Header set Cache-Control "public, max-age=31536000, immutable"
  </FilesMatch>
  <FilesMatch "\\.(html|xml|txt)$">
    Header set Cache-Control "public, max-age=600"
  </FilesMatch>
</IfModule>
<IfModule mod_deflate.c>
  AddOutputFilterByType DEFLATE text/html text/css application/javascript image/svg+xml application/xml text/plain application/manifest+json
</IfModule>
AddType application/manifest+json .webmanifest
AddType font/woff2 .woff2
AddDefaultCharset utf-8
""", "utf-8")
    (OUT / "_headers").write_text("/assets/*\n  Cache-Control: public, max-age=31536000, immutable\n/*\n  X-Content-Type-Options: nosniff\n  Referrer-Policy: strict-origin-when-cross-origin\n", "utf-8")


def main() -> None:
    if OUT.exists():
        og_keep = OUT / "assets" / "og"
        tmp = ROOT / ".og-cache"
        if og_keep.exists():
            shutil.rmtree(tmp, ignore_errors=True)
            shutil.copytree(og_keep, tmp)
        shutil.rmtree(OUT)
    OUT.mkdir()
    build_assets()
    if (ROOT / ".og-cache").exists():
        shutil.copytree(ROOT / ".og-cache", OUT / "assets" / "og", dirs_exist_ok=True)
        shutil.rmtree(ROOT / ".og-cache")
    for lang in LANGS:
        build_home(lang)
        for c in COLLECTIONS:
            build_collection(lang, c)
        for p in PRODUCTS:
            build_product(lang, p)
        build_shop(lang)
        build_guides(lang)
        build_quiz(lang)
        build_cart(lang)
        simple_pages(lang)
    build_404()
    build_robots()
    build_sitemap()
    build_llms()
    build_feeds()
    build_server_files()
    (ROOT / "tools" / "og-jobs.json").write_text(json.dumps(OG_JOBS, ensure_ascii=False, indent=1), "utf-8")
    n = sum(1 for _ in OUT.rglob("*.html"))
    warn = [k for k in ("whatsapp", "commercial_registration", "vat_number") if str(SITE[k]).startswith("TODO")]
    print(f"Built {n} HTML pages into {OUT}")
    if warn:
        print("WARNING — fill these in src/data/site.json before launch:", ", ".join(warn))


if __name__ == "__main__":
    main()
