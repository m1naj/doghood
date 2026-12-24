"use client";

import Link from "next/link";
import { use, useEffect, useRef, useState, type FormEvent } from "react";
import { DogTabs } from "@/components/DogTabs";
import { Screen } from "@/components/Screen";
import { StatePanel } from "@/components/StatePanel";
import {
  api,
  errorMessage,
  type DogProfile,
  type HealthEvent,
  type HealthEventType,
} from "@/lib/api";
import {
  HEALTH_TYPES,
  formatCalendarDate,
  formatFileSize,
  formatWeight,
  healthTypeLabel,
  mimeLabel,
  validateUploadFile,
} from "@/lib/journal-format";
import { useAuth } from "@/lib/auth-store";

type PageStatus = "idle" | "loading" | "ready" | "error";

function todayDateInput(): string {
  const now = new Date();
  const local = new Date(now.getTime() - now.getTimezoneOffset() * 60_000);
  return local.toISOString().slice(0, 10);
}

function sortEvents(events: HealthEvent[]): HealthEvent[] {
  return [...events].sort((a, b) => {
    if (a.eventDate !== b.eventDate) return a.eventDate < b.eventDate ? 1 : -1;
    return a.createdAt < b.createdAt ? 1 : -1;
  });
}

export default function DogHealthPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = use(params);
  const { token, profile } = useAuth();
  const fileInputRef = useRef<HTMLInputElement>(null);

  const [dog, setDog] = useState<DogProfile | null>(null);
  const [events, setEvents] = useState<HealthEvent[]>([]);
  const [status, setStatus] = useState<PageStatus>(token ? "loading" : "idle");
  const [loadError, setLoadError] = useState<string | null>(null);

  const [type, setType] = useState<HealthEventType>("VACCINATION");
  const [eventDate, setEventDate] = useState("");
  const [notes, setNotes] = useState("");
  const [weightKg, setWeightKg] = useState("");
  const [file, setFile] = useState<File | null>(null);
  const [pending, setPending] = useState(false);
  const [formError, setFormError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const [confirmDeleteId, setConfirmDeleteId] = useState<string | null>(null);
  const [deletingId, setDeletingId] = useState<string | null>(null);
  const [listError, setListError] = useState<string | null>(null);

  useEffect(() => {
    if (!token) return;

    let cancelled = false;
    Promise.all([api.getDog(token, id), api.getHealthEvents(token, id)])
      .then(([loadedDog, loadedEvents]) => {
        if (cancelled) return;
        setDog(loadedDog);
        setEvents(sortEvents(loadedEvents));
        setEventDate((current) => current || todayDateInput());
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
      <Screen title="Здоровье" subtitle="Приватный журнал питомца">
        <StatePanel
          kind="empty"
          title="Нужно войти в аккаунт"
          description="Журнал здоровья доступен только владельцу собаки."
          action={{ href: "/login", label: "Войти" }}
        />
      </Screen>
    );
  }

  const accessToken = token;

  if (profile && !profile.onboardingCompleted) {
    return (
      <Screen title="Здоровье" subtitle="Приватный журнал питомца">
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
      <Screen title="Здоровье" subtitle="Приватный журнал питомца">
        <StatePanel kind="loading" title="Загружаем журнал" description="Подождите немного." />
      </Screen>
    );
  }

  if (status === "error" || !dog) {
    return (
      <Screen title="Здоровье" subtitle="Приватный журнал питомца">
        <StatePanel
          kind="error"
          title="Журнал недоступен"
          description={loadError ?? "Собака не найдена или доступ закрыт."}
          action={{ href: "/dog", label: "К списку собак" }}
        />
      </Screen>
    );
  }

  async function onCreate(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setFormError(null);
    setNotice(null);

    if (!eventDate) {
      setFormError("Укажите дату события");
      return;
    }
    if (eventDate > todayDateInput()) {
      setFormError("Дата события не может быть в будущем");
      return;
    }

    let parsedWeight: number | null = null;
    if (type === "WEIGHT") {
      parsedWeight = Number.parseFloat(weightKg.replace(",", "."));
      if (!Number.isFinite(parsedWeight) || parsedWeight < 0.1 || parsedWeight > 200) {
        setFormError("Укажите вес от 0,1 до 200 кг");
        return;
      }
    }

    if (file) {
      const validation = validateUploadFile(file);
      if (validation) {
        setFormError(validation);
        return;
      }
    }

    setPending(true);
    try {
      let attachmentId: string | null = null;
      if (file) {
        const uploaded = await api.uploadAttachment(accessToken, id, file);
        attachmentId = uploaded.id;
      }

      await api.createHealthEvent(accessToken, id, {
        type,
        eventDate,
        notes: notes.trim() || null,
        weightKg: type === "WEIGHT" ? parsedWeight : null,
        attachmentId,
      });

      const refreshed = await api.getHealthEvents(accessToken, id);
      setEvents(sortEvents(refreshed));
      setType("VACCINATION");
      setEventDate(todayDateInput());
      setNotes("");
      setWeightKg("");
      setFile(null);
      if (fileInputRef.current) {
        fileInputRef.current.value = "";
      }
      setNotice("Запись добавлена в журнал");
    } catch (cause) {
      setFormError(errorMessage(cause));
    } finally {
      setPending(false);
    }
  }

  async function onDelete(eventId: string) {
    setDeletingId(eventId);
    setListError(null);
    setNotice(null);
    try {
      await api.deleteHealthEvent(accessToken, id, eventId);
      setEvents((current) => current.filter((item) => item.id !== eventId));
      setConfirmDeleteId(null);
      setNotice("Запись удалена");
    } catch (cause) {
      setListError(errorMessage(cause));
    } finally {
      setDeletingId(null);
    }
  }

  const today = todayDateInput();
  const accessRole = dog.accessRole ?? "OWNER";
  const canEdit = accessRole === "OWNER" || accessRole === "FAMILY_ADMIN";

  return (
    <Screen title="Здоровье" subtitle={`Приватный журнал питомца ${dog.name}`}>
      <DogTabs dogId={dog.id} active="health" />

      {accessRole !== "OWNER" ? (
        <p className="family-access-note card" role="note">
          {canEdit
            ? "Общий доступ семьи: вы можете добавлять и удалять записи журнала и вложения."
            : "Общий доступ семьи: режим только чтения. Добавлять и удалять записи может владелец или семейный администратор."}
        </p>
      ) : null}

      {canEdit ? (
      <div className="card">
        <h2 className="section-title">Новая запись</h2>
        <form className="journal-form" onSubmit={onCreate} noValidate>
          <div className="form-field">
            <label htmlFor="health-type">Тип события</label>
            <select
              id="health-type"
              name="type"
              value={type}
              onChange={(event) => {
                setType(event.target.value as HealthEventType);
                setFormError(null);
                setNotice(null);
              }}
              disabled={pending}
            >
              {HEALTH_TYPES.map((item) => (
                <option key={item} value={item}>
                  {healthTypeLabel(item)}
                </option>
              ))}
            </select>
          </div>

          <div className="form-field">
            <label htmlFor="health-date">Дата события</label>
            <input
              id="health-date"
              name="eventDate"
              type="date"
              value={eventDate}
              max={today}
              onChange={(event) => {
                setEventDate(event.target.value);
                setFormError(null);
                setNotice(null);
              }}
              required
              disabled={pending}
            />
            <p className="form-hint">Дата не может быть в будущем.</p>
          </div>

          {type === "WEIGHT" ? (
            <div className="form-field">
              <label htmlFor="health-weight">Вес, кг</label>
              <input
                id="health-weight"
                name="weightKg"
                type="number"
                inputMode="decimal"
                min="0.1"
                max="200"
                step="0.01"
                value={weightKg}
                onChange={(event) => {
                  setWeightKg(event.target.value);
                  setFormError(null);
                  setNotice(null);
                }}
                required
                disabled={pending}
              />
              <p className="form-hint">От 0,1 до 200 кг. Это наблюдение владельца, а не диагноз.</p>
            </div>
          ) : null}

          <div className="form-field">
            <label htmlFor="health-notes">Заметка</label>
            <textarea
              id="health-notes"
              name="notes"
              rows={3}
              value={notes}
              maxLength={2000}
              onChange={(event) => {
                setNotes(event.target.value);
                setFormError(null);
                setNotice(null);
              }}
              placeholder="Например: плановая прививка, перенёс хорошо"
              disabled={pending}
            />
          </div>

          <div className="form-field">
            <label htmlFor="health-file">Вложение</label>
            <input
              ref={fileInputRef}
              id="health-file"
              name="file"
              type="file"
              accept="image/jpeg,image/png,image/webp,application/pdf"
              onChange={(event) => {
                setFile(event.target.files?.[0] ?? null);
                setFormError(null);
                setNotice(null);
              }}
              disabled={pending}
            />
            <p className="form-hint">
              Необязательно: JPEG, PNG, WebP или PDF до 10 МБ. Файл проверяется
              антивирусом; у изображений удаляются метаданные (EXIF/GPS). Вложение
              приватное, ссылка на скачивание действует 5 минут.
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
              {pending ? "Сохраняем…" : "Добавить в журнал"}
            </button>
          </div>
        </form>
      </div>
      ) : null}

      <section className="journal-section" aria-labelledby="journal-list-title">
        <div className="section-header">
          <h2 className="section-title" id="journal-list-title">
            Записи журнала
          </h2>
          <span className="badge badge--muted">{events.length}</span>
        </div>

        {listError ? (
          <p className="form-error" role="alert">
            {listError}
          </p>
        ) : null}

        {events.length === 0 ? (
          <StatePanel
            kind="empty"
            title="Журнал пока пуст"
            description="Добавьте первую запись: вакцинацию, обработку, визит к врачу, процедуру, вес или заметку."
          />
        ) : (
          <div className="journal-list">
            {events.map((item) => (
              <article key={item.id} className="journal-card card">
                <div className="journal-card__header">
                  <span className="badge">{healthTypeLabel(item.type)}</span>
                  <time dateTime={item.eventDate} className="journal-card__date">
                    {formatCalendarDate(item.eventDate)}
                  </time>
                </div>

                {item.weightKg !== null ? (
                  <p className="journal-card__weight">{formatWeight(item.weightKg)}</p>
                ) : null}
                {item.notes ? <p className="journal-card__notes">{item.notes}</p> : null}

                {item.attachment ? (
                  <a
                    className="attachment-link"
                    href={item.attachment.downloadUrl}
                    target="_blank"
                    rel="noreferrer"
                  >
                    Открыть вложение · {mimeLabel(item.attachment.mimeType)} ·{" "}
                    {formatFileSize(item.attachment.sizeBytes)}
                  </a>
                ) : null}

                {canEdit && confirmDeleteId === item.id ? (
                  <div className="danger-zone__confirm">
                    <button
                      className="button button--danger"
                      type="button"
                      onClick={() => onDelete(item.id)}
                      disabled={deletingId === item.id}
                    >
                      {deletingId === item.id ? "Удаляем…" : "Да, удалить запись"}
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
                      disabled={pending}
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
        <Link className="button button--secondary" href={`/dog/${dog.id}/reminders`}>
          Перейти к напоминаниям
        </Link>
      </div>
    </Screen>
  );
}
