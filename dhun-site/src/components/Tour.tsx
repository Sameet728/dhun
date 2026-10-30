import { AnimatePresence, motion, useMotionValueEvent, useScroll, useTransform } from "framer-motion";
import { useRef, useState } from "react";
import { TOUR } from "../data/site";
import { IconArrow } from "./icons";

export function Tour() {
  const root = useRef<HTMLDivElement>(null);
  const [active, setActive] = useState(0);
  const { scrollYProgress } = useScroll({ target: root, offset: ["start start", "end end"] });

  useMotionValueEvent(scrollYProgress, "change", (p) => {
    const next = Math.min(TOUR.length - 1, Math.max(0, Math.floor(p * TOUR.length + 0.14)));
    setActive((cur) => (cur === next ? cur : next));
  });

  const tilt = useTransform(scrollYProgress, (p) => Math.sin(p * Math.PI * TOUR.length) * 3.2);
  const step = TOUR[active];

  return (
    <section id="tour" className="relative">
      <div ref={root} className="relative" style={{ height: `${TOUR.length * 118}vh` }}>
        <div className="sticky top-0 flex h-[100svh] items-center overflow-hidden">
          <div
            aria-hidden
            className="pointer-events-none absolute left-1/2 top-1/2 h-[46rem] w-[46rem] -translate-x-1/2 -translate-y-1/2 rounded-full opacity-50 blur-[120px]"
            style={{ background: "radial-gradient(circle, rgba(236,45,91,0.34), transparent 65%)" }}
          />

          <div className="relative mx-auto grid w-full max-w-[74rem] grid-cols-1 items-center gap-10 px-6 lg:grid-cols-[1fr_auto_1fr]">
            <div className="order-2 lg:order-1">
              <AnimatePresence mode="wait">
                <motion.div
                  key={active}
                  initial={{ opacity: 0, y: 34, filter: "blur(10px)" }}
                  animate={{ opacity: 1, y: 0, filter: "blur(0px)" }}
                  exit={{ opacity: 0, y: -28, filter: "blur(8px)" }}
                  transition={{ duration: 0.5, ease: [0.16, 1, 0.3, 1] }}
                >
                  <p className="eyebrow mb-4">{step.kicker}</p>
                  <h3 className="text-balance font-display text-[clamp(1.6rem,3.4vw,2.5rem)] font-semibold leading-[1.08]">
                    {step.title}
                  </h3>
                  <p className="mt-5 max-w-md text-[0.97rem] leading-relaxed text-fg/54">{step.body}</p>
                  <ul className="mt-7 space-y-3">
                    {step.bullets.map((b, i) => (
                      <motion.li
                        key={b}
                        initial={{ opacity: 0, x: -18 }}
                        animate={{ opacity: 1, x: 0 }}
                        transition={{ delay: 0.18 + i * 0.09, duration: 0.5, ease: [0.16, 1, 0.3, 1] }}
                        className="flex items-start gap-3 text-[0.88rem] text-fg/68"
                      >
                        <span className="mt-[7px] h-1.5 w-1.5 shrink-0 rounded-full bg-gradient-to-r from-[#EC2D5B] to-[#FF9DB2]" />
                        {b}
                      </motion.li>
                    ))}
                  </ul>
                </motion.div>
              </AnimatePresence>
            </div>

            <div className="order-1 mx-auto lg:order-2">
              <motion.div style={{ rotate: tilt }} className="relative h-[min(70vh,33rem)] w-[min(64vw,15.5rem)]">
                <AnimatePresence mode="popLayout">
                  <motion.div
                    key={active}
                    initial={{ opacity: 0, y: 46, scale: 0.93 }}
                    animate={{ opacity: 1, y: 0, scale: 1 }}
                    exit={{ opacity: 0, y: -40, scale: 0.95 }}
                    transition={{ duration: 0.62, ease: [0.16, 1, 0.3, 1] }}
                    className="absolute inset-0 z-20"
                  >
                    <div className="phone h-full">
                      <div
                        aria-hidden
                        className="pointer-events-none absolute -inset-10 -z-10 rounded-[5rem] opacity-80 blur-3xl"
                        style={{
                          background:
                            "radial-gradient(50% 42% at 46% 16%, rgba(236,45,91,0.6), transparent 70%), radial-gradient(46% 38% at 58% 86%, rgba(43,75,255,0.45), transparent 72%)",
                        }}
                      />
                      <div className="phone-notch" aria-hidden />
                      <div className="phone-screen h-full">
                        <img src={step.screens[0].src} alt={step.screens[0].alt} decoding="async" />
                      </div>
                    </div>
                  </motion.div>
                </AnimatePresence>

                {step.screens[1] && (
                  <motion.div
                    key={`${active}-sub`}
                    initial={{ opacity: 0, y: 30, rotate: 14 }}
                    animate={{ opacity: 1, y: 0, rotate: 7 }}
                    transition={{ delay: 0.22, duration: 0.7, ease: [0.16, 1, 0.3, 1] }}
                    className="absolute -right-[4%] top-[9%] z-10 hidden w-[52%] xl:block"
                  >
                    <div className="phone">
                      <div className="phone-notch" aria-hidden />
                      <div className="phone-screen">
                        <img src={step.screens[1].src} alt={step.screens[1].alt} decoding="async" />
                      </div>
                    </div>
                  </motion.div>
                )}
              </motion.div>
            </div>

            <div className="order-3 hidden lg:block">
              <div className="flex flex-col gap-3.5">
                {TOUR.map((t, i) => (
                  <div key={t.kicker} className="flex items-center gap-3">
                    <span className="h-px transition-all duration-500" style={{ width: i === active ? 34 : 14, background: i === active ? "var(--accent-ink)" : "color-mix(in oklab, var(--edge) 18%, transparent)" }} />
                    <span
                      className={`font-display text-[0.82rem] whitespace-nowrap transition-all duration-500 ${i === active ? "text-fg" : "text-fg/28"}`}
                    >
                      {t.rail}
                    </span>
                  </div>
                ))}
              </div>
            </div>
          </div>

          <div className="absolute bottom-8 left-1/2 flex -translate-x-1/2 items-center gap-3">
            <span className="text-[0.68rem] uppercase tracking-[0.28em] text-fg/32">
              {String(active + 1).padStart(2, "0")} / {String(TOUR.length).padStart(2, "0")}
            </span>
            <IconArrow className="h-4 w-4 animate-pulse text-fg/30" />
          </div>
        </div>
      </div>
    </section>
  );
}
