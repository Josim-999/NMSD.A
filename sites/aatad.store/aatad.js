const WHATSAPP = "966552190206";
const FREE_SHIP = 750;
const RELEASE = new Date("2026-12-16T00:00:00+03:00");
const PRODUCTS = [{"id": "doom-statue", "cat": "statue", "hero": "doom", "line": "McFarlane Toys · 1:10 posed statue", "name": "Victor Von Doom Statue with Scene", "price": 1557, "imgs": ["doom-statue-1", "doom-statue-2", "doom-statue-3", "doom-statue-4", "doom-statue-5"], "badge": "Collector", "desc": "1:10 scale posed figure of Victor Von Doom in his hooded cloak, with display backdrop scene, bio card and rock base.", "tags": "doomsday"}, {"id": "ml-doom", "cat": "legends", "hero": "doom", "line": "Hasbro · Marvel Legends 6\"", "name": "Doctor Doom (Avengers: Doomsday)", "price": 1557, "imgs": ["ml-doom-1"], "badge": "New", "desc": "Fully articulated 6-inch Marvel Legends figure of Doctor Doom as he appears in Avengers: Doomsday, with alternate hands.", "tags": "doomsday"}, {"id": "ml-lorddoom", "cat": "legends", "hero": "doom", "line": "Hasbro · Marvel Legends 6\"", "name": "Lord Doom (Avengers: Doomsday)", "price": 1557, "imgs": ["ml-lorddoom-1"], "badge": "New", "desc": "6-inch Marvel Legends Lord Doom in his regal green tunic, with spellbook and alternate hands. Wave 2.", "tags": "doomsday"}, {"id": "ml-thor", "cat": "legends", "hero": "thor", "line": "Hasbro · Marvel Legends 6\"", "name": "Thor (Avengers: Doomsday)", "price": 1557, "imgs": ["ml-thor-1"], "badge": null, "desc": "6-inch Marvel Legends Thor with alternate head, Mjolnir and Stormbreaker.", "tags": "doomsday"}, {"id": "ml-cap", "cat": "legends", "hero": "cap", "line": "Hasbro · Marvel Legends 6\"", "name": "Captain America (Avengers: Doomsday)", "price": 1557, "imgs": ["ml-cap-1"], "badge": null, "desc": "6-inch Marvel Legends Sam Wilson Captain America with his shield.", "tags": "doomsday"}, {"id": "ml-cyclops", "cat": "legends", "hero": "xmen", "line": "Hasbro · Marvel Legends 6\"", "name": "Cyclops (Avengers: Doomsday)", "price": 1557, "imgs": ["ml-cyclops-1"], "badge": null, "desc": "6-inch Marvel Legends Cyclops with optic-blast effect, alternate visor and hands.", "tags": "doomsday"}, {"id": "ml-gambit", "cat": "legends", "hero": "xmen", "line": "Hasbro · Marvel Legends 6\"", "name": "Gambit (Avengers: Doomsday)", "price": 1557, "imgs": ["ml-gambit-1"], "badge": null, "desc": "6-inch Marvel Legends Gambit with bo staff, charged-card effect and alternate hands.", "tags": "doomsday"}, {"id": "ml-nightcrawler", "cat": "legends", "hero": "xmen", "line": "Hasbro · Marvel Legends 6\"", "name": "Nightcrawler (Avengers: Doomsday)", "price": 1557, "imgs": ["ml-nightcrawler-1"], "badge": "New", "desc": "6-inch Marvel Legends Nightcrawler with twin swords and alternate hands. Wave 2.", "tags": "doomsday"}, {"id": "ml-beast", "cat": "legends", "hero": "xmen", "line": "Hasbro · Marvel Legends 6\"", "name": "Marvel's Beast (Avengers: Doomsday)", "price": 1557, "imgs": ["ml-beast-1"], "badge": "New", "desc": "6-inch Marvel Legends Beast with alternate head, glasses and accessories. Wave 2.", "tags": "doomsday"}, {"id": "doom-25", "cat": "kids", "hero": "doom", "line": "Hasbro · 25 cm feature figure", "name": "Doctor Doom Action Figure 25 cm", "price": 1347, "imgs": ["doom-25-1", "doom-25-2"], "badge": null, "desc": "Big 25 cm Doctor Doom with fabric cape and light-up chest, made for play.", "tags": "doomsday"}, {"id": "titan-3pack", "cat": "kids", "hero": "doom", "line": "Hasbro · Titan Hero Series", "name": "Thor, Doctor Doom & The Thing 3-Pack", "price": 1557, "imgs": ["titan-3pack-1"], "badge": "Best value", "desc": "Three 30 cm-scale Titan Hero figures from Avengers: Doomsday in one box.", "tags": "doomsday"}, {"id": "titan-doom", "cat": "kids", "hero": "doom", "line": "Hasbro · Titan Hero Series 29 cm", "name": "Doctor Doom Titan Hero Figure", "price": 537, "imgs": ["titan-doom-1"], "badge": null, "desc": "29 cm Doctor Doom figure with 5 points of articulation. Ages 4+.", "tags": "doomsday"}, {"id": "titan-thor-dd", "cat": "kids", "hero": "thor", "line": "Hasbro · Titan Hero Series 29 cm", "name": "Thor Titan Hero Figure (Doomsday)", "price": 597, "imgs": ["titan-thor-dd-1"], "badge": null, "desc": "29 cm Thor from Avengers: Doomsday with Mjolnir. Ages 4+.", "tags": "doomsday"}, {"id": "titan-torch", "cat": "kids", "hero": "ff", "line": "Hasbro · Titan Hero Series 29 cm", "name": "Human Torch Titan Hero Figure", "price": 597, "imgs": ["titan-torch-1"], "badge": null, "desc": "29 cm Human Torch from the Fantastic Four, as seen in Avengers: Doomsday.", "tags": "doomsday"}, {"id": "mask-fx", "cat": "roleplay", "hero": "doom", "line": "Hasbro · Electronic roleplay", "name": "Doctor Doom Power Surge FX Mask", "price": 1347, "imgs": ["mask-fx-1", "mask-fx-2"], "badge": "Hot", "desc": "Wearable Doctor Doom mask with light-up eyes and sound effects. Adjustable fit.", "tags": "doomsday"}, {"id": "mask-doomtech", "cat": "roleplay", "hero": "doom", "line": "Hasbro · Roleplay set", "name": "Doomtech Mask Action Set", "price": 1107, "imgs": ["mask-doomtech-1"], "badge": null, "desc": "Doctor Doom mask with a wrist launcher and discs for Doomsday roleplay.", "tags": "doomsday"}, {"id": "lego-76345", "cat": "lego", "hero": "doom", "line": "LEGO Marvel · 76345 · 18+", "name": "Doctor Doom Bust", "price": 2277, "imgs": ["lego-76345-1", "lego-76345-2"], "badge": "New", "desc": "379-piece buildable display bust of Doctor Doom with a Doom minifigure and nameplate.", "tags": "doomsday"}, {"id": "lego-40880", "cat": "lego", "hero": "doom", "line": "LEGO BrickHeadz · 40880", "name": "Avengers: Doomsday Heroes & Villain", "price": 1677, "imgs": ["lego-40880-1"], "badge": null, "desc": "BrickHeadz set of heroes and a villain from Avengers: Doomsday.", "tags": "doomsday"}, {"id": "lego-76347", "cat": "lego", "hero": "cap", "line": "LEGO Marvel · 76347 · 9+", "name": "Avengers: Doomsday Quinjet", "price": 2667, "imgs": ["lego-76347-1"], "badge": null, "desc": "433-piece Quinjet with Cyclops, Doctor Doom, The Thing and Captain America minifigures.", "tags": "doomsday"}, {"id": "lego-76348", "cat": "lego", "hero": "xmen", "line": "LEGO Marvel · 76348", "name": "Epic Battle: Avengers: Doomsday", "price": 4467, "imgs": ["lego-76348-1"], "badge": null, "desc": "Fully articulated Sentinel robot with Thor, Nightcrawler, Mystique, Mister Fantastic, Magneto and Doctor Doom.", "tags": "doomsday"}, {"id": "lego-76352", "cat": "lego", "hero": "doom", "line": "LEGO Marvel · 76352 · 12+", "name": "Avengers: Doomsday New Avengers Tower", "price": 4767, "imgs": ["lego-76352-1", "lego-76352-2"], "badge": "Best seller", "desc": "954-piece, 4-floor tower with Doctor Doom, Yelena, Red Guardian, Bucky Barnes, Human Torch and Sentry.", "tags": "doomsday"}, {"id": "pop-1636", "cat": "funko", "hero": "doom", "line": "Funko Pop! #1636", "name": "Doctor Doom Pop!", "price": 807, "imgs": ["pop-1636-1"], "badge": "New", "desc": "Avengers: Doomsday Doctor Doom vinyl bobble-head, about 11 cm, in window box.", "tags": "doomsday"}, {"id": "pop-1645", "cat": "funko", "hero": "doom", "line": "Funko Pop! #1645", "name": "Doctor Doom with Franklin Pop!", "price": 897, "imgs": ["pop-1645-1"], "badge": "Exclusive", "desc": "Two-figure Pop! of Doctor Doom with young Franklin Richards. Retailer exclusive.", "tags": "doomsday"}, {"id": "pop-1637", "cat": "funko", "hero": "thor", "line": "Funko Pop! #1637", "name": "Thor Pop!", "price": 717, "imgs": ["pop-1637-1"], "badge": null, "desc": "Avengers: Doomsday Thor vinyl bobble-head.", "tags": "doomsday"}, {"id": "pop-1639", "cat": "funko", "hero": "ff", "line": "Funko Pop! #1639", "name": "Mister Fantastic Pop!", "price": 717, "imgs": ["pop-1639-1"], "badge": null, "desc": "Avengers: Doomsday Mister Fantastic vinyl bobble-head.", "tags": "doomsday"}, {"id": "pop-1640", "cat": "funko", "hero": "xmen", "line": "Funko Pop! #1640", "name": "Magneto Pop!", "price": 717, "imgs": ["pop-1640-1"], "badge": null, "desc": "Avengers: Doomsday Magneto vinyl bobble-head.", "tags": "doomsday"}, {"id": "pop-1641", "cat": "funko", "hero": "xmen", "line": "Funko Pop! #1641", "name": "Cyclops Pop!", "price": 717, "imgs": ["pop-1641-1"], "badge": null, "desc": "Avengers: Doomsday Cyclops vinyl bobble-head.", "tags": "doomsday"}, {"id": "pop-1676", "cat": "funko", "hero": "xmen", "line": "Funko Pop! #1676", "name": "Gambit Pop!", "price": 717, "imgs": ["pop-1676-1"], "badge": null, "desc": "Avengers: Doomsday Gambit vinyl bobble-head.", "tags": "doomsday"}, {"id": "pop-1642", "cat": "funko", "hero": "xmen", "line": "Funko Pop! #1642", "name": "Nightcrawler Pop!", "price": 897, "imgs": ["pop-1642-1"], "badge": "Exclusive", "desc": "Avengers: Doomsday Nightcrawler vinyl bobble-head. Retailer exclusive.", "tags": "doomsday"}, {"id": "pop-1646", "cat": "funko", "hero": "xmen", "line": "Funko Pop! #1646", "name": "Beast Pop!", "price": 897, "imgs": ["pop-1646-1"], "badge": "Exclusive", "desc": "Avengers: Doomsday Beast vinyl bobble-head. Retailer exclusive.", "tags": "doomsday"}, {"id": "pop-1675", "cat": "funko", "hero": "xmen", "line": "Funko Pop! Jumbo #1675", "name": "Sentinel Jumbo Pop! (25 cm)", "price": 1797, "imgs": ["pop-1675-1"], "badge": "Jumbo", "desc": "Supersized 25 cm Sentinel Pop! from Avengers: Doomsday.", "tags": "doomsday"}, {"id": "bitty-lorddoom", "cat": "funko", "hero": "doom", "line": "Funko Bitty Pop! Towns", "name": "Lord Doom & Doomstadt Tower", "price": 357, "imgs": ["bitty-lorddoom-1"], "badge": null, "desc": "Tiny Lord Doom figure with a Doomstadt Tower display.", "tags": "doomsday"}, {"id": "bitty-tower", "cat": "funko", "hero": "doom", "line": "Funko Bitty Pop! Towns", "name": "Red Guardian & Avengers Tower", "price": 357, "imgs": ["bitty-tower-1"], "badge": null, "desc": "Tiny Red Guardian figure with an Avengers Tower display.", "tags": "doomsday"}, {"id": "bitty-jet", "cat": "funko", "hero": "ff", "line": "Funko Bitty Pop! Rides", "name": "The Thing & Fantastic Four Jump Jet", "price": 267, "imgs": ["bitty-jet-1"], "badge": null, "desc": "Tiny The Thing figure with the Fantastic Four Jump Jet.", "tags": "doomsday"}, {"id": "mini-mystery", "cat": "funko", "hero": "doom", "line": "Funko Pop! Mystery Minis", "name": "Avengers: Doomsday Mystery Mini (blind box)", "price": 327, "imgs": ["mini-mystery-1"], "badge": null, "desc": "One random Mystery Mini figure from the Avengers: Doomsday range per box.", "tags": "doomsday"}, {"id": "bitty-mystery", "cat": "funko", "hero": "doom", "line": "Funko Bitty Pop! Mystery", "name": "Avengers: Doomsday Bitty Pop! (blind pack)", "price": 177, "imgs": ["bitty-mystery-1"], "badge": null, "desc": "One random tiny Bitty Pop! character per pack.", "tags": "doomsday"}, {"id": "lego-76344", "cat": "lego", "hero": "ironman", "line": "LEGO Marvel · 76344 · 18+", "name": "Iron Man Mark 3 Collector's Edition", "price": 5817, "imgs": ["lego-76344-1"], "badge": "Collector", "desc": "Large buildable, posable Iron Man Mark 3 figure with display stand and minifigure.", "tags": ""}, {"id": "lego-76327", "cat": "lego", "hero": "ironman", "line": "LEGO Marvel · 76327 · 18+", "name": "Iron Man MK4 Bust", "price": 2697, "imgs": ["lego-76327-1"], "badge": null, "desc": "Buildable display bust of Iron Man's Mark 4 armour with minifigure and nameplate.", "tags": ""}, {"id": "lego-76343", "cat": "lego", "hero": "ironman", "line": "LEGO Marvel · 76343", "name": "Epic Battle: Hulkbuster vs. The Hulk", "price": 2247, "imgs": ["lego-76343-1"], "badge": null, "desc": "Brick-built Hulkbuster and Hulk battle scene with minifigures.", "tags": ""}, {"id": "lego-76269", "cat": "lego", "hero": "ironman", "line": "LEGO Marvel · 76269 · 18+", "name": "Avengers Tower", "price": 22287, "imgs": ["lego-76269-1"], "badge": "Flagship", "desc": "5,201-piece, 90 cm Avengers Tower with 31 figures including Iron Man, Captain America, Thor and Hulk.", "tags": ""}, {"id": "blokees-mk85", "cat": "kids", "hero": "ironman", "line": "Blokees · Champion Class model kit", "name": "Iron Man Mark LXXXV Model Kit", "price": 1557, "imgs": ["blokees-mk85-1"], "badge": null, "desc": "Snap-together, posable Iron Man Mark 85 model kit from The Infinity Saga.", "tags": ""}, {"id": "titan-ironman", "cat": "kids", "hero": "ironman", "line": "Hasbro · Titan Hero Series 30 cm", "name": "Iron Man Titan Hero Figure", "price": 597, "imgs": ["titan-ironman-1"], "badge": null, "desc": "30 cm Iron Man action figure with 5 points of articulation. Ages 4+.", "tags": ""}, {"id": "titan-cap", "cat": "kids", "hero": "cap", "line": "Hasbro · Titan Hero Series 30 cm", "name": "Captain America Titan Hero Figure", "price": 597, "imgs": ["titan-cap-1"], "badge": null, "desc": "30 cm Captain America with shield. Ages 4+.", "tags": ""}, {"id": "titan-thor", "cat": "kids", "hero": "thor", "line": "Hasbro · Titan Hero Series 30 cm", "name": "Thor Titan Hero Figure", "price": 597, "imgs": ["titan-thor-1"], "badge": null, "desc": "30 cm classic Thor with Mjolnir. Ages 4+.", "tags": ""}, {"id": "thor-hammer", "cat": "roleplay", "hero": "thor", "line": "Hasbro · Avengers roleplay", "name": "Thor Battle Hammer", "price": 597, "imgs": ["thor-hammer-1"], "badge": null, "desc": "Kid-size Mjolnir hammer for safe Avengers roleplay. Ages 5+.", "tags": ""}];
const CATS = {legends:"Marvel Legends", lego:"LEGO", funko:"Funko Pop!", kids:"Kids figures", roleplay:"Masks and roleplay", statue:"Statues"};
const CHARS = {
  doom:{name:"Doctor Doom", img:"lego-76345-1"},
  ironman:{name:"Iron Man", img:"lego-76327-1"},
  cap:{name:"Captain America", img:"ml-cap-1"},
  thor:{name:"Thor", img:"ml-thor-1"},
  xmen:{name:"X-Men", img:"ml-gambit-1"},
  ff:{name:"Fantastic Four", img:"titan-torch-1"}
};
const $ = s => document.querySelector(s);
const $$ = s => document.querySelectorAll(s);
const sar = n => "SAR " + n.toLocaleString("en-US");
const byId = id => PRODUCTS.find(p => p.id === id);
const IMG = "https://cdn.jsdelivr.net/gh/Josim-999/NMSD.A@cd384d3/sites/aatad.store/img/";
const img = n => `${IMG}${n}.webp`;
const esc = s => s.replace(/[&<>"]/g, c => ({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;"}[c]));
let state = {cat:"all", hero:null, q:"", sort:"feat"};
let cart = {};
try { cart = JSON.parse(localStorage.getItem("aatad_cart_v3") || "{}"); } catch(e) {}
Object.keys(cart).forEach(id => { if (!byId(id)) delete cart[id]; });

