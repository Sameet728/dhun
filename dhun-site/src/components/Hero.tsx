import { gsap } from "gsap";
import { ScrollTrigger } from "gsap/ScrollTrigger";
import { useLayoutEffect, useRef } from "react";
import { BUILD, LINKS, SCREENS } from "../data/site";
import { scrollToId, usePrefersReducedMotion } from "../hooks/useMotion";
import { IconArrow, IconDownload, IconGithub, IconPlay } from "./icons";
import { Equalizer, Magnetic, Pill } from "./ui";

gsap.registerPlugin(ScrollTrigger);

function Words({ text, className = "" }: { text: string; className?: string }) {
  return (
    <span className={className}>
      {text.split(" ").map((w, i) => (
        <span key={`${w}-${i}`} className="word-mask inline-block overflow-hidden align-bottom">
          <span className="word inline-block">{w}&nbsp;</span>
        </span>
      ))}
    </span>
  );
}

export function Hero() {
  const root = useRef<HTMLElement>(null);
  const reduced = usePrefersReducedMotion();

  useLayoutEffect(() => {
    if (reduced) return;
    const ctx = gsap.context(() => {
      const tl = gsap.timeline({ defaults: { ease: "power4.out" } });
      tl.from(".word", { yPercent: 118, duration: 1.15, stagger: 0.055 }, 0.15)
        .from(".hero-fade", { y: 22, opacity: 0, duration: 0.9, stagger: 0.11 }, 0.6)
        .from(".hero-phone", { y: 90, opacity: 0, rotate: 4, duration: 1.5, ease: "expo.out" }, 0.35)
        .from(".hero-phone-behind", { y: 130, opacity: 0, duration: 1.6, ease: "expo.out" }, 0.55)
        .from(".hero-chip", { scale: 0.7, opacity: 0, duration: 0.7, ease: "back.out(2)" }, 1.1);

      gsap.to(".hero-phone", {
        y: -110,
        rotate: -2.2,
        ease: "none",
        scrollTrigger: { trigger: root.current, start: "top top", end: "bottom top", scrub: 0.8 },
      });
      gsap.to(".hero-phone-behind", {
        y: -190,
        rotate: 7,
        ease: "none",
        scrollTrigger: { trigger: root.current, start: "top top", end: "bottom top", scrub: 0.8 },
      });
      gsap.to(".hero-inner", {
        y: 70,
        opacity: 0.25,
        ease: "none",
        scrollTrigger: { trigger: root.current, start: "top top", end: "70% top", scrub: 0.6 },
      });
    }, root);
    return () => ctx.revert();
  }, [reduced]);

  return (
    <section ref={root} id="top" className="grain relative min-h-[100svh] overflow-hidden pb-24 pt-28">
      <div className="aurora" aria-hidden>
        <b />
        <b />
        <b />
      </div>

      <div className="hero-inner relative mx-auto grid max-w-[74rem] grid-cols-1 items-center gap-16 px-6 lg:grid-cols-[1.05fr_0.95fr]">
        <div>
          <div className="hero-fade mb-7 flex flex-wrap items-center gap-2.5">
            <Pill>
              <span className="relative flex h-2 w-2">
                <span className="pulse-ring absolute inline-flex h-full w-full rounded-full bg-accent" />
                <span className="relative inline-flex h-2 w-2 rounded-full bg-[#ec2d5b]" />
              </span>
              Android · Jetpack Compose · Media3
            </Pill>
            <Pill>v{BUILD.version} · {BUILD.sizeMb} MB</Pill>
          </div>

          <h1 className="text-[clamp(2.75rem,8.2vw,5.5rem)] font-semibold leading-[0.94]">
            <Words text="Music that" className="block" />
            <Words text="flows like" className="block" />
            <span className="word-mask inline-block overflow-hidden align-bottom">
              <span className="word inline-block gradient-text">liquid glass</span>
            </span>
          </h1>

          <p className="hero-fade mt-7 max-w-xl text-[1.08rem] leading-relaxed text-fg/58">
            Dhun is a free Android player with a genuine liquid-glass interface, a recommendation engine
            that learns from what you actually finish, and downloads that still work when the signal doesn't.
            No account, no ads, nothing tracking you.
          </p>

          <div className="hero-fade mt-10 flex flex-wrap items-center gap-3.5">
            <Magnetic>
              <a
                href={LINKS.apk}
                download="Dhun.apk"
                className="group relative flex items-center gap-3 overflow-hidden rounded-full bg-gradient-to-r from-[#C2184A] via-[#EC2D5B] to-[#FF8FA6] px-7 py-4 font-display text-[0.95rem] font-semibold text-white shadow-[0_22px_60px_-22px_rgba(236,45,91,0.95)]"
              >
                <span className="absolute inset-0 -translate-x-full bg-gradient-to-r from-transparent via-white/35 to-transparent transition-transform duration-700 group-hover:translate-x-full" />
                <IconDownload className="h-5 w-5" />
                Download the APK
                <span className="ml-1 rounded-full bg-black/35 px-2.5 py-1 text-[0.7rem] font-medium tabular-nums">
                  {BUILD.sizeMb} MB
                </span>
              </a>
            </Magnetic>

            <button
              onClick={() => scrollToId("tour")}
              className="group flex items-center gap-2.5 rounded-full border border-edge/14 px-6 py-4 font-display text-[0.93rem] text-fg/80 transition hover:border-edge/30 hover:text-fg"
            >
              <IconPlay className="h-4 w-4 transition-transform group-hover:scale-110" />
              Take the tour
              <IconArrow className="h-4 w-4 -translate-x-1 opacity-0 transition-all group-hover:translate-x-0 group-hover:opacity-100" />
            </button>

            <a
              href={LINKS.github}
              target="_blank"
              rel="noreferrer noopener"
              className="flex items-center gap-2 px-1 py-4 text-[0.88rem] text-fg/45 transition hover:text-fg"
            >
              <IconGithub className="h-4 w-4" />
              {LINKS.githubLabel}
            </a>
          </div>

          <div className="hero-fade mt-12 flex flex-wrap items-center gap-x-8 gap-y-4 border-t border-edge/8 pt-7">
            {[
              { k: "Android", v: "8.0 and up" },
              { k: "Unit tests", v: `${BUILD.tests} green` },
              { k: "Trackers", v: "0 SDKs" },
              { k: "Auto-queue", v: "endless" },
            ].map((s, i) => (
              <div key={s.k} className="flex items-center gap-3">
                {i === 3 && <Equalizer />}
                <div>
                  <div className="font-display text-[1.05rem] font-semibold leading-none">{s.v}</div>
                  <div className="mt-1.5 text-[0.7rem] uppercase tracking-[0.2em] text-fg/35">{s.k}</div>
                </div>
              </div>
            ))}
          </div>
        </div>

        <div className="relative mx-auto h-[min(62vh,34rem)] w-[min(84vw,23rem)] max-w-none">
          <div className="hero-phone-behind absolute right-0 top-8 w-[62%] rotate-[9deg] opacity-95">
            <div className="phone">
              <div className="phone-notch" aria-hidden />
              <div className="phone-screen">
                <img src={SCREENS.player.src} alt={SCREENS.player.alt} decoding="async" />
              </div>
            </div>
          </div>

          <div className="hero-phone absolute left-0 top-0 w-[74%]">
            <div className="phone">
              <div
                aria-hidden
                className="pointer-events-none absolute -inset-8 -z-10 rounded-[4rem] opacity-80 blur-3xl"
                style={{
                  background:
                    "radial-gradient(55% 45% at 45% 18%, rgba(236,45,91,0.6), transparent 70%), radial-gradient(50% 40% at 60% 84%, rgba(43,75,255,0.45), transparent 72%)",
                }}
              />
              <div className="phone-notch" aria-hidden />
              <div className="phone-screen">
                <img src={SCREENS.listenNow.src} alt={SCREENS.listenNow.alt} fetchPriority="high" decoding="async" />
              </div>
            </div>
          </div>

          <div className="hero-chip glass absolute -right-2 bottom-8 flex items-center gap-3 rounded-2xl px-4 py-3">
            <span className="grid h-9 w-9 place-items-center rounded-full bg-gradient-to-br from-[#EC2D5B] to-[#FF9DB2]">
              <IconPlay className="h-4 w-4 text-fg" />
            </span>
            <div className="leading-tight">
              <div className="text-[0.82rem] font-medium">Auto-queue is on</div>
              <div className="text-[0.72rem] text-fg/45">Next ten tracks already picked</div>
            </div>
          </div>
        </div>
      </div>

      <button
        onClick={() => scrollToId("why")}
        className="hero-fade absolute bottom-7 left-1/2 hidden -translate-x-1/2 flex-col items-center gap-2 text-[0.66rem] uppercase tracking-[0.3em] text-fg/32 transition hover:text-fg/70 md:flex"
      >
        Scroll
        <span className="h-10 w-px bg-gradient-to-b from-edge/45 to-transparent" />
      </button>
    </section>
  );
}
