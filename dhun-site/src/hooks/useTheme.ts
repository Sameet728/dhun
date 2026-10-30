import { useSyncExternalStore } from "react";

export type Theme = "dark" | "light";

const KEY = "dhun-theme";

function stored(): Theme | null {
  try {
    const v = window.localStorage.getItem(KEY);
    return v === "light" || v === "dark" ? v : null;
  } catch {
    return null;
  }
}

function resolve(): Theme {
  return stored() ?? (window.matchMedia("(prefers-color-scheme: light)").matches ? "light" : "dark");
}

function apply(theme: Theme) {
  document.documentElement.dataset.theme = theme;
}

let current = resolve();
apply(current);

const listeners = new Set<() => void>();

function emit() {
  for (const l of listeners) l();
}

export function setTheme(theme: Theme) {
  current = theme;
  try {
    window.localStorage.setItem(KEY, theme);
  } catch {
    /* private mode — the choice just won't persist */
  }
  apply(theme);
  emit();
}

function subscribe(listener: () => void) {
  listeners.add(listener);
  const mq = window.matchMedia("(prefers-color-scheme: light)");
  const onSystem = () => {
    if (!stored()) setTheme(mq.matches ? "light" : "dark");
  };
  mq.addEventListener("change", onSystem);
  return () => {
    listeners.delete(listener);
    mq.removeEventListener("change", onSystem);
  };
}

export function useTheme() {
  const theme = useSyncExternalStore(
    subscribe,
    () => current,
    () => "dark" as Theme
  );
  return {
    theme,
    isLight: theme === "light",
    toggle: () => setTheme(current === "dark" ? "light" : "dark"),
  };
}
