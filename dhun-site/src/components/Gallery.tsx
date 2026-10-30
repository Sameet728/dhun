import { motion, useScroll, useTransform } from "framer-motion";
import { useRef } from "react";
import { GALLERY } from "../data/site";
import { SectionHeading } from "./ui";

function GalleryCard({ index, total }: { index: number; total: number }) {
  const screen = GALLERY[index];
  const ref = useRef<HTMLDivElement>(null);
  const { scrollYProgress } = useScroll({
    target: ref,
    offset: ["start end", "end start"],
  });
  const y = useTransform(scrollYProgress, [0, 1], [70, -70]);
  const rotate = useTransform(
    scrollYProgress,
    [0, 1],
    index % 2 === 0 ? [7, -5] : [-6, 8],
  );

  return (
    <motion.div
      ref={ref}
      style={{ y, rotate }}
      className="shrink-0"
      whileHover={{ scale: 1.04, rotate: 0, transition: { type: "spring", stiffness: 240, damping: 20 } }}
    >
      <div className="phone w-[15rem] sm:w-[17rem]">
        <div className="phone-notch" aria-hidden />
        <div className="phone-screen">
          <img src={screen.src} alt={screen.alt} loading="lazy" decoding="async" />
        </div>
      </div>
      <div className="mt-4 flex items-center gap-2 pl-2">
        <span className="font-display text-[0.7rem] tabular-nums text-fg/25">
          {String(index + 1).padStart(2, "0")}
        </span>
        <span className="text-[0.85rem] text-fg/60">{screen.label}</span>
        <span className="ml-auto text-[0.65rem] text-fg/18">{index + 1}/{total}</span>
      </div>
    </motion.div>
  );
}

export function Gallery() {
  const track = useRef<HTMLDivElement>(null);
  const { scrollXProgress } = useScroll({ container: track });

  return (
    <section id="gallery" className="relative overflow-hidden py-28 sm:py-36">
      <div className="mx-auto max-w-[74rem] px-6">
        <SectionHeading
          eyebrow="Real captures"
          title={
            <>
              Nine screens, shot on the <span className="gradient-text">phone it runs on</span>
            </>
          }
          lead="Every image is a screenshot taken from Dhun on the OnePlus it is validated on — no mockups, no retouched renders, no invented states. These particular captures predate the current four-slot dock, so the navigation you see is one revision behind the APK you download."
        />
      </div>

      <div className="relative mt-16">
        <div
          ref={track}
          className="flex gap-12 overflow-x-auto px-[max(1.5rem,calc((100vw-74rem)/2))] pb-10 [scrollbar-width:none] [&::-webkit-scrollbar]:hidden"
          style={{ scrollSnapType: "x mandatory" }}
        >
          {GALLERY.map((_, i) => (
            <div key={i} style={{ scrollSnapAlign: "center" }} className="flex">
              <GalleryCard index={i} total={GALLERY.length} />
            </div>
          ))}
        </div>
        <div className="mx-auto mt-2 h-px w-[min(28rem,70vw)] overflow-hidden rounded-full bg-fill/8">
          <motion.div
            className="h-full origin-left bg-gradient-to-r from-[#EC2D5B] to-[#FF9DB2]"
            style={{ scaleX: useTransform(scrollXProgress, [0, 1], [0.08, 1]) }}
          />
        </div>
      </div>
    </section>
  );
}
