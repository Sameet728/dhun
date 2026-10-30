import {
  motion,
  useMotionValue,
  useScroll,
  useSpring,
  useTransform,
} from "framer-motion";
import { useEffect, useRef, useState } from "react";
import { LINKS } from "../data/site";
import { scrollToId } from "../hooks/useMotion";
import { IconGithub, IconGlobe } from "./icons";

export function CreditRail() {
  const ref = useRef<HTMLDivElement>(null);
  const [tucked, setTucked] = useState(false);
  const x = useMotionValue(0);
  const y = useMotionValue(0);
  const sx = useSpring(x, { stiffness: 130, damping: 18, mass: 0.5 });
  const sy = useSpring(y, { stiffness: 130, damping: 18, mass: 0.5 });
  const rotate = useTransform(sx, [-90, 90], [-6, 6]);

  useEffect(() => {
    const onMove = (e: PointerEvent) => {
      if (e.pointerType !== "mouse" || !ref.current) return;
      const r = ref.current.getBoundingClientRect();
      const dx = e.clientX - (r.left + r.width / 2);
      const dy = e.clientY - (r.top + r.height / 2);
      if (Math.abs(dx) > 520 || Math.abs(dy) > 520) {
        x.set(0);
        y.set(0);
        return;
      }
      x.set(dx * 0.045);
      y.set(dy * 0.045);
    };
    const reset = () => {
      x.set(0);
      y.set(0);
    };
    window.addEventListener("pointermove", onMove);
    window.addEventListener("pointerdown", reset);
    return () => {
      window.removeEventListener("pointermove", onMove);
      window.removeEventListener("pointerdown", reset);
    };
  }, [x, y]);

  useEffect(() => {
    const target = document.getElementById("download");
    if (!target) return;
    const io = new IntersectionObserver(
      ([entry]) => setTucked(entry.isIntersecting),
      { rootMargin: "-45% 0px -45% 0px" }
    );
    io.observe(target);
    return () => io.disconnect();
  }, []);

  return (
    <motion.div
      ref={ref}
      initial={{ opacity: 0, y: 24 }}
      animate={{ opacity: tucked ? 0 : 1, y: tucked ? 24 : 0 }}
      transition={{ type: "spring", stiffness: 190, damping: 26 }}
      aria-hidden={tucked}
      style={{ x: sx, y: sy, rotate, pointerEvents: tucked ? "none" : "auto" }}
      className="fixed bottom-6 right-6 z-40 hidden lg:block"
    >
      <div className="glass group flex items-center gap-2.5 rounded-full p-2.5 transition-all duration-500 ease-[var(--ease-fluid)] hover:pr-4 focus-within:pr-4">
        <a
          href={LINKS.github}
          target="_blank"
          rel="noreferrer noopener"
          aria-label="Sameet Pisal on GitHub"
          title="github.com/Sameet728"
          className="grid h-8 w-8 place-items-center rounded-full bg-fill/6 text-fg/65 transition hover:bg-fill/14 hover:text-fg"
        >
          <IconGithub className="h-4 w-4" />
        </a>
        <a
          href={LINKS.website}
          target="_blank"
          rel="noreferrer noopener"
          aria-label="Sameet Pisal website"
          title={LINKS.websiteLabel}
          className="grid h-8 w-8 place-items-center rounded-full bg-fill/6 text-fg/65 transition hover:bg-fill/14 hover:text-fg"
        >
          <IconGlobe className="h-4 w-4" />
        </a>
        <button
          onClick={() => scrollToId("download")}
          aria-label="Made by Sameet Pisal — go to the download"
          className="max-w-0 overflow-hidden whitespace-nowrap text-left text-[0.78rem] text-fg/58 opacity-0 transition-all duration-500 ease-[var(--ease-fluid)] group-hover:max-w-[13rem] group-hover:opacity-100 group-focus-within:max-w-[13rem] group-focus-within:opacity-100"
        >
          <span className="block pl-1">Made by Sameet Pisal</span>
        </button>
      </div>
    </motion.div>
  );
}

export function ScrollProgress() {
  const { scrollYProgress } = useScroll();
  const scaleX = useSpring(scrollYProgress, { stiffness: 120, damping: 26, restDelta: 0.001 });
  return (
    <motion.div
      style={{ scaleX }}
      className="fixed inset-x-0 top-0 z-50 h-[2px] origin-left bg-gradient-to-r from-[#C2184A] via-[#EC2D5B] to-[#FF9DB2]"
    />
  );
}
