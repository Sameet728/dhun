import type { SVGProps } from "react";

type P = SVGProps<SVGSVGElement>;

const stroke = {
  fill: "none",
  stroke: "currentColor",
  strokeWidth: 1.5,
  strokeLinecap: "round",
  strokeLinejoin: "round",
} as const;

export const IconGlass = (p: P) => (
  <svg viewBox="0 0 24 24" {...stroke} {...p}>
    <rect x="3" y="3" width="18" height="18" rx="5" />
    <path d="M7.5 16.5c1.6-1.2 2.4-3 2.4-5.4" opacity=".6" />
    <path d="M3.6 12h16.8" opacity=".35" />
  </svg>
);

export const IconBrain = (p: P) => (
  <svg viewBox="0 0 24 24" {...stroke} {...p}>
    <path d="M9.5 4.6A2.8 2.8 0 0 0 6.4 7.1a2.6 2.6 0 0 0-1.5 4.3 2.8 2.8 0 0 0 1.3 5.1 2.7 2.7 0 0 0 3.3 2.9V4.6Z" />
    <path d="M14.5 4.6a2.8 2.8 0 0 1 3.1 2.5 2.6 2.6 0 0 1 1.5 4.3 2.8 2.8 0 0 1-1.3 5.1 2.7 2.7 0 0 1-3.3 2.9V4.6Z" opacity=".55" />
    <path d="M9.5 9.6h2.2M9.5 13.6h3.4" opacity=".7" />
  </svg>
);

export const IconBolt = (p: P) => (
  <svg viewBox="0 0 24 24" {...stroke} {...p}>
    <path d="M13.6 3.2 6.2 13.1h4.1l-.4 7.7 7.9-10.4h-4.2l0-7.2Z" />
  </svg>
);

export const IconDownload = (p: P) => (
  <svg viewBox="0 0 24 24" {...stroke} {...p}>
    <path d="M12 3.6v10.8m0 0 3.9-3.9M12 14.4l-3.9-3.9" />
    <path d="M4.6 16.6v2.1A1.8 1.8 0 0 0 6.4 20.5h11.2a1.8 1.8 0 0 0 1.8-1.8v-2.1" />
  </svg>
);

export const IconLyrics = (p: P) => (
  <svg viewBox="0 0 24 24" {...stroke} {...p}>
    <path d="M5 4.6h14v11.3H9.4L5 19.4V4.6Z" />
    <path d="M8.4 8.6h7.2M8.4 11.9h4.6" opacity=".7" />
  </svg>
);

export const IconInfinity = (p: P) => (
  <svg viewBox="0 0 24 24" {...stroke} {...p}>
    <path d="M8.4 8.7c2 0 2.5 3.3 3.6 3.3s1.6-3.3 3.6-3.3a3.3 3.3 0 0 1 0 6.6c-2 0-2.5-3.3-3.6-3.3s-1.6 3.3-3.6 3.3a3.3 3.3 0 0 1 0-6.6Z" />
  </svg>
);

export const IconArrow = (p: P) => (
  <svg viewBox="0 0 24 24" {...stroke} {...p}>
    <path d="M4.8 12h14.4m0 0-5.4-5.4M19.2 12l-5.4 5.4" />
  </svg>
);

export const IconGithub = (p: P) => (
  <svg viewBox="0 0 24 24" fill="currentColor" {...p}>
    <path d="M12 2.2a9.8 9.8 0 0 0-3.1 19.1c.5.1.7-.2.7-.5v-1.9c-2.7.6-3.3-1.2-3.3-1.2-.5-1.2-1.1-1.5-1.1-1.5-.9-.6.1-.6.1-.6 1 .1 1.6 1 1.6 1 .9 1.6 2.5 1.2 3.1.9.1-.7.4-1.2.7-1.4-2.2-.3-4.6-1.1-4.6-5 0-1.1.4-2 1-2.7-.1-.3-.4-1.3.1-2.7 0 0 .8-.3 2.7 1a9.3 9.3 0 0 1 5 0c1.9-1.3 2.7-1 2.7-1 .5 1.4.2 2.4.1 2.7.6.7 1 1.6 1 2.7 0 3.9-2.4 4.7-4.6 5 .4.3.7 1 .7 2v3c0 .3.2.6.7.5A9.8 9.8 0 0 0 12 2.2Z" />
  </svg>
);

export const IconGlobe = (p: P) => (
  <svg viewBox="0 0 24 24" {...stroke} {...p}>
    <circle cx="12" cy="12" r="8.6" />
    <path d="M12 3.4c2.3 2.4 3.4 5.3 3.4 8.6s-1.1 6.2-3.4 8.6c-2.3-2.4-3.4-5.3-3.4-8.6s1.1-6.2 3.4-8.6ZM3.7 9.6h16.6M3.7 14.4h16.6" opacity=".6" />
  </svg>
);

export const IconChevron = (p: P) => (
  <svg viewBox="0 0 24 24" {...stroke} {...p}>
    <path d="M6.5 9.5 12 15l5.5-5.5" />
  </svg>
);

export const IconPlay = (p: P) => (
  <svg viewBox="0 0 24 24" fill="currentColor" {...p}>
    <path d="M8.4 5.2 18.6 12 8.4 18.8V5.2Z" />
  </svg>
);

export const IconShield = (p: P) => (
  <svg viewBox="0 0 24 24" {...stroke} {...p}>
    <path d="M12 3.2 5 5.9v5.4c0 4 2.9 7.7 7 9.5 4.1-1.8 7-5.5 7-9.5V5.9L12 3.2Z" />
    <path d="M9 12.1l2.1 2.1L15.2 10" />
  </svg>
);

export const IconSun = (p: P) => (
  <svg viewBox="0 0 24 24" {...stroke} {...p}>
    <circle cx="12" cy="12" r="4.1" />
    <path d="M12 2.6v2.2M12 19.2v2.2M4.3 4.3l1.6 1.6M18.1 18.1l1.6 1.6M2.6 12h2.2M19.2 12h2.2M4.3 19.7l1.6-1.6M18.1 5.9l1.6-1.6" />
  </svg>
);

export const IconMoon = (p: P) => (
  <svg viewBox="0 0 24 24" {...stroke} {...p}>
    <path d="M20 14.4A8.4 8.4 0 0 1 9.6 4a8.4 8.4 0 1 0 10.4 10.4Z" />
  </svg>
);

export const ICON_MAP = {
  glass: IconGlass,
  brain: IconBrain,
  bolt: IconBolt,
  download: IconDownload,
  lyrics: IconLyrics,
  infinity: IconInfinity,
} as const;
