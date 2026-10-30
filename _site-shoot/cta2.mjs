import puppeteer from "puppeteer-core";
const b = await puppeteer.launch({ executablePath: "C:/Program Files/Google/Chrome/Application/chrome.exe", headless: "new", args: ["--no-sandbox"] });
for (const t of ["dark","light"]) {
  const p = await b.newPage();
  await p.setViewport({width:1440,height:900,deviceScaleFactor:2});
  await p.goto("http://localhost:4188/", {waitUntil:"domcontentloaded"});
  await p.evaluate((x)=>localStorage.setItem("dhun-theme",x), t);
  await p.reload({waitUntil:"networkidle2"});
  await new Promise(r=>setTimeout(r,2200));
  const handle = await p.evaluateHandle(() => [...document.querySelectorAll("a")].find(a=>a.textContent.includes("Download the APK")));
  const info = await p.evaluate((el) => {
    const chip = [...el.querySelectorAll("span")].find(s=>/MB/.test(s.textContent));
    const cs = getComputedStyle(chip), pa = getComputedStyle(el);
    return { chipColor: cs.color, chipBg: cs.backgroundColor, parentColor: pa.color };
  }, handle);
  console.log(t, JSON.stringify(info));
  await handle.screenshot({ path:`shots/cta-hero-${t}.png` });
  await p.close();
}
await b.close();
