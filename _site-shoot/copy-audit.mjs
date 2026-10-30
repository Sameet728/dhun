import puppeteer from "puppeteer-core";

const CHROME = "C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe";
const FORBIDDEN = [
  "youtube",
  "yt music",
  "ytm",
  "innertube",
  "ytimg",
  "music.youtube",
  "lrclib",
  "lyrics.ovh",
  "where does the music come from",
];

const browser = await puppeteer.launch({
  executablePath: CHROME,
  headless: "new",
  args: ["--no-sandbox", "--disable-dev-shm-usage"],
});
const page = await browser.newPage();
await page.setViewport({ width: 1440, height: 900 });
const errors = [];
page.on("pageerror", (e) => errors.push(e.message));
page.on("console", (m) => m.type() === "error" && errors.push(m.text()));

await page.goto("http://localhost:5178/", { waitUntil: "networkidle2", timeout: 60000 });
// open every FAQ accordion so collapsed answers enter the DOM
await page.evaluate(() => window.__lenis?.scrollTo(document.body.scrollHeight, { immediate: true }));
await new Promise((r) => setTimeout(r, 1200));
const toggles = await page.$$button?.() ?? [];
await page.evaluate(() => {
  document.querySelectorAll("button[aria-expanded]").forEach((b) => b.click());
});
await new Promise((r) => setTimeout(r, 900));

const audit = await page.evaluate((words) => {
  const text = document.body.innerText.toLowerCase();
  const html = document.body.innerHTML.toLowerCase();
  return {
    faqOpenCount: document.querySelectorAll("button[aria-expanded='true']").length,
    faqTotal: document.querySelectorAll("button[aria-expanded]").length,
    hits: words.filter((w) => text.includes(w) || html.includes(w)),
    docHeight: document.documentElement.scrollHeight,
  };
}, FORBIDDEN);

async function snap(name, sel) {
  await page.evaluate((s) => {
    const el = document.querySelector(s);
    if (!el) return;
    const y = el.getBoundingClientRect().top + window.scrollY - 80;
    const l = window.__lenis;
    if (l) l.scrollTo(y, { immediate: true });
    else window.scrollTo(0, Math.max(0, y));
  }, sel);
  await new Promise((r) => setTimeout(r, 1400));
  await page.screenshot({ path: `shots/audit-${name}.png` });
}
await snap("faq", "#faq");
await snap("download", "#download");
await snap("engine", "#engine");

console.log(JSON.stringify({ audit, errors }, null, 2));
await browser.close();
