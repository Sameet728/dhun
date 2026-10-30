import { motion } from "framer-motion";
import { WHY } from "../data/site";
import { ICON_MAP } from "./icons";
import { Reveal, SectionHeading } from "./ui";

export function Why() {
  return (
    <section id="why" className="relative mx-auto max-w-[74rem] px-6 py-28 sm:py-36">
      <SectionHeading
        eyebrow="Why Dhun exists"
        title={
          <>
            Six promises you can <span className="gradient-text">actually check</span> in the code
          </>
        }
        lead="Every claim below maps to a file in the project. Nothing here is a marketing placeholder, and where the app can't do something, it says so instead of faking the state."
      />

      <div className="mt-16 grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
        {WHY.map((item, i) => {
          const Icon = ICON_MAP[item.icon as keyof typeof ICON_MAP];
          return (
            <Reveal key={item.title} delay={i * 0.05}>
              <motion.article
                whileHover={{ y: -6 }}
                transition={{ type: "spring", stiffness: 260, damping: 22 }}
                className="group glass relative h-full overflow-hidden rounded-[1.6rem] p-7"
              >
                <span
                  aria-hidden
                  className="absolute inset-x-0 -top-px h-px bg-gradient-to-r from-transparent via-edge/40 to-transparent opacity-0 transition-opacity duration-500 group-hover:opacity-100"
                />
                <span
                  aria-hidden
                  className="absolute -right-16 -top-16 h-40 w-40 rounded-full bg-[#ec2d5b]/25 opacity-0 blur-3xl transition-opacity duration-700 group-hover:opacity-100"
                />

                <span className="glass-soft mb-6 grid h-11 w-11 place-items-center rounded-xl text-accent transition-transform duration-500 group-hover:scale-110">
                  <Icon className="h-5 w-5" />
                </span>

                <h3 className="font-display text-[1.22rem] font-semibold leading-snug">{item.title}</h3>
                <p className="mt-3 text-[0.92rem] leading-relaxed text-fg/52">{item.body}</p>
              </motion.article>
            </Reveal>
          );
        })}
      </div>
    </section>
  );
}
