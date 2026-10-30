import { motion } from "framer-motion";
import { BUILD, LINKS } from "../data/site";
import { scrollToId } from "../hooks/useMotion";
import { IconArrow, IconDownload, IconGithub, IconGlobe } from "./icons";
import { Logo } from "./ui";

const COLUMNS = [
  {
    title: "The app",
    links: [
      { label: "Why Dhun", to: "why" },
      { label: "Feature tour", to: "tour" },
      { label: "The engine", to: "engine" },
      { label: "Screens", to: "gallery" },
    ],
  },
  {
    title: "Get it",
    links: [
      { label: "Download APK", href: LINKS.apk },
      { label: "FAQ", to: "faq" },
      { label: "Source on GitHub", href: LINKS.github },
      { label: "Back to top", to: "top" },
    ],
  },
];

export function Footer() {
  return (
    <footer className="relative overflow-hidden border-t border-edge/8 pt-24">
      <div
        aria-hidden
        className="pointer-events-none absolute inset-x-0 -top-40 h-80 opacity-60 blur-[110px]"
        style={{ background: "radial-gradient(50% 60% at 50% 100%, rgba(236,45,91,0.4), transparent 70%)" }}
      />

      <div className="relative mx-auto max-w-[74rem] px-6">
        <div className="grid gap-14 pb-16 lg:grid-cols-[1.3fr_1fr_1fr]">
          <div>
            <div className="flex items-center gap-3">
              <Logo size={40} />
              <span className="font-display text-[1.7rem] font-semibold tracking-tight">Dhun</span>
            </div>
            <p className="mt-5 max-w-sm text-[0.92rem] leading-relaxed text-fg/48">
              A liquid-glass music player for Android — free, untracked, and built to feel like the
              interface should have been this way all along.
            </p>
            <a
              href={LINKS.apk}
              download="Dhun.apk"
              className="group mt-7 inline-flex items-center gap-2.5 rounded-full border border-edge/14 px-5 py-3 font-display text-[0.88rem] transition hover:border-accent/50 hover:text-accent"
            >
              <IconDownload className="h-4 w-4 transition-transform group-hover:translate-y-[1px]" />
              Download {BUILD.sizeMb} MB APK
            </a>
          </div>

          {COLUMNS.map((col) => (
            <div key={col.title}>
              <p className="eyebrow mb-5">{col.title}</p>
              <ul className="space-y-3">
                {col.links.map((l) => (
                  <li key={l.label}>
                    {"href" in l && l.href ? (
                      <a
                        href={l.href}
                        {...(l.href.startsWith("http") ? { target: "_blank", rel: "noreferrer noopener" } : { download: "Dhun.apk" })}
                        className="group inline-flex items-center gap-2 text-[0.9rem] text-fg/52 transition hover:text-fg"
                      >
                        {l.label}
                        <IconArrow className="h-3.5 w-3.5 -translate-x-1 opacity-0 transition-all group-hover:translate-x-0 group-hover:opacity-70" />
                      </a>
                    ) : (
                      <button
                        onClick={() => scrollToId(l.to!)}
                        className="group inline-flex items-center gap-2 text-[0.9rem] text-fg/52 transition hover:text-fg"
                      >
                        {l.label}
                        <IconArrow className="h-3.5 w-3.5 -translate-x-1 opacity-0 transition-all group-hover:translate-x-0 group-hover:opacity-70" />
                      </button>
                    )}
                  </li>
                ))}
              </ul>
            </div>
          ))}
        </div>

        <motion.div
          initial={{ opacity: 0, y: 30 }}
          whileInView={{ opacity: 1, y: 0 }}
          viewport={{ once: true, margin: "-60px" }}
          transition={{ duration: 0.9, ease: [0.16, 1, 0.3, 1] }}
          className="glass relative mb-8 flex flex-col items-start justify-between gap-6 overflow-hidden rounded-[1.7rem] p-8 sm:flex-row sm:items-center"
        >
          <div className="flex items-center gap-4">
            <span className="grid h-12 w-12 place-items-center rounded-full bg-gradient-to-br from-[#C2184A] via-[#EC2D5B] to-[#FF9DB2] font-display text-[1.1rem] font-semibold">
              SP
            </span>
            <div>
              <p className="font-display text-[1.15rem] font-semibold">Made by Sameet Pisal</p>
              <p className="mt-1 text-[0.84rem] text-fg/45">Design, engineering and the late nights.</p>
            </div>
          </div>
          <div className="flex flex-wrap items-center gap-3">
            <a
              href={LINKS.website}
              target="_blank"
              rel="noreferrer noopener"
              className="flex items-center gap-2 rounded-full border border-edge/12 px-4 py-2.5 text-[0.85rem] text-fg/65 transition hover:border-edge/30 hover:text-fg"
            >
              <IconGlobe className="h-4 w-4" />
              {LINKS.websiteLabel}
            </a>
            <a
              href={LINKS.github}
              target="_blank"
              rel="noreferrer noopener"
              className="flex items-center gap-2 rounded-full border border-edge/12 px-4 py-2.5 text-[0.85rem] text-fg/65 transition hover:border-edge/30 hover:text-fg"
            >
              <IconGithub className="h-4 w-4" />
              {LINKS.githubLabel}
            </a>
          </div>
        </motion.div>

        <div className="flex flex-col gap-3 border-t border-edge/8 py-8 text-[0.76rem] text-fg/32 sm:flex-row sm:items-center sm:justify-between">
          <span>
            v{BUILD.version} · {BUILD.packageName} · built against {BUILD.targetSdk}
          </span>
          <span>No ads. No analytics. No trackers.</span>
        </div>
      </div>

      <div
        aria-hidden
        className="pointer-events-none select-none overflow-hidden pb-4 text-center font-display text-[clamp(4rem,19vw,15rem)] font-bold leading-[0.78] tracking-tighter text-fg/[0.045]"
      >
        DHUN
      </div>
    </footer>
  );
}
