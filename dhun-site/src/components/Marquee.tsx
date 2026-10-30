import { useEffect, useRef } from "react";
import { gsap } from "gsap";

const ITEMS = [
  "Liquid glass, really rendered",
  "Mood-aware auto-queue",
  "Offline downloads",
  "Synced lyrics",
  "Endless Up Next",
  "Five accent palettes",
  "Zero tracking SDKs",
  "Drag reorder",
  "Sleep timer",
  "Playback speed",
  "Live charts & albums",
  "No account, ever",
];

export function Marquee() {
  const track = useRef<HTMLDivElement>(null);

  useEffect(() => {
    const el = track.current;
    if (!el || window.matchMedia("(prefers-reduced-motion: reduce)").matches) return;
    const distance = el.scrollWidth / 2;
    const tween = gsap.to(el, { x: -distance, duration: 42, ease: "none" });
    const onWheel = (e: WheelEvent) => {
      gsap.to(tween, { progress: tween.progress() + e.deltaY * 0.00035, duration: 0.5, overwrite: "auto" });
    };
    el.addEventListener("wheel", onWheel, { passive: true });
    return () => {
      el.removeEventListener("wheel", onWheel);
      tween.kill();
    };
  }, []);

  const strip = (
    <div className="flex shrink-0 items-center gap-10 pr-10">
      {ITEMS.map((t) => (
        <span key={t} className="flex items-center gap-10 whitespace-nowrap font-display text-[0.95rem] tracking-tight text-fg/45">
          {t}
          <span className="h-1.5 w-1.5 rounded-full bg-[#ec2d5b]/70" aria-hidden />
        </span>
      ))}
    </div>
  );

  return (
    <div className="relative overflow-hidden border-y border-edge/7 bg-fill/[0.015] py-6">
      <div className="marquee-track" ref={track} style={{ display: "flex", width: "max-content" }}>
        {strip}
        {strip}
      </div>
      <div className="pointer-events-none absolute inset-y-0 left-0 w-32 bg-gradient-to-r from-surface to-transparent" />
      <div className="pointer-events-none absolute inset-y-0 right-0 w-32 bg-gradient-to-l from-surface to-transparent" />
    </div>
  );
}
