"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { useAuth } from "@/lib/auth-store";

type SidebarItem = {
  href: string;
  label: string;
  ariaLabel?: string;
  icon: string;
  isActive: (pathname: string) => boolean;
  requires?: "moderator" | "admin";
};

type SidebarGroup = {
  label: string;
  items: SidebarItem[];
};

const GROUPS: SidebarGroup[] = [
  {
    label: "Основное",
    items: [
      {
        href: "/",
        label: "Главная",
        icon: "⌂",
        isActive: (path) => path === "/",
      },
      {
        href: "/map",
        label: "Карта и места",
        ariaLabel: "Карта",
        icon: "⌖",
        isActive: (path) => path === "/map" || path.startsWith("/places"),
      },
      {
        href: "/dog",
        label: "Моя собака",
        ariaLabel: "Собака",
        icon: "♧",
        isActive: (path) => path.startsWith("/dog"),
      },
      {
        href: "/community",
        label: "Сообщество",
        icon: "♡",
        isActive: (path) => path.startsWith("/community"),
      },
      {
        href: "/lost-pets",
        label: "Потеряшки",
        icon: "⌕",
        isActive: (path) => path.startsWith("/lost-pets"),
      },
    ],
  },
  {
    label: "Мой кабинет",
    items: [
      {
        href: "/care",
        label: "Календарь заботы",
        icon: "▦",
        isActive: (path) => path.startsWith("/care"),
      },
      {
        href: "/family",
        label: "Семья и доступ",
        icon: "♧",
        isActive: (path) => path.startsWith("/family"),
      },
      {
        href: "/profile",
        label: "Профиль",
        icon: "◉",
        isActive: (path) => path === "/profile" || path.startsWith("/u/"),
      },
      {
        href: "/settings",
        label: "Настройки",
        icon: "⚙",
        isActive: (path) => path.startsWith("/settings"),
      },
    ],
  },
  {
    label: "Ещё",
    items: [
      {
        href: "/dogs",
        label: "Каталог собак",
        icon: "🐕",
        isActive: (path) => path.startsWith("/dogs"),
      },
      {
        href: "/rules",
        label: "Правила площадки",
        icon: "ⓘ",
        isActive: (path) => path.startsWith("/rules"),
      },
      {
        href: "/moderation",
        label: "Модерация",
        icon: "☷",
        requires: "moderator",
        isActive: (path) => path.startsWith("/moderation"),
      },
      {
        href: "/admin",
        label: "Админ-панель",
        icon: "▣",
        requires: "admin",
        isActive: (path) => path.startsWith("/admin"),
      },
    ],
  },
];

export function AppSidebar() {
  const pathname = usePathname();
  const { profile } = useAuth();
  if (!pathname) return null;
  if (["/login", "/register", "/onboarding"].some((route) => pathname.startsWith(route))) {
    return null;
  }

  const canModerate =
    profile?.role === "MODERATOR" || profile?.role === "ADMIN";
  const isAdmin = profile?.role === "ADMIN";
  const ownUsername =
    profile?.onboardingCompleted && profile.username ? profile.username : null;
  const ownProfileHref = ownUsername
    ? `/u/${encodeURIComponent(ownUsername)}`
    : "/profile";

  return (
    <nav className="sidebar" aria-label="Основная навигация">
      {GROUPS.map((group) => {
        const visibleItems = group.items.filter((item) => {
          if (item.requires === "moderator") return canModerate;
          if (item.requires === "admin") return isAdmin;
          return true;
        });
        if (visibleItems.length === 0) return null;
        return (
          <div className="sidebar-group" key={group.label}>
            <div className="side-label">{group.label}</div>
            {visibleItems.map((item) => {
              const active = item.isActive(pathname);
              const href = item.href === "/profile" ? ownProfileHref : item.href;
              return (
                <Link
                  key={item.href}
                  href={href}
                  className={
                    active ? "side-link side-link--active" : "side-link"
                  }
                  aria-label={item.ariaLabel}
                  aria-current={active ? "page" : undefined}
                >
                  <span className="side-link__icon" aria-hidden="true">
                    {item.icon}
                  </span>
                  <span>{item.label}</span>
                </Link>
              );
            })}
          </div>
        );
      })}
    </nav>
  );
}
