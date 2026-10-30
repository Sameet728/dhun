import { CreditRail, ScrollProgress } from "./components/CreditRail";
import { Download } from "./components/Download";
import { Engine } from "./components/Engine";
import { Faq } from "./components/Faq";
import { Footer } from "./components/Footer";
import { Gallery } from "./components/Gallery";
import { Hero } from "./components/Hero";
import { Marquee } from "./components/Marquee";
import { Nav } from "./components/Nav";
import { Tour } from "./components/Tour";
import { Why } from "./components/Why";
import { usePrefersReducedMotion, useSmoothScroll } from "./hooks/useMotion";

export default function App() {
  const reduced = usePrefersReducedMotion();
  useSmoothScroll(!reduced);

  return (
    <main className="relative">
      <div className="ambient" aria-hidden>
        <b />
        <b />
        <b />
      </div>
      <ScrollProgress />
      <Nav />
      <Hero />
      <Marquee />
      <Why />
      <Tour />
      <Engine />
      <Gallery />
      <Download />
      <Faq />
      <Footer />
      <CreditRail />
    </main>
  );
}
