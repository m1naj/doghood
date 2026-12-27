"use client";

import Link from "next/link";
import { use, useEffect, useRef, useState, type FormEvent } from "react";
import { DogTabs } from "@/components/DogTabs";
import { Screen } from "@/components/Screen";
import { StatePanel } from "@/components/StatePanel";
import { WeightChart } from "@/components/WeightChart";
import {
  api,
  errorMessage,
  type DogProfile,
  type HealthEvent,
  type HealthEventType,
  type MedicalAlert,
  type MedicalAlertKind,
  type MedicalAlertSeverity,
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

function alertKindLabel(kind: MedicalAlertKind): string {
  return kind === "ALLERGY" ? "Аллергия" : "Противопоказание";
}

function alertSeverityLabel(severity: MedicalAlertSeverity): string {
  switch (severity) {
    case "MILD":
      return "лёгкая";
    case "MODERATE":
      return "средняя";
    case "SEVERE":
      return "тяжёлая";
    default:
      return "не указана";
  }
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
  const [clinicName, setClinicName] = useState("");
  const [vetName, setVetName] = useState("");
  const [visitReason, setVisitReason] = useState("");
  const [recommendations, setRecommendations] = useState("");
  const [costRub, setCostRub] = useState("");
  const [vaccineName, setVaccineName] = useState("");
  const [nextDueDate, setNextDueDate] = useState("");
  const [file, setFile] = useState<File | null>(null);
  const [pending, setPending] = useState(false);
  const [formError, setFormError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const [confirmDeleteId, setConfirmDeleteId] = useState<string | null>(null);
  const [deletingId, setDeletingId] = useState<string | null>(null);
  const [listError, setListError] = useState<string | null>(null);

  const [alerts, setAlerts] = useState<MedicalAlert[]>([]);
  const [alertsError, setAlertsError] = useState<string | null>(null);
  const [alertKind, setAlertKind] = useState<MedicalAlertKind>("ALLERGY");
  const [alertTitle, setAlertTitle] = useState("");
  const [alertDetails, setAlertDetails] = useState("");
  const [alertSeverity, setAlertSeverity] = useState<MedicalAlertSeverity>("UNKNOWN");
  const [alertPending, setAlertPending] = useState(false);
  const [alertFormError, setAlertFormError] = useState<string | null>(null);
  const [alertNotice, setAlertNotice] = useState<string | null>(null);
  const [deletingAlertId, setDeletingAlertId] = useState<string | null>(null);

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

  useEffect(() => {
    if (!token) return;
    let cancelled = false;
    api
      .getMedicalAlerts(token, id)
      .then((items) => {
        if (!cancelled) {
          setAlerts(items);
          setAlertsError(null);
        }
      })
      .catch((cause: unknown) => {
        if (!cancelled) setAlertsError(errorMessage(cause));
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

    let parsedCost: number | null = null;
    if (type === "VISIT" && costRub.trim()) {
      parsedCost = Number.parseFloat(costRub.replace(",", "."));
      if (!Number.isFinite(parsedCost) || parsedCost < 0) {
        setFormError("Стоимость визита должна быть неотрицательным числом.");
        return;
      }
    }
    if (type === "VACCINATION" && nextDueDate && nextDueDate < eventDate) {
      setFormError("Следующая прививка не может быть раньше даты события.");
      return;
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
        ...(type === "VISIT"
          ? {
              clinicName: clinicName.trim() || null,
              vetName: vetName.trim() || null,
              visitReason: visitReason.trim() || null,
              recommendations: recommendations.trim() || null,
              costRub: parsedCost,
            }
          : {}),
        ...(type === "VACCINATION"
          ? {
              vaccineName: vaccineName.trim() || null,
              nextDueDate: nextDueDate || null,
            }
          : {}),
      });

      const refreshed = await api.getHealthEvents(accessToken, id);
      setEvents(sortEvents(refreshed));
      setType("VACCINATION");
      setEventDate(todayDateInput());
      setNotes("");
      setWeightKg("");
      setClinicName("");
      setVetName("");
      setVisitReason("");
      setRecommendations("");
      setCostRub("");
      setVaccineName("");
      setNextDueDate("");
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

  async function onCreateAlert(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const title = alertTitle.trim();
    if (title.length < 2) {
      setAlertFormError("Укажите аллерген или ограничение — минимум 2 символа.");
      return;
    }
    setAlertPending(true);
    setAlertFormError(null);
    setAlertNotice(null);
    try {
      const created = await api.createMedicalAlert(accessToken, id, {
        kind: alertKind,
        title,
        details: alertDetails.trim() || null,
        severity: alertSeverity,
      });
      setAlerts((current) => [created, ...current]);
      setAlertTitle("");
      setAlertDetails("");
      setAlertSeverity("UNKNOWN");
      setAlertNotice("Запись добавлена в список аллергий и ограничений.");
    } catch (cause) {
      setAlertFormError(errorMessage(cause));
    } finally {
      setAlertPending(false);
    }
  }

  async function onDeleteAlert(alertId: string) {
    setDeletingAlertId(alertId);
    setAlertsError(null);
    setAlertNotice(null);
    try {
      await api.deleteMedicalAlert(accessToken, id, alertId);
      setAlerts((current) => current.filter((item) => item.id !== alertId));
    } catch (cause) {
      setAlertsError(errorMessage(cause));
    } finally {
      setDeletingAlertId(null);
    }
  }

  const today = todayDateInput();
  const accessRole = dog.accessRole ?? "OWNER";
  const canEdit = accessRole === "OWNER" || accessRole === "FAMILY_ADMIN";
  const weightPoints = events
    .filter((item) => item.type === "WEIGHT" && item.weightKg !== null)
    .map((item) => ({ id: item.id, date: item.eventDate, weightKg: item.weightKg as number }));
  const vaccinationSchedule = events
    .filter((item) => item.type === "VACCINATION" && item.nextDueDate)
    .sort((a, b) => (a.nextDueDate ?? "").localeCompare(b.nextDueDate ?? ""));

  return (
    <Screen title="Здоровье" subtitle={`Приватный журнал питомца ${dog.name}`}>
      <DogTabs dogId={dog.id} active="health" />

      <section className="card" aria-labelledby="weight-chart-title">
        <h2 className="section-title" id="weight-chart-title">
          График веса
        </h2>
        <p className="form-hint">
          Динамика по измерениям из журнала. Это наблюдения владельца, а не диагноз.
        </p>
        <WeightChart points={weightPoints} />
      </section>

      {vaccinationSchedule.length > 0 ? (
        <section className="card" aria-labelledby="vaccination-schedule-title">
          <h2 className="section-title" id="vaccination-schedule-title">
            Календарь вакцинаций
          </h2>
          <p className="form-hint">
            Плановые даты из записей журнала. Это заметки владельца, а не медицинское
            заключение; сроки подтверждайте у ветеринара.
          </p>
          <ul className="rules-list">
            {vaccinationSchedule.map((item) => (
              <li key={item.id}>
                {item.vaccineName || "Вакцинация"} —{" "}
                {formatCalendarDate(item.nextDueDate ?? "")}
                {item.nextDueDate && item.nextDueDate < today ? " (срок прошёл)" : ""}
              </li>
            ))}
          </ul>
        </section>
      ) : null}

      <section className="card" aria-labelledby="medical-alerts-title">
        <h2 className="section-title" id="medical-alerts-title">
          Аллергии и противопоказания
        </h2>
        <p className="form-hint">
          Короткий список того, что важно помнить при лечении и уходе. Это не замена
          назначениям ветеринара.
        </p>
        {alertsError ? (
          <p className="form-error" role="alert">
            {alertsError}
          </p>
        ) : null}
        {alertNotice ? (
          <p className="success-note" role="status">
            {alertNotice}
          </p>
        ) : null}
        {alerts.length === 0 ? (
          <p className="form-hint">Список пока пуст.</p>
        ) : (
          <ul className="rules-list medical-alert-list">
            {alerts.map((alert) => (
              <li key={alert.id}>
                <strong>{alertKindLabel(alert.kind)}:</strong> {alert.title}
                {alert.severity !== "UNKNOWN"
                  ? ` (${alertSeverityLabel(alert.severity)})`
                  : ""}
                {alert.details ? <span> — {alert.details}</span> : null}
                {canEdit ? (
                  <button
                    type="button"
                    className="button button--secondary medical-alert-delete"
                    onClick={() => void onDeleteAlert(alert.id)}
                    disabled={deletingAlertId === alert.id}
                  >
                    {deletingAlertId === alert.id ? "Удаляем…" : "Удалить"}
                  </button>
                ) : null}
              </li>
            ))}
          </ul>
        )}

        {canEdit ? (
          <form className="journal-form" onSubmit={onCreateAlert} noValidate>
            <div className="form-grid form-grid--two">
              <div className="form-field">
                <label htmlFor="medical-alert-kind">Тип</label>
                <select
                  id="medical-alert-kind"
                  value={alertKind}
                  onChange={(event) => setAlertKind(event.target.value as MedicalAlertKind)}
                  disabled={alertPending}
                >
                  <option value="ALLERGY">Аллергия</option>
                  <option value="CONTRAINDICATION">Противопоказание</option>
                </select>
              </div>
              <div className="form-field">
                <label htmlFor="medical-alert-severity">Степень тяжести</label>
                <select
                  id="medical-alert-severity"
                  value={alertSeverity}
                  onChange={(event) =>
                    setAlertSeverity(event.target.value as MedicalAlertSeverity)
                  }
                  disabled={alertPending}
                >
                  <option value="UNKNOWN">Не указана</option>
                  <option value="MILD">Лёгкая</option>
                  <option value="MODERATE">Средняя</option>
                  <option value="SEVERE">Тяжёлая</option>
                </select>
              </div>
            </div>
            <div className="form-field">
              <label htmlFor="medical-alert-title">Аллерген или ограничение</label>
              <input
                id="medical-alert-title"
                type="text"
                value={alertTitle}
                maxLength={160}
                placeholder="Например, курица или препарат X"
                onChange={(event) => {
                  setAlertTitle(event.target.value);
                  setAlertFormError(null);
                }}
                disabled={alertPending}
              />
            </div>
            <div className="form-field">
              <label htmlFor="medical-alert-details">Подробности (необязательно)</label>
              <textarea
                id="medical-alert-details"
                rows={2}
                value={alertDetails}
                maxLength={1000}
                placeholder="Реакция, комментарий врача, ограничения"
                onChange={(event) => setAlertDetails(event.target.value)}
                disabled={alertPending}
              />
            </div>
            {alertFormError ? (
              <p className="form-error" role="alert">
                {alertFormError}
              </p>
            ) : null}
            <div className="form-actions">
              <button
                className="button button--secondary"
                type="submit"
                disabled={alertPending}
              >
                {alertPending ? "Сохраняем…" : "Добавить в список"}
              </button>
            </div>
          </form>
        ) : null}
      </section>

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

          {type === "VISIT" ? (
            <>
              <div className="form-grid form-grid--two">
                <div className="form-field">
                  <label htmlFor="health-clinic">Клиника</label>
                  <input
                    id="health-clinic"
                    type="text"
                    value={clinicName}
                    maxLength={160}
                    placeholder="Например, «Ветлекарь»"
                    onChange={(event) => setClinicName(event.target.value)}
                    disabled={pending}
                  />
                </div>
                <div className="form-field">
                  <label htmlFor="health-vet">Врач</label>
                  <input
                    id="health-vet"
                    type="text"
                    value={vetName}
                    maxLength={160}
                    placeholder="Фамилия и имя специалиста"
                    onChange={(event) => setVetName(event.target.value)}
                    disabled={pending}
                  />
                </div>
              </div>
              <div className="form-field">
                <label htmlFor="health-visit-reason">Причина визита</label>
                <input
                  id="health-visit-reason"
                  type="text"
                  value={visitReason}
                  maxLength={300}
                  placeholder="Осмотр, вакцинация, проблема с лапой…"
                  onChange={(event) => setVisitReason(event.target.value)}
                  disabled={pending}
                />
              </div>
              <div className="form-field">
                <label htmlFor="health-recommendations">Рекомендации врача</label>
                <textarea
                  id="health-recommendations"
                  rows={2}
                  value={recommendations}
                  maxLength={2000}
                  onChange={(event) => setRecommendations(event.target.value)}
                  disabled={pending}
                />
              </div>
              <div className="form-field">
                <label htmlFor="health-cost">Стоимость визита, ₽ (необязательно)</label>
                <input
                  id="health-cost"
                  type="number"
                  inputMode="decimal"
                  min="0"
                  max="99999999.99"
                  step="0.01"
                  value={costRub}
                  onChange={(event) => setCostRub(event.target.value)}
                  disabled={pending}
                />
              </div>
            </>
          ) : null}

          {type === "VACCINATION" ? (
            <div className="form-grid form-grid--two">
              <div className="form-field">
                <label htmlFor="health-vaccine-name">Вакцина</label>
                <input
                  id="health-vaccine-name"
                  type="text"
                  value={vaccineName}
                  maxLength={160}
                  placeholder="Например, Нобивак DHPPi"
                  onChange={(event) => setVaccineName(event.target.value)}
                  disabled={pending}
                />
              </div>
              <div className="form-field">
                <label htmlFor="health-next-due">Следующая прививка</label>
                <input
                  id="health-next-due"
                  type="date"
                  value={nextDueDate}
                  min={eventDate}
                  onChange={(event) => setNextDueDate(event.target.value)}
                  disabled={pending}
                />
                <p className="form-hint">
                  Не раньше даты события. Напомним отдельным напоминанием, если создадите его.
                </p>
              </div>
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
                {item.clinicName || item.vetName ? (
                  <p className="journal-card__meta">
                    {[item.clinicName, item.vetName].filter(Boolean).join(" · ")}
                  </p>
                ) : null}
                {item.visitReason ? (
                  <p className="journal-card__meta">Причина: {item.visitReason}</p>
                ) : null}
                {item.recommendations ? (
                  <p className="journal-card__notes">Рекомендации: {item.recommendations}</p>
                ) : null}
                {item.costRub !== null ? (
                  <p className="journal-card__meta">
                    Стоимость:{" "}
                    {new Intl.NumberFormat("ru-RU", {
                      style: "currency",
                      currency: "RUB",
                      maximumFractionDigits: 2,
                    }).format(item.costRub)}
                  </p>
                ) : null}
                {item.vaccineName ? (
                  <p className="journal-card__meta">Вакцина: {item.vaccineName}</p>
                ) : null}
                {item.nextDueDate ? (
                  <p className="journal-card__meta">
                    Следующая прививка: {formatCalendarDate(item.nextDueDate)}
                  </p>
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
        <Link className="button button--primary" href={`/dog/${dog.id}/health/print`}>
          Печать / PDF для ветеринара
        </Link>
        <Link className="button button--secondary" href={`/dog/${dog.id}/reminders`}>
          Перейти к напоминаниям
        </Link>
      </div>
    </Screen>
  );
}
