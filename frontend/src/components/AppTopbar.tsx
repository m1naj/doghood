"use client";

import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { useTheme } from "@/lib/theme-store";

const FOCUSED_FLOWS = ["/login", "/register", "/onboarding"];

function shouldHideChrome(pathname: string): boolean {
  return FOCUSED_FLOWS.some((route) => pathname.startsWith(route));
}

export function AppTopbar() {
  const pathname = usePathname();
  const router = useRouter();
  const { resolvedTheme, setTheme } = useTheme();

  if (!pathname || shouldHideChrome(pathname)) return null;

  const nextTheme = resolvedTheme === "dark" ? "light" : "dark";
  const themeLabel = nextTheme === "dark" ? "Включить тёмную тему" : "Включить светлую тему";

  return (
    <header className="topbar">
      <Link className="brand" href="/">
        <span className="brandmark" aria-hidden="true">
          <svg viewBox="0 0 24 24" width="23" height="23" fill="currentColor">
            <ellipse cx="6.2" cy="10.4" rx="2.2" ry="2.7" transform="rotate(-18 6.2 10.4)" />
            <ellipse cx="10.1" cy="6.3" rx="2" ry="2.6" transform="rotate(-6 10.1 6.3)" />
            <ellipse cx="15.1" cy="6.4" rx="2" ry="2.6" transform="rotate(8 15.1 6.4)" />
            <ellipse cx="18.8" cy="10.7" rx="2" ry="2.5" transform="rotate(20 18.8 10.7)" />
            <path d="M12.3 11.1c-2.7 0-5.5 2.2-5.5 5.1 0 1.8 1.3 3 3 3 1 0 1.7-.4 2.5-.4s1.5.4 2.5.4c1.7 0 3-1.2 3-3 0-2.9-2.8-5.1-5.5-5.1Z" />
          </svg>
        </span>
        <span>doghood</span>
      </Link>
      <div className="top-actions">
        <button
          type="button"
          className="topbar-settings"
          onClick={() => router.push("/settings")}
        >
          Настройки
        </button>
        <button
          type="button"
          className="icon-button topbar-theme"
          aria-label={themeLabel}
          title={themeLabel}
          onClick={() => setTheme(nextTheme)}
        >
          {nextTheme === "dark" ? (
            <svg
              viewBox="0 0 24 24"
              width="20"
              height="20"
              fill="none"
              stroke="currentColor"
              strokeWidth="1.8"
              strokeLinecap="round"
              strokeLinejoin="round"
              aria-hidden="true"
            >
              <path d="M20 15.2A8.4 8.4 0 0 1 8.8 4a8.5 8.5 0 1 0 11.2 11.2Z" />
            </svg>
          ) : (
            <svg
              viewBox="0 0 24 24"
              width="20"
              height="20"
              fill="none"
              stroke="currentColor"
              strokeWidth="1.8"
              strokeLinecap="round"
              strokeLinejoin="round"
              aria-hidden="true"
            >
              <circle cx="12" cy="12" r="4" />
              <path d="M12 2.5v2M12 19.5v2M4.6 4.6 6 6M18 18l1.4 1.4M2.5 12h2M19.5 12h2M4.6 19.4 6 18M18 6l1.4-1.4" />
            </svg>
          )}
        </button>
      </div>
    </header>
  );
}
