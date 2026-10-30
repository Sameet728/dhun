import puppeteer from "puppeteer-core";
const b = await puppeteer.launch({ executablePath: "C:/Program Files/Google/Chrome/Application/chrome.exe", headless: "new", args: ["--no-sandbox"] });
const p = await b.newPage();
await p.setViewport({ width: 1440, height: 900 });
const errs = [];
p.on("pageerror", e => errs.push(e.message));
p.on("console", m => m.type() === "error" && errs.push(m.text()));
await p.evaluateOnNewDocument(() => localStorage.removeItem("dhun-theme"));
await p.goto("http://localhost:4188/", { waitUntil: "networkidle2" });
await new Promise(r => setTimeout(r, 1800));
const seq = [];
seq.push(await p.evaluate(() => document.documentElement.dataset.theme));
for (let i = 0; i < 3; i++) {
  await p.click('button[aria-label*="theme"]');
  await new Promise(r => setTimeout(r, 400));
  seq.push(await p.evaluate(() => ({
    t: document.documentElement.dataset.theme,
    bg: getComputedStyle(document.documentElement).backgroundColor,
    stored: localStorage.getItem("dhun-theme"),
    label: document.querySelector('button[aria-label*="theme"]').getAttribute("aria-label"),
  })));
}
// first-paint guard: does a fresh load with stored=light paint light immediately?
await p.evaluate(() => localStorage.setItem("dhun-theme", "light"));
await p.setContent("<html></html>");
await p.goto("http://localhost:4188/", { waitUntil: "domcontentloaded" });
const early = await p.evaluate(() => document.documentElement.dataset.theme);
console.log(JSON.stringify({ seq, earlyThemeAttr: early, errs }, null, 2));
await b.close();
