/* aatad.store — vanilla JS, no dependencies */
(function () {
  "use strict";
  var C = window.AATAD || {}, T = C.t || {}, L = C.lang || "ar";
  var $ = function (s, r) { return (r || document).querySelector(s); };
  var $$ = function (s, r) { return Array.prototype.slice.call((r || document).querySelectorAll(s)); };
  var store = {
    get: function (k, d) { try { var v = localStorage.getItem("aatad_" + k); return v === null ? d : JSON.parse(v); } catch (e) { return d; } },
    set: function (k, v) { try { localStorage.setItem("aatad_" + k, JSON.stringify(v)); } catch (e) {} }
  };
  var fmt = function (n) { return (Math.round(n * 100) / 100).toLocaleString(L === "ar" ? "ar-SA-u-nu-latn" : "en-US"); };

  /* ---------- analytics ---------- */
  function track(ev, data) {
    data = data || {};
    try {
      if (window.gtag) gtag("event", ev, data);
      if (window.fbq) { var m = { add_to_cart: "AddToCart", begin_checkout: "InitiateCheckout", view_item: "ViewContent", share: "Lead" }; if (m[ev]) fbq("track", m[ev], data); }
      if (window.ttq) { var t = { add_to_cart: "AddToCart", begin_checkout: "InitiateCheckout", view_item: "ViewContent" }; if (t[ev]) ttq.track(t[ev], data); }
      if (window.snaptr) { var s = { add_to_cart: "ADD_CART", begin_checkout: "START_CHECKOUT", view_item: "VIEW_CONTENT", share: "SHARE" }; if (s[ev]) snaptr("track", s[ev], data); }
    } catch (e) {}
  }

  /* ---------- toast ---------- */
  var toastEl = $("[data-toast]"), toastT;
  function toast(msg) { if (!toastEl) return; toastEl.textContent = msg; toastEl.classList.add("show"); clearTimeout(toastT); toastT = setTimeout(function () { toastEl.classList.remove("show"); }, 2200); }

  /* ---------- language preference ---------- */
  $$("[data-lang-switch]").forEach(function (a) { a.addEventListener("click", function () { store.set("lang", a.getAttribute("data-lang-switch")); }); });
  if (location.pathname === "/" && store.get("lang", "") === "en" && !(document.referrer || "").startsWith(location.origin)) { location.replace("/en/" + location.search); return; }

  /* ---------- currency ---------- */
  function detectCur() {
    var c = store.get("cur", "");
    if (c) return c;
    try { var tz = Intl.DateTimeFormat().resolvedOptions().timeZone || ""; if (/Dubai|Muscat/.test(tz)) return "AED"; } catch (e) {}
    return "SAR";
  }
  var CUR = detectCur();
  function money(sar, aed) { return fmt(CUR === "AED" ? aed : sar) + " " + C.cur[CUR]; }
  function paintPrices() {
    $$(".price[data-sar], .price-inline[data-sar]").forEach(function (el) { el.textContent = money(+el.dataset.sar, +el.dataset.aed); });
    $$("[data-currency]").forEach(function (s) { s.value = CUR; });
  }
  $$("[data-currency]").forEach(function (s) { s.addEventListener("change", function () { CUR = s.value; store.set("cur", CUR); paintPrices(); renderCart(); }); });

  /* ---------- referral ---------- */
  var qs = new URLSearchParams(location.search);
  var inRef = qs.get("ref");
  if (inRef && /^AT[A-Z0-9]{5}$/.test(inRef)) { store.set("ref_in", inRef); if (!store.get("code", "")) store.set("code", inRef); }
  var myRef = store.get("ref_me", "");
  if (!myRef) { var ch = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"; myRef = "AT"; for (var i = 0; i < 5; i++) myRef += ch[Math.floor(Math.random() * ch.length)]; store.set("ref_me", myRef); }
  function withRef(u) { try { var x = new URL(u, location.origin); x.searchParams.set("ref", myRef); return x.toString(); } catch (e) { return u; } }
  $$("[data-ref-code]").forEach(function (el) { el.textContent = myRef; });
  $$("[data-ref-copy]").forEach(function (b) { b.addEventListener("click", function () { copy(withRef(C.domain + C.base)); track("share", { method: "ref_link" }); }); });

  /* ---------- copy ---------- */
  function copy(text) {
    var done = function () { toast(T.copied); };
    if (navigator.clipboard && window.isSecureContext) navigator.clipboard.writeText(text).then(done, function () { fallback(); });
    else fallback();
    function fallback() { var ta = document.createElement("textarea"); ta.value = text; document.body.appendChild(ta); ta.select(); try { document.execCommand("copy"); done(); } catch (e) {} ta.remove(); }
  }
  $$("[data-copy]").forEach(function (b) { b.addEventListener("click", function () { copy(b.dataset.copy); store.set("code", b.dataset.copy); }); });

  /* ---------- share ---------- */
  function share(net, text, link) {
    link = withRef(link);
    var enc = encodeURIComponent, full = text + " " + link, href = "";
    if (net === "native" && navigator.share) { navigator.share({ title: document.title, text: text, url: link }).catch(function () {}); track("share", { method: "native" }); return; }
    if (net === "whatsapp" || net === "native") href = "https://wa.me/?text=" + enc(full);
    else if (net === "x") href = "https://x.com/intent/post?text=" + enc(text) + "&url=" + enc(link);
    else if (net === "telegram") href = "https://t.me/share/url?url=" + enc(link) + "&text=" + enc(text);
    else if (net === "snapchat") href = "https://www.snapchat.com/scan?attachmentUrl=" + enc(link);
    else if (net === "copy") { copy(full); track("share", { method: "copy" }); return; }
    window.open(href, "_blank", "noopener");
    track("share", { method: net });
  }
  document.addEventListener("click", function (ev) {
    var b = ev.target.closest(".share [data-net]"); if (!b) return;
    var box = b.closest("[data-share]"); share(b.dataset.net, box.dataset.text, box.dataset.url);
  });

  /* ---------- cart ---------- */
  var cart = store.get("cart", []);
  function save() { store.set("cart", cart); renderCart(); }
  function addItem(d, qty) {
    qty = Math.max(1, Math.min(10, qty || 1));
    var f = cart.filter(function (x) { return x.slug === d.slug; })[0];
    if (f) f.qty = Math.min(10, f.qty + qty); else cart.push({ slug: d.slug, ar: d.ar, en: d.en, sar: d.sar, aed: d.aed, img: d.img, qty: qty });
    save(); toast(T.added);
    track("add_to_cart", { currency: CUR, value: (CUR === "AED" ? d.aed : d.sar) * qty, items: [{ item_id: d.slug, quantity: qty }] });
  }
  function dataOf(b) { return { slug: b.dataset.add, ar: b.dataset.nameAr, en: b.dataset.nameEn, sar: +b.dataset.sar, aed: +b.dataset.aed, img: b.dataset.img }; }
  function qtyVal() { var q = $("[data-qty]"); return q ? parseInt(q.value, 10) || 1 : 1; }
  document.addEventListener("click", function (ev) {
    var b = ev.target.closest("[data-add]");
    if (b && !b.hasAttribute("data-buy-now")) { addItem(dataOf(b), b.hasAttribute("data-with-qty") ? qtyVal() : 1); if (!b.closest(".card")) openDrawer(); return; }
    var bn = ev.target.closest("[data-buy-now]");
    if (bn) { addItem(dataOf(bn), qtyVal()); location.href = C.base + "cart/"; }
  });
  function totals() {
    var sub = 0, n = 0;
    cart.forEach(function (x) { sub += (CUR === "AED" ? x.aed : x.sar) * x.qty; n += x.qty; });
    var code = store.get("code", ""), valid = codeValid(code);
    var disc = valid ? Math.round(sub * C.pct) / 100 : 0;
    var fs = CUR === "AED" ? C.fsAed : C.fsSar, fee = CUR === "AED" ? C.feeAed : C.feeSar;
    var ship = n === 0 || sub - disc >= fs ? 0 : fee;
    return { sub: sub, n: n, disc: disc, ship: ship, total: sub - disc + ship, fs: fs, code: valid ? code : "" };
  }
  function codeValid(c) { c = (c || "").trim().toUpperCase(); return !!c && (c === C.code || (/^AT[A-Z0-9]{5}$/.test(c) && c !== myRef)); }
  function renderCart() {
    var t = totals();
    $$("[data-cart-count]").forEach(function (el) { el.textContent = t.n; });
    var name = function (x) { return L === "ar" ? x.ar : x.en; };
    var linesHtml = cart.length ? cart.map(function (x, i) {
      return '<div class="line"><img src="' + x.img + '" alt="" width="64" height="64"><div><b>' + esc(name(x)) + '</b><span class="price-inline">' + money(x.sar * x.qty, x.aed * x.qty) +
        '</span><div class="q"><button type="button" data-dec="' + i + '" aria-label="-">−</button><span>' + x.qty + '</span><button type="button" data-inc="' + i + '" aria-label="+">+</button></div></div>' +
        '<button class="rm" type="button" data-rm="' + i + '">' + T.remove + "</button></div>";
    }).join("") : '<p class="muted">' + T.empty + "</p>";
    $$("[data-cart-lines]").forEach(function (el) { el.innerHTML = linesHtml; });
    var pct = Math.min(100, Math.round(((t.sub - t.disc) / t.fs) * 100));
    var freeMsg = t.n ? (t.ship === 0 ? T.free_ok : T.to_free.replace("{x}", fmt(t.fs - (t.sub - t.disc)) + " " + C.cur[CUR])) : "";
    var sumHtml = t.n ? '<div class="sum"><p class="small">' + freeMsg + '</p><div class="bar"><i style="width:' + pct + '%"></i></div>' +
      "<p><span>" + T.subtotal + "</span><span>" + fmt(t.sub) + " " + C.cur[CUR] + "</span></p>" +
      (t.disc ? "<p><span>" + T.discount + " (" + t.code + ")</span><span>−" + fmt(t.disc) + " " + C.cur[CUR] + "</span></p>" : "") +
      "<p><span>" + T.shipping + "</span><span>" + (t.ship ? fmt(t.ship) + " " + C.cur[CUR] : T.free) + "</span></p>" +
      '<p class="tot"><span>' + T.total + "</span><span>" + fmt(t.total) + " " + C.cur[CUR] + "</span></p></div>" : "";
    $$("[data-cart-summary]").forEach(function (el) { el.innerHTML = sumHtml; });
  }
  function esc(s) { return String(s).replace(/[&<>"]/g, function (c) { return { "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;" }[c]; }); }
  document.addEventListener("click", function (ev) {
    var t = ev.target, i;
    if ((i = t.getAttribute("data-inc")) !== null) { cart[i].qty = Math.min(10, cart[i].qty + 1); save(); }
    else if ((i = t.getAttribute("data-dec")) !== null) { cart[i].qty--; if (cart[i].qty < 1) cart.splice(i, 1); save(); }
    else if ((i = t.getAttribute("data-rm")) !== null) { cart.splice(i, 1); save(); }
  });
  var drawer = $("[data-drawer]");
  function openDrawer() { if (drawer) { drawer.classList.add("open"); drawer.setAttribute("aria-hidden", "false"); } }
  function closeDrawer() { if (drawer) { drawer.classList.remove("open"); drawer.setAttribute("aria-hidden", "true"); } }
  $$("[data-cart-open]").forEach(function (b) { b.addEventListener("click", function () { if (location.pathname.indexOf("/cart/") > -1) return; openDrawer(); }); });
  $$("[data-cart-close]").forEach(function (b) { b.addEventListener("click", closeDrawer); });
  if (drawer) drawer.addEventListener("click", function (ev) { if (ev.target === drawer) closeDrawer(); });
  document.addEventListener("keydown", function (ev) { if (ev.key === "Escape") closeDrawer(); });

  /* ---------- checkout via WhatsApp ---------- */
  var form = $("[data-checkout]");
  if (form) {
    var ci = $("[data-code-in]", form); ci.value = store.get("code", "");
    $("[data-code-apply]", form).addEventListener("click", function () {
      var v = ci.value.trim().toUpperCase(); if (codeValid(v)) { store.set("code", v); toast(T.code_ok); } else { store.set("code", ""); toast(T.code_bad); } renderCart();
    });
    var cs = $("[data-country]", form); cs.value = CUR === "AED" ? "AE" : "SA";
    cs.addEventListener("change", function () { CUR = cs.value === "AE" ? "AED" : "SAR"; store.set("cur", CUR); paintPrices(); renderCart(); });
    form.addEventListener("submit", function (ev) {
      ev.preventDefault();
      if (!cart.length) { toast(T.empty); return; }
      var f = new FormData(form), get = function (k) { return (f.get(k) || "").toString().trim(); };
      if (!get("name") || !get("phone") || !get("city")) { toast(T.fill); return; }
      var t = totals(), name = function (x) { return L === "ar" ? x.ar : x.en; };
      var lines = ["🛒 " + T.order_title, ""];
      cart.forEach(function (x) { lines.push("• " + name(x) + " × " + x.qty + " = " + fmt((CUR === "AED" ? x.aed : x.sar) * x.qty) + " " + CUR); });
      lines.push("", T.subtotal + ": " + fmt(t.sub) + " " + CUR);
      if (t.disc) lines.push(T.discount + " (" + t.code + "): −" + fmt(t.disc) + " " + CUR);
      lines.push(T.shipping + ": " + (t.ship ? fmt(t.ship) + " " + CUR : T.free), "*" + T.total + ": " + fmt(t.total) + " " + CUR + "*", "",
        T.name + ": " + get("name"), T.phone + ": " + get("phone"), T.country + ": " + get("country"), T.city + ": " + get("city"));
      if (get("address")) lines.push(T.address + ": " + get("address"));
      lines.push(T.payment + ": " + get("payment"));
      if (get("notes")) lines.push(T.notes + ": " + get("notes"));
      var r = store.get("ref_in", ""); if (r) lines.push(T.ref + ": " + r);
      var msg = encodeURIComponent(lines.join("\n"));
      track("begin_checkout", { currency: CUR, value: t.total });
      if (C.wa) window.location.href = "https://wa.me/" + C.wa + "?text=" + msg;
      else window.location.href = "mailto:hello@aatad.store?subject=" + encodeURIComponent(T.order_title) + "&body=" + msg;
    });
  }

  /* ---------- countdown ---------- */
  var target = Date.parse(C.target);
  var cdBig = $("[data-countdown]"), cdMini = $("[data-cd-text]");
  function pad(n) { return (n < 10 ? "0" : "") + n; }
  function tick() {
    var diff = target - Date.now();
    if (isNaN(target)) return;
    if (diff <= 0) {
      if (cdBig) { cdBig.classList.add("done"); cdBig.textContent = T.released; }
      if (cdMini) { var p = cdMini.parentNode; p.textContent = T.released; }
      return true;
    }
    var d = Math.floor(diff / 864e5), h = Math.floor(diff / 36e5) % 24, m = Math.floor(diff / 6e4) % 60, s = Math.floor(diff / 1e3) % 60;
    if (cdBig) { $("[data-cd-d]", cdBig).textContent = d; $("[data-cd-h]", cdBig).textContent = pad(h); $("[data-cd-m]", cdBig).textContent = pad(m); $("[data-cd-s]", cdBig).textContent = pad(s); }
    if (cdMini) cdMini.textContent = d + " " + T.d + " " + pad(h) + ":" + pad(m) + ":" + pad(s);
  }
  if (!tick()) { var iv = setInterval(function () { if (tick()) clearInterval(iv); }, 1000); }

  /* ---------- filter / sort / search ---------- */
  var bar = $("[data-filterbar]");
  if (bar) {
    var gridEl = bar.nextElementSibling, cards = $$(".card", gridEl), state = { line: "all", q: (qs.get("q") || "").toLowerCase() };
    var si = $("[data-search]", bar); if (si) { si.value = qs.get("q") || ""; si.addEventListener("input", function () { state.q = si.value.toLowerCase().trim(); apply(); }); }
    $$("[data-filter]", bar).forEach(function (b) { b.addEventListener("click", function () { $$("[data-filter]", bar).forEach(function (x) { x.classList.remove("is-on"); }); b.classList.add("is-on"); state.line = b.dataset.filter; apply(); }); });
    var so = $("[data-sort]", bar); so.addEventListener("change", function () {
      var sorted = cards.slice(); if (so.value === "low") sorted.sort(function (a, b) { return a.dataset.price - b.dataset.price; }); else if (so.value === "high") sorted.sort(function (a, b) { return b.dataset.price - a.dataset.price; });
      sorted.forEach(function (c) { gridEl.appendChild(c); });
    });
    function apply() {
      var shown = 0;
      cards.forEach(function (c) { var ok = (state.line === "all" || c.dataset.line === state.line) && (!state.q || c.dataset.name.indexOf(state.q) > -1); c.hidden = !ok; if (ok) shown++; });
      var nr = $("[data-noresult]"); if (nr) nr.hidden = shown > 0;
    }
    apply();
  }

  /* ---------- product page: view event + sticky bar ---------- */
  var pdp = $("[data-product]");
  if (pdp) {
    track("view_item", { currency: "SAR", value: +pdp.dataset.sar, items: [{ item_id: pdp.dataset.product }] });
    var sticky = $("[data-sticky]"), mainBtn = $("[data-with-qty]");
    if (sticky && mainBtn && "IntersectionObserver" in window) new IntersectionObserver(function (en) { sticky.classList.toggle("show", !en[0].isIntersecting); }).observe(mainBtn);
  }

  /* ---------- quiz ---------- */
  var qbox = $("[data-quiz-box]");
  if (qbox) {
    var Q = JSON.parse($("[data-quiz-data]").textContent), idx = 0, score = {};
    function q() {
      if (idx >= Q.questions.length) return result();
      var it = Q.questions[idx];
      qbox.innerHTML = '<div class="progress"><i style="width:' + (idx / Q.questions.length * 100) + '%"></i></div><p class="muted small">' +
        T.q_of.replace("{i}", idx + 1).replace("{n}", Q.questions.length) + "</p><h2>" + esc(it.q) + '</h2><div class="quiz-opts">' +
        it.a.map(function (a) { return '<button type="button" data-k="' + a[1] + '">' + esc(a[0]) + "</button>"; }).join("") + "</div>";
    }
    function result() {
      var best = Object.keys(score).sort(function (a, b) { return score[b] - score[a]; })[0] || "doom", r = Q.results[best];
      var shareUrl = C.domain + C.base + "quiz/";
      qbox.innerHTML = '<div class="quiz-res"><p class="muted">' + T.your_result + "</p><h2>" + esc(r.name) + '</h2><img src="' + r.img + '" alt="' + esc(r.name) + '"><p>' + esc(r.text) + "</p>" +
        '<div class="share" data-share data-text="' + esc(T.share_quiz.replace("{r}", r.name)) + '" data-url="' + shareUrl + '"><button type="button" data-net="native">📤</button><button type="button" data-net="whatsapp">WhatsApp</button><button type="button" data-net="snapchat">Snapchat</button><button type="button" data-net="x">X</button><button type="button" data-net="copy">🔗</button></div>' +
        '<p><a class="btn btn-primary" href="' + r.url + '">' + esc(T.shop_result.replace("{r}", r.name)) + '</a> <button class="btn btn-ghost" type="button" data-retake>' + T.retake + "</button></p></div>";
      track("quiz_complete", { result: best });
    }
    qbox.addEventListener("click", function (ev) {
      var b = ev.target.closest("[data-k]"); if (b) { score[b.dataset.k] = (score[b.dataset.k] || 0) + 1; idx++; q(); return; }
      if (ev.target.closest("[data-retake]")) { idx = 0; score = {}; q(); }
    });
    q();
  }

  paintPrices();
  renderCart();
})();
