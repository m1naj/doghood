"use client";

import Link from "next/link";
import { use, useEffect, useState } from "react";
import { Screen } from "@/components/Screen";
import { StatePanel } from "@/components/StatePanel";
import { WeightChart } from "@/components/WeightChart";
import {
  api,
  errorMessage,
  type DogProfile,
  type HealthEvent,
  type MedicalAlert,
  type Reminder,
} from "@/lib/api";
import { useAuth } from "@/lib/auth-store";
import {
  formatCalendarDate,
  formatReminderDue,
  formatWeight,
  healthTypeLabel,
  recurrenceLabel,
  reminderCategoryLabel,
} from "@/lib/journal-format";

type LoadStatus = "idle" | "loading" | "ready" | "error";

function alertKindLabel(kind: MedicalAlert["kind"]): string {
  return kind === "ALLERGY" ? "Аллергия" : "Противопоказание";
}

function alertSeverityLabel(severity: MedicalAlert["severity"]): string {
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

function formatRub(value: number): string {
  return new Intl.NumberFormat("ru-RU", {
    style: "currency",
    currency: "RUB",
    maximumFractionDigits: 2,
  }).format(value);
}

export default function HealthPrintPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = use(params);
  const { token, profile } = useAuth();
  const [dog, setDog] = useState<DogProfile | null>(null);
  const [events, setEvents] = useState<HealthEvent[]>([]);
  const [alerts, setAlerts] = useState<MedicalAlert[]>([]);
  const [reminders, setReminders] = useState<Reminder[]>([]);
  const [status, setStatus] = useState<LoadStatus>(token ? "loading" : "idle");
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!token) return;
    let cancelled = false;
    Promise.all([
      api.getDog(token, id),
      api.getHealthEvents(token, id),
      api.getMedicalAlerts(token, id),
      api.getReminders(token, id),
    ])
      .then(([loadedDog, loadedEvents, loadedAlerts, loadedReminders]) => {
        if (cancelled) return;
        setDog(loadedDog);
        setEvents(loadedEvents);
        setAlerts(loadedAlerts);
        setReminders(loadedReminders);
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
  }, [token, id]);

  if (!token) {
    return (
      <Screen title="Карта здоровья" subtitle="Печатная версия для ветеринара">
        <StatePanel
          kind="empty"
          title="Нужно войти в аккаунт"
          description="Печатная карта доступна владельцу и участникам семьи."
          action={{ href: "/login", label: "Войти" }}
        />
      </Screen>
    );
  }

  if (profile && !profile.onboardingCompleted) {
    return (
      <Screen title="Карта здоровья" subtitle="Печатная версия для ветеринара">
        <StatePanel
          kind="disabled"
          title="Сначала настройте профиль"
          description="Выберите город и язык, затем добавьте собаку."
          action={{ href: "/onboarding", label: "Настроить профиль" }}
        />
      </Screen>
    );
  }

  if (status === "loading" || status === "idle") {
    return (
      <Screen title="Карта здоровья" subtitle="Печатная версия для ветеринара">
        <StatePanel kind="loading" title="Готовим карту" description="Подождите немного." />
      </Screen>
    );
  }

  if (status === "error" || !dog) {
    return (
      <Screen title="Карта здоровья" subtitle="Печатная версия для ветеринара">
        <StatePanel
          kind="error"
          title="Не удалось открыть карту"
          description={error ?? "Собака не найдена или доступ закрыт."}
          action={{ href: `/dog/${id}/health`, label: "К журналу здоровья" }}
        />
      </Screen>
    );
  }

  const weightEvents = events
    .filter((event) => event.type === "WEIGHT" && event.weightKg !== null)
    .sort((a, b) => (a.eventDate < b.eventDate ? 1 : -1));
  const weightPoints = [...weightEvents]
    .reverse()
    .map((event) => ({ id: event.id, date: event.eventDate, weightKg: event.weightKg as number }));
  const vaccinations = events
    .filter((event) => event.type === "VACCINATION")
    .sort((a, b) => (a.eventDate < b.eventDate ? 1 : -1));
  const visits = events
    .filter((event) => event.type === "VISIT")
    .sort((a, b) => (a.eventDate < b.eventDate ? 1 : -1));
  const otherEvents = events
    .filter((event) => ["TREATMENT", "PROCEDURE", "NOTE"].includes(event.type))
    .sort((a, b) => (a.eventDate < b.eventDate ? 1 : -1));
  const activeReminders = reminders
    .filter((reminder) => reminder.status === "ACTIVE")
    .sort((a, b) => (a.dueAt < b.dueAt ? -1 : 1));

  return (
    <Screen
      title="Карта здоровья"
      subtitle={`${dog.name} · печатная версия для ветеринара`}
      className="print-page"
      action={
        <div className="section-actions no-print">
          <button
            type="button"
            className="button button--primary"
            onClick={() => window.print()}
          >
            Печать / сохранить PDF
          </button>
          <Link className="button button--secondary" href={`/dog/${dog.id}/health`}>
            Назад
          </Link>
        </div>
      }
    >
      <section className="card">
        <h2 className="section-title">Питомец</h2>
        <p className="journal-card__meta">
          <strong>{dog.name}</strong>
          {dog.breed ? ` · ${dog.breed}` : ""}
          {dog.birthDate ? ` · дата рождения: ${formatCalendarDate(dog.birthDate)}` : ""}
        </p>
        <p className="form-hint">
          Документ сформирован владельцем в Doghood{" "}
          {new Intl.DateTimeFormat("ru-RU", { dateStyle: "long", timeStyle: "short" }).format(
            new Date(),
          )}
          . Это не официальная ветеринарная карта и не медицинское заключение.
        </p>
      </section>

      <section className="card">
        <h2 className="section-title">Аллергии и противопоказания</h2>
        {alerts.length === 0 ? (
          <p className="form-hint">Не указаны.</p>
        ) : (
          <ul className="rules-list">
            {alerts.map((alert) => (
              <li key={alert.id}>
                <strong>{alertKindLabel(alert.kind)}:</strong> {alert.title}
                {alert.severity !== "UNKNOWN" ? ` (${alertSeverityLabel(alert.severity)})` : ""}
                {alert.details ? ` — ${alert.details}` : ""}
              </li>
            ))}
          </ul>
        )}
      </section>

      <section className="card">
        <h2 className="section-title">Вес</h2>
        <WeightChart points={weightPoints} />
        {weightEvents.length > 0 ? (
          <ul className="rules-list">
            {weightEvents.map((event) => (
              <li key={event.id}>
                {formatCalendarDate(event.eventDate)} — {formatWeight(event.weightKg as number)}
              </li>
            ))}
          </ul>
        ) : null}
      </section>

      <section className="card">
        <h2 className="section-title">Вакцинации и следующие сроки</h2>
        {vaccinations.length === 0 ? (
          <p className="form-hint">Записей нет.</p>
        ) : (
          <ul className="rules-list">
            {vaccinations.map((event) => (
              <li key={event.id}>
                {formatCalendarDate(event.eventDate)} — {event.vaccineName || "Вакцинация"}
                {event.nextDueDate
                  ? `; следующая: ${formatCalendarDate(event.nextDueDate)}`
                  : ""}
                {event.notes ? ` (${event.notes})` : ""}
              </li>
            ))}
          </ul>
        )}
      </section>

      <section className="card">
        <h2 className="section-title">Визиты к ветеринару</h2>
        {visits.length === 0 ? (
          <p className="form-hint">Записей нет.</p>
        ) : (
          <ul className="rules-list">
            {visits.map((event) => (
              <li key={event.id}>
                {formatCalendarDate(event.eventDate)}
                {event.clinicName ? ` · ${event.clinicName}` : ""}
                {event.vetName ? ` · ${event.vetName}` : ""}
                {event.visitReason ? ` — ${event.visitReason}` : ""}
                {event.recommendations ? `. Рекомендации: ${event.recommendations}` : ""}
                {event.costRub !== null ? ` (${formatRub(event.costRub)})` : ""}
                {event.notes ? ` Примечание: ${event.notes}` : ""}
              </li>
            ))}
          </ul>
        )}
      </section>

      <section className="card">
        <h2 className="section-title">Текущие назначения и напоминания</h2>
        {activeReminders.length === 0 ? (
          <p className="form-hint">Активных напоминаний нет.</p>
        ) : (
          <ul className="rules-list">
            {activeReminders.map((reminder) => (
              <li key={reminder.id}>
                {formatReminderDue(reminder.dueAt, reminder.timeZone)} — {reminder.title} (
                {reminderCategoryLabel(reminder.category)}, {recurrenceLabel(reminder.recurrence)})
                {reminder.details ? ` — ${reminder.details}` : ""}
              </li>
            ))}
          </ul>
        )}
      </section>

      {otherEvents.length > 0 ? (
        <section className="card">
          <h2 className="section-title">Прочие записи журнала</h2>
          <ul className="rules-list">
            {otherEvents.map((event) => (
              <li key={event.id}>
                {formatCalendarDate(event.eventDate)} — {healthTypeLabel(event.type)}
                {event.notes ? `: ${event.notes}` : ""}
              </li>
            ))}
          </ul>
        </section>
      ) : null}
    </Screen>
  );
}
