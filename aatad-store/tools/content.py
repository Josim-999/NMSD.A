"""Bilingual editorial content for aatad.store.

Every guide is written "answer-first" (AEO/GEO): the first paragraph answers the
question in one or two sentences, headings are phrased as the questions people type
or ask AI assistants, and each guide carries FAQ pairs that become FAQPage schema.
"""

UPDATED = "2026-12-07"

COLLECTIONS = {
    "avengers-doomsday": {
        "ar": {"name": "ألعاب أفنجرز: دومزداي", "title": "ألعاب ومجسمات أفنجرز دومزداي الأصلية في السعودية والإمارات",
               "desc": "تسوق تشكيلة Avengers: Doomsday الرسمية: دكتور دوم مارفل ليجندز، ليغو، فانكو بوب والمزيد. أصلية 100%، توصيل سريع للرياض وجدة ودبي وأبوظبي، تابي وتمارا والدفع عند الاستلام.",
               "intro": "كل ألعاب ومجسمات فيلم Avengers: Doomsday الرسمية في مكان واحد — من دكتور دوم مارفل ليجندز إلى ليغو وفانكو بوب. منتجات أصلية من Hasbro و LEGO و Funko و Mattel مع توصيل لكل مدن السعودية والإمارات."},
        "en": {"name": "Avengers: Doomsday Toys", "title": "Authentic Avengers: Doomsday Toys & Figures in Saudi Arabia & UAE",
               "desc": "Shop the official Avengers: Doomsday range: Marvel Legends Doctor Doom, LEGO, Funko Pop! and more. 100% authentic, fast delivery to Riyadh, Jeddah, Dubai & Abu Dhabi. Tabby, Tamara & cash on delivery.",
               "intro": "Every official Avengers: Doomsday toy and figure in one place — from Marvel Legends Doctor Doom to LEGO and Funko Pop!. Genuine Hasbro, LEGO, Funko and Mattel products delivered across Saudi Arabia and the UAE."},
    },
    "doctor-doom": {
        "ar": {"name": "دكتور دوم", "title": "مجسمات وألعاب دكتور دوم الأصلية — أفنجرز دومزداي",
               "desc": "كل منتجات دكتور دوم من فيلم أفنجرز: دومزداي: مارفل ليجندز، ليغو، فانكو، دمى للأطفال. توصيل سريع في السعودية والإمارات.",
               "intro": "دكتور دوم هو الشرير الرئيسي في Avengers: Doomsday — وهو نجم تشكيلة الألعاب كلها. اختر نسختك: مجسم مارفل ليجندز، تمثال ليغو، فانكو بوب أو دمية للأطفال."},
        "en": {"name": "Doctor Doom", "title": "Authentic Doctor Doom Figures & Toys — Avengers: Doomsday",
               "desc": "Every Doctor Doom product from Avengers: Doomsday: Marvel Legends, LEGO, Funko and kids' plush. Fast delivery in Saudi Arabia & UAE.",
               "intro": "Doctor Doom is the main villain of Avengers: Doomsday — and the star of the whole toy line. Pick your version: Marvel Legends figure, LEGO bust, Funko Pop! or a kids' plush."},
    },
    "mcu": {
        "ar": {"name": "ألعاب مارفل MCU", "title": "ألعاب ومجسمات مارفل MCU الأصلية — آيرون مان، سبايدر مان، قفاز اللانهاية",
               "desc": "تشكيلة ألعاب عالم مارفل السينمائي: آيرون مان، سبايدر مان، كابتن أمريكا، قفاز اللانهاية. أصلية ومضمونة مع توصيل في السعودية والإمارات.",
               "intro": "أبطال عالم مارفل السينمائي (MCU) كلهم هنا: آيرون مان، سبايدر مان، كابتن أمريكا وقفاز اللانهاية — للأطفال والمقتنين."},
        "en": {"name": "MCU Toys", "title": "Authentic Marvel MCU Toys & Figures — Iron Man, Spider-Man, Infinity Gauntlet",
               "desc": "Marvel Cinematic Universe toys: Iron Man, Spider-Man, Captain America, the Infinity Gauntlet. Authentic and guaranteed, delivered in Saudi Arabia & UAE.",
               "intro": "All the heroes of the Marvel Cinematic Universe: Iron Man, Spider-Man, Captain America and the Infinity Gauntlet — for kids and collectors."},
    },
    "marvel-legends": {
        "ar": {"name": "مارفل ليجندز", "title": "مجسمات مارفل ليجندز 6 إنش الأصلية في السعودية والإمارات",
               "desc": "مجسمات Hasbro Marvel Legends بمقاس 6 إنش للمقتنين: دكتور دوم، ماغنيتو، سايكلوبس، آيرون مان والمزيد.",
               "intro": "Marvel Legends من Hasbro هي السلسلة المفضلة للمقتنين: مقاس 6 إنش (15 سم)، مفاصل متعددة، وتفاصيل دقيقة."},
        "en": {"name": "Marvel Legends", "title": "Authentic Marvel Legends 6-inch Figures in Saudi Arabia & UAE",
               "desc": "Hasbro Marvel Legends 6-inch collector figures: Doctor Doom, Magneto, Cyclops, Iron Man and more.",
               "intro": "Hasbro Marvel Legends is the collector's favourite: 6-inch (15 cm) scale, multiple points of articulation and detailed sculpts."},
    },
    "funko-pop": {
        "ar": {"name": "فانكو بوب", "title": "فانكو بوب مارفل وأفنجرز دومزداي الأصلي",
               "desc": "فانكو بوب دكتور دوم، لورد دوم، سنتنل جامبو، آيرون مان. أصلي بعلبته مع توصيل سريع.",
               "intro": "فانكو بوب أسهل طريقة لبدء مجموعة مارفل — وموجة دومزداي فيها نسخ نادرة مثل دوم المعدني بنسخة الكروم."},
        "en": {"name": "Funko Pop!", "title": "Authentic Marvel & Avengers: Doomsday Funko Pop!",
               "desc": "Funko Pop! Doctor Doom, Lord Doom, Jumbo Sentinel, Iron Man. Authentic, boxed, fast delivery.",
               "intro": "Funko Pop! is the easiest way to start a Marvel collection — and the Doomsday wave includes rarities like the die-cast chrome chase Doom."},
    },
    "lego": {
        "ar": {"name": "ليغو مارفل", "title": "ليغو مارفل وأفنجرز دومزداي الأصلي",
               "desc": "مجموعات ليغو مارفل: تمثال دكتور دوم والمزيد. أصلية مع توصيل للسعودية والإمارات.",
               "intro": "مجموعات ليغو مارفل لعشاق التركيب — من تمثال رأس دكتور دوم للكبار إلى مجموعات المعارك."},
        "en": {"name": "LEGO Marvel", "title": "Authentic LEGO Marvel & Avengers: Doomsday Sets",
               "desc": "LEGO Marvel sets: the Doctor Doom bust and more. Authentic, delivered to Saudi Arabia & UAE.",
               "intro": "LEGO Marvel sets for builders — from the adult Doctor Doom bust to battle sets."},
    },
    "x-men": {
        "ar": {"name": "إكس-مِن", "title": "مجسمات إكس-مِن من أفنجرز دومزداي: ماغنيتو، سايكلوبس، غامبيت",
               "desc": "الإكس-مِن في دومزداي: مجسمات مارفل ليجندز لماغنيتو وسايكلوبس وغامبيت، وفانكو سنتنل جامبو.",
               "intro": "لأول مرة يلتقي الإكس-مِن بالأفنجرز على الشاشة الكبيرة — وهذه مجسماتهم الرسمية."},
        "en": {"name": "X-Men", "title": "X-Men Figures from Avengers: Doomsday: Magneto, Cyclops, Gambit",
               "desc": "The X-Men in Doomsday: Marvel Legends Magneto, Cyclops and Gambit, plus Funko Jumbo Sentinel.",
               "intro": "The X-Men meet the Avengers on the big screen — these are their official figures."},
    },
    "kids": {
        "ar": {"name": "ألعاب أطفال مارفل", "title": "ألعاب مارفل للأطفال — هدايا أفنجرز للأولاد والبنات",
               "desc": "ألعاب مارفل آمنة ومناسبة للأطفال: دمية دكتور دوم بالأصوات، تايتان هيرو 12 إنش، سبايدر مان.",
               "intro": "هدايا مارفل مناسبة لأعمار 3 سنوات فما فوق — متينة، ممتعة، وأصلية."},
        "en": {"name": "Marvel Toys for Kids", "title": "Marvel Toys for Kids — Avengers Gifts for Boys & Girls",
               "desc": "Kid-friendly Marvel toys: Doctor Doom plush with sounds, Titan Hero 12-inch, Spider-Man.",
               "intro": "Marvel gifts for ages 3 and up — durable, fun and authentic."},
    },
    "gifts-under-100": {
        "ar": {"name": "هدايا أقل من 100", "title": "هدايا مارفل أقل من 100 ريال / درهم",
               "desc": "أفضل هدايا مارفل وأفنجرز بأقل من 100 ريال أو درهم: فانكو بوب، تايتان هيرو والمزيد.",
               "intro": "ميزانيتك أقل من 100؟ هذه أفضل هدايا مارفل الأصلية بسعر ممتاز."},
        "en": {"name": "Gifts under 100", "title": "Marvel Gifts under 100 SAR / AED",
               "desc": "The best Marvel and Avengers gifts under 100 SAR or AED: Funko Pop!, Titan Hero and more.",
               "intro": "Budget under 100? These are the best authentic Marvel gifts at a great price."},
    },
    "gifts-under-200": {
        "ar": {"name": "هدايا أقل من 200", "title": "هدايا مارفل أقل من 200 ريال / درهم", "desc": "هدايا مارفل الأصلية بأقل من 200.", "intro": "هدايا مميزة بأقل من 200."},
        "en": {"name": "Gifts under 200", "title": "Marvel Gifts under 200 SAR / AED", "desc": "Authentic Marvel gifts under 200.", "intro": "Standout gifts under 200."},
    },
    "gifts-for-adults": {
        "ar": {"name": "هدايا للمقتنين الكبار", "title": "هدايا مارفل فاخرة للكبار والمقتنين",
               "desc": "قطع فاخرة للمقتنين: قفاز اللانهاية، تمثال ليغو دوم، فانكو المعدني.", "intro": "قطع عرض فاخرة للمكتب والمجلس وغرفة الألعاب."},
        "en": {"name": "Gifts for Collectors", "title": "Premium Marvel Gifts for Adults & Collectors",
               "desc": "Premium collector pieces: Infinity Gauntlet, LEGO Doom bust, die-cast Funko.", "intro": "Premium display pieces for the office, majlis and game room."},
    },
}

