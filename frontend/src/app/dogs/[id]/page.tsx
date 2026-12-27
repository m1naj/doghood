"use client";

import Link from "next/link";
import { use, useEffect, useState } from "react";
import { AuthorLink } from "@/components/AuthorLink";
import { BlockAuthorAction } from "@/components/BlockAuthorAction";
import { DogPhoto } from "@/components/DogPhoto";
import { ReportForm } from "@/components/ReportForm";
import { Screen } from "@/components/Screen";
import { StatePanel } from "@/components/StatePanel";
import { api, errorMessage, type PublicDogProfile } from "@/lib/api";
import { formatAgeMonths, SEX_LABELS } from "@/lib/journal-format";
import { useAuth } from "@/lib/auth-store";

type PublicCardStatus = "loading" | "ready" | "error";

export default function PublicDogPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = use(params);
  const { token } = useAuth();
  const [dog, setDog] = useState<PublicDogProfile | null>(null);
  const [status, setStatus] = useState<PublicCardStatus>("loading");
  const [error, setError] = useState<string | null>(null);
  const [blockedMessage, setBlockedMessage] = useState<string | null>(null);

  useEffect(() => {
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

  if (status === "loading") {
    return (
      <Screen title="Карточка питомца" subtitle="Публичная карточка, открытая владельцем">
        <StatePanel kind="loading" title="Загружаем карточку" description="Подождите немного." />
      </Screen>
    );
  }

  if (blockedMessage) {
    return (
      <Screen title="Карточка питомца" subtitle="Публичная карточка, открытая владельцем">
        <StatePanel
          kind="empty"
          title="Карточка скрыта"
          description={blockedMessage}
          action={{ href: "/dogs", label: "К публичным карточкам" }}
        />
      </Screen>
    );
  }

  if (status === "error" || !dog) {
    return (
      <Screen title="Карточка питомца" subtitle="Публичная карточка, открытая владельцем">
        <StatePanel
          kind="error"
          title="Карточка недоступна"
          description={error ?? "Питомец не найден или владелец скрыл карточку."}
          action={{ href: "/", label: "На главную" }}
        />
      </Screen>
    );
  }

  const meta = [
    dog.breed,
    dog.sex ? SEX_LABELS[dog.sex] ?? SEX_LABELS.UNKNOWN : SEX_LABELS.UNKNOWN,
    formatAgeMonths(dog.ageMonths),
    dog.coatColor,
    dog.distinctiveFeatures,
  ]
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
        {dog.contact ? (
          <p className="public-dog-card__meta">
            Контакт для связи: <strong>{dog.contact}</strong>
          </p>
        ) : null}
        <div className="public-dog-card__author">
          <AuthorLink author={dog.author} />
        </div>
        <p className="form-hint public-dog-card__note">
          Владелец открыл эту карточку публично — она доступна всем посетителям по ссылке
          и может показываться в городском каталоге публичных карточек. Документы, заметки
          и контакты остаются приватными; точная дата рождения и микрочип не публикуются,
          контакт показывается только по выбору владельца.
        </p>
      </article>

      <section className="card public-dog-report" aria-labelledby="public-dog-report-title">
        <div>
          <h2 className="section-title" id="public-dog-report-title">
            Жалоба на карточку
          </h2>
          <p className="form-hint">
            Если карточка нарушает правила, сообщите администратору. Владелец карточки не
            увидит, кто отправил жалобу.
          </p>
        </div>
        {token ? (
          <div className="public-dog-report__actions">
            <ReportForm token={token} targetType="PUBLIC_DOG_CARD" targetId={dog.id} />
            <BlockAuthorAction
              token={token}
              targetType="PUBLIC_DOG_CARD"
              targetId={dog.id}
              confirmText="Скрыть публичные карточки этого владельца? Вы перестанете видеть их в каталоге, а он не увидит ваши."
              successMessage="Владелец карточки заблокирован. Его публичные карточки скрыты из каталога."
              onBlocked={(message) => {
                setBlockedMessage(message);
                setDog(null);
              }}
            />
          </div>
        ) : (
          <>
            <p className="form-hint">
              Пожаловаться на карточку могут только авторизованные пользователи.
            </p>
            <div className="form-actions">
              <Link className="button button--secondary" href="/login">
                Войти, чтобы пожаловаться
              </Link>
            </div>
          </>
        )}
      </section>

      <div className="section-actions">
        <Link className="button button--secondary" href="/dogs">
          Все публичные карточки
        </Link>
      </div>
    </Screen>
  );
}
