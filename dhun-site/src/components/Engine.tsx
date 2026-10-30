import { gsap } from "gsap";
import { ScrollTrigger } from "gsap/ScrollTrigger";
import { useLayoutEffect, useRef } from "react";
import { STACK, TRUTHS } from "../data/site";
import { IconShield } from "./icons";
import { Reveal, SectionHeading } from "./ui";

gsap.registerPlugin(ScrollTrigger);

const CHAIN = [
  { k: "Events", v: "played · skipped · liked" },
  { k: "Retrieval", v: "candidates from history" },
  { k: "Filters", v: "mood + language strictness" },
  { k: "Scoring", v: "affinity · recency · energy" },
  { k: "Diversity", v: "no single-artist collapse" },
  { k: "Up Next", v: "appended, endless" },
];

const METRICS = [
  { to: 123, label: "JVM unit tests", note: "engine decisions pinned" },
  { to: 30, suffix: "s", label: "Meaningful-listen floor", note: "below it, a track barely counts" },
  { to: 14, suffix: "d", label: "Taste half-life", note: "recency weighting" },
  { to: 121, suffix: " Hz", label: "Validated display", note: "8.3 ms per frame budget" },
];

function Counter({ to, suffix = "" }: { to: number; suffix?: string }) {
  const ref = useRef<HTMLSpanElement>(null);
  useLayoutEffect(() => {
    const el = ref.current;
    if (!el) return;
    const obj = { v: 0 };
    const ctx = gsap.context(() => {
      gsap.to(obj, {
        v: to,
        duration: 1.7,
        ease: "power2.out",
        scrollTrigger: { trigger: el, start: "top 88%", once: true },
        onUpdate: () => {
          el.textContent = `${Math.round(obj.v)}${suffix}`;
        },
      });
    });
    return () => ctx.revert();
  }, [to, suffix]);
  return <span ref={ref}>0{suffix}</span>;
}

export function Engine() {
  const chain = useRef<HTMLDivElement>(null);

  useLayoutEffect(() => {
    const el = chain.current;
    if (!el || window.matchMedia("(prefers-reduced-motion: reduce)").matches) return;
    const ctx = gsap.context(() => {
      gsap.fromTo(
        ".chain-beam",
        { x: "0%" },
        {
          x: "100%",
          duration: 3.4,
          ease: "sine.inOut",
          repeat: -1,
          repeatDelay: 0.6,
          scrollTrigger: { trigger: el, start: "top 85%" },
        },
      );
      gsap.from(".chain-node", {
        y: 26,
        opacity: 0,
        duration: 0.7,
        stagger: 0.09,
        ease: "power3.out",
        scrollTrigger: { trigger: el, start: "top 85%", once: true },
      });
    }, el);
    return () => ctx.revert();
  }, []);

  return (
    <section id="engine" className="relative mx-auto max-w-[74rem] px-6 py-28 sm:py-36">
      <SectionHeading
        eyebrow="Under the glass"
        title={
          <>
            The engine decides what plays next — <span className="gradient-text">in six stages</span>
          </>
        }
        lead="Dhun does not shuffle a random pool. It records what you truly finished, then runs retrieval, filtering, scoring and a diversity pass before anything reaches your queue. Each stage is its own tested file."
      />

      <div ref={chain} className="mt-16">
        <div className="relative overflow-hidden rounded-[1.7rem] border border-edge/8 bg-fill/[0.02] px-6 py-10">
          <div className="hairline absolute inset-x-0 top-1/2 h-px" />
          <div
            aria-hidden
            className="chain-beam absolute left-0 top-1/2 h-px w-1/3 -translate-y-1/2 bg-gradient-to-r from-transparent via-accent to-transparent"
          />
          <div className="relative grid grid-cols-2 gap-6 md:grid-cols-3 lg:grid-cols-6">
            {CHAIN.map((c, i) => (
              <div key={c.k} className="chain-node flex flex-col gap-2">
                <span className="font-display text-[0.7rem] tabular-nums tracking-[0.2em] text-fg/28">
                  {String(i + 1).padStart(2, "0")}
                </span>
                <span className="glass-soft rounded-xl px-3.5 py-3 font-display text-[0.92rem] font-semibold">
                  {c.k}
                </span>
                <span className="text-[0.75rem] leading-snug text-fg/40">{c.v}</span>
              </div>
            ))}
          </div>
        </div>
      </div>

      <div className="mt-6 grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        {METRICS.map((m, i) => (
          <Reveal key={m.label} delay={i * 0.06}>
            <div className="glass h-full rounded-[1.4rem] p-6">
              <div className="font-display text-[2.4rem] font-semibold leading-none tabular-nums">
                <Counter to={m.to} suffix={m.suffix ?? ""} />
              </div>
              <div className="mt-4 text-[0.86rem] font-medium text-fg/78">{m.label}</div>
              <div className="mt-1 text-[0.76rem] leading-snug text-fg/38">{m.note}</div>
            </div>
          </Reveal>
        ))}
      </div>

      <div className="mt-6 grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        {TRUTHS.map((t, i) => (
          <Reveal key={t.label} delay={i * 0.05}>
            <div className="relative h-full overflow-hidden rounded-[1.4rem] border border-accent/18 bg-accent/[0.05] p-6">
              <IconShield className="mb-4 h-5 w-5 text-accent" />
              <div className="font-display text-[1.55rem] font-semibold leading-none">{t.value}</div>
              <div className="mt-2.5 text-[0.84rem] font-medium text-fg/80">{t.label}</div>
              <p className="mt-2 text-[0.78rem] leading-relaxed text-fg/45">{t.body}</p>
            </div>
          </Reveal>
        ))}
      </div>

      <Reveal>
        <div className="mt-10 flex flex-wrap items-center gap-x-8 gap-y-4 border-t border-edge/8 pt-8">
          <span className="eyebrow">Built with</span>
          {STACK.map((s) => (
            <span key={s.name} className="group flex items-baseline gap-2">
              <span className="font-display text-[0.95rem] text-fg/85">{s.name}</span>
              <span className="text-[0.75rem] text-fg/32">{s.note}</span>
            </span>
          ))}
        </div>
      </Reveal>
    </section>
  );
}