# Collections shown in main navigation (order matters)
NAV_COLLECTIONS = ["avengers-doomsday", "doctor-doom", "mcu", "marvel-legends", "funko-pop", "lego", "kids"]

LINE_LABEL = {
    "marvel-legends": {"ar": "مارفل ليجندز", "en": "Marvel Legends"},
    "lego": {"ar": "ليغو", "en": "LEGO"},
    "funko": {"ar": "فانكو بوب", "en": "Funko Pop!"},
    "plush": {"ar": "دمى", "en": "Plush"},
    "roleplay": {"ar": "لعب أدوار", "en": "Role-play"},
    "titan-hero": {"ar": "تايتان هيرو", "en": "Titan Hero"},
}

CHARACTER_LABEL = {
    "doom": {"ar": "دكتور دوم", "en": "Doctor Doom"},
    "cap": {"ar": "كابتن أمريكا", "en": "Captain America"},
    "cyclops": {"ar": "سايكلوبس", "en": "Cyclops"},
    "magneto": {"ar": "ماغنيتو", "en": "Magneto"},
    "gambit": {"ar": "غامبيت", "en": "Gambit"},
    "sentinel": {"ar": "سنتنل", "en": "Sentinel"},
    "thanos": {"ar": "قفاز اللانهاية", "en": "Infinity Gauntlet"},
    "ironman": {"ar": "آيرون مان", "en": "Iron Man"},
    "spiderman": {"ar": "سبايدر مان", "en": "Spider-Man"},
}