function brandLine(p){ return esc(p.line.replace(/ · /g, ", ")); }
function card(p){
  const two = p.imgs.length > 1;
  const t = p.badge ? `<span class="tag ${/Exclusive|Collector|Flagship|Jumbo/.test(p.badge)?'brass':''}">${p.badge}</span>` : "";
  return `<article class="card">
    <div class="pic" data-view="${p.id}">${t}<img class="a ${two?'has2':''}" src="${img(p.imgs[0])}" alt="${esc(p.name)}" loading="lazy" width="800" height="800">${two?`<img class="b" src="${img(p.imgs[1])}" alt="" loading="lazy">`:''}</div>
    <div class="info"><span class="brand">${brandLine(p)}</span><h3 data-view="${p.id}">${esc(p.name)}</h3>
      <div class="row"><span class="price"><small>SAR</small>${p.price.toLocaleString("en-US")}</span><button class="add" data-add="${p.id}">Add to cart</button></div></div>
  </article>`;
}
function list(){
  const q = state.q.trim().toLowerCase();
  let l = PRODUCTS.filter(p =>
    (state.cat === "all" || (state.cat === "doomsday" ? p.tags.includes("doomsday") : p.cat === state.cat)) &&
    (!state.hero || p.hero === state.hero) &&
    (!q || (p.name + " " + p.line + " " + (CHARS[p.hero]||{}).name + " " + CATS[p.cat] + " " + p.desc).toLowerCase().includes(q)));
  if (state.sort === "low") l = [...l].sort((a,b) => a.price - b.price);
  if (state.sort === "high") l = [...l].sort((a,b) => b.price - a.price);
  return l;
}
function render(){
  const opts = [["all","All"],["doomsday","Doomsday"],...Object.entries(CATS)];
  $("#chips").innerHTML = opts.filter(([k]) => k==="all"||k==="doomsday"||PRODUCTS.some(p=>p.cat===k))
    .map(([k,v]) => `<button class="chip" data-cat="${k}" aria-pressed="${state.cat===k}">${v}</button>`).join("");
  $$("#chips .chip").forEach(b => b.onclick = () => { state.cat = b.dataset.cat; render(); });
  $$("#chars .char").forEach(b => b.setAttribute("aria-pressed", state.hero === b.dataset.hero));
  const l = list();
  const bits = [];
  if (state.hero) bits.push(CHARS[state.hero].name);
  if (state.q) bits.push(`matching “${esc(state.q)}”`);
  $("#result").innerHTML = `${l.length} ${l.length===1?"toy":"toys"}${bits.length?", "+bits.join(", "):""}${state.hero||state.q?' <button class="more" id="clear" style="margin-left:8px">Clear</button>':''}`;
  const c = $("#clear"); if (c) c.onclick = () => { state.hero=null; state.q=""; $("#q").value=""; render(); };
  $("#grid").innerHTML = l.length ? l.map(card).join("") : `<div class="empty-res"><p>No toys match that search.</p><p style="margin-top:12px"><button class="btn btn-line" data-wa-ask>Ask us to find it on WhatsApp</button></p></div>`;
  bind();
}
function bind(){
  $$("[data-add]").forEach(b => b.onclick = e => { e.stopPropagation(); add(b.dataset.add); b.textContent = "Added"; b.classList.add("done"); setTimeout(()=>{ b.textContent="Add to cart"; b.classList.remove("done"); },1400); });
  $$("[data-view]").forEach(el => el.onclick = e => { e.preventDefault(); openModal(el.dataset.view); });
  $$("[data-wa]").forEach(b => b.onclick = () => { const p = byId(b.dataset.wa); wa(`Hi AATAD, I'd like to order:\n• ${p.name} (${p.line}): ${sar(p.price)}\n\nName: \nCity: `); });
  $$("[data-wa-ask]").forEach(b => b.onclick = () => wa(`Hi AATAD, can you find this for me: ${state.q}`));
}

