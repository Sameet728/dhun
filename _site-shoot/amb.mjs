import puppeteer from "puppeteer-core";
const b = await puppeteer.launch({ executablePath: "C:/Program Files/Google/Chrome/Application/chrome.exe", headless: "new", args: ["--no-sandbox"] });
for (const t of ["dark","light"]) {
  const p = await b.newPage();
  await p.setViewport({width:1440,height:900});
  await p.goto("http://localhost:4188/", {waitUntil:"domcontentloaded"});
  await p.evaluate((x)=>localStorage.setItem("dhun-theme",x), t);
  await p.reload({waitUntil:"networkidle2"});
  await new Promise(r=>setTimeout(r,1800));
  const o = await p.evaluate(() => {
    const ab = document.querySelector(".ambient b"), au = document.querySelector(".aurora b");
    const cs = ab && getComputedStyle(ab), cu = au && getComputedStyle(au);
    return { ambientChildOpacity: cs?.opacity, ambientChildBg: cs?.backgroundImage.slice(0,110),
             auroraChildBlend: cu?.mixBlendMode, auroraChildOpacity: cu?.opacity };
  });
  console.log(t, JSON.stringify(o));
  await p.close();
}
await b.close();
