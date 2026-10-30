import { motion, useMotionValueEvent, useScroll } from "framer-motion";
import { useState } from "react";
import { LINKS } from "../data/site";
import { scrollToId } from "../hooks/useMotion";
import { IconDownload, IconGithub } from "./icons";
import { ThemeToggle, Wordmark } from "./ui";

const NAV = [
  { id: "why", label: "Why Dhun" },
  { id: "tour", label: "Tour" },
  { id: "engine", label: "Engine" },
  { id: "gallery", label: "Screens" },
  { id: "faq", label: "FAQ" },
];

export function Nav() {
  const { scrollY } = useScroll();
  const [stuck, setStuck] = useState(false);

  useMotionValueEvent(scrollY, "change", (v) => setStuck(v > 40));

  return (
    <motion.header
      initial={{ y: -80, opacity: 0 }}
      animate={{ y: 0, opacity: 1 }}
      transition={{ duration: 1, delay: 0.2, ease: [0.16, 1, 0.3, 1] }}
      className="fixed inset-x-0 top-0 z-50 flex justify-center px-4 pt-3"
    >
      <motion.nav
        animate={{ width: stuck ? "min(100%, 46rem)" : "min(100%, 74rem)" }}
        transition={{ duration: 0.55, ease: [0.16, 1, 0.3, 1] }}
        className="relative flex items-center justify-between gap-4 rounded-full border px-4 py-2.5 sm:px-5"
        style={{
          borderColor: stuck ? "color-mix(in oklab, var(--edge) 12%, transparent)" : "transparent",
          boxShadow: stuck ? "0 18px 40px -22px var(--shadow-strong)" : "none",
          transition: "border-color .5s var(--ease-fluid), box-shadow .5s var(--ease-fluid)",
        }}
      >
        {/* The blurred plate fades instead of animating a colour, so it can
            resolve through the theme token rather than a hard-coded rgba. */}
        <span
          aria-hidden
          className="absolute inset-0 -z-10 rounded-full backdrop-blur-xl"
          style={{
            background: "var(--nav-stuck)",
            opacity: stuck ? 1 : 0,
            transition: "opacity .5s var(--ease-fluid)",
          }}
        />
        <button onClick={() => scrollToId("top")} className="shrink-0" aria-label="Dhun home">
          <Wordmark />
        </button>

        <div className="hidden items-center gap-1 md:flex">
          {NAV.map((item) => (
            <button
              key={item.id}
              onClick={() => scrollToId(item.id)}
              className="relative whitespace-nowrap rounded-full px-3.5 py-2 text-[0.83rem] text-fg/60 transition-colors hover:text-fg"
            >
              {item.label}
            </button>
          ))}
        </div>

        <div className="flex shrink-0 items-center gap-2">
          <ThemeToggle />
          <a
            href={LINKS.github}
            target="_blank"
            rel="noreferrer noopener"
            aria-label="GitHub"
            className="grid h-9 w-9 place-items-center rounded-full border border-edge/10 text-fg/65 transition hover:border-edge/25 hover:text-fg"
          >
            <IconGithub className="h-[17px] w-[17px]" />
          </a>
          <a
            href={LINKS.apk}
            download="Dhun.apk"
            className="group flex items-center gap-2 rounded-full bg-gradient-to-r from-[#C2184A] via-[#EC2D5B] to-[#FF8FA6] px-4 py-2 text-[0.8rem] font-semibold text-white shadow-[0_10px_30px_-12px_rgba(236,45,91,0.9)] transition hover:brightness-110"
          >
            <IconDownload className="h-4 w-4 transition-transform group-hover:translate-y-[1px]" />
            <span className="hidden sm:inline">Download APK</span>
            <span className="sm:hidden">APK</span>
          </a>
        </div>
      </motion.nav>
    </motion.header>
  );
}
