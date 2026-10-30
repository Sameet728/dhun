import puppeteer from "puppeteer-core";
const b = await puppeteer.launch({ executablePath: "C:/Program Files/Google/Chrome/Application/chrome.exe", headless: "new", args: ["--no-sandbox"] });
for (const t of ["dark","light"]) {
  const p = await b.newPage();
  await p.setViewport({width:1440,height:900,deviceScaleFactor:2});
  await p.goto("http://localhost:4188/", {waitUntil:"domcontentloaded"});
  await p.evaluate((x)=>localStorage.setItem("dhun-theme",x), t);
  await p.reload({waitUntil:"networkidle2"});
  await new Promise(r=>setTimeout(r,2200));
  const el = await p.$('a[href$=".apk"][download]');
  await el.screenshot({ path:`shots/cta-${t}.png` });
  await p.close();
}
await b.close();
