// Renders Open Graph share images (1200x630) and app icons with Playwright.
// Usage: node tools/og.js   (run after python3 tools/build.py)
const { chromium } = require("playwright");
const fs = require("fs");
const path = require("path");

const ROOT = path.resolve(__dirname, "..");
const PUB = path.join(ROOT, "public");
const jobs = JSON.parse(fs.readFileSync(path.join(__dirname, "og-jobs.json"), "utf8"));
const font = (f) => "file://" + path.join(PUB, "assets/fonts", f);
const esc = (s) => String(s).replace(/[&<>]/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;" }[c]));

const css = `@font-face{font-family:C;src:url(${font("cairo-arabic.woff2")});font-weight:200 1000}
@font-face{font-family:C;src:url(${font("cairo-latin.woff2")});font-weight:200 1000;unicode-range:U+0000-00FF,U+2000-206F}
*{margin:0;box-sizing:border-box}body{width:1200px;height:630px;font-family:C,sans-serif;color:#f4efe2;overflow:hidden}`;

function ogHtml(j) {
  const img = "file://" + path.join(PUB, j.img.replace(/^\//, ""));
  return `<!doctype html><html dir="rtl"><head><meta charset="utf-8"><style>${css}
.bg{position:absolute;inset:0;background:radial-gradient(circle at 25% 40%,${j.color},#0b1410 62%),#0b1410}
.hex{position:absolute;inset:0;background-image:radial-gradient(rgba(255,255,255,.06) 1px,transparent 1px);background-size:22px 22px}
.img{position:absolute;left:60px;top:65px;width:500px;height:500px;border-radius:32px;box-shadow:0 0 90px rgba(47,143,91,.5);border:2px solid rgba(201,165,74,.5)}
.txt{position:absolute;right:60px;top:70px;width:560px;height:490px;display:flex;flex-direction:column;justify-content:center}
.brand{font-weight:900;font-size:34px;color:#c9a54a;letter-spacing:2px}
h1{font-weight:900;font-size:${j.title.length > 40 ? 44 : 58}px;line-height:1.25;margin:14px 0}
p{font-size:24px;line-height:1.45;color:#cfd8d2;white-space:pre-line;direction:ltr;text-align:right}
.pill{margin-top:22px;align-self:flex-start;background:#c9a54a;color:#0b1410;font-weight:900;font-size:24px;padding:8px 22px;border-radius:999px}
</style></head><body><div class="bg"></div><div class="hex"></div><img class="img" src="${img}">
<div class="txt"><div class="brand">عتاد · AATAD.STORE</div><h1>${esc(j.title)}</h1><p>${esc(j.sub)}</p><div class="pill">أصلي 100% · السعودية والإمارات 🇸🇦🇦🇪</div></div></body></html>`;
}

const iconHtml = (size) => `<!doctype html><html><head><style>*{margin:0}body{width:${size}px;height:${size}px;background:#0b1410;display:grid;place-items:center}</style></head>
<body><img src="file://${path.join(PUB, "favicon.svg")}" style="width:${Math.round(size * 0.82)}px;height:${Math.round(size * 0.82)}px"></body></html>`;

(async () => {
  const browser = await chromium.launch();
  const ctx = await browser.newContext({ viewport: { width: 1200, height: 630 }, deviceScaleFactor: 1 });
  const page = await ctx.newPage();
  const out = path.join(PUB, "assets/og");
  fs.mkdirSync(out, { recursive: true });
  const tmp = path.join(__dirname, ".og-tmp.html");
  for (const j of jobs) {
    fs.writeFileSync(tmp, ogHtml(j));
    await page.goto("file://" + tmp);
    await page.evaluate(() => document.fonts.ready);
    await page.screenshot({ path: path.join(out, j.key + ".jpg"), type: "jpeg", quality: 85 });
  }
  for (const s of [180, 192, 512, 32]) {
    await page.setViewportSize({ width: s, height: s });
    fs.writeFileSync(tmp, iconHtml(s));
    await page.goto("file://" + tmp);
    // icons are written to src/ (kept between builds) and public/
    const rel = s === 32 ? ["static/favicon.ico", "favicon.ico"] : [`assets/img/logo-${s}.png`, `assets/img/logo-${s}.png`];
    fs.mkdirSync(path.dirname(path.join(ROOT, "src", rel[0])), { recursive: true });
    await page.screenshot({ path: path.join(ROOT, "src", rel[0]), type: "png" }); // PNG-in-.ico works in all modern browsers
    fs.copyFileSync(path.join(ROOT, "src", rel[0]), path.join(PUB, rel[1]));
  }
  fs.unlinkSync(tmp);
  await browser.close();
  console.log(`Rendered ${jobs.length} OG images + icons`);
})();
