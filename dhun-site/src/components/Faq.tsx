import { AnimatePresence, motion } from "framer-motion";
import { useState } from "react";
import { FAQ } from "../data/site";
import { IconChevron } from "./icons";
import { Reveal, SectionHeading } from "./ui";

export function Faq() {
  const [open, setOpen] = useState<number | null>(0);

  return (
    <section id="faq" className="relative mx-auto max-w-[74rem] px-6 py-28 sm:py-36">
      <SectionHeading
        eyebrow="Straight answers"
        title="The questions this app deserves"
        lead="No invented numbers, no vague promises. If something is a limitation, it is written here."
      />

      <div className="mt-14 grid gap-10 lg:grid-cols-[0.8fr_1.2fr]">
        <Reveal>
          <div className="glass-soft sticky top-28 rounded-[1.5rem] p-7">
            <p className="font-display text-[1.05rem] font-semibold leading-snug">
              Built by one person, tested on one phone, shipped as a file.
            </p>
            <p className="mt-4 text-[0.86rem] leading-relaxed text-fg/48">
              Dhun is validated on a OnePlus Nord CE5. Other devices absolutely run it, but I only claim what I
              have watched happen with my own eyes on that hardware.
            </p>
            <div className="mt-6 flex items-center gap-3 border-t border-edge/8 pt-5">
              <span className="relative flex h-2.5 w-2.5">
                <span className="pulse-ring absolute inline-flex h-full w-full rounded-full bg-accent" />
                <span className="relative inline-flex h-2.5 w-2.5 rounded-full bg-[#22c55e]" />
              </span>
              <span className="text-[0.8rem] text-fg/55">{BUILD_LINE}</span>
            </div>
          </div>
        </Reveal>

        <div className="divide-y divide-edge/8 border-y border-edge/8">
          {FAQ.map((item, i) => {
            const isOpen = open === i;
            return (
              <div key={item.q}>
                <button
                  onClick={() => setOpen(isOpen ? null : i)}
                  className="flex w-full items-center gap-6 py-6 text-left"
                  aria-expanded={isOpen}
                >
                  <span className="font-display text-[0.72rem] tabular-nums text-fg/25">
                    {String(i + 1).padStart(2, "0")}
                  </span>
                  <span
                    className={`flex-1 font-display text-[1.02rem] font-medium transition-colors sm:text-[1.15rem] ${isOpen ? "text-fg" : "text-fg/72"}`}
                  >
                    {item.q}
                  </span>
                  <motion.span
                    animate={{ rotate: isOpen ? 180 : 0 }}
                    transition={{ duration: 0.4, ease: [0.16, 1, 0.3, 1] }}
                    className="grid h-7 w-7 shrink-0 place-items-center rounded-full border border-edge/12 text-fg/55"
                  >
                    <IconChevron className="h-4 w-4" />
                  </motion.span>
                </button>
                <AnimatePresence initial={false}>
                  {isOpen && (
                    <motion.div
                      initial={{ height: 0, opacity: 0 }}
                      animate={{ height: "auto", opacity: 1 }}
                      exit={{ height: 0, opacity: 0 }}
                      transition={{ duration: 0.45, ease: [0.16, 1, 0.3, 1] }}
                      className="overflow-hidden"
                    >
                      <p className="max-w-2xl pb-7 pl-[3.4rem] pr-8 text-[0.92rem] leading-relaxed text-fg/50">
                        {item.a}
                      </p>
                    </motion.div>
                  )}
                </AnimatePresence>
              </div>
            );
          })}
        </div>
      </div>
    </section>
  );
}

const BUILD_LINE = "Current build v1.0.0 · 123 unit tests green";
