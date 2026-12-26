"use client";

import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useSyncExternalStore,
  type ReactNode,
} from "react";

export type ThemePreference = "system" | "light" | "dark";
export type ResolvedTheme = "light" | "dark";

export const THEME_STORAGE_KEY = "doghood-theme";
const THEME_COLORS: Record<ResolvedTheme, string> = {
  light: "#F4F6F3",
  dark: "#0B100E",
};

type ThemeContextValue = {
  theme: ThemePreference;
  resolvedTheme: ResolvedTheme;
  setTheme: (theme: ThemePreference) => void;
};

const ThemeContext = createContext<ThemeContextValue | null>(null);

function isThemePreference(value: string | null): value is ThemePreference {
  return value === "system" || value === "light" || value === "dark";
}

function systemTheme(): ResolvedTheme {
  return window.matchMedia("(prefers-color-scheme: dark)").matches ? "dark" : "light";
}

function applyTheme(resolved: ResolvedTheme, preference: ThemePreference): void {
  const root = document.documentElement;
  root.dataset.theme = resolved;
  root.dataset.themePreference = preference;
  root.style.colorScheme = resolved;
  document
    .querySelector('meta[name="theme-color"]')
    ?.setAttribute("content", THEME_COLORS[resolved]);
}

/* Tiny external store: the theme is a device UI preference in localStorage. */
let cachedPreference: ThemePreference | null = null;
const themeListeners = new Set<() => void>();

function readStoredTheme(): ThemePreference {
  try {
    const stored = window.localStorage.getItem(THEME_STORAGE_KEY);
    return isThemePreference(stored) ? stored : "system";
  } catch {
    return "system";
  }
}

function themeSnapshot(): ThemePreference {
  if (cachedPreference === null) {
    cachedPreference = readStoredTheme();
  }
  return cachedPreference;
}

function serverThemeSnapshot(): ThemePreference {
  return "system";
}

function subscribeTheme(listener: () => void): () => void {
  themeListeners.add(listener);
  const onStorage = (event: StorageEvent) => {
    if (event.key !== THEME_STORAGE_KEY) return;
    cachedPreference = readStoredTheme();
    listener();
  };
  window.addEventListener("storage", onStorage);
  return () => {
    themeListeners.delete(listener);
    window.removeEventListener("storage", onStorage);
  };
}

function subscribeSystem(listener: () => void): () => void {
  const media = window.matchMedia("(prefers-color-scheme: dark)");
  media.addEventListener("change", listener);
  return () => media.removeEventListener("change", listener);
}

function systemSnapshot(): boolean {
  return window.matchMedia("(prefers-color-scheme: dark)").matches;
}

function serverSystemSnapshot(): boolean {
  return false;
}

/**
 * Applies light/dark appearance via data-theme on <html>. The initial value is
 * set before paint by the inline script in app/layout.tsx. "system" follows
 * prefers-color-scheme changes live; explicit choices are persisted locally as
 * a device UI preference (never auth or personal data).
 */
export function ThemeProvider({ children }: { children: ReactNode }) {
  const theme = useSyncExternalStore(subscribeTheme, themeSnapshot, serverThemeSnapshot);
  const systemDark = useSyncExternalStore(
    subscribeSystem,
    systemSnapshot,
    serverSystemSnapshot,
  );
  const resolvedTheme: ResolvedTheme =
    theme === "system" ? (systemDark ? "dark" : "light") : theme;

  useEffect(() => {
    applyTheme(resolvedTheme, theme);
    if (cachedPreference !== null) {
      try {
        window.localStorage.setItem(THEME_STORAGE_KEY, theme);
      } catch {
        // Storage may be unavailable (private mode); theme still applies for this tab.
      }
    }
  }, [theme, resolvedTheme]);

  const setTheme = useCallback((next: ThemePreference) => {
    if (!isThemePreference(next)) return;
    cachedPreference = next;
    try {
      window.localStorage.setItem(THEME_STORAGE_KEY, next);
    } catch {
      // Ignore storage failures; the in-memory preference still switches immediately.
    }
    applyTheme(next === "system" ? systemTheme() : next, next);
    themeListeners.forEach((listener) => listener());
  }, []);

  const value = useMemo<ThemeContextValue>(
    () => ({ theme, resolvedTheme, setTheme }),
    [theme, resolvedTheme, setTheme],
  );

  return <ThemeContext.Provider value={value}>{children}</ThemeContext.Provider>;
}

export function useTheme(): ThemeContextValue {
  const value = useContext(ThemeContext);
  if (!value) throw new Error("useTheme must be used inside ThemeProvider");
  return value;
}
