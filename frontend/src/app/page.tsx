"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { Screen } from "@/components/Screen";
import { StatePanel } from "@/components/StatePanel";
import { api, errorMessage, type Reminder } from "@/lib/api";
import { formatReminderDue, recurrenceLabel } from "@/lib/journal-format";
import { useAuth } from "@/lib/auth-store";

type HomeStatus = "idle" | "loading" | "ready" | "error";

export default function HomePage() {
  const { token, profile } = useAuth();
  const [reminders, setReminders] = useState<Reminder[]>([]);
  const [status, setStatus] = useState<HomeStatus>(token ? "loading" : "idle");
  const [error, setError] = useState<string | null>(null);

  const needsOnboarding = Boolean(token && profile && !profile.onboardingCompleted);
  const canLoad = Boolean(token && !needsOnboarding);

  useEffect(() => {
    if (!token || needsOnboarding) return;

    let cancelled = false;

    api.getReminders(token)
      .then((items) => {
        if (cancelled) return;
        setReminders(items);
        setStatus("ready");
      })
      .catch((cause: unknown) => {
        if (cancelled) return;
        setError(errorMessage(cause));
        setStatus("error");
      });

    return () => {
      cancelled = true;
    };
  }, [token, needsOnboarding]);

  const activeReminders = reminders
    .filter((item) => item.status === "ACTIVE")
    .slice(0, 3);

  return (
    <Screen title="Добрый день" subtitle="Ваш день с собакой">
      {!token ? (
        <StatePanel
          kind="empty"
          title="Напоминаний пока нет"
          description="Войдите или создайте аккаунт, добавьте профиль собаки — здесь появятся ближайшие напоминания."
          action={{ href: "/login", label: "Войти" }}
        />
      ) : needsOnboarding ? (
        <StatePanel
          kind="disabled"
          title="Настройте профиль"
          description="Выберите город и язык — затем здесь появятся напоминания."
          action={{ href: "/onboarding", label: "Настроить профиль" }}
        />
      ) : status === "loading" || status === "idle" ? (
        <StatePanel kind="loading" title="Загружаем напоминания" description="Подождите немного." />
      ) : status === "error" ? (
        <>
          <StatePanel
            kind="error"
            title="Не удалось загрузить напоминания"
            description={error ?? "Попробуйте открыть страницу ещё раз."}
            action={{ href: "/dog", label: "Открыть профили собак" }}
          />
        </>
      ) : activeReminders.length === 0 ? (
        <StatePanel
          kind="empty"
          title="Напоминаний пока нет"
          description="Добавьте профиль собаки и создайте первое напоминание — оно появится на этом экране."
          action={{
            href: "/dog",
            label: "Открыть профиль собаки",
          }}
        />
      ) : (
        <section aria-labelledby="nearest-reminders-title">
          <div className="section-header">
            <h2 className="section-title" id="nearest-reminders-title">
              Ближайшие напоминания
            </h2>
            <Link className="section-link" href="/dog">
              Все собаки
            </Link>
          </div>
          <div className="reminder-list">
            {activeReminders.map((item) => (
              <Link
                key={item.id}
                className="reminder-card card"
                href={`/dog/${item.dogId}/reminders`}
              >
                <span className="reminder-card__title">{item.title}</span>
                <span className="reminder-card__due">
                  {formatReminderDue(item.dueAt, item.timeZone)}
                </span>
                <span className="reminder-card__meta">
                  {item.dogName} · {recurrenceLabel(item.recurrence)}
                </span>
              </Link>
            ))}
          </div>
        </section>
      )}

      {canLoad ? (
        <div className="section-actions">
          {status === "ready" && activeReminders.length > 0 ? (
            <Link className="button button--secondary" href="/dog">
              Мои собаки
            </Link>
          ) : null}
        </div>
      ) : null}

      <section className="home-places-entry card" aria-labelledby="home-places-title">
        <div>
          <h2 className="section-title" id="home-places-title">
            Места рядом
          </h2>
          <p className="form-hint">
            Найдите парки, площадки и кафе, куда можно с собакой. Демо-карточки
            явно помечены и не считаются проверенными.
          </p>
        </div>
        <Link className="button button--secondary" href="/map">
          Открыть поиск мест
        </Link>
      </section>

      <section className="home-lost-pets-entry card" aria-labelledby="home-lost-pets-title">
        <div>
          <h2 className="section-title" id="home-lost-pets-title">
            Потеряшки
          </h2>
          <p className="form-hint">
            Объявления о пропавших и найденных собаках вашего города. Приблизительная зона
            вместо точного адреса, публикация после проверки модератором.
          </p>
        </div>
        <Link className="button button--secondary" href="/lost-pets">
          Открыть объявления
        </Link>
      </section>

      <section className="home-public-dogs-entry card" aria-labelledby="home-public-dogs-title">
        <div>
          <h2 className="section-title" id="home-public-dogs-title">
            Публичные карточки
          </h2>
          <p className="form-hint">
            Каталог собак, чьи владельцы сами открыли карточку для других. Поиск по городу,
            кличке и породе; заметки, документы и контакты остаются скрыты.
          </p>
        </div>
        <Link className="button button--secondary" href="/dogs">
          Открыть каталог
        </Link>
      </section>
    </Screen>
  );
}
