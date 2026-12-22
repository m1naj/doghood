"use client";

import { use, useEffect, useState } from "react";
import { DogPhoto } from "@/components/DogPhoto";
import { Screen } from "@/components/Screen";
import { StatePanel } from "@/components/StatePanel";
import { api, errorMessage, type PublicDogProfile } from "@/lib/api";
import { formatAgeMonths, SEX_LABELS } from "@/lib/journal-format";
import { useAuth } from "@/lib/auth-store";

type PublicCardStatus = "idle" | "loading" | "ready" | "error";

export default function PublicDogPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = use(params);
  const { token } = useAuth();
  const [dog, setDog] = useState<PublicDogProfile | null>(null);
  const [status, setStatus] = useState<PublicCardStatus>(token ? "loading" : "idle");
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!token) return;

    let cancelled = false;
    api.getPublicDog(token, id)
      .then((item) => {
        if (cancelled) return;
        setDog(item);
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
      <Screen title="Карточка питомца" subtitle="Открыта владельцем для других пользователей">
        <StatePanel
          kind="empty"
          title="Нужно войти в аккаунт"
          description="Публичные карточки питомцев доступны авторизованным пользователям Doghood."
          action={{ href: "/login", label: "Войти" }}
        />
      </Screen>
    );
  }

  if (status === "loading") {
    return (
      <Screen title="Карточка питомца" subtitle="Открыта владельцем для других пользователей">
        <StatePanel kind="loading" title="Загружаем карточку" description="Подождите немного." />
      </Screen>
    );
  }

  if (status === "error" || !dog) {
    return (
      <Screen title="Карточка питомца" subtitle="Открыта владельцем для других пользователей">
        <StatePanel
          kind="error"
          title="Карточка недоступна"
          description={error ?? "Питомец не найден или владелец скрыл карточку."}
          action={{ href: "/", label: "На главную" }}
        />
      </Screen>
    );
  }

  const meta = [dog.breed, SEX_LABELS[dog.sex] ?? SEX_LABELS.UNKNOWN, formatAgeMonths(dog.ageMonths)]
    .filter(Boolean)
    .join(" · ");

  return (
    <Screen title={dog.name} subtitle="Публичная карточка питомца">
      <article className="public-dog-card card">
        <div className="public-dog-card__photo">
          <DogPhoto photo={dog.photo} name={dog.name} size="lg" />
        </div>
        <h2 className="public-dog-card__name">{dog.name}</h2>
        <p className="public-dog-card__meta">{meta}</p>
        <p className="form-hint public-dog-card__note">
          Владелец открыл эту карточку для других пользователей Doghood. Документы,
          заметки и контакты остаются приватными.
        </p>
      </article>
    </Screen>
  );
}
