"""Bilingual SEO/AEO content for aatad.store.

Rules followed:
- Answer-first: each page opens with a 1–2 sentence direct answer (what AI assistants quote).
- Only facts the store already states (WhatsApp ordering, free KSA delivery over SAR 750,
  UAE fee confirmed on WhatsApp, 7-day returns on unopened items, Jeddah, release 16 Dec 2026).
- No payment-method claims (Tabby/Tamara/COD) because the store does not state them.
- Prices are never typed into prose: product cards pull the live price, so content never goes stale.
"""

UPDATED = "2026-12-07"

# ------------------------------------------------------------------ collections
# match: dict with any of cat / hero / dd / slugs  (OR within a key, AND across keys)
COLLECTIONS = [
    {
        "slug": "avengers-doomsday", "match": {"dd": True},
        "ar": {
            "name": "ألعاب أفنجرز: دومزداي",
            "title": "ألعاب أفنجرز دومزداي الأصلية في السعودية والإمارات — مارفل ليجندز وليغو وفانكو",
            "desc": "كل ألعاب ومجسمات أفنجرز: دومزداي في مكان واحد: مارفل ليجندز، ليغو، فانكو بوب، تايتن هيرو وأقنعة دكتور دوم. منتجات أصلية مع توصيل لكل مدن السعودية والإمارات.",
            "answer": "تشكيلة أفنجرز: دومزداي في AATAD تضم {n} منتجاً أصلياً من هاسبرو وليغو وفانكو وماكفارلين تويز: مجسمات مارفل ليجندز 6 إنش، خمس مجموعات ليغو، فانكو بوب، مجسمات تايتن هيرو للأطفال وأقنعة دكتور دوم. نوصل لجميع مدن السعودية (مجاناً فوق 750 ريال) ولكل الإمارات.",
            "body": "<h2>ما الذي يميز تشكيلة دومزداي؟</h2><p>الفيلم يجمع الأفنجرز مع الإكس-مين والأربعة الخارقين في مواجهة دكتور دوم، ولهذا تضم التشكيلة شخصيات لم تجتمع من قبل: ماغنيتو وسايكلوبس وغامبيت ونايتكرولر وبيست بجانب ثور وكابتن أمريكا ودوم.</p><h2>كيف تختار؟</h2><ul><li><b>للعرض والمقتنين:</b> <a href=\"{base}c/marvel-legends/\">مارفل ليجندز</a> و<a href=\"{base}c/collectors/\">قطع المقتنين</a>.</li><li><b>لمحبي التركيب:</b> <a href=\"{base}c/lego/\">ليغو</a>.</li><li><b>هدية سريعة:</b> <a href=\"{base}c/funko-pop/\">فانكو بوب</a>.</li><li><b>للأطفال:</b> <a href=\"{base}c/kids/\">تايتن هيرو والأقنعة</a>.</li></ul>",
            "faq": [
                ("ما هي ألعاب أفنجرز: دومزداي المتوفرة؟", "مجسمات مارفل ليجندز 6 إنش (دكتور دوم، لورد دوم، ثور، كابتن أمريكا، سايكلوبس، غامبيت، نايتكرولر، بيست)، ومجموعات ليغو (تمثال دكتور دوم 76345، كوين جت 76347، المعركة الملحمية 76348، برج الأفنجرز الجديد 76352، بريك هيدز 40880)، وفانكو بوب، ومجسمات تايتن هيرو، وأقنعة دكتور دوم."),
                ("هل ألعاب دومزداي في AATAD أصلية؟", "نعم، كلها منتجات أصلية مغلقة من المصنع من شركات مرخصة مثل هاسبرو وليغو وفانكو وماكفارلين تويز."),
                ("كيف أطلب ألعاب دومزداي؟", "أضف المنتجات إلى السلة واضغط «أرسل الطلب عبر واتساب»، ونؤكد لك التوفر والتوصيل وطرق الدفع قبل أي دفع."),
            ],
        },
        "en": {
            "name": "Avengers: Doomsday toys",
            "title": "Authentic Avengers: Doomsday Toys in Saudi Arabia & UAE — Marvel Legends, LEGO, Funko",
            "desc": "Every Avengers: Doomsday toy in one place: Marvel Legends, LEGO, Funko Pop!, Titan Hero and Doctor Doom masks. Genuine products delivered across Saudi Arabia and the UAE.",
            "answer": "AATAD's Avengers: Doomsday range has {n} genuine products from Hasbro, LEGO, Funko and McFarlane Toys: 6-inch Marvel Legends figures, five LEGO sets, Funko Pop!, Titan Hero figures for kids and Doctor Doom masks. We deliver to every Saudi city (free over SAR 750) and across the UAE.",
            "body": "<h2>What makes the Doomsday range special?</h2><p>The film brings the Avengers together with the X-Men and the Fantastic Four against Doctor Doom, so the range includes characters never sold together before: Magneto, Cyclops, Gambit, Nightcrawler and Beast alongside Thor, Captain America and Doom.</p><h2>How to choose</h2><ul><li><b>Display and collectors:</b> <a href=\"{base}c/marvel-legends/\">Marvel Legends</a> and <a href=\"{base}c/collectors/\">collector pieces</a>.</li><li><b>Builders:</b> <a href=\"{base}c/lego/\">LEGO</a>.</li><li><b>Quick gift:</b> <a href=\"{base}c/funko-pop/\">Funko Pop!</a>.</li><li><b>Kids:</b> <a href=\"{base}c/kids/\">Titan Hero and masks</a>.</li></ul>",
            "faq": [
                ("Which Avengers: Doomsday toys are available?", "6-inch Marvel Legends figures (Doctor Doom, Lord Doom, Thor, Captain America, Cyclops, Gambit, Nightcrawler, Beast), LEGO sets (Doctor Doom Bust 76345, Quinjet 76347, Epic Battle 76348, New Avengers Tower 76352, BrickHeadz 40880), Funko Pop!, Titan Hero figures and Doctor Doom masks."),
                ("Are AATAD's Doomsday toys genuine?", "Yes. All are factory-sealed products from licensed manufacturers such as Hasbro, LEGO, Funko and McFarlane Toys."),
                ("How do I order Doomsday toys?", "Add items to your cart and tap “Send order on WhatsApp”. We confirm stock, delivery and payment options before anything is charged."),
            ],
        },
    },
    {
        "slug": "doctor-doom", "match": {"hero": ["doom"]},
        "ar": {
            "name": "دكتور دوم",
            "title": "مجسمات وألعاب دكتور دوم الأصلية — أفنجرز: دومزداي | السعودية والإمارات",
            "desc": "كل منتجات دكتور دوم: مجسم مارفل ليجندز، لورد دوم، تمثال ليغو 76345، تمثال ماكفارلين، فانكو بوب، قناع دوم الإلكتروني ومجسمات للأطفال.",
            "answer": "دكتور دوم هو الشرير الرئيسي في أفنجرز: دومزداي، ويؤدي دوره روبرت داوني جونيور. لدينا {n} منتجاً لدوم: مجسمات مارفل ليجندز (دوم ولورد دوم)، تمثال ليغو 76345 للكبار، تمثال ماكفارلين بمقياس 1:10، فانكو بوب، أقنعة إلكترونية ومجسمات تايتن هيرو للأطفال.",
            "body": "<h2>أي نسخة من دوم تناسبك؟</h2><ul><li><b>للمقتنين:</b> مجسم مارفل ليجندز 6 إنش أو تمثال ماكفارلين مع مشهد العرض.</li><li><b>للتركيب والديكور:</b> <a href=\"{base}p/lego-76345/\">ليغو تمثال دكتور دوم 76345</a> (379 قطعة، 18+).</li><li><b>للأطفال:</b> <a href=\"{base}p/titan-doom/\">دوم تايتن هيرو 29 سم</a> أو <a href=\"{base}p/mask-fx/\">القناع الإلكتروني بالإضاءة والأصوات</a>.</li></ul><p>تعرف أكثر على الشخصية في <a href=\"{base}guide/who-is-doctor-doom/\">من هو دكتور دوم؟</a></p>",
            "faq": [
                ("من يلعب دور دكتور دوم في أفنجرز: دومزداي؟", "روبرت داوني جونيور، الذي اشتهر سابقاً بدور آيرون مان."),
                ("ما أفضل مجسم دكتور دوم للمقتنين؟", "مجسم دكتور دوم مارفل ليجندز 6 إنش للعرض المفصل، أو تمثال فيكتور فون دوم من ماكفارلين تويز بمقياس 1:10 كقطعة عرض أكبر."),
                ("هل يوجد دكتور دوم للأطفال؟", "نعم: مجسم دوم تايتن هيرو 29 سم، ومجسم دوم 25 سم بإضاءة، وقناع دوم الإلكتروني بالإضاءة والأصوات."),
            ],
        },
        "en": {
            "name": "Doctor Doom",
            "title": "Authentic Doctor Doom Figures & Toys — Avengers: Doomsday | Saudi Arabia & UAE",
            "desc": "Every Doctor Doom product: Marvel Legends, Lord Doom, LEGO bust 76345, McFarlane statue, Funko Pop!, the electronic Doom mask and kids' figures.",
            "answer": "Doctor Doom is the main villain of Avengers: Doomsday, played by Robert Downey Jr. We stock {n} Doom products: Marvel Legends figures (Doom and Lord Doom), the adult LEGO bust 76345, a 1:10 McFarlane statue, Funko Pop!, electronic masks and Titan Hero figures for kids.",
            "body": "<h2>Which Doom is right for you?</h2><ul><li><b>Collectors:</b> the 6-inch Marvel Legends figure or the McFarlane statue with display scene.</li><li><b>Build and display:</b> <a href=\"{base}p/lego-76345/\">LEGO Doctor Doom Bust 76345</a> (379 pieces, 18+).</li><li><b>Kids:</b> <a href=\"{base}p/titan-doom/\">Doom Titan Hero 29 cm</a> or the <a href=\"{base}p/mask-fx/\">light-and-sound electronic mask</a>.</li></ul><p>Learn more in <a href=\"{base}guide/who-is-doctor-doom/\">Who is Doctor Doom?</a></p>",
            "faq": [
                ("Who plays Doctor Doom in Avengers: Doomsday?", "Robert Downey Jr., previously known for playing Iron Man."),
                ("What is the best Doctor Doom figure for collectors?", "The 6-inch Marvel Legends Doctor Doom for detailed display, or McFarlane Toys' 1:10 Victor Von Doom statue for a bigger centrepiece."),
                ("Is there a Doctor Doom toy for kids?", "Yes: the 29 cm Titan Hero Doom, the 25 cm light-up Doom figure and the light-and-sound electronic Doom mask."),
            ],
        },
    },
    {
        "slug": "marvel-legends", "match": {"cat": ["legends"]},
        "ar": {
            "name": "مارفل ليجندز",
            "title": "مجسمات مارفل ليجندز 6 إنش الأصلية — أفنجرز: دومزداي | السعودية والإمارات",
            "desc": "مجسمات Hasbro Marvel Legends بمقاس 6 إنش من أفنجرز: دومزداي: دكتور دوم، لورد دوم، ثور، كابتن أمريكا، سايكلوبس، غامبيت، نايتكرولر وبيست.",
            "answer": "مارفل ليجندز سلسلة مجسمات من هاسبرو بمقاس 6 إنش (حوالي 15 سم) بمفاصل كاملة وأيادٍ وإكسسوارات بديلة، مصممة للعرض والمقتنين. لدينا {n} مجسمات من موجتي أفنجرز: دومزداي الأولى والثانية.",
            "body": "<h2>موجات دومزداي</h2><ul><li><b>الموجة الأولى:</b> دكتور دوم، ثور، كابتن أمريكا، سايكلوبس، غامبيت.</li><li><b>الموجة الثانية:</b> لورد دوم، نايتكرولر، بيست.</li></ul><h2>مارفل ليجندز أم تايتن هيرو؟</h2><p>مارفل ليجندز للعرض والتفاصيل، وتايتن هيرو (29–30 سم) للعب الأطفال. التفاصيل في <a href=\"{base}guide/marvel-legends-vs-titan-hero-vs-funko-vs-lego/\">دليل المقارنة</a>.</p>",
            "faq": [
                ("ما مقاس مجسمات مارفل ليجندز؟", "6 إنش، أي حوالي 15 سم للشخصية بالحجم البشري، بمقياس تقريبي 1:12."),
                ("هل مارفل ليجندز مناسبة للأطفال؟", "هي مصممة للمقتنين أساساً بسبب القطع الصغيرة والإكسسوارات. للأطفال الصغار نرشح مجسمات تايتن هيرو."),
            ],
        },
        "en": {
            "name": "Marvel Legends",
            "title": "Authentic Marvel Legends 6-inch Figures — Avengers: Doomsday | Saudi Arabia & UAE",
            "desc": "Hasbro Marvel Legends 6-inch Avengers: Doomsday figures: Doctor Doom, Lord Doom, Thor, Captain America, Cyclops, Gambit, Nightcrawler and Beast.",
            "answer": "Marvel Legends is Hasbro's 6-inch (about 15 cm) figure line, fully articulated with swap hands and accessories, designed for display and collectors. We stock {n} figures from Avengers: Doomsday waves 1 and 2.",
            "body": "<h2>Doomsday waves</h2><ul><li><b>Wave 1:</b> Doctor Doom, Thor, Captain America, Cyclops, Gambit.</li><li><b>Wave 2:</b> Lord Doom, Nightcrawler, Beast.</li></ul><h2>Marvel Legends or Titan Hero?</h2><p>Marvel Legends are for display and detail; Titan Hero (29–30 cm) are for kids' play. See the <a href=\"{base}guide/marvel-legends-vs-titan-hero-vs-funko-vs-lego/\">comparison guide</a>.</p>",
            "faq": [
                ("What size are Marvel Legends figures?", "6 inches, about 15 cm for a human-sized character, roughly 1:12 scale."),
                ("Are Marvel Legends suitable for kids?", "They are designed mainly for collectors because of small parts and accessories. For young kids we recommend Titan Hero figures."),
            ],
        },
    },
    {
        "slug": "lego", "match": {"cat": ["lego"]},
        "ar": {
            "name": "ليغو مارفل",
            "title": "ليغو مارفل وأفنجرز دومزداي الأصلي في السعودية — 76345، 76347، 76348، 76352",
            "desc": "مجموعات ليغو مارفل وأفنجرز: دومزداي الأصلية: تمثال دكتور دوم 76345، كوين جت 76347، برج الأفنجرز الجديد 76352، آيرون مان مارك 3 وبرج الأفنجرز 76269.",
            "answer": "لدينا {n} مجموعات ليغو مارفل أصلية، منها خمس مجموعات من أفنجرز: دومزداي: تمثال دكتور دوم 76345 (379 قطعة، 18+)، كوين جت 76347 (433 قطعة، 9+)، المعركة الملحمية 76348، برج الأفنجرز الجديد 76352 (954 قطعة، 12+) وبريك هيدز 40880.",
            "body": "<p>اقرأ <a href=\"{base}guide/avengers-doomsday-lego-sets/\">دليل مجموعات ليغو دومزداي</a> لمقارنة القطع والأعمار.</p>",
            "faq": [
                ("ما هي مجموعات ليغو أفنجرز: دومزداي؟", "76345 تمثال دكتور دوم، 76347 كوين جت، 76348 المعركة الملحمية، 76352 برج الأفنجرز الجديد، و40880 بريك هيدز أبطال وشرير."),
                ("ما أفضل ليغو مارفل للكبار؟", "تمثال دكتور دوم 76345 وآيرون مان مارك 3 إصدار المقتنين 76344 وبرج الأفنجرز 76269 لعشاق المجموعات الكبيرة."),
            ],
        },
        "en": {
            "name": "LEGO Marvel",
            "title": "Authentic LEGO Marvel & Avengers: Doomsday Sets in Saudi Arabia — 76345, 76347, 76348, 76352",
            "desc": "Genuine LEGO Marvel and Avengers: Doomsday sets: Doctor Doom Bust 76345, Quinjet 76347, New Avengers Tower 76352, Iron Man Mark 3 and Avengers Tower 76269.",
            "answer": "We stock {n} genuine LEGO Marvel sets, including five from Avengers: Doomsday: Doctor Doom Bust 76345 (379 pieces, 18+), Quinjet 76347 (433 pieces, 9+), Epic Battle 76348, New Avengers Tower 76352 (954 pieces, 12+) and BrickHeadz 40880.",
            "body": "<p>Read the <a href=\"{base}guide/avengers-doomsday-lego-sets/\">Doomsday LEGO sets guide</a> to compare pieces and ages.</p>",
            "faq": [
                ("What are the Avengers: Doomsday LEGO sets?", "76345 Doctor Doom Bust, 76347 Quinjet, 76348 Epic Battle, 76352 New Avengers Tower and 40880 BrickHeadz Heroes & Villain."),
                ("What is the best LEGO Marvel set for adults?", "The Doctor Doom Bust 76345, Iron Man Mark 3 Collector's Edition 76344 and, for big builds, Avengers Tower 76269."),
            ],
        },
    },
    {
        "slug": "funko-pop", "match": {"cat": ["funko"]},
        "ar": {
            "name": "فانكو بوب",
            "title": "فانكو بوب أفنجرز دومزداي ومارفل الأصلي — دكتور دوم، سنتينل جامبو، بيتي بوب",
            "desc": "فانكو بوب أفنجرز: دومزداي الأصلي: دكتور دوم 1636، دوم مع فرانكلين 1645، سنتينل جامبو 25 سم، ثور، ماغنيتو، سايكلوبس، غامبيت، بيتي بوب وعلب المفاجآت.",
            "answer": "لدينا {n} منتجاً من فانكو لأفنجرز: دومزداي: فانكو بوب فينيل (دكتور دوم 1636، دوم مع فرانكلين 1645، ثور، ماغنيتو، سايكلوبس، غامبيت، نايتكرولر، بيست، مستر فانتاستك)، سنتينل جامبو 25 سم، مجموعات بيتي بوب وعلب مفاجآت.",
            "body": "<p>فانكو بوب أسهل طريقة لبدء مجموعة مارفل وأنسب هدية سريعة. علب المفاجآت (Mystery) تضيف متعة الاكتشاف.</p>",
            "faq": [
                ("ما أرقام فانكو بوب أفنجرز: دومزداي؟", "من أبرزها: دكتور دوم 1636، ثور 1637، مستر فانتاستك 1639، ماغنيتو 1640، سايكلوبس 1641، نايتكرولر 1642، دوم مع فرانكلين 1645، بيست 1646، سنتينل جامبو 1675 وغامبيت 1676."),
                ("ما هو بيتي بوب؟", "نسخة مصغرة من فانكو بوب تأتي عادة مع مشهد أو مركبة، مثل لورد دوم وبرج دومشتات."),
            ],
        },
        "en": {
            "name": "Funko Pop!",
            "title": "Authentic Avengers: Doomsday & Marvel Funko Pop! — Doctor Doom, Jumbo Sentinel, Bitty Pop!",
            "desc": "Genuine Avengers: Doomsday Funko Pop!: Doctor Doom 1636, Doom with Franklin 1645, 25 cm Jumbo Sentinel, Thor, Magneto, Cyclops, Gambit, Bitty Pop! and mystery boxes.",
            "answer": "We stock {n} Avengers: Doomsday Funko products: Pop! vinyl (Doctor Doom 1636, Doom with Franklin 1645, Thor, Magneto, Cyclops, Gambit, Nightcrawler, Beast, Mister Fantastic), the 25 cm Jumbo Sentinel, Bitty Pop! sets and mystery boxes.",
            "body": "<p>Funko Pop! is the easiest way to start a Marvel collection and the best quick gift. Mystery boxes add the fun of the reveal.</p>",
            "faq": [
                ("What are the Avengers: Doomsday Funko Pop! numbers?", "Highlights: Doctor Doom 1636, Thor 1637, Mister Fantastic 1639, Magneto 1640, Cyclops 1641, Nightcrawler 1642, Doom with Franklin 1645, Beast 1646, Jumbo Sentinel 1675 and Gambit 1676."),
                ("What is a Bitty Pop!?", "A mini Funko Pop! that usually comes with a scene or vehicle, such as Lord Doom with Doomstadt Tower."),
            ],
        },
    },
    {
        "slug": "kids", "match": {"cat": ["kids", "roleplay"]},
        "ar": {
            "name": "ألعاب مارفل للأطفال",
            "title": "ألعاب مارفل وأفنجرز للأطفال — تايتن هيرو، أقنعة دكتور دوم، مطرقة ثور",
            "desc": "ألعاب مارفل للأطفال من 4 سنوات: مجسمات تايتن هيرو 30 سم، قناع دكتور دوم الإلكتروني، مطرقة ثور، مجسم دوم بإضاءة ومجموعة الثلاثة مجسمات.",
            "answer": "أفضل ألعاب مارفل للأطفال هي مجسمات تايتن هيرو (29–30 سم، لعمر 4 سنوات فأكثر) لأنها كبيرة ومتينة، وألعاب لعب الأدوار مثل قناع دكتور دوم الإلكتروني ومطرقة ثور. لدينا {n} منتجاً مناسباً للأطفال.",
            "body": "<h2>هدية حسب العمر</h2><ul><li><b>4 سنوات فأكثر:</b> تايتن هيرو (آيرون مان، كابتن أمريكا، ثور، دوم، الشعلة البشرية).</li><li><b>5 سنوات فأكثر:</b> <a href=\"{base}p/thor-hammer/\">مطرقة ثور</a>.</li><li><b>لعشاق دوم:</b> <a href=\"{base}p/mask-fx/\">القناع الإلكتروني</a> أو <a href=\"{base}p/doom-25/\">دوم 25 سم بإضاءة</a>.</li></ul>",
            "faq": [
                ("ما أفضل لعبة مارفل لطفل عمره 5 سنوات؟", "مجسم تايتن هيرو 30 سم لبطله المفضل، أو مطرقة ثور، أو قناع دكتور دوم الإلكتروني."),
                ("ما الفرق بين تايتن هيرو ومارفل ليجندز؟", "تايتن هيرو أكبر (29–30 سم) وأبسط وأمتن للعب، ومارفل ليجندز أصغر (15 سم) ومفصلة للعرض والمقتنين."),
            ],
        },
        "en": {
            "name": "Marvel toys for kids",
            "title": "Marvel & Avengers Toys for Kids — Titan Hero, Doctor Doom Masks, Thor Hammer",
            "desc": "Marvel toys for kids aged 4+: 30 cm Titan Hero figures, the electronic Doctor Doom mask, Thor's hammer, a light-up Doom figure and a 3-figure pack.",
            "answer": "The best Marvel toys for kids are Titan Hero figures (29–30 cm, ages 4+) because they're big and sturdy, plus role-play toys like the electronic Doctor Doom mask and Thor's hammer. We stock {n} kid-friendly products.",
            "body": "<h2>Gift by age</h2><ul><li><b>4+:</b> Titan Hero (Iron Man, Captain America, Thor, Doom, Human Torch).</li><li><b>5+:</b> <a href=\"{base}p/thor-hammer/\">Thor Battle Hammer</a>.</li><li><b>Doom fans:</b> the <a href=\"{base}p/mask-fx/\">electronic mask</a> or the <a href=\"{base}p/doom-25/\">25 cm light-up Doom</a>.</li></ul>",
            "faq": [
                ("What is the best Marvel toy for a 5-year-old?", "A 30 cm Titan Hero figure of their favourite hero, Thor's Battle Hammer, or the electronic Doctor Doom mask."),
                ("What is the difference between Titan Hero and Marvel Legends?", "Titan Hero figures are bigger (29–30 cm), simpler and sturdier for play; Marvel Legends are smaller (15 cm) and articulated for display."),
            ],
        },
    },
    {
        "slug": "x-men", "match": {"hero": ["xmen"]},
        "ar": {
            "name": "إكس-مين",
            "title": "مجسمات إكس-مين من أفنجرز: دومزداي — سايكلوبس، غامبيت، نايتكرولر، بيست، ماغنيتو",
            "desc": "الإكس-مين في أفنجرز: دومزداي: مجسمات مارفل ليجندز لسايكلوبس وغامبيت ونايتكرولر وبيست، وفانكو بوب ماغنيتو وسنتينل جامبو.",
            "answer": "أفنجرز: دومزداي أول فيلم يجمع الإكس-مين بالأفنجرز، ولهذا تضم تشكيلته {n} منتجاً للإكس-مين: مارفل ليجندز سايكلوبس وغامبيت ونايتكرولر وبيست، وفانكو بوب ماغنيتو وسايكلوبس وغامبيت، وسنتينل جامبو.",
            "body": "", "faq": [("هل الإكس-مين في أفنجرز: دومزداي؟", "نعم، تضم تشكيلة الألعاب الرسمية سايكلوبس وغامبيت ونايتكرولر وبيست وماغنيتو، مما يعكس ظهورهم في الفيلم.")],
        },
        "en": {
            "name": "X-Men",
            "title": "X-Men Figures from Avengers: Doomsday — Cyclops, Gambit, Nightcrawler, Beast, Magneto",
            "desc": "The X-Men in Avengers: Doomsday: Marvel Legends Cyclops, Gambit, Nightcrawler and Beast, plus Funko Pop! Magneto and the Jumbo Sentinel.",
            "answer": "Avengers: Doomsday is the first film to unite the X-Men with the Avengers, so its range includes {n} X-Men products: Marvel Legends Cyclops, Gambit, Nightcrawler and Beast, Funko Pop! Magneto, Cyclops and Gambit, and the Jumbo Sentinel.",
            "body": "", "faq": [("Are the X-Men in Avengers: Doomsday?", "Yes. The official toy range includes Cyclops, Gambit, Nightcrawler, Beast and Magneto, reflecting their role in the film.")],
        },
    },
    {
        "slug": "iron-man", "match": {"hero": ["ironman"]},
        "ar": {
            "name": "آيرون مان",
            "title": "ألعاب ومجسمات آيرون مان الأصلية — ليغو مارك 3، هالكباستر، تايتن هيرو",
            "desc": "منتجات آيرون مان: ليغو آيرون مان مارك 3 إصدار المقتنين 76344، تمثال MK4 76327، هالكباستر ضد هالك 76343، برج الأفنجرز 76269، مجسم مارك 85 وتايتن هيرو.",
            "answer": "لدينا {n} منتجات آيرون مان: ليغو مارك 3 إصدار المقتنين 76344، تمثال MK4 النصفي 76327، المعركة الملحمية هالكباستر ضد هالك 76343، برج الأفنجرز 76269، مجسم تركيب مارك 85 من بلوكيز، ومجسم تايتن هيرو 30 سم للأطفال.",
            "body": "", "faq": [("ما أفضل هدية آيرون مان للكبار؟", "ليغو آيرون مان مارك 3 إصدار المقتنين 76344 أو تمثال MK4 النصفي 76327.")],
        },
        "en": {
            "name": "Iron Man",
            "title": "Authentic Iron Man Toys & Figures — LEGO Mark 3, Hulkbuster, Titan Hero",
            "desc": "Iron Man products: LEGO Iron Man Mark 3 Collector's Edition 76344, MK4 Bust 76327, Hulkbuster vs. Hulk 76343, Avengers Tower 76269, Mark 85 model kit and Titan Hero.",
            "answer": "We stock {n} Iron Man products: LEGO Mark 3 Collector's Edition 76344, MK4 Bust 76327, Epic Battle Hulkbuster vs. Hulk 76343, Avengers Tower 76269, the Blokees Mark 85 model kit and a 30 cm Titan Hero figure for kids.",
            "body": "", "faq": [("What is the best Iron Man gift for adults?", "The LEGO Iron Man Mark 3 Collector's Edition 76344 or the MK4 Bust 76327.")],
        },
    },
    {
        "slug": "collectors", "match": {"slugs": ["doom-statue", "lego-76345", "lego-76344", "lego-76327", "lego-76269", "ml-doom", "ml-lorddoom", "pop-1675", "blokees-mk85"]},
        "ar": {
            "name": "قطع المقتنين",
            "title": "هدايا مارفل فاخرة للكبار والمقتنين — تماثيل، ليغو للكبار، مارفل ليجندز",
            "desc": "قطع عرض فاخرة لعشاق مارفل: تمثال فيكتور فون دوم من ماكفارلين، ليغو تمثال دوم 76345، آيرون مان مارك 3، برج الأفنجرز 76269 وسنتينل جامبو.",
            "answer": "أفضل قطع مارفل للمقتنين عندنا: تمثال فيكتور فون دوم من ماكفارلين تويز بمقياس 1:10، ليغو تمثال دكتور دوم 76345 (18+)، ليغو آيرون مان مارك 3 إصدار المقتنين 76344، برج الأفنجرز 76269، ومجسمات مارفل ليجندز لدوم ولورد دوم.",
            "body": "<p>قطع مثالية للمكتب والمجلس وغرفة الألعاب، وهدايا مميزة للمناسبات.</p>", "faq": [("ما أفخم هدية مارفل لمحب بالغ؟", "برج الأفنجرز ليغو 76269 كأكبر مجموعة، أو تمثال فيكتور فون دوم من ماكفارلين تويز كقطعة عرض مميزة.")],
        },
        "en": {
            "name": "Collector pieces",
            "title": "Premium Marvel Gifts for Adults & Collectors — Statues, Adult LEGO, Marvel Legends",
            "desc": "Premium display pieces: McFarlane Victor Von Doom statue, LEGO Doom Bust 76345, Iron Man Mark 3, Avengers Tower 76269 and the Jumbo Sentinel.",
            "answer": "Our best collector pieces: McFarlane Toys' 1:10 Victor Von Doom statue, the LEGO Doctor Doom Bust 76345 (18+), LEGO Iron Man Mark 3 Collector's Edition 76344, Avengers Tower 76269 and the Marvel Legends Doom and Lord Doom figures.",
            "body": "<p>Ideal for the office, majlis or game room, and standout gifts.</p>", "faq": [("What is the most premium Marvel gift for an adult fan?", "LEGO Avengers Tower 76269 as the biggest build, or McFarlane Toys' Victor Von Doom statue as a display centrepiece.")],
        },
    },
]

