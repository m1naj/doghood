"use client";

import { usePathname } from "next/navigation";
import type { ReactNode } from "react";

type ScreenProps = {
  title: string;
  subtitle?: string;
  eyebrow?: string;
  action?: ReactNode;
  children: ReactNode;
  className?: string;
};

function eyebrowForPath(pathname: string): string | null {
  if (pathname === "/") return "Ежедневник";
  if (
    ["/login", "/register", "/verify-email", "/forgot-password", "/reset-password"].includes(
      pathname,
    )
  ) {
    return "Аккаунт";
  }
  if (pathname.startsWith("/onboarding")) return "Настройка профиля";
  if (pathname.startsWith("/offline")) return "Doghood";
  if (pathname.startsWith("/rules")) return "Doghood";
  if (pathname.startsWith("/care")) return "Планы семьи";
  if (pathname.startsWith("/family")) return "Общий доступ";
  if (pathname.startsWith("/dogs")) return "Сообщество";
  if (pathname.startsWith("/map")) return "Город рядом";
  if (pathname.startsWith("/places/suggest")) return "Карта и места";
  if (pathname.startsWith("/places/")) return "Карта и места";
  if (pathname.startsWith("/lost-pets/new")) return "Объявления";
  if (pathname.startsWith("/lost-pets")) return "Доска города";
  if (pathname.startsWith("/community/new")) return "Сообщество";
  if (pathname.startsWith("/community")) return "Лента и добрые истории";
  if (pathname.startsWith("/moderation")) return "Проверка контента";
  if (pathname.startsWith("/admin")) return "Управление";
  if (pathname.startsWith("/notifications")) return "Связь с сервисом";
  if (pathname.startsWith("/blocks")) return "Приватность";
  if (pathname.startsWith("/settings")) return "Персонализация";
  if (pathname.startsWith("/profile")) return "Мой аккаунт";
  if (pathname.includes("/followers") || pathname.includes("/following")) return "Сообщество";
  if (pathname.startsWith("/u/")) return "Профиль автора";
  if (pathname.includes("/health/print")) return "Для ветеринара";
  if (pathname.includes("/passport/print")) return "Для ветеринара";
  if (pathname.includes("/passport")) return "Документы питомца";
  if (pathname.includes("/health")) return "Уход и здоровье";
  if (pathname.includes("/reminders")) return "Уход и планы";
  if (pathname.includes("/gallery")) return "Архив и воспоминания";
  if (pathname.startsWith("/dog")) return "Мой питомец";
  return null;
}

export function Screen({ title, subtitle, eyebrow, action, children, className }: ScreenProps) {
  const pathname = usePathname();
  const resolvedEyebrow = eyebrow ?? eyebrowForPath(pathname ?? "");
  return (
    <section
      aria-labelledby="screen-title"
      className={className ? `screen ${className}` : "screen"}
    >
      <header className="screen-header">
        <div className="screen-header__text">
          {resolvedEyebrow ? <div className="eyebrow">{resolvedEyebrow}</div> : null}
          <h1 className="screen-title" id="screen-title">
            {title}
          </h1>
          {subtitle ? <p className="screen-subtitle">{subtitle}</p> : null}
        </div>
        {action ? <div className="screen-header__action">{action}</div> : null}
      </header>
      {children}
    </section>
  );
}