/* cart */
function save(){ try { localStorage.setItem("aatad_cart_v3", JSON.stringify(cart)); } catch(e) {} }
function add(id){ cart[id] = (cart[id]||0) + 1; save(); renderCart(); toast(byId(id).name + " added to cart"); }
function setQty(id,d){ cart[id] = (cart[id]||0) + d; if (cart[id] <= 0) delete cart[id]; save(); renderCart(); }
function totals(){ const ids = Object.keys(cart); return {ids, n: ids.reduce((s,id)=>s+cart[id],0), sub: ids.reduce((s,id)=>s+byId(id).price*cart[id],0)}; }
function renderCart(){
  const {ids,n,sub} = totals();
  $("#count").textContent = n; $("#mCount").textContent = n;
  $("#items").innerHTML = ids.length ? ids.map(id => { const p = byId(id); return `<div class="it"><img src="${img(p.imgs[0])}" alt=""><div><h4>${esc(p.name)}</h4>
    <div class="qty"><button data-q="${id}" data-d="-1" aria-label="Remove one">−</button>${cart[id]}<button data-q="${id}" data-d="1" aria-label="Add one">+</button></div></div><span class="p">${sar(p.price*cart[id])}</span></div>`; }).join("")
    : `<div class="cart-empty"><p>Your cart is empty.</p><p style="margin-top:14px"><a href="#doomsday" class="btn btn-main" onclick="closeAll()">Shop the Doomsday wave</a></p></div>`;
  $$("[data-q]").forEach(b => b.onclick = () => setQty(b.dataset.q, +b.dataset.d));
  $("#sub").textContent = sar(sub);
  $("#prog").style.width = Math.min(100, sub/FREE_SHIP*100) + "%";
  $("#shipNote").textContent = !n ? `Free delivery on orders over ${sar(FREE_SHIP)}.` : sub >= FREE_SHIP ? "Free delivery unlocked." : `Add ${sar(FREE_SHIP-sub)} more for free delivery.`;
  $("#checkout").disabled = !n; $("#checkout").style.opacity = n ? 1 : .5;
}
function wa(text){ window.open(`https://wa.me/${WHATSAPP}?text=${encodeURIComponent(text)}`, "_blank", "noopener"); }
$("#checkout").onclick = () => {
  const {ids,sub} = totals(); if (!ids.length) return;
  const lines = ids.map(id => `• ${cart[id]} × ${byId(id).name}: ${sar(byId(id).price*cart[id])}`).join("\n");
  wa(`Hi AATAD, I'd like to order:\n${lines}\n\nSubtotal: ${sar(sub)}${sub>=FREE_SHIP?" (free delivery)":""}\nName: \nCity: `);
};
$("[data-wa-help]").onclick = e => { e.preventDefault(); wa("Hi AATAD, I have a question: "); };

