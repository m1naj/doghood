"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { Screen } from "@/components/Screen";
import { StatePanel } from "@/components/StatePanel";
import { api, errorMessage, type DogProfile, type Reminder } from "@/lib/api";
import { formatReminderDue, recurrenceLabel } from "@/lib/journal-format";
import { useAuth } from "@/lib/auth-store";

type HomeStatus = "idle" | "loading" | "ready" | "error";

export default function HomePage() {
  const { token, profile } = useAuth();
  const [reminders, setReminders] = useState<Reminder[]>([]);
  const [dogs, setDogs] = useState<DogProfile[]>([]);
  const [status, setStatus] = useState<HomeStatus>(token ? "loading" : "idle");
  const [error, setError] = useState<string | null>(null);

  const needsOnboarding = Boolean(token && profile && !profile.onboardingCompleted);

  useEffect(() => {
    if (!token || needsOnboarding) return;

    let cancelled = false;

    Promise.all([api.getReminders(token), api.getDogs(token)])
      .then(([items, loadedDogs]) => {
        if (cancelled) return;
        setReminders(items);
        setDogs(loadedDogs);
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
  const firstDogId = dogs[0]?.id ?? null;
  const heroPrimaryHref = !token
    ? "/login?next=/dog"
    : firstDogId
      ? `/dog/${firstDogId}`
      : "/dog";
  const heroSecondaryHref = "/map";
  const heroSecondaryLabel = "Исследовать город";

  return (
    <Screen title="Добрый день" subtitle="Ваш день с питомцем">
      <div className="home-page">
        <section className="home-hero card" aria-labelledby="home-hero-title">
          <span className="home-hero__eyebrow">Doghood · ваш мир с собакой</span>
          <h2 className="home-hero__title" id="home-hero-title">
            Больше заботы.
            <br />
            Меньше суеты.
          </h2>
          <p className="home-hero__text">
            Здоровье, напоминания, прогулки и люди рядом — всё важное в одном
            спокойном месте.
          </p>
          <div className="home-hero__actions">
            {token ? (
              <>
                <Link className="button button--primary" href={heroPrimaryHref}>
                  Открыть профиль собаки
                </Link>
                <Link className="button button--secondary" href={heroSecondaryHref}>
                  {heroSecondaryLabel}
                </Link>
              </>
            ) : (
              <Link className="button button--primary" href="/login">
                Войти
              </Link>
            )}
          </div>
          <div className="hero-art" aria-hidden="true">
            🐕
          </div>
        </section>

        {!token ? (
          <section className="home-reminders card" aria-labelledby="nearest-reminders-title">
            <div className="section-header">
              <h2 className="section-title" id="nearest-reminders-title">
                Ближайшие напоминания
              </h2>
            </div>
            <StatePanel
              kind="empty"
              title="Напоминаний пока нет"
              description="Войдите, чтобы создать профиль собаки и собрать уход в одном месте."
              action={{ href: "/login", label: "Войти" }}
            />
          </section>
        ) : needsOnboarding ? (
          <StatePanel
            kind="disabled"
            title="Профиль питомца"
            description="Выберите город и язык — потом можно добавить первую собаку и напоминания."
            action={{ href: "/onboarding", label: "Продолжить профиль" }}
          />
        ) : status === "loading" || status === "idle" ? (
          <StatePanel kind="loading" title="Загружаем напоминания" description="Подождите немного." />
        ) : status === "error" ? (
          <StatePanel
            kind="error"
            title="Не удалось загрузить напоминания"
            description={error ?? "Попробуйте открыть профиль ещё раз."}
            action={{ href: "/dog", label: "Открыть собаку" }}
          />
        ) : (
          <section className="home-reminders card" aria-labelledby="nearest-reminders-title">
            <div className="section-header">
              <h2 className="section-title" id="nearest-reminders-title">
                Ближайшие напоминания
              </h2>
              <Link className="section-link" href="/care">
                Все события →
              </Link>
            </div>
            {activeReminders.length === 0 ? (
              dogs.length === 0 ? (
                <StatePanel
                  kind="empty"
                  title="Напоминаний пока нет"
                  description="Добавьте профиль собаки и создайте первое напоминание — оно появится на этом экране."
                  action={{ href: "/dog", label: "Добавить первую собаку" }}
                />
              ) : (
                <StatePanel
                  kind="empty"
                  title="Напоминаний пока нет"
                  description="Профиль собаки уже создан. Добавьте первое напоминание о вакцинации, лекарстве или прогулке — оно появится здесь."
                  action={{
                    href: `/dog/${dogs[0].id}/reminders`,
                    label: "Создать напоминание",
                  }}
                />
              )
            ) : (
              <div className="reminder-list">
                {activeReminders.map((item) => (
                  <Link
                    key={item.id}
                    className="reminder-card"
                    href={`/dog/${item.dogId}/reminders`}
                  >
                    <span className="reminder-card__icon" aria-hidden="true">
                      <svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round">
                        <path d="M18 8a6 6 0 0 0-12 0c0 7-3 7-3 9h18c0-2-3-2-3-9Z" />
                        <path d="M10 21h4" />
                      </svg>
                    </span>
                    <span className="reminder-card__content">
                      <span className="reminder-card__title">{item.title}</span>
                      <span className="reminder-card__meta">
                        {item.dogName} · {recurrenceLabel(item.recurrence)}
                      </span>
                    </span>
                    <span className="reminder-card__due">
                      {formatReminderDue(item.dueAt, item.timeZone)}
                    </span>
                  </Link>
                ))}
              </div>
            )}
          </section>
        )}

        <section className="home-discover" aria-labelledby="home-discover-title">
          <div className="section-header">
            <h2 className="section-title" id="home-discover-title">
              Рядом с вами
            </h2>
            <Link className="section-link" href="/map">
              Открыть карту →
            </Link>
          </div>
          <div className="home-quick-grid">
            <Link className="home-quick-card" href="/map">
              <span className="home-quick-card__icon home-quick-card__icon--green" aria-hidden="true">
                <svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round">
                  <path d="M12 21s7-5.2 7-11a7 7 0 1 0-14 0c0 5.8 7 11 7 11Z" />
                  <circle cx="12" cy="10" r="2.5" />
                </svg>
              </span>
              <span className="home-quick-card__title">Места рядом</span>
              <span className="home-quick-card__hint">Парки, клиники, груминг и прогулки</span>
            </Link>
            <Link className="home-quick-card" href="/lost-pets">
              <span className="home-quick-card__icon home-quick-card__icon--amber" aria-hidden="true">
                <svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round">
                  <circle cx="11" cy="11" r="6.5" />
                  <path d="m16 16 4.5 4.5" />
                </svg>
              </span>
              <span className="home-quick-card__title">Потеряшки</span>
              <span className="home-quick-card__hint">Помочь найти или сообщить о находке</span>
            </Link>
            <Link
              className="home-quick-card"
              href="/dogs"
              aria-label="Открыть каталог публичных собак"
            >
              <span className="home-quick-card__icon home-quick-card__icon--blue" aria-hidden="true">
                <svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round">
                  <circle cx="7.5" cy="9" r="2.2" />
                  <circle cx="16.5" cy="9" r="2.2" />
                  <path d="M12 11c-3.2 0-5.5 2.6-5.5 5.2 0 1.6 1.2 2.8 2.8 2.8h5.4c1.6 0 2.8-1.2 2.8-2.8C17.5 13.6 15.2 11 12 11Z" />
                </svg>
              </span>
              <span className="home-quick-card__title">Публичные собаки</span>
              <span className="home-quick-card__hint">Каталог питомцев, открытых хозяевами</span>
            </Link>
          </div>
        </section>
      </div>
    </Screen>
  );
}