# ---------------------------------------------------------------- Store FAQ
STORE_FAQ = {
    "ar": [
        ("هل منتجات عتاد أصلية؟", "نعم. كل منتجات عتاد أصلية 100% من الشركات المصنعة الرسمية مثل Hasbro و LEGO و Funko و Mattel، وتصل في علبتها الأصلية. إذا ثبت أن أي منتج غير أصلي نعيد لك كامل المبلغ."),
        ("هل توصلون لكل مدن السعودية؟", "نعم، نوصل لجميع مدن المملكة: الرياض، جدة، مكة، المدينة، الدمام، الخبر، أبها، تبوك وغيرها. التوصيل عادة خلال 1–4 أيام عمل."),
        ("هل توصلون للإمارات؟", "نعم، نوصل لدبي وأبوظبي والشارقة وعجمان ورأس الخيمة والفجيرة وأم القيوين خلال 1–3 أيام عمل."),
        ("ما طرق الدفع المتاحة؟", "مدى، فيزا، ماستركارد، Apple Pay، تقسيط تابي (Tabby) وتمارا (Tamara)، والدفع عند الاستلام."),
        ("هل يمكنني التقسيط بتابي أو تمارا؟", "نعم، يمكنك تقسيط طلبك على 4 دفعات بدون فوائد عبر تابي أو تمارا حسب أهليتك لدى مزود الخدمة."),
        ("كم رسوم الشحن؟", "الشحن مجاني للطلبات فوق 299 ريال / درهم. للطلبات الأقل الرسوم 25 ريال / درهم."),
        ("ما سياسة الاسترجاع؟", "يمكنك إرجاع المنتج خلال 14 يوماً من الاستلام بشرط أن يكون بحالته الأصلية وعلبته غير مفتوحة. المنتجات التالفة أو الخاطئة نستبدلها مجاناً."),
        ("ما هو الطلب المسبق (Pre-order)؟", "الطلب المسبق يحجز لك المنتج قبل وصوله لمخزوننا. نتواصل معك فور وصوله ونشحنه لك أولاً. يمكنك إلغاء الطلب المسبق في أي وقت قبل الشحن."),
        ("متى يعرض فيلم أفنجرز دومزداي في السعودية والإمارات؟", "الإصدار العالمي 18 ديسمبر 2026، وتشير قوائم صالات VOX في الإمارات إلى عروض مبكرة في 16–17 ديسمبر. تأكد من مواعيد Muvi و VOX و AMC في مدينتك."),
        ("كيف أطلب؟", "أضف المنتجات للسلة ثم اضغط «أكمل الطلب عبر واتساب». يصلك تأكيد الطلب ورابط الدفع أو تختار الدفع عند الاستلام."),
    ],
    "en": [
        ("Are Aatad products authentic?", "Yes. Every Aatad product is 100% authentic from official manufacturers such as Hasbro, LEGO, Funko and Mattel, and arrives in its original packaging. If any item is proven not to be genuine, we refund you in full."),
        ("Do you deliver across Saudi Arabia?", "Yes — Riyadh, Jeddah, Makkah, Madinah, Dammam, Khobar, Abha, Tabuk and every other city in the Kingdom, usually within 1–4 business days."),
        ("Do you deliver in the UAE?", "Yes — Dubai, Abu Dhabi, Sharjah, Ajman, Ras Al Khaimah, Fujairah and Umm Al Quwain within 1–3 business days."),
        ("Which payment methods do you accept?", "Mada, Visa, Mastercard, Apple Pay, Tabby and Tamara instalments, and cash on delivery."),
        ("Can I pay in instalments with Tabby or Tamara?", "Yes, split your order into 4 interest-free payments with Tabby or Tamara, subject to the provider's eligibility check."),
        ("How much is shipping?", "Free shipping on orders over 299 SAR / AED. Below that, shipping is 25 SAR / AED."),
        ("What is your return policy?", "Return any item within 14 days of delivery in its original, unopened condition. Damaged or wrong items are replaced free of charge."),
        ("What does pre-order mean?", "A pre-order reserves the item before it reaches our stock. We contact you when it lands and ship yours first. You can cancel a pre-order any time before it ships."),
        ("When is Avengers: Doomsday released in Saudi Arabia and the UAE?", "The worldwide release is 18 December 2026, and VOX Cinemas UAE listings point to early screenings on 16–17 December. Check Muvi, VOX and AMC for your city."),
        ("How do I order?", "Add items to your cart and tap ‘Complete order on WhatsApp’. You receive an order confirmation and a payment link, or choose cash on delivery."),
    ],
}

