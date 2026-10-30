import { motion } from "framer-motion";
import { useState } from "react";
import { BUILD, LINKS, PERMISSIONS } from "../data/site";
import { scrollToId, usePrefersReducedMotion } from "../hooks/useMotion";
import { IconArrow, IconDownload, IconGithub, IconGlobe, IconShield } from "./icons";
import { Magnetic, SectionHeading } from "./ui";

const STEPS = [
  "Tap the download button — the APK is served straight from this site, no middleman.",
  "On Android, open the file and allow installing from this source when prompted.",
  "Install. It replaces any earlier Dhun build instead of conflicting with it.",
  "Grant the notification permission the first time playback starts, then press play.",
];

export function Download() {
  const [copied, setCopied] = useState(false);
  const reduced = usePrefersReducedMotion();

  const copyHash = async () => {
    try {
      await navigator.clipboard.writeText(BUILD.sha256);
      setCopied(true);
      setTimeout(() => setCopied(false), 1800);
    } catch {
      scrollToId("download");
    }
  };

  return (
    <section id="download" className="relative mx-auto max-w-[74rem] px-6 py-28 sm:py-36">
      <SectionHeading
        eyebrow="Get it"
        title={
          <>
            One file. <span className="gradient-text">No account, no store, no setup.</span>
          </>
        }
        lead="This is the same build running on the test phone today. It is debug-signed because it is a personal release rather than a Play Store listing — read that as a caveat, not a hidden catch."
      />

      <div className="mt-14 grid gap-5 lg:grid-cols-[1.15fr_1fr]">
        <motion.div className="glass relative overflow-hidden rounded-[1.8rem] p-8 sm:p-10">
          <div
            aria-hidden
            className="pointer-events-none absolute -right-24 -top-24 h-64 w-64 rounded-full bg-[#ec2d5b]/30 blur-3xl"
          />
          <div className="flex flex-wrap items-center gap-3">
            <span className="rounded-full bg-accent/14 px-3 py-1 font-display text-[0.72rem] tracking-wide text-accent">
              v{BUILD.version} · build {BUILD.versionCode}
            </span>
            <span className="text-[0.75rem] text-fg/35">Compiled {BUILD.built}</span>
          </div>

          <h3 className="mt-6 font-display text-[clamp(1.7rem,3.4vw,2.4rem)] font-semibold leading-tight">
            Dhun.apk — {BUILD.sizeMb} MB
          </h3>
          <p className="mt-3 max-w-md text-[0.92rem] leading-relaxed text-fg/50">
            Signed with the debug key, {BUILD.sizeBytes}. Requires {BUILD.minSdk}, targets {BUILD.targetSdk}.
            Package id <span className="text-fg/75">{BUILD.packageName}</span>.
          </p>

          <div className="mt-8 flex flex-wrap items-center gap-3">
            <Magnetic strength={0.28}>
              <a
                href={LINKS.apk}
                download="Dhun.apk"
                className="group relative flex items-center gap-3 overflow-hidden rounded-full bg-gradient-to-r from-[#C2184A] via-[#EC2D5B] to-[#FF9DB2] px-7 py-4 font-display text-[0.95rem] font-semibold text-white shadow-[0_22px_60px_-22px_rgba(236,45,91,0.95)]"
              >
                <span
                  className="absolute inset-0 -translate-x-full bg-gradient-to-r from-transparent via-white/35 to-transparent"
                  style={reduced ? undefined : { animation: "sheen 3.4s linear infinite" }}
                />
                <IconDownload className="relative h-5 w-5" />
                <span className="relative">Download for Android</span>
                <IconArrow className="relative h-4 w-4 transition-transform group-hover:translate-x-1" />
              </a>
            </Magnetic>
            <a
              href={LINKS.github}
              target="_blank"
              rel="noreferrer noopener"
              className="flex items-center gap-2 rounded-full border border-edge/14 px-5 py-4 font-display text-[0.9rem] text-fg/78 transition hover:border-edge/32 hover:text-fg"
            >
              <IconGithub className="h-4 w-4" />
              Source
            </a>
          </div>

          <button
            onClick={copyHash}
            className="mt-7 flex w-full items-start gap-3 rounded-xl border border-edge/8 bg-fill/[0.04] p-4 text-left transition hover:border-edge/20"
          >
            <IconShield className="mt-0.5 h-4 w-4 shrink-0 text-fg/40" />
            <span className="min-w-0">
              <span className="block text-[0.7rem] uppercase tracking-[0.2em] text-fg/35">
                SHA-256 · click to copy
              </span>
              <span className="mt-1.5 block break-all font-mono text-[0.72rem] leading-relaxed text-fg/55">
                {BUILD.sha256}
              </span>
              <span className="mt-1 block text-[0.72rem] text-accent">{copied ? "Copied" : ""}</span>
            </span>
          </button>
        </motion.div>

        <div className="grid gap-5">
          <div className="glass-soft rounded-[1.6rem] p-7">
            <p className="eyebrow mb-5">Install</p>
            <ol className="space-y-4">
              {STEPS.map((s, i) => (
                <li key={i} className="flex gap-4">
                  <span className="grid h-6 w-6 shrink-0 place-items-center rounded-full border border-edge/14 font-display text-[0.7rem] tabular-nums text-fg/55">
                    {i + 1}
                  </span>
                  <span className="text-[0.86rem] leading-relaxed text-fg/58">{s}</span>
                </li>
              ))}
            </ol>
          </div>

          <div className="glass-soft rounded-[1.6rem] p-7">
            <div className="mb-5 flex items-center justify-between">
              <p className="eyebrow">Permissions, and why</p>
              <span className="rounded-full bg-fill/6 px-2.5 py-1 text-[0.68rem] text-fg/45">
                {PERMISSIONS.length} total
              </span>
            </div>
            <ul className="space-y-3.5">
              {PERMISSIONS.map((p) => (
                <li key={p.name} className="flex flex-col gap-1">
                  <span className="font-mono text-[0.74rem] text-fg/72">{p.name}</span>
                  <span className="text-[0.78rem] leading-snug text-fg/38">{p.why}</span>
                </li>
              ))}
            </ul>
          </div>
        </div>
      </div>

      <div className="mt-5 flex flex-wrap items-center justify-between gap-4 rounded-[1.4rem] border border-edge/8 bg-fill/[0.02] px-7 py-5">
        <p className="max-w-2xl text-[0.82rem] leading-relaxed text-fg/42">
          Dhun is a personal, debug-signed build rather than a store release, and it carries no distribution
          licence. Treat it as a player for listening you are already allowed to do.
        </p>
        <a
          href={LINKS.website}
          target="_blank"
          rel="noreferrer noopener"
          className="flex items-center gap-2 text-[0.84rem] text-fg/55 transition hover:text-fg"
        >
          <IconGlobe className="h-4 w-4" />
          {LINKS.websiteLabel}
        </a>
      </div>
    </section>
  );
}
