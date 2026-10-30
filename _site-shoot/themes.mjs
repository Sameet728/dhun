import puppeteer from "puppeteer-core";
import fs from "node:fs";

const OUT = "shots";
fs.mkdirSync(OUT, { recursive: true });
const CHROME = "C:/Program Files/Google/Chrome/Application/chrome.exe";
const URL = "http://localhost:4188/";

const SECTIONS = [
  ["hero", "#top", 0],
  ["why", "#why", -60],
  ["tour", "#tour", -40],
  ["engine", "#engine", -60],
  ["gallery", "#gallery", -60],
  ["download", "#download", -60],
  ["faq", "#faq", -60],
  ["footer", "footer", -60],
];

const browser = await puppeteer.launch({
  executablePath: CHROME,
  headless: "new",
  args: ["--no-sandbox", "--disable-dev-shm-usage"],
});

async function shoot(theme, width, height, dsf, tag) {
  const page = await browser.newPage();
  await page.setViewport({ width, height, deviceScaleFactor: dsf });
  const errors = [];
  page.on("pageerror", (e) => errors.push("PAGEERROR " + e.message));
  page.on("console", (m) => m.type() === "error" && errors.push("CONSOLE " + m.text()));
  page.on("requestfailed", (r) => errors.push("REQFAIL " + r.url()));

  await page.goto(URL, { waitUntil: "domcontentloaded" });
  await page.evaluate((t) => localStorage.setItem("dhun-theme", t), theme);
  await page.reload({ waitUntil: "networkidle2" });
  await new Promise((r) => setTimeout(r, 2600));

  const state = await page.evaluate(() => {
    const cs = getComputedStyle(document.documentElement);
    const body = getComputedStyle(document.body);
    const g = document.querySelector(".glass");
    return {
      attr: cs.getPropertyValue("content"),
      dataTheme: document.documentElement.dataset.theme,
      surface: cs.getPropertyValue("--surface").trim(),
      fg: cs.getPropertyValue("--fg").trim(),
      bodyColor: body.color,
      htmlBg: cs.backgroundColor,
      glassBorder: g ? getComputedStyle(g).borderTopColor : null,
      glassBg: g ? getComputedStyle(g).backgroundImage.slice(0, 70) : null,
      overflowX: document.documentElement.scrollWidth > window.innerWidth,
      lenis: !!window.__lenis,
      toggleLabel: document.querySelector('button[aria-label*="theme"]')?.getAttribute("aria-label"),
      gradText: document
        .querySelector(".gradient-text")
        ?.getAttribute("style") === null
        ? getComputedStyle(document.querySelector(".gradient-text")).backgroundImage.slice(0, 90)
        : "inline",
      ambientOpacity: getComputedStyle(document.querySelector(".ambient") || document.body).opacity,
    };
  });

  for (const [name, sel, extra] of SECTIONS) {
    await page.evaluate(
      (s, e) => {
        const el = document.querySelector(s);
        if (!el) return;
        const y = el.getBoundingClientRect().top + window.scrollY - (80 + e);
        const l = window.__lenis;
        if (l) l.scrollTo(y, { immediate: true });
        else window.scrollTo(0, Math.max(0, y));
      },
      sel,
      extra
    );
    await new Promise((r) => setTimeout(r, 1500));
    await page.screenshot({ path: `${OUT}/${tag}-${name}.png` });
  }

  // reload persistence check
  await page.reload({ waitUntil: "networkidle2" });
  await new Promise((r) => setTimeout(r, 1500));
  const persisted = await page.evaluate(() => document.documentElement.dataset.theme);
  await page.close();
  return { state, persisted, errors };
}

const dark = await shoot("dark", 1440, 900, 1, "th-dark");
const light = await shoot("light", 1440, 900, 1, "th-light");
const lightM = await shoot("light", 390, 844, 2, "th-light-m");
const darkM = await shoot("dark", 390, 844, 2, "th-dark-m");

console.log(JSON.stringify({ dark, light, lightM, darkM }, null, 2));
await browser.close();