# ---------------------------------------------------------------- Guides
GUIDES = [
    {
        "slug": "avengers-doomsday-release-date-saudi-uae",
        "date": "2026-12-07",
        "color": "#1f5c3a",
        "ar": {
            "title": "موعد عرض أفنجرز دومزداي في السعودية والإمارات 2026 — كل ما تحتاج معرفته",
            "desc": "متى يعرض فيلم Avengers: Doomsday في السعودية ودبي؟ الموعد، الصالات (VOX، Muvi، AMC)، صيغ IMAX و ScreenX، الأبطال، وما تشاهده قبل الفيلم.",
            "h1": "موعد عرض أفنجرز: دومزداي في السعودية والإمارات",
            "answer": "يعرض فيلم Avengers: Doomsday عالمياً في 18 ديسمبر 2026، وتظهر قوائم VOX Cinemas في الإمارات عروضاً مبكرة في 16–17 ديسمبر 2026. في السعودية يُتوقع العرض في نفس الأسبوع عبر Muvi و VOX و AMC — تأكد من تطبيق الصالة في مدينتك.",
            "body": """
<h2>متى يعرض أفنجرز دومزداي في الإمارات؟</h2>
<p>حسب تقارير خليج تايمز، تعرض صالات VOX في الإمارات الفيلم قبل الولايات المتحدة بيومين، مع فتح الحجز المسبق. بعض القوائم تذكر 16 ديسمبر وأخرى 17 ديسمبر 2026، لذلك راجع تطبيق VOX أو Reel أو Novo قبل الحجز.</p>
<h2>متى يعرض في السعودية؟</h2>
<p>لم يُعلن موعد سعودي منفصل حتى تاريخ تحديث هذا المقال. صالات Muvi توفر صيغة ScreenX في عزيز مول بجدة، والنخيل مول وحياة مول وبارك أفنيو في الرياض. توقع العرض في أسبوع 17–18 ديسمبر.</p>
<h2>جدول سريع</h2>
<table><thead><tr><th>الدولة</th><th>الموعد المتوقع</th><th>أبرز الصالات</th></tr></thead><tbody>
<tr><td>الإمارات</td><td>16–17 ديسمبر 2026</td><td>VOX، Reel، Novo</td></tr>
<tr><td>السعودية</td><td>أسبوع 17–18 ديسمبر 2026</td><td>Muvi، VOX، AMC</td></tr>
<tr><td>الولايات المتحدة</td><td>18 ديسمبر 2026</td><td>—</td></tr></tbody></table>
<h2>ما قصة الفيلم ومن الشرير؟</h2>
<p>الشرير الرئيسي هو <strong>دكتور دوم</strong> ويؤدي دوره روبرت داوني جونيور، والإخراج للأخوين روسو. الفيلم يجمع الأفنجرز مع أبطال من الإكس-مِن والفنتاستك فور، ولهذا تشمل تشكيلة الألعاب الرسمية ماغنيتو وسايكلوبس وغامبيت.</p>
<h2>كيف تستعد للفيلم؟</h2>
<ul><li>شاهد الأفلام الأساسية قبل العرض — راجع <a href="{base}guides/mcu-watch-order-before-avengers-doomsday/">ترتيب مشاهدة أفلام مارفل قبل دومزداي</a>.</li>
<li>احجز مبكراً لعروض IMAX و ScreenX لأنها تمتلئ أولاً.</li>
<li>جهز مجسم دوم على مكتبك قبل العرض: <a href="{base}collections/doctor-doom/">تشكيلة دكتور دوم</a>.</li></ul>
""",
            "faq": [
                ("هل أفنجرز دومزداي يعرض في السعودية؟", "متوقع أن يعرض في صالات السعودية في نفس أسبوع الإصدار العالمي (17–18 ديسمبر 2026). تحقق من Muvi و VOX و AMC."),
                ("من يلعب دور دكتور دوم؟", "روبرت داوني جونيور، الذي اشتهر سابقاً بدور آيرون مان."),
                ("هل يوجد مشهد بعد التترات؟", "أفلام الأفنجرز عادة تتضمن مشاهد إضافية، لذا ننصحك بالبقاء حتى نهاية التترات."),
            ],
        },
        "en": {
            "title": "Avengers: Doomsday Release Date in Saudi Arabia & UAE (2026) — Everything You Need to Know",
            "desc": "When does Avengers: Doomsday release in Saudi Arabia and Dubai? Dates, cinemas (VOX, Muvi, AMC), IMAX & ScreenX, cast, and what to watch first.",
            "h1": "Avengers: Doomsday Release Date in Saudi Arabia & the UAE",
            "answer": "Avengers: Doomsday releases worldwide on 18 December 2026, and VOX Cinemas UAE listings show early screenings on 16–17 December 2026. In Saudi Arabia it is expected the same week at Muvi, VOX and AMC — confirm in your local cinema app.",
            "body": """
<h2>When does Avengers: Doomsday come out in the UAE?</h2>
<p>According to Khaleej Times, VOX Cinemas UAE is showing the film two days before the US, with pre-sales open. Some listings say 16 December and others 17 December 2026, so check VOX, Reel or Novo before booking.</p>
<h2>When does it come out in Saudi Arabia?</h2>
<p>No separate Saudi date had been announced when this guide was updated. Muvi offers ScreenX at Aziz Mall in Jeddah and at Nakheel Mall, Hayat Mall and Park Avenue in Riyadh. Expect screenings the week of 17–18 December.</p>
<h2>Quick table</h2>
<table><thead><tr><th>Country</th><th>Expected date</th><th>Main cinemas</th></tr></thead><tbody>
<tr><td>UAE</td><td>16–17 Dec 2026</td><td>VOX, Reel, Novo</td></tr>
<tr><td>Saudi Arabia</td><td>Week of 17–18 Dec 2026</td><td>Muvi, VOX, AMC</td></tr>
<tr><td>United States</td><td>18 Dec 2026</td><td>—</td></tr></tbody></table>
<h2>Who is the villain?</h2>
<p>The main villain is <strong>Doctor Doom</strong>, played by Robert Downey Jr., with the Russo brothers directing. The film brings the Avengers together with X-Men and Fantastic Four characters — which is why the official toy line includes Magneto, Cyclops and Gambit.</p>
<h2>How to get ready</h2>
<ul><li>Catch up on the essentials — see our <a href="{base}guides/mcu-watch-order-before-avengers-doomsday/">MCU watch order before Doomsday</a>.</li>
<li>Book IMAX and ScreenX early; they sell out first.</li>
<li>Put a Doom on your desk before opening night: <a href="{base}collections/doctor-doom/">Doctor Doom collection</a>.</li></ul>
""",
            "faq": [
                ("Is Avengers: Doomsday showing in Saudi Arabia?", "It is expected in Saudi cinemas the same week as the worldwide release (17–18 December 2026). Check Muvi, VOX and AMC."),
                ("Who plays Doctor Doom?", "Robert Downey Jr., previously famous as Iron Man."),
                ("Is there a post-credits scene?", "Avengers films usually include extra scenes, so stay until the credits end."),
            ],
        },
    },
    {
        "slug": "mcu-watch-order-before-avengers-doomsday",
        "date": "2026-12-07",
        "color": "#1d3f8f",
        "ar": {
            "title": "ترتيب أفلام مارفل قبل أفنجرز دومزداي — قائمة المشاهدة الأساسية (2026)",
            "desc": "ما الأفلام التي يجب مشاهدتها قبل Avengers: Doomsday؟ قائمة مختصرة وأخرى كاملة بالترتيب، تشمل Deadpool & Wolverine و Fantastic Four و Thunderbolts.",
            "h1": "ترتيب مشاهدة أفلام مارفل قبل أفنجرز: دومزداي",
            "answer": "إذا وقتك ضيق، شاهد هذه السبعة بالترتيب: Avengers: Endgame، ثم مسلسل Loki، ثم Doctor Strange in the Multiverse of Madness، ثم Deadpool & Wolverine، ثم Captain America: Brave New World، ثم Thunderbolts*، ثم The Fantastic Four: First Steps.",
            "body": """
<h2>القائمة الأساسية (7 أعمال)</h2>
<ol>
<li><strong>Avengers: Endgame</strong> (2019) — نهاية ملحمة إنفينيتي وبداية مرحلة جديدة.</li>
<li><strong>Loki</strong> (الموسمان 1–2) — أساس فكرة الأكوان المتعددة.</li>
<li><strong>Doctor Strange in the Multiverse of Madness</strong> (2022).</li>
<li><strong>Deadpool &amp; Wolverine</strong> (2024) — عودة شخصيات الإكس-مِن القديمة ومنها غامبيت.</li>
<li><strong>Captain America: Brave New World</strong> (2025) — سام ويلسون قائداً.</li>
<li><strong>Thunderbolts*</strong> (2025) — فريق يلينا وبكي.</li>
<li><strong>The Fantastic Four: First Steps</strong> (2025) — عائلة الفنتاستك فور، المرتبطة تاريخياً بدكتور دوم.</li>
</ol>
<h2>إضافات ننصح بها</h2>
<ul><li>Spider-Man: No Way Home (2021) — الأكوان المتعددة.</li>
<li>Shang-Chi (2021) و Black Panther: Wakanda Forever (2022) — شانغ تشي ونامور ضمن تشكيلة فانكو دومزداي.</li>
<li>X-Men (2000) و X2 (2003) — لفهم ماغنيتو وسايكلوبس.</li></ul>
<h2>لماذا دكتور دوم مهم؟</h2>
<p>في القصص المصورة، دوم هو العدو الأكبر للفنتاستك فور وحاكم دولة لاتفيريا، ومن أذكى شخصيات مارفل. وجوده يجعل دومزداي حدثاً يجمع عوالم مارفل كلها.</p>
<p>جاهز للحدث؟ <a href="{base}collections/avengers-doomsday/">تسوق ألعاب دومزداي</a> أو اكتشف <a href="{base}quiz/">أي بطل من دومزداي أنت؟</a></p>
""",
            "faq": [
                ("هل يجب مشاهدة كل أفلام مارفل قبل دومزداي؟", "لا. القائمة الأساسية من 7 أعمال تكفي لفهم القصة."),
                ("ما أهم فيلم قبل دومزداي؟", "Avengers: Endgame ثم The Fantastic Four: First Steps لارتباط الفنتاستك فور بدكتور دوم."),
                ("أين أشاهد أفلام مارفل في الخليج؟", "معظم أفلام مارفل متاحة على Disney+ عبر OSN+ في المنطقة، حسب الاشتراك والدولة."),
            ],
        },
        "en": {
            "title": "MCU Watch Order Before Avengers: Doomsday — The Essential List (2026)",
            "desc": "What to watch before Avengers: Doomsday? A short essential list and an extended list in order, including Deadpool & Wolverine, Fantastic Four and Thunderbolts*.",
            "h1": "MCU Watch Order Before Avengers: Doomsday",
            "answer": "Short on time? Watch these seven in order: Avengers: Endgame, the Loki series, Doctor Strange in the Multiverse of Madness, Deadpool & Wolverine, Captain America: Brave New World, Thunderbolts*, and The Fantastic Four: First Steps.",
            "body": """
<h2>The essential list (7 titles)</h2>
<ol>
<li><strong>Avengers: Endgame</strong> (2019) — the end of the Infinity Saga.</li>
<li><strong>Loki</strong> (seasons 1–2) — the foundation of the multiverse.</li>
<li><strong>Doctor Strange in the Multiverse of Madness</strong> (2022).</li>
<li><strong>Deadpool &amp; Wolverine</strong> (2024) — the return of legacy X-Men characters, including Gambit.</li>
<li><strong>Captain America: Brave New World</strong> (2025) — Sam Wilson takes the lead.</li>
<li><strong>Thunderbolts*</strong> (2025) — Yelena, Bucky and team.</li>
<li><strong>The Fantastic Four: First Steps</strong> (2025) — the family most tied to Doctor Doom.</li>
</ol>
<h2>Recommended extras</h2>
<ul><li>Spider-Man: No Way Home (2021) — multiverse.</li>
<li>Shang-Chi (2021) and Black Panther: Wakanda Forever (2022) — Shang-Chi and Namor appear in the Doomsday Funko wave.</li>
<li>X-Men (2000) and X2 (2003) — for Magneto and Cyclops.</li></ul>
<h2>Why does Doctor Doom matter?</h2>
<p>In the comics, Doom is the Fantastic Four's greatest enemy, ruler of Latveria and one of Marvel's smartest characters. His arrival makes Doomsday an event that pulls every corner of Marvel together.</p>
<p>Ready? <a href="{base}collections/avengers-doomsday/">Shop Doomsday toys</a> or find out <a href="{base}quiz/">which Doomsday hero you are</a>.</p>
""",
            "faq": [
                ("Do I need to watch every Marvel movie before Doomsday?", "No. The seven-title essential list is enough to follow the story."),
                ("What is the most important film to watch before Doomsday?", "Avengers: Endgame, then The Fantastic Four: First Steps because of the Fantastic Four's link to Doctor Doom."),
                ("Where can I stream Marvel films in the Gulf?", "Most Marvel films are on Disney+ via OSN+ in the region, depending on your subscription and country."),
            ],
        },
    },
    {
        "slug": "best-avengers-doomsday-toys-gift-guide",
        "date": "2026-12-07",
        "color": "#8a6a12",
        "ar": {
            "title": "أفضل ألعاب أفنجرز دومزداي كهدايا 2026 — حسب العمر والميزانية",
            "desc": "دليل هدايا أفنجرز دومزداي: أفضل لعبة للأطفال، للمراهقين، وللمقتنين الكبار، بأسعار من 65 إلى 549 ريال/درهم.",
            "h1": "أفضل ألعاب أفنجرز: دومزداي كهدايا — حسب العمر والميزانية",
            "answer": "أفضل هدية دومزداي للمقتنين هي مجسم دكتور دوم مارفل ليجندز (139)، وللأطفال دمية دوم بالإضاءة والأصوات (149) أو كابتن أمريكا تايتان هيرو (79)، وللهدية الفاخرة تمثال ليغو دوم (249) أو قفاز اللانهاية (549).",
            "body": """
<h2>أفضل الهدايا حسب الفئة</h2>
<table><thead><tr><th>لمن؟</th><th>اختيارنا</th><th>السعر التقريبي</th></tr></thead><tbody>
<tr><td>أطفال 3–6 سنوات</td><td><a href="{base}products/doctor-doom-plush-12-inch-lights-sound/">دمية دوم 12 إنش بالأصوات</a></td><td>149</td></tr>
<tr><td>أطفال 4–10 سنوات</td><td><a href="{base}products/marvel-titan-hero-captain-america-12-inch/">كابتن أمريكا تايتان هيرو</a></td><td>79</td></tr>
<tr><td>مراهقون ومقتنون</td><td><a href="{base}products/marvel-legends-doctor-doom-avengers-doomsday/">دكتور دوم مارفل ليجندز</a></td><td>139</td></tr>
<tr><td>هدية سريعة</td><td><a href="{base}products/funko-pop-doctor-doom-avengers-doomsday/">فانكو بوب دوم</a></td><td>69</td></tr>
<tr><td>هدية فاخرة للكبار</td><td><a href="{base}products/lego-doctor-doom-bust/">تمثال ليغو دوم</a></td><td>249</td></tr>
<tr><td>الهدية الأسطورية</td><td><a href="{base}products/marvel-legends-infinity-gauntlet-electronic/">قفاز اللانهاية الإلكتروني</a></td><td>549</td></tr>
</tbody></table>
<h2>نصائح لاختيار الهدية</h2>
<ul><li><strong>للأطفال:</strong> اختر منتجات مكتوب عليها العمر المناسب، وتجنب القطع الصغيرة تحت 3 سنوات.</li>
<li><strong>للمقتنين:</strong> العلبة جزء من القيمة — احتفظ بها سليمة.</li>
<li><strong>للثنائيات:</strong> دوم + كابتن أمريكا (سام ويلسون) يصنعان مشهد مواجهة رائع على الرف.</li></ul>
<p>أضف كود <strong>DOOM10</strong> لخصم 10% على طلبك الأول خلال أسبوع العرض.</p>
""",
            "faq": [
                ("ما أفضل لعبة دومزداي للأطفال؟", "دمية دكتور دوم 12 إنش بالإضاءة والأصوات لأعمار 3+، أو كابتن أمريكا تايتان هيرو 12 إنش لأعمار 4+."),
                ("ما أفضل هدية لمحب مارفل بالغ؟", "تمثال ليغو دكتور دوم أو قفاز اللانهاية الإلكتروني القابل للارتداء."),
                ("ما أرخص هدية دومزداي أصلية؟", "فانكو بوب دكتور دوم بحوالي 69 ريال/درهم."),
            ],
        },
        "en": {
            "title": "Best Avengers: Doomsday Toys to Gift in 2026 — by Age & Budget",
            "desc": "Avengers: Doomsday gift guide: the best toy for kids, teens and adult collectors, from 65 to 549 SAR/AED.",
            "h1": "Best Avengers: Doomsday Gifts — by Age & Budget",
            "answer": "The best Doomsday gift for collectors is the Marvel Legends Doctor Doom (139); for kids, the Doom plush with lights and sound (149) or Titan Hero Captain America (79); for a premium gift, the LEGO Doom bust (249) or the Infinity Gauntlet (549).",
            "body": """
<h2>Best gifts by type</h2>
<table><thead><tr><th>For</th><th>Our pick</th><th>Approx. price</th></tr></thead><tbody>
<tr><td>Kids 3–6</td><td><a href="{base}products/doctor-doom-plush-12-inch-lights-sound/">Doom 12-inch plush with sound</a></td><td>149</td></tr>
<tr><td>Kids 4–10</td><td><a href="{base}products/marvel-titan-hero-captain-america-12-inch/">Titan Hero Captain America</a></td><td>79</td></tr>
<tr><td>Teens & collectors</td><td><a href="{base}products/marvel-legends-doctor-doom-avengers-doomsday/">Marvel Legends Doctor Doom</a></td><td>139</td></tr>
<tr><td>Quick gift</td><td><a href="{base}products/funko-pop-doctor-doom-avengers-doomsday/">Funko Pop! Doom</a></td><td>69</td></tr>
<tr><td>Premium adult gift</td><td><a href="{base}products/lego-doctor-doom-bust/">LEGO Doom bust</a></td><td>249</td></tr>
<tr><td>The legendary gift</td><td><a href="{base}products/marvel-legends-infinity-gauntlet-electronic/">Infinity Gauntlet electronic fist</a></td><td>549</td></tr>
</tbody></table>
<h2>Tips for choosing</h2>
<ul><li><strong>Kids:</strong> follow the age rating on the box; avoid small parts under 3.</li>
<li><strong>Collectors:</strong> the box is part of the value — keep it mint.</li>
<li><strong>Pairs:</strong> Doom + Captain America (Sam Wilson) make a great showdown display.</li></ul>
<p>Use code <strong>DOOM10</strong> for 10% off your first order during release week.</p>
""",
            "faq": [
                ("What is the best Doomsday toy for kids?", "The 12-inch Doctor Doom plush with lights and sounds for ages 3+, or the 12-inch Titan Hero Captain America for ages 4+."),
                ("What is the best gift for an adult Marvel fan?", "The LEGO Doctor Doom bust or the wearable Infinity Gauntlet electronic fist."),
                ("What is the cheapest authentic Doomsday gift?", "The Funko Pop! Doctor Doom at around 69 SAR/AED."),
            ],
        },
    },
    {
        "slug": "marvel-legends-vs-funko-vs-lego",
        "date": "2026-12-07",
        "color": "#4b1f5c",
        "ar": {
            "title": "مارفل ليجندز أم فانكو بوب أم ليغو؟ أيهم أفضل لك — مقارنة كاملة",
            "desc": "الفرق بين Marvel Legends و Funko Pop و LEGO و Titan Hero: الحجم، السعر، العمر المناسب، وأيهم أفضل للعرض أو اللعب.",
            "h1": "مارفل ليجندز أم فانكو بوب أم ليغو؟",
            "answer": "اختر مارفل ليجندز إذا تريد مجسمات واقعية بمفاصل للعرض (6 إنش)، وفانكو بوب لمجموعة لطيفة بسعر منخفض، وليغو إذا تحب تجربة التركيب، وتايتان هيرو للأطفال الصغار لأنه كبير ومتين وسعره اقتصادي.",
            "body": """
<h2>جدول المقارنة</h2>
<table><thead><tr><th>السلسلة</th><th>الحجم</th><th>الأفضل لـ</th><th>العمر</th><th>السعر عندنا</th></tr></thead><tbody>
<tr><td>Marvel Legends</td><td>6 إنش / 15 سم</td><td>العرض الواقعي والمقتنين</td><td>4+ (للمقتنين غالباً)</td><td>129–139</td></tr>
<tr><td>Funko Pop!</td><td>~9.5 سم</td><td>مجموعة لطيفة وهدايا سريعة</td><td>3+</td><td>65–219</td></tr>
<tr><td>LEGO</td><td>حسب المجموعة</td><td>تجربة التركيب والديكور</td><td>حسب المجموعة (18+ للتمثال)</td><td>249+</td></tr>
<tr><td>Titan Hero</td><td>12 إنش / 30 سم</td><td>لعب الأطفال اليومي</td><td>4+</td><td>79</td></tr></tbody></table>
<h2>ما هو مقاس مارفل ليجندز؟</h2>
<p>مقياس 1:12 تقريباً، أي حوالي 15 سم للشخصية البشرية، مع مفاصل متعددة تسمح بوضعيات العرض.</p>
<h2>هل فانكو بوب استثمار؟</h2>
<p>بعض نسخ فانكو مثل «تشيس» والكروم النادرة ترتفع قيمتها، خاصة إذا حُفظت العلبة سليمة. لكن اشترِ ما تحبه أولاً.</p>
<p>ابدأ من <a href="{base}collections/marvel-legends/">مارفل ليجندز</a> أو <a href="{base}collections/funko-pop/">فانكو بوب</a> أو <a href="{base}collections/lego/">ليغو</a>.</p>
""",
            "faq": [
                ("ما الفرق بين مارفل ليجندز وتايتان هيرو؟", "مارفل ليجندز مجسمات 6 إنش مفصلة للمقتنين، وتايتان هيرو مجسمات 12 إنش أبسط وأمتن للأطفال."),
                ("هل فانكو بوب مناسب للأطفال؟", "نعم للأعمار 3+، لكنه مصمم أساساً للعرض أكثر من اللعب."),
            ],
        },
        "en": {
            "title": "Marvel Legends vs Funko Pop! vs LEGO — Which Is Right for You?",
            "desc": "The difference between Marvel Legends, Funko Pop!, LEGO and Titan Hero: size, price, age and whether each is best for display or play.",
            "h1": "Marvel Legends vs Funko Pop! vs LEGO",
            "answer": "Choose Marvel Legends for realistic, articulated 6-inch display figures; Funko Pop! for a fun, low-cost collection; LEGO if you love building; and Titan Hero for young kids because it's big, durable and affordable.",
            "body": """
<h2>Comparison table</h2>
<table><thead><tr><th>Line</th><th>Size</th><th>Best for</th><th>Age</th><th>Our price</th></tr></thead><tbody>
<tr><td>Marvel Legends</td><td>6 in / 15 cm</td><td>Realistic display, collectors</td><td>4+ (mostly collectors)</td><td>129–139</td></tr>
<tr><td>Funko Pop!</td><td>~9.5 cm</td><td>Fun collection, quick gifts</td><td>3+</td><td>65–219</td></tr>
<tr><td>LEGO</td><td>Varies by set</td><td>Building and décor</td><td>Varies (18+ for bust)</td><td>249+</td></tr>
<tr><td>Titan Hero</td><td>12 in / 30 cm</td><td>Everyday kids' play</td><td>4+</td><td>79</td></tr></tbody></table>
<h2>What scale is Marvel Legends?</h2>
<p>Roughly 1:12 — about 15 cm for a human character — with multiple points of articulation for display poses.</p>
<h2>Are Funko Pops an investment?</h2>
<p>Some variants such as chases and rare chromes grow in value, especially with a mint box. But buy what you love first.</p>
<p>Start with <a href="{base}collections/marvel-legends/">Marvel Legends</a>, <a href="{base}collections/funko-pop/">Funko Pop!</a> or <a href="{base}collections/lego/">LEGO</a>.</p>
""",
            "faq": [
                ("What's the difference between Marvel Legends and Titan Hero?", "Marvel Legends are detailed 6-inch collector figures; Titan Hero are simpler, sturdier 12-inch figures for kids."),
                ("Are Funko Pops suitable for kids?", "Yes for ages 3+, though they are designed more for display than play."),
            ],
        },
    },
    {
        "slug": "how-to-spot-fake-marvel-toys",
        "date": "2026-12-07",
        "color": "#7a2b2b",
        "ar": {
            "title": "كيف تعرف أن مجسم مارفل أصلي أو تقليد؟ 7 علامات قبل الشراء",
            "desc": "دليل كشف مجسمات مارفل ليجندز وفانكو بوب المقلدة في السعودية والإمارات: العلبة، الطباعة، الباركود، السعر، والبائع.",
            "h1": "كيف تعرف أن مجسم مارفل أصلي؟",
            "answer": "المجسم الأصلي يأتي في علبة بطباعة حادة وشعار الشركة (Hasbro/Funko/LEGO) ونصوص حقوق ملكية وباركود واضح، وطلاء نظيف ومتناسق، وسعره قريب من سعر السوق. السعر المنخفض جداً والطباعة الباهتة والأخطاء الإملائية علامات تقليد.",
            "body": """
<h2>7 علامات للمنتج الأصلي</h2>
<ol>
<li><strong>جودة طباعة العلبة:</strong> ألوان حادة، بدون بهتان أو ضبابية.</li>
<li><strong>الشعارات والحقوق:</strong> شعار الشركة المصنعة ونص حقوق الملكية وبلد الصنع.</li>
<li><strong>الباركود ورقم المنتج:</strong> واضح وقابل للمسح.</li>
<li><strong>الطلاء:</strong> نظيف ومتناسق بدون خروج عن الحدود.</li>
<li><strong>المفاصل والمواد:</strong> البلاستيك المقلد أخف وأكثر لمعاناً، والمفاصل رخوة أو مكسورة.</li>
<li><strong>السعر:</strong> إذا كان أرخص بكثير من السوق فغالباً تقليد.</li>
<li><strong>البائع:</strong> اشترِ من متجر بسجل تجاري واضح وسياسة استرجاع مكتوبة.</li>
</ol>
<h2>ضمان عتاد</h2>
<p>كل منتجات عتاد أصلية 100%، وإذا ثبت عكس ذلك نعيد لك كامل المبلغ. تعرف علينا في <a href="{base}about/">من نحن</a>.</p>
""",
            "faq": [
                ("هل المجسمات الرخيصة في الأسواق أصلية؟", "ليس دائماً. السعر الأقل بكثير من سعر السوق علامة شائعة على التقليد."),
                ("هل عتاد يبيع منتجات أصلية؟", "نعم، كل منتجاتنا أصلية من الشركات المصنعة مع ضمان استرداد كامل المبلغ."),
            ],
        },
        "en": {
            "title": "How to Spot Fake Marvel Toys — 7 Signs Before You Buy",
            "desc": "How to spot counterfeit Marvel Legends and Funko Pop! in Saudi Arabia and the UAE: box, print, barcode, price and seller.",
            "h1": "How to Tell If a Marvel Figure Is Authentic",
            "answer": "Authentic figures come in a sharply printed box with the manufacturer's logo (Hasbro/Funko/LEGO), copyright text and a clear barcode, have clean consistent paint, and sell near market price. Very low prices, faded printing and spelling mistakes are signs of a fake.",
            "body": """
<h2>7 signs of an authentic product</h2>
<ol>
<li><strong>Box print quality:</strong> crisp colours, no fading or blur.</li>
<li><strong>Logos and legal text:</strong> manufacturer logo, copyright line and country of manufacture.</li>
<li><strong>Barcode and item number:</strong> clear and scannable.</li>
<li><strong>Paint:</strong> clean and consistent, no bleeding.</li>
<li><strong>Joints and materials:</strong> fake plastic feels lighter and shinier; joints are loose or broken.</li>
<li><strong>Price:</strong> far below market usually means fake.</li>
<li><strong>Seller:</strong> buy from a store with a visible commercial registration and written return policy.</li>
</ol>
<h2>The Aatad guarantee</h2>
<p>Every Aatad product is 100% authentic; if proven otherwise, we refund you in full. Learn more <a href="{base}about/">about us</a>.</p>
""",
            "faq": [
                ("Are cheap market figures authentic?", "Not always. A price far below market is a common sign of a counterfeit."),
                ("Does Aatad sell authentic products?", "Yes, all our products are authentic from the manufacturers, with a full-refund guarantee."),
            ],
        },
    },
]