/* overlays */
let lastFocus = null;
function lock(on){ document.body.classList.toggle("lock", on); $("#shade").classList.toggle("on", on); }
function openCart(){ lastFocus = document.activeElement; $("#drawer").classList.add("on"); $("#drawer").setAttribute("aria-hidden","false"); lock(true); $("#closeCart").focus(); }
function closeAll(){ $("#drawer").classList.remove("on"); $("#drawer").setAttribute("aria-hidden","true"); $("#modal").classList.remove("on"); lock(false); if (lastFocus) lastFocus.focus(); }
function openModal(id){
  const p = byId(id); lastFocus = document.activeElement;
  $("#mbox").innerHTML = `<button class="x" onclick="closeAll()" aria-label="Close">×</button>
    <div class="gal"><div class="main"><img id="gm" src="${img(p.imgs[0])}" alt="${esc(p.name)}"></div>
      ${p.imgs.length>1?`<div class="thumbs">${p.imgs.map((n,i)=>`<button data-g="${n}" aria-current="${i===0}" aria-label="Photo ${i+1}"><img src="${img(n)}" alt=""></button>`).join("")}</div>`:""}</div>
    <div class="mb"><span class="brand">${brandLine(p)}</span><h2>${esc(p.name)}</h2><p class="d">${esc(p.desc)}</p>
      <span class="price"><small>SAR</small>${p.price.toLocaleString("en-US")}</span>
      <p class="ship">VAT included. ${p.price>=FREE_SHIP?"Free delivery across the Kingdom.":"Free delivery on orders over "+sar(FREE_SHIP)+"."}</p>
      <div class="cta"><button class="btn btn-main" data-add="${p.id}">Add to cart</button><button class="btn btn-wa" data-wa="${p.id}">Order on WhatsApp</button></div></div>`;
  $("#modal").classList.add("on"); lock(true); bind();
  $$("[data-g]").forEach(b => b.onclick = () => { $("#gm").src = img(b.dataset.g); $$("[data-g]").forEach(x=>x.setAttribute("aria-current", x===b)); });
  $("#mbox .x").focus();
}
$("#modal").onclick = e => { if (e.target.id === "modal") closeAll(); };
$("#openCart").onclick = openCart; $("#mCart").onclick = openCart; $("#closeCart").onclick = closeAll; $("#shade").onclick = closeAll;
document.addEventListener("keydown", e => { if (e.key === "Escape") closeAll(); });
function toast(t){ const el = $("#toast"); el.textContent = t; el.classList.add("on"); clearTimeout(el._t); el._t = setTimeout(() => el.classList.remove("on"), 1800); }

