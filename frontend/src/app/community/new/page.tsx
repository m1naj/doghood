"use client";

import Link from "next/link";
import { useState, type FormEvent } from "react";
import { Screen } from "@/components/Screen";
import { StatePanel } from "@/components/StatePanel";
import { api, errorMessage, type CommunityPost } from "@/lib/api";
import { useAuth } from "@/lib/auth-store";

export default function NewCommunityPostPage() {
  const { token, profile } = useAuth();
  const needsOnboarding = Boolean(token && profile && (!profile.onboardingCompleted || !profile.city));
  const cityName = profile?.city?.name ?? "города";

  const [body, setBody] = useState("");
  const [formError, setFormError] = useState<string | null>(null);
  const [submitError, setSubmitError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [created, setCreated] = useState<CommunityPost | null>(null);

  if (!token) {
    return (
      <Screen title="Написать пост" subtitle="Лента вашего города">
        <StatePanel
          kind="empty"
          title="Нужно войти в аккаунт"
          description="Писать в ленту сообщества можно только авторизованным пользователям Doghood."
          action={{ href: "/login", label: "Войти" }}
        />
      </Screen>
    );
  }

  if (!profile) {
    return (
      <Screen title="Написать пост" subtitle="Лента вашего города">
        <StatePanel kind="loading" title="Загружаем профиль" description="Подождите немного." />
      </Screen>
    );
  }

  if (needsOnboarding || !profile.city) {
    return (
      <Screen title="Написать пост" subtitle="Лента вашего города">
        <StatePanel
          kind="disabled"
          title="Сначала выберите город"
          description="Публикация появится в ленте города из вашего профиля."
          action={{ href: "/onboarding", label: "Настроить профиль" }}
        />
      </Screen>
    );
  }

  const authToken = token;

  function resetForm(): void {
    setBody("");
    setFormError(null);
    setSubmitError(null);
    setCreated(null);
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>): Promise<void> {
    event.preventDefault();
    const trimmed = body.trim();
    if (trimmed.length < 10) {
      setFormError("Напишите текст публикации — минимум 10 символов.");
      setSubmitError(null);
      return;
    }

    setSubmitting(true);
    setFormError(null);
    setSubmitError(null);
    try {
      const post = await api.createCommunityPost(authToken, { body: trimmed });
      setCreated(post);
      setBody("");
    } catch (cause) {
      setSubmitError(errorMessage(cause));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <Screen title="Написать пост" subtitle="Лента вашего города">
      <div className="community-page">
        <div className="place-toolbar">
          <p className="form-hint">
            {profile.trustedPublisher ? (
              <>
                Вы доверенный автор: публикация будет привязана к городу{" "}
                <strong>{cityName}</strong> и сразу появится в ленте для всех пользователей
                города, без проверки модератором.
              </>
            ) : (
              <>
                Публикация будет привязана к городу <strong>{cityName}</strong> и после проверки
                модератором появится в ленте для всех пользователей города.
              </>
            )}{" "}
            Это текстовая лента, а не мессенджер: комментарии, реакции и личные сообщения
            пока не входят в MVP.
          </p>
          <Link className="button button--secondary" href="/community">
            К ленте
          </Link>
        </div>

        {created ? (
          <section className="post-success card" role="status" aria-labelledby="community-created-title">
            <h2 className="section-title" id="community-created-title">
              {created.status === "PUBLISHED"
                ? "Публикация опубликована"
                : "Публикация отправлена на модерацию"}
            </h2>
            <p className="form-hint">
              {created.status === "PUBLISHED"
                ? `Доверенный автор: публикация сразу появилась в ленте города ${cityName}.`
                : `После одобрения модератором публикация появится в ленте города ${cityName} для всех его жителей. Сейчас она видна только вам в разделе «Мои публикации».`}
            </p>
            <div className="form-actions">
              <Link className="button button--primary" href="/community">
                Перейти к ленте
              </Link>
              <button type="button" className="button button--secondary" onClick={resetForm}>
                Написать ещё
              </button>
            </div>
          </section>
        ) : (
          <form className="suggest-form card" onSubmit={handleSubmit} noValidate>
            <h2 className="section-title">Новая публикация</h2>
            <p className="form-hint">
              Не указывайте личные данные, телефоны, точный домашний адрес и другую
              чувствительную информацию. Автор публикации не раскрывается.
            </p>

            <div className="form-field">
              <label htmlFor="community-body">Текст публикации</label>
              <textarea
                id="community-body"
                value={body}
                maxLength={2000}
                placeholder="Например, где вы гуляете с собакой или ищете компанию для прогулки"
                onChange={(event) => setBody(event.target.value)}
              />
              <p className="form-hint">
                От 10 до 2000 символов. Сейчас: {body.trim().length}.
              </p>
            </div>

            {formError ? (
              <p className="form-error" role="alert">
                {formError}
              </p>
            ) : null}
            {submitError ? (
              <p className="form-error" role="alert">
                {submitError}
              </p>
            ) : null}

            <div className="form-actions">
              <button type="submit" className="button button--primary" disabled={submitting}>
                {submitting
                  ? "Отправляем…"
                  : profile.trustedPublisher
                    ? "Опубликовать"
                    : "Отправить на модерацию"}
              </button>
              <button
                type="button"
                className="button button--secondary"
                onClick={() => {
                  setBody("");
                  setFormError(null);
                  setSubmitError(null);
                }}
                disabled={submitting}
              >
                Очистить
              </button>
            </div>
          </form>
        )}
      </div>
    </Screen>
  );
}
