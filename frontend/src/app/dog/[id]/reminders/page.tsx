"use client";

import Link from "next/link";
import { use, useEffect, useState, type FormEvent } from "react";
import { DogTabs } from "@/components/DogTabs";
import { Screen } from "@/components/Screen";
import { StatePanel } from "@/components/StatePanel";
import {
  api,
  errorMessage,
  type DogProfile,
  type Reminder,
  type ReminderRecurrence,
} from "@/lib/api";
import {
  RECURRENCES,
  formatCompletedAt,
  formatReminderDue,
  recurrenceLabel,
  reminderStatusLabel,
} from "@/lib/journal-format";
import { useAuth } from "@/lib/auth-store";

type PageStatus = "idle" | "loading" | "ready" | "error";

function sortReminders(items: Reminder[]): Reminder[] {
  return [...items].sort((a, b) => {
    if (a.dueAt !== b.dueAt) return a.dueAt < b.dueAt ? -1 : 1;
    return a.createdAt < b.createdAt ? -1 : 1;
  });
}

export default function DogRemindersPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = use(params);
  const { token, profile } = useAuth();

  const [dog, setDog] = useState<DogProfile | null>(null);
  const [reminders, setReminders] = useState<Reminder[]>([]);
  const [status, setStatus] = useState<PageStatus>(token ? "loading" : "idle");
  const [loadError, setLoadError] = useState<string | null>(null);

  const [title, setTitle] = useState("");
  const [dueLocal, setDueLocal] = useState("");
  const [recurrence, setRecurrence] = useState<ReminderRecurrence>("NONE");
  const [pending, setPending] = useState(false);
  const [formError, setFormError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const [completingId, setCompletingId] = useState<string | null>(null);
  const [confirmDeleteId, setConfirmDeleteId] = useState<string | null>(null);
  const [deletingId, setDeletingId] = useState<string | null>(null);
  const [listError, setListError] = useState<string | null>(null);

  useEffect(() => {
    if (!token) return;

    let cancelled = false;
    Promise.all([api.getDog(token, id), api.getReminders(token, id)])
      .then(([loadedDog, loadedReminders]) => {
        if (cancelled) return;
        setDog(loadedDog);
        setReminders(sortReminders(loadedReminders));
        setStatus("ready");
      })
      .catch((cause: unknown) => {
        if (cancelled) return;
        setLoadError(errorMessage(cause));
        setStatus("error");
      });

    return () => {
      cancelled = true;
    };
  }, [token, id]);

  if (!token) {
    return (
      <Screen title="Напоминания" subtitle="Расписание ухода за питомцем">
        <StatePanel
          kind="empty"
          title="Нужно войти в аккаунт"
          description="Напоминания доступны только владельцу собаки."
          action={{ href: "/login", label: "Войти" }}
        />
      </Screen>
    );
  }

  const accessToken = token;

  if (profile && !profile.onboardingCompleted) {
    return (
      <Screen title="Напоминания" subtitle="Расписание ухода за питомцем">
        <StatePanel
          kind="disabled"
          title="Сначала настройте профиль"
          description="Выберите город и язык, затем добавьте собаку."
          action={{ href: "/onboarding", label: "Настроить профиль" }}
        />
      </Screen>
    );
  }

  if (status === "loading") {
    return (
      <Screen title="Напоминания" subtitle="Расписание ухода за питомцем">
        <StatePanel kind="loading" title="Загружаем напоминания" description="Подождите немного." />
      </Screen>
    );
  }

  if (status === "error" || !dog) {
    return (
      <Screen title="Напоминания" subtitle="Расписание ухода за питомцем">
        <StatePanel
          kind="error"
          title="Напоминания недоступны"
          description={loadError ?? "Собака не найдена или доступ закрыт."}
          action={{ href: "/dog", label: "К списку собак" }}
        />
      </Screen>
    );
  }

  const cityTimeZone = profile?.city?.timeZone ?? null;
  const accessRole = dog.accessRole ?? "OWNER";
  const canEdit = accessRole === "OWNER" || accessRole === "FAMILY_ADMIN";

  async function onCreate(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setFormError(null);
    setNotice(null);

    if (!title.trim()) {
      setFormError("Укажите название напоминания");
      return;
    }
    if (!dueLocal) {
      setFormError("Укажите дату и время");
      return;
    }

    setPending(true);
    try {
      await api.createReminder(accessToken, {
        dogId: id,
        title: title.trim(),
        dueLocal,
        recurrence,
      });
      const refreshed = await api.getReminders(accessToken, id);
      setReminders(sortReminders(refreshed));
      setTitle("");
      setDueLocal("");
      setRecurrence("NONE");
      setNotice("Напоминание создано");
    } catch (cause) {
      setFormError(errorMessage(cause));
    } finally {
      setPending(false);
    }
  }

  async function onComplete(reminderId: string) {
    setCompletingId(reminderId);
    setListError(null);
    setNotice(null);
    try {
      const updated = await api.completeReminder(accessToken, reminderId);
      setReminders((current) =>
        sortReminders(current.map((item) => (item.id === updated.id ? updated : item))),
      );
      setNotice(
        updated.status === "COMPLETED"
          ? "Напоминание выполнено"
          : "Выполнение отмечено, следующее срабатывание перенесено",
      );
    } catch (cause) {
      setListError(errorMessage(cause));
    } finally {
      setCompletingId(null);
    }
  }

  async function onDelete(reminderId: string) {
    setDeletingId(reminderId);
    setListError(null);
    setNotice(null);
    try {
      await api.deleteReminder(accessToken, reminderId);
      setReminders((current) => current.filter((item) => item.id !== reminderId));
      setConfirmDeleteId(null);
      setNotice("Напоминание удалено");
    } catch (cause) {
      setListError(errorMessage(cause));
    } finally {
      setDeletingId(null);
    }
  }

  return (
    <Screen title="Напоминания" subtitle={`Расписание ухода за питомцем ${dog.name}`}>
      <DogTabs dogId={dog.id} active="reminders" />

      {accessRole !== "OWNER" ? (
        <p className="family-access-note card" role="note">
          {canEdit
            ? "Общий доступ семьи: вы можете создавать, отмечать и удалять напоминания."
            : "Общий доступ семьи: вы можете отмечать напоминания выполненными; создавать и удалять их могут владелец или семейный администратор."}
        </p>
      ) : null}

      {canEdit ? (
      <div className="card">
        <h2 className="section-title">Новое напоминание</h2>
        <form className="journal-form" onSubmit={onCreate} noValidate>
          <div className="form-field">
            <label htmlFor="reminder-title">Название</label>
            <input
              id="reminder-title"
              name="title"
              type="text"
              value={title}
              maxLength={120}
              placeholder="Например: обработка от клещей"
              onChange={(event) => {
                setTitle(event.target.value);
                setFormError(null);
                setNotice(null);
              }}
              required
              disabled={pending}
            />
          </div>

          <div className="form-field">
            <label htmlFor="reminder-due">Дата и время</label>
            <input
              id="reminder-due"
              name="dueLocal"
              type="datetime-local"
              value={dueLocal}
              onChange={(event) => {
                setDueLocal(event.target.value);
                setFormError(null);
                setNotice(null);
              }}
              required
              disabled={pending}
            />
            <p className="form-hint">
              Время указывается в часовом поясе вашего города
              {cityTimeZone ? ` (${cityTimeZone})` : ""}. Выберите время в будущем.
            </p>
          </div>

          <div className="form-field">
            <label htmlFor="reminder-recurrence">Повторяемость</label>
            <select
              id="reminder-recurrence"
              name="recurrence"
              value={recurrence}
              onChange={(event) => {
                setRecurrence(event.target.value as ReminderRecurrence);
                setFormError(null);
                setNotice(null);
              }}
              disabled={pending}
            >
              {RECURRENCES.map((item) => (
                <option key={item} value={item}>
                  {recurrenceLabel(item)}
                </option>
              ))}
            </select>
            <p className="form-hint">
              Повторяющиеся напоминания сохраняют локальное время; в конце месяца дата
              переносится на последний день следующего месяца.
            </p>
          </div>

          {formError ? (
            <p className="form-error" role="alert">
              {formError}
            </p>
          ) : null}
          {notice ? (
            <p className="success-note" role="status">
              {notice}
            </p>
          ) : null}

          <div className="form-actions">
            <button className="button button--primary" type="submit" disabled={pending}>
              {pending ? "Сохраняем…" : "Создать напоминание"}
            </button>
          </div>
        </form>
        <p className="form-hint">
          Уведомления на почту и push появятся в одном из следующих срезов. Сейчас
          напоминания видны на главной и в этом списке.
        </p>
      </div>
      ) : null}

      <section className="journal-section" aria-labelledby="reminders-list-title">
        <div className="section-header">
          <h2 className="section-title" id="reminders-list-title">
            Расписание
          </h2>
          <span className="badge badge--muted">{reminders.length}</span>
        </div>

        {listError ? (
          <p className="form-error" role="alert">
            {listError}
          </p>
        ) : null}

        {reminders.length === 0 ? (
          <StatePanel
            kind="empty"
            title="Напоминаний пока нет"
            description="Создайте первое напоминание: обработку, прививку, визит к врачу или покупку корма."
          />
        ) : (
          <div className="journal-list">
            {reminders.map((item) => (
              <article key={item.id} className="journal-card card">
                <div className="journal-card__header">
                  <h3 className="journal-card__title">{item.title}</h3>
                  <span
                    className={`badge ${item.status === "COMPLETED" ? "badge--muted" : ""}`}
                  >
                    {reminderStatusLabel(item.status)}
                  </span>
                </div>

                <p className="journal-card__due">
                  {formatReminderDue(item.dueAt, item.timeZone)}
                </p>
                <p className="journal-card__meta">
                  {recurrenceLabel(item.recurrence)} · {item.timeZone}
                </p>

                {item.status === "ACTIVE" ? (
                  <div className="journal-card__actions">
                    <button
                      className="button button--primary"
                      type="button"
                      onClick={() => onComplete(item.id)}
                      disabled={completingId === item.id || deletingId === item.id}
                    >
                      {completingId === item.id ? "Отмечаем…" : "Отметить выполнение"}
                    </button>
                  </div>
                ) : null}

                {item.history.length > 0 ? (
                  <details className="history">
                    <summary>История выполнений ({item.history.length})</summary>
                    <ul className="history__list">
                      {item.history.map((completion) => (
                        <li key={completion.id} className="history__item">
                          <span>
                            Срок: {formatCompletedAt(completion.dueAt, item.timeZone)}
                          </span>
                          <span>
                            Выполнено:{" "}
                            {formatCompletedAt(completion.completedAt, item.timeZone)}
                          </span>
                          {completion.nextDueAt ? (
                            <span>
                              Далее: {formatReminderDue(completion.nextDueAt, item.timeZone)}
                            </span>
                          ) : null}
                        </li>
                      ))}
                    </ul>
                  </details>
                ) : null}

                {canEdit && confirmDeleteId === item.id ? (
                  <div className="danger-zone__confirm">
                    <button
                      className="button button--danger"
                      type="button"
                      onClick={() => onDelete(item.id)}
                      disabled={deletingId === item.id}
                    >
                      {deletingId === item.id ? "Удаляем…" : "Да, удалить напоминание"}
                    </button>
                    <button
                      className="button button--secondary"
                      type="button"
                      onClick={() => setConfirmDeleteId(null)}
                      disabled={deletingId === item.id}
                    >
                      Отмена
                    </button>
                  </div>
                ) : canEdit ? (
                  <div className="journal-card__actions">
                    <button
                      className="button button--secondary"
                      type="button"
                      onClick={() => setConfirmDeleteId(item.id)}
                      disabled={completingId === item.id}
                    >
                      Удалить
                    </button>
                  </div>
                ) : null}
              </article>
            ))}
          </div>
        )}
      </section>

      <div className="section-actions">
        <Link className="button button--secondary" href={`/dog/${dog.id}/health`}>
          Перейти к журналу здоровья
        </Link>
      </div>
    </Screen>
  );
}
