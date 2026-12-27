"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { DogPhoto } from "@/components/DogPhoto";
import { Screen } from "@/components/Screen";
import { StatePanel } from "@/components/StatePanel";
import { api, errorMessage, type DogProfile } from "@/lib/api";
import { dogSummary } from "@/lib/dog-format";
import { useAuth } from "@/lib/auth-store";

type DogListStatus = "idle" | "loading" | "ready" | "error";

export default function DogPage() {
  const { token, profile } = useAuth();
  const [dogs, setDogs] = useState<DogProfile[]>([]);
  const [status, setStatus] = useState<DogListStatus>(token ? "loading" : "idle");
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!token) return;

    let cancelled = false;

    api.getDogs(token)
      .then((items) => {
        if (cancelled) return;
        setDogs(items);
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
  }, [token]);

  if (!token) {
    return (
      <Screen title="Моя собака" subtitle="Профиль, здоровье и документы">
        <StatePanel
          kind="empty"
          title="Войдите в аккаунт"
          description="После входа здесь появятся профили ваших собак."
          action={{ href: "/login", label: "Войти" }}
        />
      </Screen>
    );
  }

  if (profile && !profile.onboardingCompleted) {
    return (
      <Screen title="Моя собака" subtitle="Профиль, здоровье и документы">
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
      <Screen title="Моя собака" subtitle="Профиль, здоровье и документы">
        <StatePanel kind="loading" title="Загружаем профили" description="Подождите немного." />
      </Screen>
    );
  }

  if (status === "error") {
    return (
      <Screen title="Моя собака" subtitle="Профиль, здоровье и документы">
        <StatePanel
          kind="error"
          title="Не удалось загрузить профили"
          description={error ?? "Попробуйте ещё раз."}
          action={{ href: "/dog", label: "Повторить" }}
        />
      </Screen>
    );
  }

  if (dogs.length === 0) {
    return (
      <Screen title="Моя собака" subtitle="Профиль, здоровье и документы">
        <StatePanel
          kind="empty"
          title="Профилей собаки пока нет"
          description="Добавьте первую собаку: имя, породу и дату рождения. Документы останутся приватными."
          action={{ href: "/dog/new", label: "Добавить собаку" }}
        />
      </Screen>
    );
  }

  return (
    <Screen title="Моя собака" subtitle="Профиль, здоровье и документы">
      <div className="dog-list">
        {dogs.map((dog) => (
          <article key={dog.id} className="dog-card card">
            <div className="dog-card__identity">
              <DogPhoto photo={dog.photo} name={dog.name} size="sm" />
              <div className="dog-card__body">
                <h2 className="dog-card__title">{dog.name}</h2>
                <p className="dog-card__meta">{dogSummary(dog)}</p>
                {dog.accessRole === "FAMILY_ADMIN" ? (
                  <span className="badge">Семейный администратор</span>
                ) : dog.accessRole === "MEMBER" ? (
                  <span className="badge badge--muted">Участник семьи</span>
                ) : null}
              </div>
            </div>
            <Link className="button button--secondary dog-card__action" href={`/dog/${dog.id}`}>
              Открыть
            </Link>
          </article>
        ))}
      </div>

      <div className="section-actions">
        <Link className="button button--secondary" href="/care">
          Календарь заботы
        </Link>
        <Link className="button button--primary" href="/dog/new">
          Добавить ещё одну собаку
        </Link>
      </div>
    </Screen>
  );
}