/* rail, characters, search, jumps */
const railIds = ["ml-doom","lego-76352","mask-fx","pop-1636","lego-76345","ml-lorddoom","titan-3pack","lego-76347","pop-1675","ml-thor","doom-statue","lego-76348"];
$("#rail").innerHTML = railIds.map(id => card(byId(id))).join("");
$("#ddCount").textContent = PRODUCTS.filter(p => p.tags.includes("doomsday")).length;
$("#chars").innerHTML = Object.entries(CHARS).map(([k,c]) => `<button class="char" data-hero="${k}" aria-pressed="false"><img src="${img(c.img)}" alt="" loading="lazy"><b>${c.name}</b><span>${PRODUCTS.filter(p=>p.hero===k).length} toys</span></button>`).join("");
$$("#chars .char").forEach(b => b.onclick = () => { state.hero = state.hero === b.dataset.hero ? null : b.dataset.hero; state.cat = "all"; render(); $("#shop").scrollIntoView({behavior:"smooth"}); });
let qt; $("#q").addEventListener("input", e => { clearTimeout(qt); qt = setTimeout(() => { state.q = e.target.value; render(); if (state.q) $("#shop").scrollIntoView({behavior:"smooth"}); }, 250); });
$$("[data-jump]").forEach(a => a.addEventListener("click", () => { state.cat = a.dataset.jump; state.hero = null; render(); }));
$("#sort").onchange = e => { state.sort = e.target.value; render(); };
$("#heroPrice").textContent = sar(byId("ml-doom").price);

/* countdown */
function tick(){
  const d = Math.max(0, RELEASE - Date.now());
  if (!d) { $("#countdown").innerHTML = '<div style="flex:1"><b>Now showing</b><small>in Saudi cinemas</small></div>'; return false; }
  const f = n => String(n).padStart(2,"0");
  $("#cd-d").textContent = Math.floor(d/864e5); $("#cd-h").textContent = f(Math.floor(d/36e5)%24);
  $("#cd-m").textContent = f(Math.floor(d/6e4)%60); $("#cd-s").textContent = f(Math.floor(d/1e3)%60);
  return true;
}
if (tick()) { const iv = setInterval(() => { if (!tick()) clearInterval(iv); }, 1000); }
$("#yr").textContent = new Date().getFullYear();

/* structured data for search engines */
$("#ld").textContent = JSON.stringify({"@context":"https://schema.org","@type":"ItemList","itemListElement":PRODUCTS.map((p,i)=>({"@type":"ListItem","position":i+1,"item":{"@type":"Product","name":p.name,"image":img(p.imgs[0]),"description":p.desc,"offers":{"@type":"Offer","priceCurrency":"SAR","price":p.price,"availability":"https://schema.org/InStock"}}}))});

render(); renderCart();
