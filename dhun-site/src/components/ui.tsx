import { motion, useMotionValue, useSpring } from "framer-motion";
import { useRef, type ReactNode } from "react";
import type { Screen } from "../data/site";
import { useTheme } from "../hooks/useTheme";
import { IconMoon, IconSun } from "./icons";

export function Logo({ size = 34 }: { size?: number }) {
  return (
    <svg width={size} height={size} viewBox="0 0 108 108" aria-hidden="true">
      <defs>
        <linearGradient id="dhun-mark" x1="0" y1="108" x2="108" y2="0" gradientUnits="userSpaceOnUse">
          <stop offset="0" stopColor="#B3123F" />
          <stop offset="0.48" stopColor="#F43F5E" />
          <stop offset="1" stopColor="#FF9DB2" />
        </linearGradient>
      </defs>
      <rect width="108" height="108" rx="26" fill="url(#dhun-mark)" />
      <circle cx="54" cy="64" r="15.5" fill="none" stroke="#fff" strokeWidth="8.6" />
      <path d="M69.5 64V29" stroke="#fff" strokeWidth="8.6" strokeLinecap="round" />
      <circle cx="54" cy="64" r="4.6" fill="#fff" />
    </svg>
  );
}

export function Wordmark() {
  return (
    <span className="flex items-center gap-2.5">
      <Logo size={30} />
      <span className="font-display text-[1.28rem] font-semibold tracking-tight">Dhun</span>
    </span>
  );
}

export function SectionHeading({
  eyebrow,
  title,
  lead,
  align = "left",
}: {
  eyebrow: string;
  title: ReactNode;
  lead?: string;
  align?: "left" | "center";
}) {
  return (
    <div className={align === "center" ? "mx-auto max-w-3xl text-center" : "max-w-3xl"}>
      <Reveal>
        <p className="eyebrow mb-5">{eyebrow}</p>
      </Reveal>
      <Reveal delay={0.06}>
        <h2 className="text-balance text-[clamp(2rem,5.2vw,3.6rem)] font-semibold leading-[1.03]">{title}</h2>
      </Reveal>
      {lead && (
        <Reveal delay={0.12}>
          <p
            className={`mt-6 text-[1.02rem] leading-relaxed text-fg/55 ${align === "center" ? "mx-auto max-w-2xl" : "max-w-2xl"}`}
          >
            {lead}
          </p>
        </Reveal>
      )}
    </div>
  );
}

export function Reveal({
  children,
  delay = 0,
  y = 26,
}: {
  children: ReactNode;
  delay?: number;
  y?: number;
}) {
  return (
    <motion.div
      initial={{ opacity: 0, y, filter: "blur(6px)" }}
      whileInView={{ opacity: 1, y: 0, filter: "blur(0px)" }}
      viewport={{ once: true, margin: "-12% 0px" }}
      transition={{ duration: 0.85, delay, ease: [0.16, 1, 0.3, 1] }}
    >
      {children}
    </motion.div>
  );
}

/** Cursor-following magnetism, used on the two primary CTAs. */
export function Magnetic({ children, strength = 0.35 }: { children: ReactNode; strength?: number }) {
  const ref = useRef<HTMLSpanElement>(null);
  const mx = useMotionValue(0);
  const my = useMotionValue(0);
  const x = useSpring(mx, { stiffness: 190, damping: 16, mass: 0.4 });
  const y = useSpring(my, { stiffness: 190, damping: 16, mass: 0.4 });

  return (
    <motion.span
      ref={ref}
      style={{ x, y }}
      className="inline-block"
      onPointerMove={(e) => {
        if (e.pointerType !== "mouse" || !ref.current) return;
        const r = ref.current.getBoundingClientRect();
        mx.set((e.clientX - (r.left + r.width / 2)) * strength);
        my.set((e.clientY - (r.top + r.height / 2)) * strength);
      }}
      onPointerLeave={() => {
        mx.set(0);
        my.set(0);
      }}
    >
      {children}
    </motion.span>
  );
}

export function Phone({
  screen,
  className = "",
  glow = true,
}: {
  screen: Screen;
  className?: string;
  glow?: boolean;
}) {
  return (
    <div className={`phone ${className}`}>
      {glow && (
        <div
          aria-hidden
          className="pointer-events-none absolute -inset-6 -z-10 rounded-[3.5rem] opacity-70 blur-3xl"
          style={{
            background:
              "radial-gradient(60% 50% at 50% 20%, rgba(236,45,91,0.55), transparent 70%), radial-gradient(50% 45% at 50% 85%, rgba(43,75,255,0.4), transparent 72%)",
          }}
        />
      )}
      <div className="phone-notch" aria-hidden />
      <div className="phone-screen">
        <img src={screen.src} alt={screen.alt} loading="eager" decoding="async" />
      </div>
    </div>
  );
}

export function Equalizer() {
  return (
    <span className="eq" aria-hidden>
      <i />
      <i />
      <i />
      <i />
      <i />
    </span>
  );
}

export function Pill({ children }: { children: ReactNode }) {
  return (
    <span className="glass-soft inline-flex items-center gap-2 rounded-full px-3.5 py-1.5 text-[0.72rem] font-medium tracking-wide text-fg/70">
      {children}
    </span>
  );
}

/* Shows the mode you would switch to, not the one you are in. */
export function ThemeToggle() {
  const { isLight, toggle } = useTheme();
  return (
    <button
      onClick={toggle}
      aria-label={isLight ? "Switch to dark theme" : "Switch to light theme"}
      title={isLight ? "Dark" : "Light"}
      className="grid h-9 w-9 place-items-center rounded-full border border-edge/10 text-fg/65 transition hover:border-edge/25 hover:text-fg"
    >
      <motion.span
        key={isLight ? "moon" : "sun"}
        initial={{ y: 14, opacity: 0, rotate: -50, scale: 0.7 }}
        animate={{ y: 0, opacity: 1, rotate: 0, scale: 1 }}
        transition={{ type: "spring", stiffness: 340, damping: 22 }}
        className="grid place-items-center"
      >
        {isLight ? <IconMoon className="h-[17px] w-[17px]" /> : <IconSun className="h-[17px] w-[17px]" />}
      </motion.span>
    </button>
  );
}
