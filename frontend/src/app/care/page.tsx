"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { Screen } from "@/components/Screen";
import { StatePanel } from "@/components/StatePanel";
import {
  api,
  errorMessage,
  type Reminder,
  type ReminderCategory,
} from "@/lib/api";
import { useAuth } from "@/lib/auth-store";
import {
  REMINDER_CATEGORIES,
  formatReminderDue,
  recurrenceLabel,
  reminderCategoryLabel,
  reminderStatusLabel,
} from "@/lib/journal-format";

type LoadStatus = "idle" | "loading" | "ready" | "error";
type CategoryFilter = "ALL" | ReminderCategory;

function sortByDue(items: Reminder[]): Reminder[] {
  return [...items].sort((a, b) => {
    if (a.status !== b.status) return a.status === "ACTIVE" ? -1 : 1;
    return a.dueAt < b.dueAt ? -1 : a.dueAt > b.dueAt ? 1 : 0;
  });
}

export default function CareCalendarPage() {
  const { token, profile } = useAuth();
  const [reminders, setReminders] = useState<Reminder[]>([]);
  const [status, setStatus] = useState<LoadStatus>(token ? "loading" : "idle");
  const [error, setError] = useState<string | null>(null);
  const [reloadKey, setReloadKey] = useState(0);
  const [categoryFilter, setCategoryFilter] = useState<CategoryFilter>("ALL");
  const [completingId, setCompletingId] = useState<string | null>(null);
  const [actionErrors, setActionErrors] = useState<Record<string, string>>({});
  const [notice, setNotice] = useState<string | null>(null);

  useEffect(() => {
    if (!token) return;
    let cancelled = false;
    setStatus("loading");
    setError(null);
    api
      .getReminders(token)
      .then((items) => {
        if (cancelled) return;
        setReminders(sortByDue(items));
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
  }, [token, reloadKey]);

  if (!token) {
    return (
      <Screen title="Календарь заботы" subtitle="Все задачи по собакам в одном месте">
        <StatePanel
          kind="empty"
          title="Нужно войти в аккаунт"
          description="Календарь заботы доступен владельцу и участникам семьи."
          action={{ href: "/login", label: "Войти" }}
        />
      </Screen>
    );
  }

  if (profile && !profile.onboardingCompleted) {
    return (
      <Screen title="Календарь заботы" subtitle="Все задачи по собакам в одном месте">
        <StatePanel
          kind="disabled"
          title="Сначала настройте профиль"
          description="Выберите город и язык, затем добавьте собаку и напоминания."
          action={{ href: "/onboarding", label: "Настроить профиль" }}
        />
      </Screen>
    );
  }

  if (status === "loading" || status === "idle") {
    return (
      <Screen title="Календарь заботы" subtitle="Все задачи по собакам в одном месте">
        <StatePanel kind="loading" title="Загружаем календарь" description="Подождите немного." />
      </Screen>
    );
  }

  if (status === "error") {
    return (
      <Screen title="Календарь заботы" subtitle="Все задачи по собакам в одном месте">
        <StatePanel
          kind="error"
          title="Не удалось загрузить календарь"
          description={error ?? "Попробуйте ещё раз."}
        />
        <div className="section-actions">
          <button
            type="button"
            className="button button--secondary"
            onClick={() => setReloadKey((key) => key + 1)}
          >
            Повторить
          </button>
        </div>
      </Screen>
    );
  }

  const visible = reminders.filter(
    (item) => categoryFilter === "ALL" || item.category === categoryFilter,
  );
  const activeCount = reminders.filter((item) => item.status === "ACTIVE").length;

  async function handleComplete(reminderId: string): Promise<void> {
    if (!token) return;
    setCompletingId(reminderId);
    setNotice(null);
    setActionErrors((previous) => {
      const next = { ...previous };
      delete next[reminderId];
      return next;
    });
    try {
      const updated = await api.completeReminder(token, reminderId);
      setReminders((current) =>
        sortByDue(current.map((item) => (item.id === updated.id ? updated : item))),
      );
      setNotice(
        updated.status === "COMPLETED"
          ? "Задача выполнена."
          : "Выполнение отмечено, следующее срабатывание перенесено.",
      );
    } catch (cause) {
      setActionErrors((previous) => ({
        ...previous,
        [reminderId]: errorMessage(cause),
      }));
    } finally {
      setCompletingId(null);
    }
  }

  return (
    <Screen title="Календарь заботы" subtitle="Все задачи по собакам в одном месте">
      <div className="care-page">
        <section className="card" aria-labelledby="care-summary-title">
          <h2 className="section-title" id="care-summary-title">
            Расписание семьи
          </h2>
          <p className="form-hint">
            Активных задач: {activeCount}. Всего в календаре: {reminders.length}. Задачи
            создаются и редактируются на странице напоминаний конкретной собаки;
            ответственного можно назначить из участников вашей семьи.
          </p>
          {notice ? (
            <p className="success-note" role="status">
              {notice}
            </p>
          ) : null}
          <div className="form-field care-filter">
            <label htmlFor="care-category">Категория</label>
            <select
              id="care-category"
              value={categoryFilter}
              onChange={(event) => setCategoryFilter(event.target.value as CategoryFilter)}
            >
              <option value="ALL">Все категории</option>
              {REMINDER_CATEGORIES.map((item) => (
                <option key={item} value={item}>
                  {reminderCategoryLabel(item)}
                </option>
              ))}
            </select>
          </div>
        </section>

        {reminders.length === 0 ? (
          <StatePanel
            kind="empty"
            title="В календаре пока пусто"
            description="Создайте напоминание о вакцинации, лекарстве, прогулке или груминге — оно появится здесь вместе с задачами других собак."
            action={{ href: "/dog", label: "Открыть моих собак" }}
          />
        ) : visible.length === 0 ? (
          <StatePanel
            kind="empty"
            title="В этой категории задач нет"
            description="Выберите другую категорию или покажите все задачи."
          />
        ) : (
          <div className="journal-list">
            {visible.map((item) => {
              const actionError = actionErrors[item.id];
              return (
                <article key={item.id} className="journal-card card">
                  <div className="journal-card__header">
                    <h3 className="journal-card__title">{item.title}</h3>
                    <span
                      className={`badge ${item.status === "COMPLETED" ? "badge--muted" : ""}`}
                    >
                      {reminderStatusLabel(item.status)}
                    </span>
                  </div>
                  <p className="journal-card__meta">
                    <Link href={`/dog/${item.dogId}/reminders`}>{item.dogName || "Собака"}</Link>
                    {" · "}
                    <span className="badge badge--muted">
                      {reminderCategoryLabel(item.category)}
                    </span>
                  </p>
                  <p className="journal-card__due">
                    {formatReminderDue(item.dueAt, item.timeZone)}
                  </p>
                  <p className="journal-card__meta">
                    {recurrenceLabel(item.recurrence)} · {item.timeZone}
                  </p>
                  {item.details ? <p className="journal-card__notes">{item.details}</p> : null}
                  {item.assigneeEmail ? (
                    <p className="journal-card__meta">Ответственный: {item.assigneeEmail}</p>
                  ) : (
                    <p className="journal-card__meta">Ответственный: вся семья</p>
                  )}
                  {actionError ? (
                    <p className="form-error" role="alert">
                      {actionError}
                    </p>
                  ) : null}
                  {item.status === "ACTIVE" ? (
                    <div className="journal-card__actions">
                      <button
                        type="button"
                        className="button button--primary"
                        onClick={() => void handleComplete(item.id)}
                        disabled={completingId === item.id}
                      >
                        {completingId === item.id ? "Отмечаем…" : "Отметить выполнение"}
                      </button>
                    </div>
                  ) : null}
                </article>
              );
            })}
          </div>
        )}
      </div>
    </Screen>
  );
}