# ---------------------------------------------------------------- Quiz
QUIZ = {
    "ar": {
        "title": "أي بطل من أفنجرز دومزداي أنت؟ اختبار مارفل",
        "desc": "اختبار سريع من 5 أسئلة يكشف شخصيتك في أفنجرز: دومزداي. شارك نتيجتك مع أصحابك!",
        "h1": "أي شخصية من أفنجرز: دومزداي أنت؟",
        "intro": "5 أسئلة فقط. شارك النتيجة على سناب وواتساب وتحدَّ أصحابك!",
        "questions": [
            {"q": "وش أول شي تسويه في الويكند؟", "a": [("أخطط لكل شي بالتفصيل", "doom"), ("أجمع الشلة وأقودهم", "cap"), ("أشتغل على مشروعي الخاص", "ironman"), ("أطلع مغامرة بدون خطة", "gambit")]},
            {"q": "قوتك الخارقة المفضلة؟", "a": [("الذكاء الخارق", "doom"), ("القيادة والشجاعة", "cap"), ("التحكم بالمعادن", "magneto"), ("خفة الحركة", "spiderman")]},
            {"q": "في الشلة أنت…", "a": [("العقل المدبر", "doom"), ("القائد", "cap"), ("المضحك", "spiderman"), ("الهادي اللي يركز", "cyclops")]},
            {"q": "وش تختار من هذي؟", "a": [("عرش وقلعة", "doom"), ("درع", "cap"), ("بدلة تقنية", "ironman"), ("كوتشينة", "gambit")]},
            {"q": "أهم شي عندك؟", "a": [("القوة والسيطرة", "magneto"), ("العدل", "cap"), ("العائلة والأصدقاء", "spiderman"), ("التركيز على الهدف", "cyclops")]},
        ],
        "results": {
            "doom": ("دكتور دوم", "عبقري، طموح، وما ترضى بأقل من القمة. أنت العقل المدبر في أي مكان.", "marvel-legends-doctor-doom-avengers-doomsday"),
            "cap": ("كابتن أمريكا", "قائد بالفطرة والكل يثق فيك. تقف مع الحق دائماً.", "marvel-legends-captain-america-sam-wilson-doomsday"),
            "ironman": ("آيرون مان", "مبدع وواثق وتحب التقنية. أفكارك تسبق الكل.", "marvel-legends-iron-man"),
            "magneto": ("ماغنيتو", "قوي الشخصية ومبادئك ما تتغير. حضورك يملى المكان.", "marvel-legends-magneto-doomsday"),
            "spiderman": ("سبايدر مان", "خفيف دم وقلبك طيب، ودايماً موجود لأصحابك.", "marvel-legends-spider-man"),
            "cyclops": ("سايكلوبس", "مركز وهادي وتعرف وش تبي. القائد الصامت.", "marvel-legends-cyclops-doomsday"),
            "gambit": ("غامبيت", "عفوي وكاريزمي وتحب المغامرة. ما فيه يوم ممل معك.", "marvel-legends-gambit-doomsday"),
        },
    },
    "en": {
        "title": "Which Avengers: Doomsday Character Are You? Marvel Quiz",
        "desc": "A quick 5-question quiz that reveals your Avengers: Doomsday character. Share your result with friends!",
        "h1": "Which Avengers: Doomsday character are you?",
        "intro": "Just 5 questions. Share your result on Snapchat and WhatsApp and challenge your friends!",
        "questions": [
            {"q": "First thing you do on the weekend?", "a": [("Plan everything in detail", "doom"), ("Gather the squad and lead", "cap"), ("Work on my own project", "ironman"), ("Go on an unplanned adventure", "gambit")]},
            {"q": "Your favourite superpower?", "a": [("Genius intellect", "doom"), ("Leadership and courage", "cap"), ("Controlling metal", "magneto"), ("Agility", "spiderman")]},
            {"q": "In your friend group you are…", "a": [("The mastermind", "doom"), ("The leader", "cap"), ("The funny one", "spiderman"), ("The calm, focused one", "cyclops")]},
            {"q": "Pick one:", "a": [("A throne and a castle", "doom"), ("A shield", "cap"), ("A tech suit", "ironman"), ("A deck of cards", "gambit")]},
            {"q": "What matters most to you?", "a": [("Power and control", "magneto"), ("Justice", "cap"), ("Family and friends", "spiderman"), ("Focus on the goal", "cyclops")]},
        ],
        "results": {
            "doom": ("Doctor Doom", "Brilliant, ambitious and never settle for less than the top. You're the mastermind in every room.", "marvel-legends-doctor-doom-avengers-doomsday"),
            "cap": ("Captain America", "A natural leader everyone trusts. You always stand for what's right.", "marvel-legends-captain-america-sam-wilson-doomsday"),
            "ironman": ("Iron Man", "Creative, confident and tech-obsessed. Your ideas are ahead of everyone.", "marvel-legends-iron-man"),
            "magneto": ("Magneto", "Strong-willed with unshakeable principles. Your presence fills the room.", "marvel-legends-magneto-doomsday"),
            "spiderman": ("Spider-Man", "Funny, kind-hearted and always there for your friends.", "marvel-legends-spider-man"),
            "cyclops": ("Cyclops", "Focused, calm and you know what you want. The quiet leader.", "marvel-legends-cyclops-doomsday"),
            "gambit": ("Gambit", "Spontaneous, charismatic and adventurous. Never a dull day with you.", "marvel-legends-gambit-doomsday"),
        },
    },
}
