import puppeteer from "puppeteer-core";
import fs from "node:fs";

const OUT = "shots";
fs.mkdirSync(OUT, { recursive: true });
const CHROME = "C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe";
const URL = "http://localhost:4188/";

const browser = await puppeteer.launch({
  executablePath: CHROME,
  headless: "new",
  args: ["--no-sandbox", "--disable-dev-shm-usage", "--force-device-scale-factor=1"],
});
const page = await browser.newPage();
await page.setViewport({ width: 1440, height: 900, deviceScaleFactor: 1 });

const errors = [];
page.on("console", (m) => m.type() === "error" && errors.push(m.text()));
page.on("pageerror", (e) => errors.push("PAGEERROR: " + e.message));
page.on("requestfailed", (r) => errors.push("REQFAIL: " + r.url() + " " + r.failure()?.errorText));
page.on("response", (r) => r.status() >= 400 && errors.push(`HTTP ${r.status()}: ${r.url()}`));

await page.goto(URL, { waitUntil: "networkidle2", timeout: 60000 });
await new Promise((r) => setTimeout(r, 2500));

const report = await page.evaluate(() => {
  const apk = document.querySelector('a[href*="dhun.apk"]');
  return {
    docHeight: document.documentElement.scrollHeight,
    overflowX: document.documentElement.scrollWidth > window.innerWidth,
    lenis: !!window.__lenis,
    fonts: getComputedStyle(document.querySelector("h1")).fontFamily,
    apkHref: apk ? apk.getAttribute("href") : null,
    sections: [...document.querySelectorAll("section[id]")].map((s) => s.id),
    imgsBroken: [...document.querySelectorAll("img")].filter((i) => i.complete && i.naturalWidth === 0).map((i) => i.src),
  };
});

// verify the APK is actually served with bytes
const apkHead = await page.evaluate(async () => {
  const res = await fetch("/dhun.apk", { method: "GET", headers: { Range: "bytes=0-15" } });
  const buf = await res.arrayBuffer();
  return { status: res.status, type: res.headers.get("content-type"), bytes: buf.byteLength };
});

async function snap(name, sel, extra = 0) {
  const y = await page.evaluate(
    (s, e) => {
      const el = document.querySelector(s);
      if (!el) return -999;
      const top = el.getBoundingClientRect().top + window.scrollY - (80 + e);
      const l = window.__lenis;
      if (l) l.scrollTo(top, { immediate: true });
      else window.scrollTo(0, Math.max(0, top));
      return Math.max(0, Math.round(top));
    },
    sel,
    extra
  );
  await new Promise((r) => setTimeout(r, 1400));
  await page.screenshot({ path: `${OUT}/prod-${name}.png` });
  return y;
}

const marks = {};
for (const [n, s, e] of [
  ["hero", "#top", 0],
  ["why", "#why", -60],
  ["engine", "#engine", -60],
  ["download", "#download", -60],
  ["footer", "footer", -60],
]) {
  marks[n] = await snap(n, s, e);
}

await page.setViewport({ width: 390, height: 844, deviceScaleFactor: 2 });
await new Promise((r) => setTimeout(r, 1200));
marks["m-hero"] = await snap("mobile-hero", "#top", 0);
marks["m-download"] = await snap("mobile-download", "#download", -40);

console.log(JSON.stringify({ report, apkHead, marks, errors }, null, 2));
await browser.close();
