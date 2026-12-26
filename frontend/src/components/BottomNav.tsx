"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { useAuth } from "@/lib/auth-store";

type NavItem = {
  href: string;
  label: string;
  icon: "home" | "map" | "health" | "community" | "profile";
};

const items: NavItem[] = [
  { href: "/", label: "Главная", icon: "home" },
  { href: "/map", label: "Карта", icon: "map" },
  { href: "/dog", label: "Собака", icon: "health" },
  { href: "/community", label: "Сообщество", icon: "community" },
  { href: "/profile", label: "Профиль", icon: "profile" },
];

function NavIcon({ name }: { name: NavItem["icon"] }) {
  const common = {
    className: "bottom-nav__icon",
    viewBox: "0 0 24 24",
    fill: "none",
    stroke: "currentColor",
    strokeWidth: 1.75,
    strokeLinecap: "round" as const,
    strokeLinejoin: "round" as const,
    "aria-hidden": true,
  };

  switch (name) {
    case "home":
      return (
        <svg {...common}>
          <path d="M3.5 10.5 12 3.5l8.5 7" />
          <path d="M5.5 9.8V20h13V9.8" />
          <path d="M9.5 20v-5.5h5V20" />
        </svg>
      );
    case "map":
      return (
        <svg {...common}>
          <path d="M9 3.5 3.5 5.5v15L9 18.5l6 2 5.5-2v-15L15 5.5 9 3.5Z" />
          <path d="M9 3.5v15M15 5.5v15" />
        </svg>
      );
    case "health":
      return (
        <svg {...common}>
          <path d="M12 20s-6.5-4.1-6.5-9a3.7 3.7 0 0 1 6.5-2.4A3.7 3.7 0 0 1 18.5 11c0 4.9-6.5 9-6.5 9Z" />
          <path d="M7.5 12.5h2l1.2-2 1.8 4 1.2-2h2.8" />
        </svg>
      );
    case "community":
      return (
        <svg {...common}>
          <circle cx="9" cy="8.5" r="3" />
          <circle cx="17" cy="9.5" r="2.2" />
          <path d="M3.5 19c0-3 2.4-5 5.5-5s5.5 2 5.5 5" />
          <path d="M16 14.5c2.7-.2 4.5 1.6 4.5 4.5" />
        </svg>
      );
    case "profile":
      return (
        <svg {...common}>
          <circle cx="12" cy="8" r="3.5" />
          <path d="M5 20c0-3.6 3.1-6 7-6s7 2.4 7 6" />
        </svg>
      );
  }
}

export function BottomNav() {
  const pathname = usePathname();
  const { token, profile } = useAuth();
  const focusedFlow = ["/login", "/register", "/onboarding"].some((route) =>
    pathname.startsWith(route),
  );

  if (focusedFlow) return null;

  // The «Профиль» tab opens the owner's public profile (Instagram-like view);
  // account settings and public-profile editing stay one tap away behind
  // «Редактировать профиль» on /profile.
  const ownUsername =
    token && profile?.onboardingCompleted && profile.username
      ? profile.username
      : null;
  const ownProfileHref = ownUsername
    ? `/u/${encodeURIComponent(ownUsername)}`
    : "/profile";

  return (
    <nav className="bottom-nav" aria-label="Основная навигация">
      {items.map((item) => {
        const href = item.icon === "profile" ? ownProfileHref : item.href;
        const active =
          item.icon === "profile"
            ? pathname === "/profile" ||
              pathname.startsWith("/profile/") ||
              (ownUsername !== null &&
                (pathname === ownProfileHref ||
                  pathname.startsWith(`${ownProfileHref}/`)))
            : item.href === "/"
              ? pathname === "/"
              : pathname.startsWith(item.href);
        return (
          <Link
            key={item.href}
            className="bottom-nav__link"
            href={href}
            aria-current={active ? "page" : undefined}
          >
            <NavIcon name={item.icon} />
            <span>{item.label}</span>
          </Link>
        );
      })}
    </nav>
  );
}