# ------------------------------------------------------------------ guides
GUIDES = [
    {
        "slug": "avengers-doomsday-release-date-saudi-arabia-uae",
        "products": ["ml-doom", "lego-76345", "pop-1636", "mask-fx"],
        "ar": {
            "title": "موعد عرض أفنجرز دومزداي في السعودية والإمارات 2026 — التاريخ والصالات",
            "desc": "متى يعرض فيلم Avengers: Doomsday في السعودية ودبي؟ يعرض 16 ديسمبر 2026 قبل أمريكا بيومين. الصالات، صيغ IMAX وScreenX، الأبطال وما تشاهده قبل الفيلم.",
            "h1": "موعد عرض أفنجرز: دومزداي في السعودية والإمارات",
            "answer": "يُعرض فيلم أفنجرز: دومزداي في صالات السعودية والإمارات يوم الأربعاء 16 ديسمبر 2026، قبل عرضه في الولايات المتحدة يوم 18 ديسمبر بيومين، حسب قوائم VOX Cinemas التي نقلتها خليج تايمز.",
            "body": """<h2>جدول سريع</h2><table><thead><tr><th>الدولة</th><th>الموعد</th><th>صالات</th></tr></thead><tbody>
<tr><td>السعودية</td><td>16 ديسمبر 2026</td><td>VOX، Muvi، AMC، Reel</td></tr><tr><td>الإمارات</td><td>16 ديسمبر 2026</td><td>VOX، Reel، Novo</td></tr><tr><td>الولايات المتحدة</td><td>18 ديسمبر 2026</td><td>—</td></tr></tbody></table>
<p class="src">المصدر: <a href="https://www.khaleejtimes.com/lifestyle/avengers-doomsday-uae-early-release-december-2026" rel="noopener" target="_blank">خليج تايمز</a> نقلاً عن VOX Cinemas. تأكد من مواعيد العروض في تطبيق صالتك.</p>
<h2>أين أشاهده بصيغة ScreenX في السعودية؟</h2><p>توفر صالات Muvi صيغة ScreenX في عزيز مول بجدة، وفي النخيل مول وحياة مول وبارك أفنيو بالرياض.</p>
<h2>من الشرير ومن الأبطال؟</h2><p>الشرير هو <a href="{base}c/doctor-doom/">دكتور دوم</a> بأداء روبرت داوني جونيور، والإخراج للأخوين روسو. يجمع الفيلم الأفنجرز مع الإكس-مين والأربعة الخارقين.</p>
<h2>كيف تستعد؟</h2><ul><li>راجع <a href="{base}guide/mcu-watch-order-before-avengers-doomsday/">ترتيب أفلام مارفل قبل دومزداي</a>.</li><li>احجز عروض IMAX وScreenX مبكراً لأنها تمتلئ أولاً.</li><li>جهز <a href="{base}c/avengers-doomsday/">ألعاب دومزداي</a> قبل العرض، فالطلب يرتفع في أسبوع الفيلم.</li></ul>""",
            "faq": [("متى يعرض أفنجرز دومزداي في السعودية؟", "يوم 16 ديسمبر 2026 حسب قوائم الصالات، قبل الولايات المتحدة بيومين."),
                    ("متى يعرض أفنجرز دومزداي في دبي والإمارات؟", "يوم 16 ديسمبر 2026 في صالات VOX وغيرها."),
                    ("من يلعب دور دكتور دوم؟", "روبرت داوني جونيور.")],
        },
        "en": {
            "title": "Avengers: Doomsday Release Date in Saudi Arabia & UAE (2026) — Date and Cinemas",
            "desc": "When does Avengers: Doomsday release in Saudi Arabia and Dubai? 16 December 2026, two days before the US. Cinemas, IMAX and ScreenX, cast and what to watch first.",
            "h1": "Avengers: Doomsday Release Date in Saudi Arabia & the UAE",
            "answer": "Avengers: Doomsday opens in Saudi Arabia and UAE cinemas on Wednesday 16 December 2026, two days before the US release on 18 December, according to VOX Cinemas listings reported by Khaleej Times.",
            "body": """<h2>Quick table</h2><table><thead><tr><th>Country</th><th>Date</th><th>Cinemas</th></tr></thead><tbody>
<tr><td>Saudi Arabia</td><td>16 Dec 2026</td><td>VOX, Muvi, AMC, Reel</td></tr><tr><td>UAE</td><td>16 Dec 2026</td><td>VOX, Reel, Novo</td></tr><tr><td>United States</td><td>18 Dec 2026</td><td>—</td></tr></tbody></table>
<p class="src">Source: <a href="https://www.khaleejtimes.com/lifestyle/avengers-doomsday-uae-early-release-december-2026" rel="noopener" target="_blank">Khaleej Times</a>, citing VOX Cinemas. Confirm showtimes in your cinema's app.</p>
<h2>Where can I watch it in ScreenX in Saudi Arabia?</h2><p>Muvi offers ScreenX at Aziz Mall in Jeddah and at Nakheel Mall, Hayat Mall and Park Avenue in Riyadh.</p>
<h2>Who is the villain?</h2><p>The villain is <a href="{base}c/doctor-doom/">Doctor Doom</a>, played by Robert Downey Jr., with the Russo brothers directing. The film unites the Avengers with the X-Men and the Fantastic Four.</p>
<h2>How to get ready</h2><ul><li>Check the <a href="{base}guide/mcu-watch-order-before-avengers-doomsday/">MCU watch order before Doomsday</a>.</li><li>Book IMAX and ScreenX early; they fill first.</li><li>Get your <a href="{base}c/avengers-doomsday/">Doomsday toys</a> before release week, when demand peaks.</li></ul>""",
            "faq": [("When is Avengers: Doomsday released in Saudi Arabia?", "16 December 2026 per cinema listings, two days before the US."),
                    ("When is Avengers: Doomsday released in Dubai and the UAE?", "16 December 2026 at VOX and other cinemas."),
                    ("Who plays Doctor Doom?", "Robert Downey Jr.")],
        },
    },
    {
        "slug": "mcu-watch-order-before-avengers-doomsday",
        "products": ["ml-cap", "ml-thor", "pop-1639", "titan-torch"],
        "ar": {
            "title": "ترتيب أفلام مارفل قبل أفنجرز دومزداي — قائمة المشاهدة الأساسية 2026",
            "desc": "وش أشوف قبل Avengers: Doomsday؟ قائمة من 7 أعمال بالترتيب، وإضافات مقترحة تشمل Deadpool & Wolverine وFantastic Four وThunderbolts.",
            "h1": "ترتيب مشاهدة أفلام مارفل قبل أفنجرز: دومزداي",
            "answer": "إذا وقتك ضيق شاهد سبعة أعمال بالترتيب: Avengers: Endgame، ثم مسلسل Loki، ثم Doctor Strange in the Multiverse of Madness، ثم Deadpool & Wolverine، ثم Captain America: Brave New World، ثم Thunderbolts*، ثم The Fantastic Four: First Steps.",
            "body": """<h2>القائمة الأساسية</h2><ol><li><b>Avengers: Endgame</b> (2019) — نهاية ملحمة إنفينيتي.</li><li><b>Loki</b> (الموسمان 1–2) — أساس الأكوان المتعددة.</li><li><b>Doctor Strange in the Multiverse of Madness</b> (2022).</li><li><b>Deadpool &amp; Wolverine</b> (2024) — عودة شخصيات إكس-مين قديمة منها غامبيت.</li><li><b>Captain America: Brave New World</b> (2025) — سام ويلسون قائداً.</li><li><b>Thunderbolts*</b> (2025).</li><li><b>The Fantastic Four: First Steps</b> (2025) — العائلة الأكثر ارتباطاً بدكتور دوم.</li></ol>
<h2>إضافات مقترحة</h2><ul><li>Spider-Man: No Way Home (2021).</li><li>X-Men (2000) وX2 (2003) لفهم ماغنيتو وسايكلوبس ونايتكرولر.</li></ul>
<p>بعدها تعرف على <a href="{base}guide/who-is-doctor-doom/">من هو دكتور دوم</a> وتسوق <a href="{base}c/x-men/">مجسمات الإكس-مين</a> و<a href="{base}c/avengers-doomsday/">تشكيلة دومزداي</a>.</p>""",
            "faq": [("هل يجب مشاهدة كل أفلام مارفل قبل دومزداي؟", "لا، سبعة أعمال أساسية تكفي لفهم القصة."),
                    ("ما أهم فيلم قبل دومزداي؟", "Avengers: Endgame ثم The Fantastic Four: First Steps لارتباطه بدكتور دوم.")],
        },
        "en": {
            "title": "MCU Watch Order Before Avengers: Doomsday — The Essential List (2026)",
            "desc": "What to watch before Avengers: Doomsday? Seven essential titles in order, plus suggested extras including Deadpool & Wolverine, Fantastic Four and Thunderbolts*.",
            "h1": "MCU Watch Order Before Avengers: Doomsday",
            "answer": "Short on time? Watch seven titles in order: Avengers: Endgame, the Loki series, Doctor Strange in the Multiverse of Madness, Deadpool & Wolverine, Captain America: Brave New World, Thunderbolts*, and The Fantastic Four: First Steps.",
            "body": """<h2>The essential list</h2><ol><li><b>Avengers: Endgame</b> (2019) — end of the Infinity Saga.</li><li><b>Loki</b> (seasons 1–2) — the multiverse foundation.</li><li><b>Doctor Strange in the Multiverse of Madness</b> (2022).</li><li><b>Deadpool &amp; Wolverine</b> (2024) — legacy X-Men return, including Gambit.</li><li><b>Captain America: Brave New World</b> (2025) — Sam Wilson leads.</li><li><b>Thunderbolts*</b> (2025).</li><li><b>The Fantastic Four: First Steps</b> (2025) — the family most tied to Doctor Doom.</li></ol>
<h2>Suggested extras</h2><ul><li>Spider-Man: No Way Home (2021).</li><li>X-Men (2000) and X2 (2003) for Magneto, Cyclops and Nightcrawler.</li></ul>
<p>Then read <a href="{base}guide/who-is-doctor-doom/">who Doctor Doom is</a> and shop <a href="{base}c/x-men/">X-Men figures</a> and the <a href="{base}c/avengers-doomsday/">Doomsday range</a>.</p>""",
            "faq": [("Do I need to watch every Marvel film before Doomsday?", "No, seven essential titles are enough to follow the story."),
                    ("What is the most important film to watch before Doomsday?", "Avengers: Endgame, then The Fantastic Four: First Steps for its link to Doctor Doom.")],
        },
    },
    {
        "slug": "who-is-doctor-doom",
        "products": ["ml-doom", "ml-lorddoom", "doom-statue", "lego-76345"],
        "ar": {
            "title": "من هو دكتور دوم؟ شرير أفنجرز دومزداي بأداء روبرت داوني جونيور",
            "desc": "من هو دكتور دوم (فيكتور فون دوم)؟ حاكم لاتفيريا وعدو الأربعة الخارقين، وشرير Avengers: Doomsday بأداء روبرت داوني جونيور. القصة والقدرات وأشهر مجسماته.",
            "h1": "من هو دكتور دوم؟",
            "answer": "دكتور دوم (فيكتور فون دوم) عبقري علمي وساحر وحاكم دولة لاتفيريا الخيالية في قصص مارفل، والعدو الأكبر للأربعة الخارقين. هو الشرير الرئيسي في فيلم أفنجرز: دومزداي (2026) ويؤدي دوره روبرت داوني جونيور.",
            "body": """<h2>ما قدرات دكتور دوم؟</h2><ul><li>ذكاء علمي يضاهي ريد ريتشاردز (مستر فانتاستك).</li><li>إتقان السحر.</li><li>درع متطور يمنحه القوة والطيران والحماية.</li><li>عقلية قائد وحاكم دولة.</li></ul>
<h2>لماذا روبرت داوني جونيور؟</h2><p>عودة داوني جونيور إلى مارفل بعد دوره الشهير كآيرون مان، لكن هذه المرة كشرير، من أكثر أخبار الفيلم إثارة للجمهور.</p>
<h2>ما «لورد دوم»؟</h2><p>تصميم بديل لدوم بطابع ملكي يظهر في تشكيلة الألعاب، منها <a href="{base}p/ml-lorddoom/">مجسم لورد دوم مارفل ليجندز</a> و<a href="{base}p/bitty-lorddoom/">بيتي بوب لورد دوم</a>.</p>
<p>كل منتجات الشخصية في <a href="{base}c/doctor-doom/">صفحة دكتور دوم</a>.</p>""",
            "faq": [("ما اسم دكتور دوم الحقيقي؟", "فيكتور فون دوم."), ("من أين دكتور دوم؟", "من دولة لاتفيريا الخيالية في أوروبا الشرقية ضمن عالم مارفل."), ("هل دكتور دوم هو آيرون مان؟", "لا، هما شخصيتان مختلفتان، لكن روبرت داوني جونيور الذي لعب آيرون مان يؤدي دور دوم في دومزداي.")],
        },
        "en": {
            "title": "Who Is Doctor Doom? The Avengers: Doomsday Villain Played by Robert Downey Jr.",
            "desc": "Who is Doctor Doom (Victor Von Doom)? Ruler of Latveria, the Fantastic Four's nemesis and the villain of Avengers: Doomsday, played by Robert Downey Jr. Story, powers and best figures.",
            "h1": "Who Is Doctor Doom?",
            "answer": "Doctor Doom (Victor Von Doom) is a scientific genius, sorcerer and ruler of the fictional nation of Latveria in Marvel stories, and the Fantastic Four's greatest enemy. He is the main villain of Avengers: Doomsday (2026), played by Robert Downey Jr.",
            "body": """<h2>What are Doctor Doom's powers?</h2><ul><li>Scientific genius rivalling Reed Richards (Mister Fantastic).</li><li>Mastery of sorcery.</li><li>Advanced armour for strength, flight and protection.</li><li>The mind of a ruler and strategist.</li></ul>
<h2>Why Robert Downey Jr.?</h2><p>His return to Marvel after his famous Iron Man role — this time as a villain — is one of the film's biggest talking points.</p>
<h2>What is “Lord Doom”?</h2><p>A regal alternate Doom design in the toy range, including the <a href="{base}p/ml-lorddoom/">Marvel Legends Lord Doom</a> and the <a href="{base}p/bitty-lorddoom/">Lord Doom Bitty Pop!</a>.</p>
<p>See every product on the <a href="{base}c/doctor-doom/">Doctor Doom page</a>.</p>""",
            "faq": [("What is Doctor Doom's real name?", "Victor Von Doom."), ("Where is Doctor Doom from?", "The fictional Eastern European nation of Latveria in the Marvel universe."), ("Is Doctor Doom Iron Man?", "No, they are different characters, but Robert Downey Jr., who played Iron Man, plays Doom in Doomsday.")],
        },
    },
    {
        "slug": "avengers-doomsday-lego-sets",
        "products": ["lego-76345", "lego-76347", "lego-76348", "lego-76352", "lego-40880"],
        "ar": {
            "title": "مجموعات ليغو أفنجرز دومزداي — 76345، 76347، 76348، 76352، 40880 (دليل كامل)",
            "desc": "كل مجموعات ليغو Avengers: Doomsday: تمثال دكتور دوم 76345 (379 قطعة)، كوين جت 76347 (433 قطعة)، برج الأفنجرز الجديد 76352 (954 قطعة)، المعركة الملحمية 76348 وبريك هيدز 40880.",
            "h1": "مجموعات ليغو أفنجرز: دومزداي",
            "answer": "هناك خمس مجموعات ليغو لأفنجرز: دومزداي: تمثال دكتور دوم 76345 (379 قطعة، 18+)، كوين جت 76347 (433 قطعة، 9+)، المعركة الملحمية 76348، برج الأفنجرز الجديد 76352 (954 قطعة، 12+) وبريك هيدز أبطال وشرير 40880.",
            "body": """<table><thead><tr><th>الرقم</th><th>المجموعة</th><th>القطع</th><th>العمر</th></tr></thead><tbody>
<tr><td>76345</td><td><a href="{base}p/lego-76345/">تمثال دكتور دوم</a></td><td>379</td><td>18+</td></tr>
<tr><td>76347</td><td><a href="{base}p/lego-76347/">كوين جت</a></td><td>433</td><td>9+</td></tr>
<tr><td>76348</td><td><a href="{base}p/lego-76348/">المعركة الملحمية</a></td><td>—</td><td>—</td></tr>
<tr><td>76352</td><td><a href="{base}p/lego-76352/">برج الأفنجرز الجديد</a></td><td>954</td><td>12+</td></tr>
<tr><td>40880</td><td><a href="{base}p/lego-40880/">بريك هيدز أبطال وشرير</a></td><td>—</td><td>—</td></tr></tbody></table>
<h2>أي مجموعة أختار؟</h2><ul><li><b>للكبار والديكور:</b> تمثال دكتور دوم 76345.</li><li><b>للأطفال 9+:</b> كوين جت 76347.</li><li><b>أكبر تجربة:</b> برج الأفنجرز الجديد 76352.</li><li><b>هدية صغيرة:</b> بريك هيدز 40880.</li></ul><p>كل مجموعات ليغو في <a href="{base}c/lego/">صفحة ليغو مارفل</a>.</p>""",
            "faq": [("كم عدد قطع ليغو برج الأفنجرز الجديد 76352؟", "954 قطعة، لعمر 12 سنة فأكثر."), ("كم عدد قطع ليغو تمثال دكتور دوم 76345؟", "379 قطعة، للكبار 18+."), ("ما أفضل ليغو دومزداي للأطفال؟", "كوين جت 76347 (433 قطعة، 9+).")],
        },
        "en": {
            "title": "Avengers: Doomsday LEGO Sets — 76345, 76347, 76348, 76352, 40880 (Full Guide)",
            "desc": "Every Avengers: Doomsday LEGO set: Doctor Doom Bust 76345 (379 pcs), Quinjet 76347 (433 pcs), New Avengers Tower 76352 (954 pcs), Epic Battle 76348 and BrickHeadz 40880.",
            "h1": "Avengers: Doomsday LEGO Sets",
            "answer": "There are five Avengers: Doomsday LEGO sets: Doctor Doom Bust 76345 (379 pieces, 18+), Quinjet 76347 (433 pieces, 9+), Epic Battle 76348, New Avengers Tower 76352 (954 pieces, 12+) and BrickHeadz Heroes & Villain 40880.",
            "body": """<table><thead><tr><th>Set</th><th>Name</th><th>Pieces</th><th>Age</th></tr></thead><tbody>
<tr><td>76345</td><td><a href="{base}p/lego-76345/">Doctor Doom Bust</a></td><td>379</td><td>18+</td></tr>
<tr><td>76347</td><td><a href="{base}p/lego-76347/">Quinjet</a></td><td>433</td><td>9+</td></tr>
<tr><td>76348</td><td><a href="{base}p/lego-76348/">Epic Battle</a></td><td>—</td><td>—</td></tr>
<tr><td>76352</td><td><a href="{base}p/lego-76352/">New Avengers Tower</a></td><td>954</td><td>12+</td></tr>
<tr><td>40880</td><td><a href="{base}p/lego-40880/">BrickHeadz Heroes &amp; Villain</a></td><td>—</td><td>—</td></tr></tbody></table>
<h2>Which set should I pick?</h2><ul><li><b>Adults and display:</b> Doctor Doom Bust 76345.</li><li><b>Kids 9+:</b> Quinjet 76347.</li><li><b>Biggest build:</b> New Avengers Tower 76352.</li><li><b>Small gift:</b> BrickHeadz 40880.</li></ul><p>All sets on the <a href="{base}c/lego/">LEGO Marvel page</a>.</p>""",
            "faq": [("How many pieces is LEGO New Avengers Tower 76352?", "954 pieces, ages 12+."), ("How many pieces is the LEGO Doctor Doom Bust 76345?", "379 pieces, for adults 18+."), ("What is the best Doomsday LEGO set for kids?", "The Quinjet 76347 (433 pieces, 9+).")],
        },
    },
    {
        "slug": "marvel-legends-vs-titan-hero-vs-funko-vs-lego",
        "products": ["ml-doom", "titan-doom", "pop-1636", "lego-76345"],
        "ar": {
            "title": "مارفل ليجندز أم تايتن هيرو أم فانكو بوب أم ليغو؟ أيهم أفضل لك",
            "desc": "الفرق بين Marvel Legends وTitan Hero وFunko Pop وLEGO: الحجم، العمر، الاستخدام، وأفضل اختيار للعرض أو اللعب أو الهدية.",
            "h1": "مارفل ليجندز أم تايتن هيرو أم فانكو بوب أم ليغو؟",
            "answer": "اختر مارفل ليجندز (15 سم، مفصلة) للعرض والمقتنين، وتايتن هيرو (29–30 سم، متين) لأطفال 4 سنوات فأكثر، وفانكو بوب لمجموعة لطيفة وهدية سريعة، وليغو إذا كانت متعة التركيب هي الهدف.",
            "body": """<table><thead><tr><th>السلسلة</th><th>الحجم</th><th>الأفضل لـ</th><th>العمر</th></tr></thead><tbody>
<tr><td><a href="{base}c/marvel-legends/">مارفل ليجندز</a></td><td>15 سم</td><td>العرض والتفاصيل</td><td>المقتنون</td></tr>
<tr><td><a href="{base}c/kids/">تايتن هيرو</a></td><td>29–30 سم</td><td>لعب الأطفال</td><td>4+</td></tr>
<tr><td><a href="{base}c/funko-pop/">فانكو بوب</a></td><td>حوالي 10 سم (جامبو 25 سم)</td><td>المجموعات والهدايا</td><td>الجميع</td></tr>
<tr><td><a href="{base}c/lego/">ليغو</a></td><td>حسب المجموعة</td><td>التركيب والديكور</td><td>9+ إلى 18+</td></tr></tbody></table>
<h2>مثال: دكتور دوم بأربع طرق</h2><p>نفس الشخصية متوفرة كمجسم مارفل ليجندز، وتايتن هيرو 29 سم، وفانكو بوب 1636، وتمثال ليغو 76345 — اختر حسب من سيستخدمها وأين ستُعرض.</p>""",
            "faq": [("ما الفرق بين مارفل ليجندز وتايتن هيرو؟", "مارفل ليجندز 15 سم بمفاصل كثيرة للعرض، وتايتن هيرو 29–30 سم أبسط وأمتن للعب الأطفال."), ("أيهم أفضل كهدية لطفل؟", "تايتن هيرو للأعمار 4+، أو ليغو كوين جت 76347 للأعمار 9+.")],
        },
        "en": {
            "title": "Marvel Legends vs Titan Hero vs Funko Pop! vs LEGO — Which Is Right for You?",
            "desc": "The difference between Marvel Legends, Titan Hero, Funko Pop! and LEGO: size, age, use, and the best pick for display, play or gifting.",
            "h1": "Marvel Legends vs Titan Hero vs Funko Pop! vs LEGO",
            "answer": "Pick Marvel Legends (15 cm, articulated) for display and collectors, Titan Hero (29–30 cm, sturdy) for kids 4+, Funko Pop! for a fun collection or quick gift, and LEGO when building is the point.",
            "body": """<table><thead><tr><th>Line</th><th>Size</th><th>Best for</th><th>Age</th></tr></thead><tbody>
<tr><td><a href="{base}c/marvel-legends/">Marvel Legends</a></td><td>15 cm</td><td>Display and detail</td><td>Collectors</td></tr>
<tr><td><a href="{base}c/kids/">Titan Hero</a></td><td>29–30 cm</td><td>Kids' play</td><td>4+</td></tr>
<tr><td><a href="{base}c/funko-pop/">Funko Pop!</a></td><td>About 10 cm (Jumbo 25 cm)</td><td>Collections and gifts</td><td>All</td></tr>
<tr><td><a href="{base}c/lego/">LEGO</a></td><td>Varies</td><td>Building and décor</td><td>9+ to 18+</td></tr></tbody></table>
<h2>Example: Doctor Doom four ways</h2><p>The same character comes as a Marvel Legends figure, a 29 cm Titan Hero, Funko Pop! 1636 and the LEGO bust 76345 — choose by who will use it and where it will sit.</p>""",
            "faq": [("What's the difference between Marvel Legends and Titan Hero?", "Marvel Legends are 15 cm with lots of articulation for display; Titan Hero are 29–30 cm, simpler and sturdier for kids."), ("Which is best as a gift for a child?", "Titan Hero for ages 4+, or the LEGO Quinjet 76347 for ages 9+.")],
        },
    },
    {
        "slug": "how-to-spot-fake-marvel-toys",
        "products": ["ml-doom", "pop-1636", "lego-76352", "doom-statue"],
        "ar": {
            "title": "كيف تعرف أن مجسم مارفل أصلي أو تقليد؟ 7 علامات قبل الشراء",
            "desc": "دليل كشف مجسمات مارفل ليجندز وفانكو بوب وليغو المقلدة في السعودية والإمارات: العلبة، الطباعة، الباركود، الطلاء، السعر والبائع.",
            "h1": "كيف تعرف أن مجسم مارفل أصلي؟",
            "answer": "المنتج الأصلي يأتي في علبة مغلقة من المصنع بطباعة حادة، وعليها شعار الشركة (Hasbro أو LEGO أو Funko) ونص حقوق الملكية والباركود، وطلاؤه نظيف ومتناسق، وسعره قريب من سعر السوق. الطباعة الباهتة والأخطاء الإملائية والسعر المنخفض جداً علامات تقليد.",
            "body": """<h2>7 علامات</h2><ol><li><b>العلبة مغلقة من المصنع</b> بدون إعادة تغليف.</li><li><b>جودة الطباعة:</b> ألوان حادة بلا ضبابية.</li><li><b>الشعار وحقوق الملكية</b> وبلد الصنع.</li><li><b>الباركود ورقم المنتج</b> (رقم مجموعة ليغو أو رقم فانكو بوب).</li><li><b>الطلاء</b> نظيف ومتناسق.</li><li><b>المواد والمفاصل:</b> التقليد أخف وأكثر لمعاناً ومفاصله رخوة.</li><li><b>البائع:</b> متجر واضح الهوية بسياسة استرجاع مكتوبة.</li></ol>
<h2>منتجات AATAD</h2><p>نبيع منتجات أصلية مغلقة من المصنع من شركات مرخصة مثل هاسبرو وليغو وفانكو وماكفارلين تويز، مع استرجاع خلال 7 أيام للمنتجات غير المفتوحة. تواصل معنا على واتساب لأي سؤال قبل الشراء.</p>""",
            "faq": [("كيف أعرف أن ليغو أصلي؟", "تحقق من رقم المجموعة وشعار LEGO على العلبة وجودة الطباعة، والقطع الأصلية عليها شعار LEGO صغير."), ("هل منتجات AATAD أصلية؟", "نعم، منتجات أصلية مغلقة من المصنع من شركات مرخصة.")],
        },
        "en": {
            "title": "How to Spot Fake Marvel Toys — 7 Signs Before You Buy",
            "desc": "How to spot counterfeit Marvel Legends, Funko Pop! and LEGO in Saudi Arabia and the UAE: box, print, barcode, paint, price and seller.",
            "h1": "How to Tell If a Marvel Toy Is Genuine",
            "answer": "A genuine product comes factory-sealed in a sharply printed box with the manufacturer's logo (Hasbro, LEGO or Funko), copyright text and barcode, has clean consistent paint, and sells near market price. Faded print, spelling mistakes and a very low price are signs of a fake.",
            "body": """<h2>7 signs</h2><ol><li><b>Factory-sealed box</b>, not re-taped.</li><li><b>Print quality:</b> crisp colours, no blur.</li><li><b>Logo and copyright</b> line and country of manufacture.</li><li><b>Barcode and item number</b> (LEGO set number or Funko Pop! number).</li><li><b>Paint</b> clean and consistent.</li><li><b>Materials and joints:</b> fakes feel lighter and shinier with loose joints.</li><li><b>Seller:</b> a clearly identified store with a written return policy.</li></ol>
<h2>AATAD products</h2><p>We sell factory-sealed products from licensed manufacturers including Hasbro, LEGO, Funko and McFarlane Toys, with returns within 7 days on unopened items. Message us on WhatsApp with any question before buying.</p>""",
            "faq": [("How do I know LEGO is genuine?", "Check the set number, the LEGO logo on the box and print quality; genuine bricks carry a tiny LEGO logo."), ("Are AATAD products genuine?", "Yes, factory-sealed products from licensed manufacturers.")],
        },
    },
]

