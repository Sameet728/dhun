import puppeteer from "puppeteer-core";

const CHROME = "C:/Program Files/Google/Chrome/Application/chrome.exe";
const browser = await puppeteer.launch({ executablePath: CHROME, headless: "new", args: ["--no-sandbox", "--disable-dev-shm-usage"] });

for (const theme of ["dark", "light"]) {
  const page = await browser.newPage();
  await page.setViewport({ width: 1440, height: 900 });
  await page.goto("http://localhost:4188/", { waitUntil: "domcontentloaded" });
  await page.evaluate((t) => localStorage.setItem("dhun-theme", t), theme);
  await page.reload({ waitUntil: "networkidle2" });
  await new Promise((r) => setTimeout(r, 2000));

  const out = await page.evaluate(() => {
    const g = document.querySelector(".gradient-text");
    const amb = document.querySelector(".ambient");
    const aur = document.querySelector(".aurora");
    const mark = [...document.querySelectorAll(".gradient-text")].map((e) => {
      const cs = getComputedStyle(e);
      return { tag: e.tagName, text: e.textContent.trim().slice(0, 34), image: cs.backgroundImage.slice(0, 120) };
    });
    return {
      gradientComputed: g ? getComputedStyle(g).backgroundImage : null,
      gradientCount: mark.length,
      sample: mark.slice(0, 3),
      ambientExists: !!amb,
      ambientOpacity: amb ? getComputedStyle(amb).opacity : null,
      ambientBg: amb ? getComputedStyle(amb).background.slice(0, 140) : null,
      auroraBlend: aur ? getComputedStyle(aur).mixBlendMode : null,
      themeColorMeta: document.querySelector('meta[name="theme-color"]')?.content,
    };
  });
  console.log(theme, JSON.stringify(out, null, 2));
  await page.close();
}
await browser.close();
