"use client";

import Link from "next/link";
import { use, useEffect, useState } from "react";
import { Screen } from "@/components/Screen";
import { StatePanel } from "@/components/StatePanel";
import {
  api,
  errorMessage,
  type DogProfile,
  type HealthEvent,
  type MedicalAlert,
} from "@/lib/api";
import { useAuth } from "@/lib/auth-store";
import {
  formatCalendarDate,
  formatWeight,
  healthTypeLabel,
} from "@/lib/journal-format";

type LoadStatus = "idle" | "loading" | "ready" | "error";

function alertKindLabel(kind: MedicalAlert["kind"]): string {
  return kind === "ALLERGY" ? "Аллергия" : "Противопоказание";
}

export default function DogPassportPrintPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = use(params);
  const { token, profile } = useAuth();
  const [dog, setDog] = useState<DogProfile | null>(null);
  const [events, setEvents] = useState<HealthEvent[]>([]);
  const [alerts, setAlerts] = useState<MedicalAlert[]>([]);
  const [status, setStatus] = useState<LoadStatus>(token ? "loading" : "idle");
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!token) return;
    let cancelled = false;
    Promise.all([
      api.getDog(token, id),
      api.getHealthEvents(token, id),
      api.getMedicalAlerts(token, id),
    ])
      .then(([loadedDog, loadedEvents, loadedAlerts]) => {
        if (cancelled) return;
        setDog(loadedDog);
        setEvents(loadedEvents);
        setAlerts(loadedAlerts);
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
      <Screen title="Паспорт питомца" subtitle="Печатная версия для ветеринара">
        <StatePanel
          kind="empty"
          title="Нужно войти в аккаунт"
          description="Печатный паспорт доступен владельцу и участникам семьи."
          action={{ href: "/login", label: "Войти" }}
        />
      </Screen>
    );
  }

  if (status === "loading" || status === "idle") {
    return (
      <Screen title="Паспорт питомца" subtitle="Печатная версия для ветеринара">
        <StatePanel kind="loading" title="Готовим паспорт" description="Подождите немного." />
      </Screen>
    );
  }

  if (status === "error" || !dog) {
    return (
      <Screen title="Паспорт питомца" subtitle="Печатная версия для ветеринара">
        <StatePanel
          kind="error"
          title="Не удалось открыть паспорт"
          description={error ?? "Собака не найдена или доступ закрыт."}
        />
      </Screen>
    );
  }

  const weightEvents = events.filter((item) => item.type === "WEIGHT" && item.weightKg !== null);
  const latestWeight = weightEvents[0] ?? null;
  const vaccinations = events
    .filter((item) => item.type === "VACCINATION")
    .sort((a, b) => (a.eventDate < b.eventDate ? 1 : -1));
  const visits = events
    .filter((item) => item.type === "VISIT")
    .sort((a, b) => (a.eventDate < b.eventDate ? 1 : -1));
  const ownerContacts = [profile?.email, profile?.phone].filter(Boolean).join(" · ");

  return (
    <Screen
      title="Паспорт питомца"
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
          <Link className="button button--secondary" href={`/dog/${dog.id}/passport`}>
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
        <ul className="rules-list">
          {dog.sex !== "UNKNOWN" ? <li>Пол: {dog.sex === "MALE" ? "кобель" : "сука"}</li> : null}
          {dog.coatColor ? <li>Окрас и шерсть: {dog.coatColor}</li> : null}
          {dog.distinctiveFeatures ? <li>Особые приметы: {dog.distinctiveFeatures}</li> : null}
          {dog.microchip ? <li>Микрочип: {dog.microchip}</li> : null}
          {latestWeight?.weightKg !== null && latestWeight ? (
            <li>
              Последний вес: {formatWeight(latestWeight.weightKg as number)} (
              {formatCalendarDate(latestWeight.eventDate)})
            </li>
          ) : null}
          {ownerContacts ? <li>Контакты владельца: {ownerContacts}</li> : null}
        </ul>
        <p className="form-hint">
          Сформировано владельцем в Doghood{" "}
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
                {alert.details ? ` — ${alert.details}` : ""}
              </li>
            ))}
          </ul>
        )}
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
                {event.notes ? ` (${event.notes})` : ""}
              </li>
            ))}
          </ul>
        )}
      </section>

      <section className="card">
        <h2 className="section-title">Прочие записи здоровья</h2>
        {events.filter((item) => !["VACCINATION", "VISIT", "WEIGHT"].includes(item.type))
          .length === 0 ? (
          <p className="form-hint">Записей нет.</p>
        ) : (
          <ul className="rules-list">
            {events
              .filter((item) => !["VACCINATION", "VISIT", "WEIGHT"].includes(item.type))
              .map((event) => (
                <li key={event.id}>
                  {formatCalendarDate(event.eventDate)} — {healthTypeLabel(event.type)}
                  {event.notes ? `: ${event.notes}` : ""}
                </li>
              ))}
          </ul>
        )}
      </section>
    </Screen>
  );
}
