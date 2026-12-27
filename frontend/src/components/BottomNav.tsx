"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";

type NavItem = {
  href: string;
  label: string;
  icon: string;
};

const items: NavItem[] = [
  { href: "/", label: "Главная", icon: "⌂" },
  { href: "/map", label: "Карта", icon: "⌖" },
  { href: "/dog", label: "Собака", icon: "🐾" },
  { href: "/community", label: "Лента", icon: "♡" },
  { href: "/profile", label: "Профиль", icon: "◉" },
];

export function BottomNav() {
  const pathname = usePathname();
  const focusedFlow = ["/login", "/register", "/onboarding"].some((route) =>
    pathname.startsWith(route),
  );

  if (focusedFlow) return null;

  return (
    <nav className="bottom-nav" aria-label="Основная навигация">
      {items.map((item) => {
        const active =
          item.href === "/"
            ? pathname === "/"
            : pathname.startsWith(item.href);
        return (
          <Link
            key={item.href}
            className="bottom-nav__link"
            href={item.href}
            aria-current={active ? "page" : undefined}
          >
            <span className="bottom-nav__icon" aria-hidden="true">
              {item.icon}
            </span>
            <span>{item.label}</span>
          </Link>
        );
      })}
    </nav>
  );
}