STORE_FAQ = {
    "ar": [
        ("هل توصلون إلى جميع مدن السعودية؟", "نعم. نوصل إلى الرياض وجدة ومكة المكرمة والمدينة المنورة والدمام والخبر وجميع مدن المملكة. التوصيل مجاني داخل السعودية للطلبات فوق 750 ريال، وأقل من ذلك نؤكد لك رسوم التوصيل على واتساب قبل الدفع."),
        ("هل توصلون إلى دبي والإمارات؟", "نعم، نوصل إلى دبي وأبوظبي والشارقة وباقي الإمارات. نؤكد لك رسوم الشحن إلى الإمارات على واتساب قبل الدفع."),
        ("كيف أطلب وأدفع؟", "أضف الألعاب إلى السلة واضغط «أرسل الطلب عبر واتساب». نؤكد لك توفر المنتج والتوصيل وطرق الدفع المتاحة لمدينتك قبل أي دفع."),
        ("هل الألعاب أصلية؟", "نعم. نبيع منتجات أصلية مغلقة من المصنع من شركات مرخصة مثل هاسبرو وليغو وفانكو وماكفارلين تويز. AATAD متجر مستقل."),
        ("هل يمكنني استرجاع المنتج؟", "يمكن استرجاع المنتجات غير المفتوحة خلال 7 أيام من الاستلام. راسلنا على واتساب لترتيب ذلك."),
        ("أين يقع متجر AATAD؟", "AATAD متجر إلكتروني مقره جدة في المملكة العربية السعودية، ويخدم كل مدن السعودية والإمارات."),
        ("هل الأسعار شاملة الضريبة؟", "نعم، كل الأسعار بالريال السعودي وتشمل ضريبة القيمة المضافة."),
        ("متى يُعرض فيلم أفنجرز: دومزداي؟", "يُعرض في صالات السينما في السعودية والإمارات يوم 16 ديسمبر 2026، قبل موعد عرضه في الولايات المتحدة في 18 ديسمبر."),
        ("ما هي ألعاب دومزداي الأكثر طلباً؟", "مجسم دكتور دوم مارفل ليجندز، ليغو تمثال دكتور دوم 76345، ليغو برج الأفنجرز الجديد 76352، فانكو بوب دكتور دوم 1636 وقناع دوم الإلكتروني."),
        ("هل لديكم ألعاب مارفل للأطفال؟", "نعم: مجسمات تايتن هيرو 29–30 سم لعمر 4 سنوات فأكثر، ومطرقة ثور، وأقنعة دكتور دوم بالإضاءة والأصوات."),
    ],
    "en": [
        ("Do you deliver across Saudi Arabia?", "Yes: Riyadh, Jeddah, Makkah, Madinah, Dammam, Khobar and every other Saudi city. Delivery in Saudi Arabia is free on orders over SAR 750. Below that, we confirm the fee on WhatsApp before you pay."),
        ("Do you deliver to Dubai and the UAE?", "Yes, we deliver to Dubai, Abu Dhabi, Sharjah and the rest of the UAE. We confirm the UAE delivery fee on WhatsApp before you pay."),
        ("How do I order and pay?", "Add toys to your cart and tap “Send order on WhatsApp”. We confirm stock, delivery and the payment options for your city before anything is charged."),
        ("Are the toys genuine?", "Yes. We sell factory-sealed products made by licensed manufacturers including Hasbro, LEGO, Funko and McFarlane Toys. AATAD is an independent retailer."),
        ("Can I return an item?", "Unopened items can be returned within 7 days of delivery. Message us on WhatsApp to arrange it."),
        ("Where is AATAD based?", "AATAD is an online store based in Jeddah, Saudi Arabia, serving every city in Saudi Arabia and the UAE."),
        ("Do prices include VAT?", "Yes, all prices are in Saudi riyals and include VAT."),
        ("When is Avengers: Doomsday released?", "It opens in cinemas in Saudi Arabia and the UAE on 16 December 2026, two days before the US release on 18 December."),
        ("What are the most popular Doomsday toys?", "The Marvel Legends Doctor Doom, LEGO Doctor Doom Bust 76345, LEGO New Avengers Tower 76352, Funko Pop! Doctor Doom 1636 and the electronic Doom mask."),
        ("Do you have Marvel toys for kids?", "Yes: 29–30 cm Titan Hero figures for ages 4+, Thor's Battle Hammer and light-and-sound Doctor Doom masks."),
    ],
}
