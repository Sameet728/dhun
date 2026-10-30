import puppeteer from "puppeteer-core";
import fs from "node:fs";

const OUT = "shots";
fs.mkdirSync(OUT, { recursive: true });

const CHROME = "C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe";
const URL = "http://localhost:5178/";

const SECTIONS = [
  ["hero", "#top", 0],
  ["why", "#why", -60],
  ["tour-1", "#tour", -20],
  ["engine", "#engine", -60],
  ["gallery", "#gallery", -60],
  ["download", "#download", -60],
  ["faq", "#faq", -60],
  ["footer", "footer", -60],
];

const jump = (sel, extra = 0) =>
  `(() => {
     const el = document.querySelector(${JSON.stringify(sel)});
     if (!el) return -999;
     const y = el.getBoundingClientRect().top + window.scrollY - ${80 + extra};
     const l = window.__lenis;
     if (l) l.scrollTo(y, { immediate: true }); else window.scrollTo(0, Math.max(0, y));
     return Math.max(0, Math.round(y));
  })()`;

const browser = await puppeteer.launch({
  executablePath: CHROME,
  headless: "new",
  args: ["--no-sandbox", "--disable-dev-shm-usage", "--force-device-scale-factor=1"],
});
const errors = [];

async function shoot(label, width, height, plan) {
  const page = await browser.newPage();
  page.on("console", (m) => {
    if (m.type() === "error") errors.push(`[${label}] ${m.text()}`);
  });
  page.on("pageerror", (e) => errors.push(`[${label}] PAGEERROR ${e.message}`));
  page.on("requestfailed", (r) => errors.push(`[${label}] REQFAIL ${r.url()} ${r.failure()?.errorText}`));

  await page.setViewport({ width, height, deviceScaleFactor: 1 });
  await page.goto(URL, { waitUntil: "networkidle2", timeout: 60000 });
  await new Promise((r) => setTimeout(r, 2500));

  for (const [name, sel, off] of plan) {
    const y = await page.evaluate(jump(sel, off));
    if (y < 0) {
      errors.push(`[${label}] MISSING ${sel}`);
      continue;
    }
    await new Promise((r) => setTimeout(r, 1400));
    await page.screenshot({ path: `${OUT}/${label}-${name}.png` });
  }

  // mid-tour frames to prove the pinned steps advance
  if (label === "desktop") {
    for (const frac of [0.35, 0.62, 0.88]) {
      await page.evaluate((f) => {
        const el = document.querySelector("#tour");
        const rect = el.getBoundingClientRect();
        const total = el.offsetHeight - window.innerHeight;
        const y = rect.top + window.scrollY + total * f;
        const l = window.__lenis;
        if (l) l.scrollTo(y, { immediate: true });
        else window.scrollTo(0, y);
      }, frac);
      await new Promise((r) => setTimeout(r, 1200));
      await page.screenshot({ path: `${OUT}/desktop-tour-step-${Math.round(frac * 100)}.png` });
    }
  }

  await page.close();
}

await shoot("desktop", 1440, 900, SECTIONS);
await shoot("mobile", 390, 844, [
  ["hero", "#top", 0],
  ["why", "#why", -40],
  ["tour", "#tour", 0],
  ["download", "#download", -40],
  ["footer", "footer", -40],
]);

const tall = await browser.newPage();
await tall.setViewport({ width: 1440, height: 900 });
await tall.goto(URL, { waitUntil: "networkidle2" });
const dims = await tall.evaluate(() => ({
  docHeight: document.body.scrollHeight,
  overflowX: document.documentElement.scrollWidth > window.innerWidth,
  lenis: !!window.__lenis,
  fonts: getComputedStyle(document.querySelector("h1")).fontFamily,
}));
console.log(JSON.stringify(dims, null, 2));
await tall.close();

await browser.close();
console.log(errors.length ? "ISSUES:\n" + errors.join("\n") : "NO CONSOLE/NETWORK ERRORS");
console.log("shots:", fs.readdirSync(OUT).join(" "));
