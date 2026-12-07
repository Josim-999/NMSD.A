/* AATAD store script. Works on every page; the page HTML already contains all content. */
(function(){
const WHATSAPP = "966552190206";
const FREE_SHIP = 750;
const RELEASE = new Date("2026-12-16T00:00:00+03:00");
const P = {"doom-statue": {"ar": "تمثال فيكتور فون دوم مع مشهد العرض", "en": "Victor Von Doom Statue with Scene", "price": 1557, "img": "doom-statue-1", "url": {"ar": "/p/doom-statue/", "en": "/en/p/doom-statue/"}}, "ml-doom": {"ar": "مجسم دكتور دوم مارفل ليجندز (أفنجرز: دومزداي)", "en": "Doctor Doom (Avengers: Doomsday)", "price": 1557, "img": "ml-doom-1", "url": {"ar": "/p/ml-doom/", "en": "/en/p/ml-doom/"}}, "ml-lorddoom": {"ar": "مجسم لورد دوم مارفل ليجندز (أفنجرز: دومزداي)", "en": "Lord Doom (Avengers: Doomsday)", "price": 1557, "img": "ml-lorddoom-1", "url": {"ar": "/p/ml-lorddoom/", "en": "/en/p/ml-lorddoom/"}}, "ml-thor": {"ar": "مجسم ثور مارفل ليجندز (أفنجرز: دومزداي)", "en": "Thor (Avengers: Doomsday)", "price": 1557, "img": "ml-thor-1", "url": {"ar": "/p/ml-thor/", "en": "/en/p/ml-thor/"}}, "ml-cap": {"ar": "مجسم كابتن أمريكا مارفل ليجندز (أفنجرز: دومزداي)", "en": "Captain America (Avengers: Doomsday)", "price": 1557, "img": "ml-cap-1", "url": {"ar": "/p/ml-cap/", "en": "/en/p/ml-cap/"}}, "ml-cyclops": {"ar": "مجسم سايكلوبس مارفل ليجندز (أفنجرز: دومزداي)", "en": "Cyclops (Avengers: Doomsday)", "price": 1557, "img": "ml-cyclops-1", "url": {"ar": "/p/ml-cyclops/", "en": "/en/p/ml-cyclops/"}}, "ml-gambit": {"ar": "مجسم غامبيت مارفل ليجندز (أفنجرز: دومزداي)", "en": "Gambit (Avengers: Doomsday)", "price": 1557, "img": "ml-gambit-1", "url": {"ar": "/p/ml-gambit/", "en": "/en/p/ml-gambit/"}}, "ml-nightcrawler": {"ar": "مجسم نايتكرولر مارفل ليجندز (أفنجرز: دومزداي)", "en": "Nightcrawler (Avengers: Doomsday)", "price": 1557, "img": "ml-nightcrawler-1", "url": {"ar": "/p/ml-nightcrawler/", "en": "/en/p/ml-nightcrawler/"}}, "ml-beast": {"ar": "مجسم بيست مارفل ليجندز (أفنجرز: دومزداي)", "en": "Marvel's Beast (Avengers: Doomsday)", "price": 1557, "img": "ml-beast-1", "url": {"ar": "/p/ml-beast/", "en": "/en/p/ml-beast/"}}, "doom-25": {"ar": "مجسم دكتور دوم 25 سم بإضاءة", "en": "Doctor Doom Action Figure 25 cm", "price": 1347, "img": "doom-25-1", "url": {"ar": "/p/doom-25/", "en": "/en/p/doom-25/"}}, "titan-3pack": {"ar": "مجموعة ثور ودكتور دوم وذا ثينغ (3 مجسمات)", "en": "Thor, Doctor Doom & The Thing 3-Pack", "price": 1557, "img": "titan-3pack-1", "url": {"ar": "/p/titan-3pack/", "en": "/en/p/titan-3pack/"}}, "titan-doom": {"ar": "مجسم دكتور دوم تايتن هيرو 29 سم", "en": "Doctor Doom Titan Hero Figure", "price": 537, "img": "titan-doom-1", "url": {"ar": "/p/titan-doom/", "en": "/en/p/titan-doom/"}}, "titan-thor-dd": {"ar": "مجسم ثور تايتن هيرو 29 سم (دومزداي)", "en": "Thor Titan Hero Figure (Doomsday)", "price": 597, "img": "titan-thor-dd-1", "url": {"ar": "/p/titan-thor-dd/", "en": "/en/p/titan-thor-dd/"}}, "titan-torch": {"ar": "مجسم الشعلة البشرية تايتن هيرو 29 سم", "en": "Human Torch Titan Hero Figure", "price": 597, "img": "titan-torch-1", "url": {"ar": "/p/titan-torch/", "en": "/en/p/titan-torch/"}}, "mask-fx": {"ar": "قناع دكتور دوم الإلكتروني بإضاءة وأصوات", "en": "Doctor Doom Power Surge FX Mask", "price": 1347, "img": "mask-fx-1", "url": {"ar": "/p/mask-fx/", "en": "/en/p/mask-fx/"}}, "mask-doomtech": {"ar": "مجموعة قناع دوم تك مع قاذف", "en": "Doomtech Mask Action Set", "price": 1107, "img": "mask-doomtech-1", "url": {"ar": "/p/mask-doomtech/", "en": "/en/p/mask-doomtech/"}}, "lego-76345": {"ar": "ليغو تمثال نصفي لدكتور دوم 76345", "en": "Doctor Doom Bust", "price": 2277, "img": "lego-76345-1", "url": {"ar": "/p/lego-76345/", "en": "/en/p/lego-76345/"}}, "lego-40880": {"ar": "ليغو بريك هيدز أبطال وشرير أفنجرز: دومزداي 40880", "en": "Avengers: Doomsday Heroes & Villain", "price": 1677, "img": "lego-40880-1", "url": {"ar": "/p/lego-40880/", "en": "/en/p/lego-40880/"}}, "lego-76347": {"ar": "ليغو طائرة كوين جت أفنجرز: دومزداي 76347", "en": "Avengers: Doomsday Quinjet", "price": 2667, "img": "lego-76347-1", "url": {"ar": "/p/lego-76347/", "en": "/en/p/lego-76347/"}}, "lego-76348": {"ar": "ليغو المعركة الملحمية أفنجرز: دومزداي 76348", "en": "Epic Battle: Avengers: Doomsday", "price": 4467, "img": "lego-76348-1", "url": {"ar": "/p/lego-76348/", "en": "/en/p/lego-76348/"}}, "lego-76352": {"ar": "ليغو برج الأفنجرز الجديد أفنجرز: دومزداي 76352", "en": "Avengers: Doomsday New Avengers Tower", "price": 4767, "img": "lego-76352-1", "url": {"ar": "/p/lego-76352/", "en": "/en/p/lego-76352/"}}, "pop-1636": {"ar": "فانكو بوب دكتور دوم 1636", "en": "Doctor Doom Pop!", "price": 807, "img": "pop-1636-1", "url": {"ar": "/p/pop-1636/", "en": "/en/p/pop-1636/"}}, "pop-1645": {"ar": "فانكو بوب دكتور دوم مع فرانكلين 1645", "en": "Doctor Doom with Franklin Pop!", "price": 897, "img": "pop-1645-1", "url": {"ar": "/p/pop-1645/", "en": "/en/p/pop-1645/"}}, "pop-1637": {"ar": "فانكو بوب ثور 1637", "en": "Thor Pop!", "price": 717, "img": "pop-1637-1", "url": {"ar": "/p/pop-1637/", "en": "/en/p/pop-1637/"}}, "pop-1639": {"ar": "فانكو بوب مستر فانتاستك 1639", "en": "Mister Fantastic Pop!", "price": 717, "img": "pop-1639-1", "url": {"ar": "/p/pop-1639/", "en": "/en/p/pop-1639/"}}, "pop-1640": {"ar": "فانكو بوب ماغنيتو 1640", "en": "Magneto Pop!", "price": 717, "img": "pop-1640-1", "url": {"ar": "/p/pop-1640/", "en": "/en/p/pop-1640/"}}, "pop-1641": {"ar": "فانكو بوب سايكلوبس 1641", "en": "Cyclops Pop!", "price": 717, "img": "pop-1641-1", "url": {"ar": "/p/pop-1641/", "en": "/en/p/pop-1641/"}}, "pop-1676": {"ar": "فانكو بوب غامبيت 1676", "en": "Gambit Pop!", "price": 717, "img": "pop-1676-1", "url": {"ar": "/p/pop-1676/", "en": "/en/p/pop-1676/"}}, "pop-1642": {"ar": "فانكو بوب نايتكرولر 1642", "en": "Nightcrawler Pop!", "price": 897, "img": "pop-1642-1", "url": {"ar": "/p/pop-1642/", "en": "/en/p/pop-1642/"}}, "pop-1646": {"ar": "فانكو بوب بيست 1646", "en": "Beast Pop!", "price": 897, "img": "pop-1646-1", "url": {"ar": "/p/pop-1646/", "en": "/en/p/pop-1646/"}}, "pop-1675": {"ar": "فانكو بوب جامبو سنتينل 25 سم", "en": "Sentinel Jumbo Pop! (25 cm)", "price": 1797, "img": "pop-1675-1", "url": {"ar": "/p/pop-1675/", "en": "/en/p/pop-1675/"}}, "bitty-lorddoom": {"ar": "فانكو بيتي بوب لورد دوم وبرج دومشتات", "en": "Lord Doom & Doomstadt Tower", "price": 357, "img": "bitty-lorddoom-1", "url": {"ar": "/p/bitty-lorddoom/", "en": "/en/p/bitty-lorddoom/"}}, "bitty-tower": {"ar": "فانكو بيتي بوب الحارس الأحمر وبرج الأفنجرز", "en": "Red Guardian & Avengers Tower", "price": 357, "img": "bitty-tower-1", "url": {"ar": "/p/bitty-tower/", "en": "/en/p/bitty-tower/"}}, "bitty-jet": {"ar": "فانكو بيتي بوب ذا ثينغ وطائرة الأربعة الخارقين", "en": "The Thing & Fantastic Four Jump Jet", "price": 267, "img": "bitty-jet-1", "url": {"ar": "/p/bitty-jet/", "en": "/en/p/bitty-jet/"}}, "mini-mystery": {"ar": "فانكو ميني مفاجأة أفنجرز: دومزداي (علبة مغلقة)", "en": "Avengers: Doomsday Mystery Mini (blind box)", "price": 327, "img": "mini-mystery-1", "url": {"ar": "/p/mini-mystery/", "en": "/en/p/mini-mystery/"}}, "bitty-mystery": {"ar": "فانكو بيتي بوب مفاجأة أفنجرز: دومزداي", "en": "Avengers: Doomsday Bitty Pop! (blind pack)", "price": 177, "img": "bitty-mystery-1", "url": {"ar": "/p/bitty-mystery/", "en": "/en/p/bitty-mystery/"}}, "lego-76344": {"ar": "ليغو آيرون مان مارك 3 إصدار المقتنين 76344", "en": "Iron Man Mark 3 Collector's Edition", "price": 5817, "img": "lego-76344-1", "url": {"ar": "/p/lego-76344/", "en": "/en/p/lego-76344/"}}, "lego-76327": {"ar": "ليغو تمثال نصفي آيرون مان MK4 76327", "en": "Iron Man MK4 Bust", "price": 2697, "img": "lego-76327-1", "url": {"ar": "/p/lego-76327/", "en": "/en/p/lego-76327/"}}, "lego-76343": {"ar": "ليغو المعركة الملحمية هالكباستر ضد هالك 76343", "en": "Epic Battle: Hulkbuster vs. The Hulk", "price": 2247, "img": "lego-76343-1", "url": {"ar": "/p/lego-76343/", "en": "/en/p/lego-76343/"}}, "lego-76269": {"ar": "ليغو برج الأفنجرز 76269", "en": "Avengers Tower", "price": 22287, "img": "lego-76269-1", "url": {"ar": "/p/lego-76269/", "en": "/en/p/lego-76269/"}}, "blokees-mk85": {"ar": "مجسم تركيب آيرون مان مارك 85", "en": "Iron Man Mark LXXXV Model Kit", "price": 1557, "img": "blokees-mk85-1", "url": {"ar": "/p/blokees-mk85/", "en": "/en/p/blokees-mk85/"}}, "titan-ironman": {"ar": "مجسم آيرون مان تايتن هيرو 30 سم", "en": "Iron Man Titan Hero Figure", "price": 597, "img": "titan-ironman-1", "url": {"ar": "/p/titan-ironman/", "en": "/en/p/titan-ironman/"}}, "titan-cap": {"ar": "مجسم كابتن أمريكا تايتن هيرو 30 سم", "en": "Captain America Titan Hero Figure", "price": 597, "img": "titan-cap-1", "url": {"ar": "/p/titan-cap/", "en": "/en/p/titan-cap/"}}, "titan-thor": {"ar": "مجسم ثور تايتن هيرو 30 سم", "en": "Thor Titan Hero Figure", "price": 597, "img": "titan-thor-1", "url": {"ar": "/p/titan-thor/", "en": "/en/p/titan-thor/"}}, "thor-hammer": {"ar": "مطرقة ثور للأطفال", "en": "Thor Battle Hammer", "price": 597, "img": "thor-hammer-1", "url": {"ar": "/p/thor-hammer/", "en": "/en/p/thor-hammer/"}}};
const LANG = document.documentElement.lang.startsWith("ar") ? "ar" : "en";
const T = {
  ar:{add:"أضف للسلة",added:"تمت الإضافة",addedToast:" أُضيف إلى السلة",empty:"سلتك فارغة.",shop:"تسوّق تشكيلة دومزداي",
      free:"توصيل مجاني داخل السعودية للطلبات فوق ",unlocked:"حصلت على توصيل مجاني داخل السعودية.",more:n=>`أضف ${n} للحصول على توصيل مجاني داخل السعودية.`,
      hi:"مرحباً AATAD، أريد طلب:",sub:"المجموع",name:"الاسم",city:"المدينة والدولة",src:"وصلتكم من",q:"مرحباً AATAD، عندي سؤال: ",
      find:"مرحباً AATAD، هل يمكنكم توفير: ",toys:n=>`${n} ${n===1?"لعبة":(n<=10?"ألعاب":"لعبة")}`,match:"تطابق",clear:"مسح",copied:"تم نسخ الرابط",
      now:"يُعرض الآن",cin:"في صالات السينما",remove:"إزالة واحدة",plus:"إضافة واحدة",freeTag:"(توصيل مجاني)",noRes:"لا توجد ألعاب تطابق بحثك."},
  en:{add:"Add to cart",added:"Added",addedToast:" added to cart",empty:"Your cart is empty.",shop:"Shop the Doomsday wave",
      free:"Free delivery in Saudi Arabia on orders over ",unlocked:"Free delivery in Saudi Arabia unlocked.",more:n=>`Add ${n} more for free delivery in Saudi Arabia.`,
      hi:"Hi AATAD, I'd like to order:",sub:"Subtotal",name:"Name",city:"City and country",src:"Found you via",q:"Hi AATAD, I have a question: ",
      find:"Hi AATAD, can you find this for me: ",toys:n=>`${n} ${n===1?"toy":"toys"}`,match:"matching",clear:"Clear",copied:"Link copied",
      now:"Now showing",cin:"in cinemas",remove:"Remove one",plus:"Add one",freeTag:"(free delivery)",noRes:"No toys match that search."}
}[LANG];
const $ = s => document.querySelector(s), $$ = s => document.querySelectorAll(s);
const sar = n => "SAR " + n.toLocaleString("en-US");
const name = id => P[id][LANG];

/* remember where the visitor came from (utm_source / ref) for WhatsApp order attribution */
try {
  const u = new URLSearchParams(location.search);
  const s = u.get("utm_source") || u.get("ref");
  if (s) localStorage.setItem("aatad_src", (s + (u.get("utm_campaign") ? "/" + u.get("utm_campaign") : "")).slice(0,60));
  else if (!localStorage.getItem("aatad_src") && document.referrer && !document.referrer.includes(location.host)) {
    localStorage.setItem("aatad_src", new URL(document.referrer).hostname.replace("www.",""));
  }
} catch(e) {}
const source = () => { try { return localStorage.getItem("aatad_src"); } catch(e) { return null; } };
function wa(text){
  const s = source(); if (s) text += `\n${T.src}: ${s}`;
  window.open(`https://wa.me/${WHATSAPP}?text=${encodeURIComponent(text)}`, "_blank", "noopener");
}

/* cart */
let cart = {};
try { cart = JSON.parse(localStorage.getItem("aatad_cart_v4") || "{}"); } catch(e) {}
Object.keys(cart).forEach(id => { if (!P[id]) delete cart[id]; });
const save = () => { try { localStorage.setItem("aatad_cart_v4", JSON.stringify(cart)); } catch(e) {} };
function totals(){ const ids = Object.keys(cart); return {ids, n: ids.reduce((s,i)=>s+cart[i],0), sub: ids.reduce((s,i)=>s+P[i].price*cart[i],0)}; }
function add(id){ cart[id] = (cart[id]||0) + 1; save(); renderCart(); toast(name(id) + T.addedToast); }
function setQty(id,d){ cart[id] = (cart[id]||0) + d; if (cart[id] <= 0) delete cart[id]; save(); renderCart(); }
function renderCart(){
  const {ids,n,sub} = totals();
  $$("[data-count]").forEach(e => e.textContent = n);
  const items = $("#items"); if (!items) return;
  items.innerHTML = ids.length ? ids.map(id => `<div class="it"><img src="/img/${P[id].img}.webp" alt=""><div><h4>${name(id)}</h4>
    <div class="qty"><button data-qid="${id}" data-d="-1" aria-label="${T.remove}">−</button>${cart[id]}<button data-qid="${id}" data-d="1" aria-label="${T.plus}">+</button></div></div><span class="p">${sar(P[id].price*cart[id])}</span></div>`).join("")
    : `<div class="cart-empty"><p>${T.empty}</p><p style="margin-top:14px"><a href="${LANG==="ar"?"/":"/en/"}#doomsday" class="btn btn-main" data-close>${T.shop}</a></p></div>`;
  $$("[data-qid]").forEach(b => b.onclick = () => setQty(b.dataset.qid, +b.dataset.d));
  $$("[data-close]").forEach(b => b.addEventListener("click", closeAll));
  $("#sub").textContent = sar(sub);
  $("#prog").style.width = Math.min(100, sub/FREE_SHIP*100) + "%";
  $("#shipNote").textContent = !n ? T.free + sar(FREE_SHIP) + "." : sub >= FREE_SHIP ? T.unlocked : T.more(sar(FREE_SHIP-sub));
  $("#checkout").disabled = !n; $("#checkout").style.opacity = n ? 1 : .5;
}
document.addEventListener("click", e => {
  const a = e.target.closest("[data-add]");
  if (a) { e.preventDefault(); add(a.dataset.add); const t = a.textContent; a.textContent = T.added; a.classList.add("done"); setTimeout(()=>{ a.textContent = t; a.classList.remove("done"); },1400); return; }
  const w = e.target.closest("[data-wa]");
  if (w) { e.preventDefault(); const id = w.dataset.wa; wa(`${T.hi}\n• ${name(id)}: ${sar(P[id].price)}\n${location.origin}${P[id].url[LANG]}\n\n${T.name}: \n${T.city}: `); return; }
  const h = e.target.closest("[data-wa-help]");
  if (h) { e.preventDefault(); wa(T.q); }
});
const co = $("#checkout");
if (co) co.onclick = () => {
  const {ids,sub} = totals(); if (!ids.length) return;
  wa(`${T.hi}\n${ids.map(id => `• ${cart[id]} × ${name(id)}: ${sar(P[id].price*cart[id])}`).join("\n")}\n\n${T.sub}: ${sar(sub)}${sub>=FREE_SHIP?" "+T.freeTag:""}\n${T.name}: \n${T.city}: `);
};

/* drawer */
let last = null;
const lock = on => { document.body.classList.toggle("lock", on); $("#shade").classList.toggle("on", on); };
function openCart(){ last = document.activeElement; $("#drawer").classList.add("on"); $("#drawer").setAttribute("aria-hidden","false"); lock(true); $("#closeCart").focus(); }
function closeAll(){ $("#drawer").classList.remove("on"); $("#drawer").setAttribute("aria-hidden","true"); lock(false); if (last) last.focus(); }
$$("[data-open-cart]").forEach(b => b.onclick = openCart);
$("#closeCart").onclick = closeAll; $("#shade").onclick = closeAll;
document.addEventListener("keydown", e => { if (e.key === "Escape") closeAll(); });
function toast(t){ const el = $("#toast"); el.textContent = t; el.classList.add("on"); clearTimeout(el._t); el._t = setTimeout(() => el.classList.remove("on"), 1800); }

/* home: filters, search, sort (cards are already in the HTML) */
const grid = $("#grid");
if (grid) {
  const cards = [...grid.querySelectorAll(".card")];
  const state = {cat:"all", hero:null, q:"", sort:"feat"};
  function apply(){
    const q = state.q.trim().toLowerCase();
    let shown = cards.filter(c => (state.cat==="all" || (state.cat==="doomsday" ? c.dataset.dd==="1" : c.dataset.cat===state.cat)) && (!state.hero || c.dataset.hero===state.hero) && (!q || c.dataset.q.includes(q)));
    cards.forEach(c => c.hidden = !shown.includes(c));
    const ord = state.sort==="low" ? [...shown].sort((a,b)=>a.dataset.price-b.dataset.price) : state.sort==="high" ? [...shown].sort((a,b)=>b.dataset.price-a.dataset.price) : cards.filter(c=>shown.includes(c));
    ord.forEach(c => grid.appendChild(c));
    $$("#chips .chip").forEach(b => b.setAttribute("aria-pressed", b.dataset.cat===state.cat));
    $$("#chars .char").forEach(b => b.setAttribute("aria-pressed", state.hero===b.dataset.hero));
    const bits = []; if (state.hero) bits.push($(`#chars [data-hero="${state.hero}"] b`).textContent); if (state.q) bits.push(`${T.match} “${state.q.replace(/[<>&"]/g,"")}”`);
    $("#result").innerHTML = T.toys(shown.length) + (bits.length ? (LANG==="ar"?"، ":", ") + bits.join(LANG==="ar"?"، ":", ") : "") + (state.hero||state.q ? ` <button class="more" id="clear" style="margin-inline-start:8px">${T.clear}</button>` : "");
    const c = $("#clear"); if (c) c.onclick = () => { state.hero=null; state.q=""; $("#q").value=""; apply(); };
    $("#noRes").hidden = shown.length > 0;
  }
  $$("#chips .chip").forEach(b => b.onclick = () => { state.cat = b.dataset.cat; apply(); });
  $$("#chars .char").forEach(b => b.onclick = () => { state.hero = state.hero===b.dataset.hero ? null : b.dataset.hero; state.cat="all"; apply(); $("#shop").scrollIntoView({behavior:"smooth"}); });
  $$("[data-jump]").forEach(a => a.addEventListener("click", () => { state.cat = a.dataset.jump; state.hero = null; apply(); }));
  let qt; $("#q").addEventListener("input", e => { clearTimeout(qt); qt = setTimeout(() => { state.q = e.target.value; apply(); if (state.q) $("#shop").scrollIntoView({behavior:"smooth"}); }, 250); });
  $("#sort").onchange = e => { state.sort = e.target.value; apply(); };
  const ask = $("#askFind"); if (ask) ask.onclick = () => wa(T.find + state.q);
  const pre = new URLSearchParams(location.search).get("q"); if (pre) { $("#q").value = pre; state.q = pre; }
  apply();
} else {
  /* search box on inner pages jumps to the home page search */
  const q = $("#q"); if (q) q.addEventListener("keydown", e => { if (e.key==="Enter" && q.value.trim()) location.href = (LANG==="ar"?"/":"/en/") + "?q=" + encodeURIComponent(q.value.trim()) + "#shop"; });
}

/* product gallery */
$$("[data-g]").forEach(b => b.onclick = () => { $("#gm").src = b.dataset.g; $$("[data-g]").forEach(x => x.setAttribute("aria-current", x===b)); });

/* sharing */
$$("[data-share]").forEach(b => b.onclick = async () => {
  const url = location.origin + location.pathname, title = document.title, how = b.dataset.share;
  const tagged = s => url + "?utm_source=" + s + "&utm_medium=share";
  if (how==="native" && navigator.share) { try { await navigator.share({title, url: tagged("native")}); } catch(e) {} return; }
  if (how==="wa") window.open("https://wa.me/?text=" + encodeURIComponent(title + "\n" + tagged("whatsapp")), "_blank", "noopener");
  if (how==="snap") window.open("https://www.snapchat.com/scan?attachmentUrl=" + encodeURIComponent(tagged("snapchat")), "_blank", "noopener");
  if (how==="x") window.open("https://x.com/intent/post?text=" + encodeURIComponent(title) + "&url=" + encodeURIComponent(tagged("x")), "_blank", "noopener");
  if (how==="copy" || (how==="native" && !navigator.share)) { try { await navigator.clipboard.writeText(tagged("copy")); toast(T.copied); } catch(e) { prompt("", url); } }
});

/* countdown */
const cd = $("#countdown");
if (cd) {
  const tick = () => {
    const d = Math.max(0, RELEASE - Date.now());
    if (!d) { cd.innerHTML = `<div style="flex:1"><b>${T.now}</b><small>${T.cin}</small></div>`; return false; }
    const f = n => String(n).padStart(2,"0");
    $("#cd-d").textContent = Math.floor(d/864e5); $("#cd-h").textContent = f(Math.floor(d/36e5)%24);
    $("#cd-m").textContent = f(Math.floor(d/6e4)%60); $("#cd-s").textContent = f(Math.floor(d/1e3)%60);
    return true;
  };
  if (tick()) { const iv = setInterval(() => { if (!tick()) clearInterval(iv); }, 1000); }
}
renderCart();
})();
