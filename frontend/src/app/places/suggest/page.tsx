"use client";

import Link from "next/link";
import { useEffect, useState, type FormEvent } from "react";
import { AppealSection } from "@/components/AppealSection";
import { Screen } from "@/components/Screen";
import { StatePanel } from "@/components/StatePanel";
import {
  api,
  errorMessage,
  type Appeal,
  type AppealTargetType,
  type PlaceCategory,
  type PlaceSuggestion,
  type PlaceSuggestionInput,
} from "@/lib/api";
import { useAuth } from "@/lib/auth-store";
import { formatPlaceDate, placeSuggestionStatusLabel } from "@/lib/place-format";

type LoadStatus = "idle" | "loading" | "ready" | "error";

type FormState = {
  name: string;
  categorySlug: string;
  address: string;
  lat: string;
  lon: string;
  description: string;
  visitingRules: string;
  phone: string;
  website: string;
  openingHours: string;
};

const EMPTY_FORM: FormState = {
  name: "",
  categorySlug: "",
  address: "",
  lat: "",
  lon: "",
  description: "",
  visitingRules: "",
  phone: "",
  website: "",
  openingHours: "",
};

const WEBSITE_PATTERN = /^https?:\/\/\S+$/;

function parseCoordinate(raw: string): number | null {
  const normalized = raw.trim().replace(",", ".");
  if (!normalized) return null;
  const value = Number(normalized);
  return Number.isFinite(value) ? value : null;
}

function optional(value: string): string | undefined {
  const trimmed = value.trim();
  return trimmed ? trimmed : undefined;
}

function validateForm(form: FormState): string | null {
  const name = form.name.trim();
  if (name.length < 2) return "Укажите название места — минимум 2 символа.";
  if (!form.categorySlug) return "Выберите категорию места.";
  const address = form.address.trim();
  if (address.length < 2) return "Укажите адрес — минимум 2 символа.";
  const lat = parseCoordinate(form.lat);
  if (lat === null || lat < -90 || lat > 90) {
    return "Укажите широту числом от -90 до 90.";
  }
  const lon = parseCoordinate(form.lon);
  if (lon === null || lon < -180 || lon > 180) {
    return "Укажите долготу числом от -180 до 180.";
  }
  const website = form.website.trim();
  if (website && !WEBSITE_PATTERN.test(website)) {
    return "Сайт должен начинаться с http:// или https:// и не содержать пробелов.";
  }
  return null;
}

export default function SuggestPlacePage() {
  const { token, profile } = useAuth();
  const city = profile?.city ?? null;
  const needsOnboarding = Boolean(token && profile && (!profile.onboardingCompleted || !city));
  const canLoad = Boolean(token && !needsOnboarding && city);

  const [categories, setCategories] = useState<PlaceCategory[]>([]);
  const [suggestions, setSuggestions] = useState<PlaceSuggestion[]>([]);
  const [status, setStatus] = useState<LoadStatus>(canLoad ? "loading" : "idle");
  const [loadError, setLoadError] = useState<string | null>(null);
  const [reloadKey, setReloadKey] = useState(0);

  const [form, setForm] = useState<FormState>(EMPTY_FORM);
  const [formError, setFormError] = useState<string | null>(null);
  const [submitError, setSubmitError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [created, setCreated] = useState<PlaceSuggestion | null>(null);
  const [appeals, setAppeals] = useState<Appeal[]>([]);

  useEffect(() => {
    if (!token || needsOnboarding || !city) return;
    let cancelled = false;
    api
      .getMyAppeals(token)
      .then((items) => {
        if (!cancelled) setAppeals(items);
      })
      .catch(() => undefined);
    return () => {
      cancelled = true;
    };
  }, [token, needsOnboarding, city]);

  useEffect(() => {
    if (!token || needsOnboarding || !city) return;

    let cancelled = false;

    Promise.all([api.getPlaceCategories(token), api.getMyPlaceSuggestions(token)])
      .then(([categoryItems, suggestionItems]) => {
        if (cancelled) return;
        setCategories(categoryItems);
        setSuggestions(suggestionItems);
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
  }, [token, needsOnboarding, city, reloadKey]);

  if (!token) {
    return (
      <Screen title="Предложить место" subtitle="Добавьте место, которое знаете">
        <StatePanel
          kind="empty"
          title="Нужно войти в аккаунт"
          description="Предлагать места могут авторизованные пользователи Doghood."
          action={{ href: "/login", label: "Войти" }}
        />
      </Screen>
    );
  }

  if (needsOnboarding || !city) {
    return (
      <Screen title="Предложить место" subtitle="Добавьте место, которое знаете">
        <StatePanel
          kind="disabled"
          title="Сначала выберите город"
          description="Новое место привязывается к городу из профиля, чтобы после проверки его увидели пользователи этого города."
          action={{ href: "/onboarding", label: "Настроить профиль" }}
        />
      </Screen>
    );
  }

  const authToken = token;
  const cityName = city.name;

  function findAppeal(targetType: AppealTargetType, targetId: string): Appeal | null {
    return appeals.find((item) => item.targetType === targetType && item.targetId === targetId) ?? null;
  }

  function handleAppealCreated(appeal: Appeal): void {
    setAppeals((previous) => [
      appeal,
      ...previous.filter((item) => item.id !== appeal.id && !(item.targetType === appeal.targetType && item.targetId === appeal.targetId)),
    ]);
  }

  if (status === "idle" || status === "loading") {
    return (
      <Screen title="Предложить место" subtitle="Добавьте место, которое знаете">
        <StatePanel
          kind="loading"
          title="Готовим форму"
          description="Загружаем категории и ваши предложения."
        />
      </Screen>
    );
  }

  if (status === "error") {
    return (
      <Screen title="Предложить место" subtitle="Добавьте место, которое знаете">
        <StatePanel
          kind="error"
          title="Не удалось открыть форму"
          description={loadError ?? "Попробуйте ещё раз."}
        />
        <div className="section-actions">
          <button
            type="button"
            className="button button--secondary"
            onClick={() => {
              setStatus("loading");
              setLoadError(null);
              setReloadKey((key) => key + 1);
            }}
          >
            Повторить
          </button>
          <Link className="button button--secondary" href="/map">
            К поиску мест
          </Link>
        </div>
      </Screen>
    );
  }

  function updateField(field: keyof FormState, value: string): void {
    setForm((previous) => ({ ...previous, [field]: value }));
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>): Promise<void> {
    event.preventDefault();
    const validation = validateForm(form);
    if (validation) {
      setFormError(validation);
      setSubmitError(null);
      setCreated(null);
      return;
    }
    const lat = parseCoordinate(form.lat);
    const lon = parseCoordinate(form.lon);
    if (lat === null || lon === null) return;

    const payload: PlaceSuggestionInput = {
      name: form.name.trim(),
      categorySlug: form.categorySlug,
      address: form.address.trim(),
      lat,
      lon,
      description: optional(form.description),
      visitingRules: optional(form.visitingRules),
      phone: optional(form.phone),
      website: optional(form.website),
      openingHours: optional(form.openingHours),
    };

    setSubmitting(true);
    setFormError(null);
    setSubmitError(null);
    setCreated(null);
    try {
      const suggestion = await api.suggestPlace(authToken, payload);
      setCreated(suggestion);
      setSuggestions((previous) => [suggestion, ...previous]);
      setForm(EMPTY_FORM);
    } catch (cause) {
      setSubmitError(errorMessage(cause));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <Screen title="Предложить место" subtitle="Добавьте место, которое знаете">
      <div className="place-stack">
        <div className="place-toolbar">
          <p className="form-hint">
            Место будет добавлено в город <strong>{cityName}</strong>.{" "}
            {profile?.trustedPublisher
              ? "Вы доверенный автор: карточка сразу появится в поиске как предложенная пользователем (без проверки модератором)."
              : "После отправки оно попадёт на модерацию и станет доступно всем пользователям из этого города только после одобрения."}
          </p>
          <Link className="button button--secondary" href="/map">
            К поиску мест
          </Link>
        </div>

        {created ? (
          <div className="success-banner" role="status">
            <p className="success-banner__title">
              {created.status === "APPROVED"
                ? "Место опубликовано"
                : "Предложение отправлено на модерацию"}
            </p>
            <p className="form-hint">
              {created.status === "APPROVED" ? (
                <>
                  «{created.name}» уже доступно в поиске для пользователей из города{" "}
                  {cityName} как карточка, предложенная доверенным автором (статус «не
                  проверено модератором»).
                </>
              ) : (
                <>
                  «{created.name}» появится в поиске для пользователей из города {cityName}{" "}
                  после решения модератора. Статус можно отслеживать в разделе «Мои
                  предложения» ниже.
                </>
              )}
            </p>
            {created.status === "APPROVED" ? (
              <div className="form-actions">
                <Link className="button button--secondary" href={`/places/${created.placeId}`}>
                  Открыть карточку места
                </Link>
              </div>
            ) : null}
          </div>
        ) : null}

        <form className="suggest-form card" onSubmit={handleSubmit} noValidate>
          <h2 className="section-title">Новое место</h2>
          <p className="form-hint">
            Расскажите, что это за место. Не указывайте чужие личные данные и не добавляйте
            места, которых нет. Поля, которых вы не знаете, оставьте пустыми — модератор
            проверит карточку перед публикацией.{" "}
            <Link href="/rules">Правила площадки</Link>.
          </p>

          <div className="form-grid form-grid--two">
            <div className="form-field">
              <label htmlFor="suggest-name">Название места</label>
              <input
                id="suggest-name"
                type="text"
                value={form.name}
                maxLength={160}
                placeholder="Например, парк или кафе"
                onChange={(event) => updateField("name", event.target.value)}
              />
            </div>
            <div className="form-field">
              <label htmlFor="suggest-category">Категория</label>
              <select
                id="suggest-category"
                value={form.categorySlug}
                onChange={(event) => updateField("categorySlug", event.target.value)}
              >
                <option value="">Выберите категорию</option>
                {categories.map((category) => (
                  <option key={category.id} value={category.slug}>
                    {category.name}
                  </option>
                ))}
              </select>
            </div>
          </div>

          <div className="form-field">
            <label htmlFor="suggest-address">Адрес</label>
            <input
              id="suggest-address"
              type="text"
              value={form.address}
              maxLength={240}
              placeholder={`Город, улица, дом — например, ${cityName}, ул. Примерная, 1`}
              onChange={(event) => updateField("address", event.target.value)}
            />
          </div>

          <div className="form-grid form-grid--two">
            <div className="form-field">
              <label htmlFor="suggest-lat">Широта</label>
              <input
                id="suggest-lat"
                type="text"
                inputMode="decimal"
                value={form.lat}
                placeholder="Например, 55.751244"
                onChange={(event) => updateField("lat", event.target.value)}
              />
            </div>
            <div className="form-field">
              <label htmlFor="suggest-lon">Долгота</label>
              <input
                id="suggest-lon"
                type="text"
                inputMode="decimal"
                value={form.lon}
                placeholder="Например, 37.618423"
                onChange={(event) => updateField("lon", event.target.value)}
              />
            </div>
          </div>
          <p className="form-hint">
            Выбор точки на карте пока недоступен: картографический провайдер ещё не выбран
            (открытый вопрос №2). Координаты можно скопировать из внешнего картографического
            сервиса и вставить сюда — они используются только для поиска рядом.
          </p>

          <div className="form-field">
            <label htmlFor="suggest-description">Описание</label>
            <textarea
              id="suggest-description"
              value={form.description}
              maxLength={2000}
              placeholder="Что это за место и чем оно подходит владельцам собак"
              onChange={(event) => updateField("description", event.target.value)}
            />
          </div>

          <div className="form-field">
            <label htmlFor="suggest-rules">Правила посещения с собакой</label>
            <textarea
              id="suggest-rules"
              value={form.visitingRules}
              maxLength={2000}
              placeholder="Например: только на поводке, можно ли на террасу"
              onChange={(event) => updateField("visitingRules", event.target.value)}
            />
          </div>

          <div className="form-grid form-grid--two">
            <div className="form-field">
              <label htmlFor="suggest-phone">Телефон</label>
              <input
                id="suggest-phone"
                type="tel"
                value={form.phone}
                maxLength={40}
                placeholder="Необязательно"
                onChange={(event) => updateField("phone", event.target.value)}
              />
            </div>
            <div className="form-field">
              <label htmlFor="suggest-hours">Часы работы</label>
              <input
                id="suggest-hours"
                type="text"
                value={form.openingHours}
                maxLength={240}
                placeholder="Необязательно"
                onChange={(event) => updateField("openingHours", event.target.value)}
              />
            </div>
          </div>

          <div className="form-field">
            <label htmlFor="suggest-website">Сайт</label>
            <input
              id="suggest-website"
              type="url"
              value={form.website}
              maxLength={300}
              placeholder="https://example.ru"
              onChange={(event) => updateField("website", event.target.value)}
            />
            <p className="form-hint">Только ссылка, начинающаяся с http:// или https://.</p>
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
            <button
              type="submit"
              className="button button--primary"
              disabled={submitting}
            >
              {submitting
                ? "Отправляем…"
                : profile?.trustedPublisher
                  ? "Опубликовать"
                  : "Отправить на модерацию"}
            </button>
            <button
              type="button"
              className="button button--secondary"
              onClick={() => {
                setForm(EMPTY_FORM);
                setFormError(null);
                setSubmitError(null);
              }}
              disabled={submitting}
            >
              Очистить форму
            </button>
          </div>
        </form>

        <section aria-labelledby="my-suggestions-title">
          <div className="section-header">
            <h2 className="section-title" id="my-suggestions-title">
              Мои предложения
            </h2>
          </div>
          {suggestions.length === 0 ? (
            <StatePanel
              kind="empty"
              title="Вы ещё не предлагали места"
              description="Заполните форму выше — предложение появится здесь со статусом модерации."
            />
          ) : (
            <div className="suggestion-list">
              {suggestions.map((suggestion) => (
                <article key={suggestion.id} className="suggestion-card card">
                  <div className="suggestion-card__header">
                    <span className="badge badge--muted">{suggestion.category.name}</span>
                    <span
                      className={
                        suggestion.status === "PENDING"
                          ? "badge badge--warn"
                          : suggestion.status === "APPROVED"
                            ? "badge"
                            : "badge badge--danger"
                      }
                    >
                      {placeSuggestionStatusLabel(suggestion.status)}
                    </span>
                  </div>
                  <h3 className="suggestion-card__title">{suggestion.name}</h3>
                  <p className="suggestion-card__meta">{suggestion.address}</p>
                  <p className="suggestion-card__meta">
                    Отправлено {formatPlaceDate(suggestion.createdAt)}
                    {suggestion.moderatedAt
                      ? ` · решение ${formatPlaceDate(suggestion.moderatedAt)}`
                      : ""}
                  </p>
                  {suggestion.status === "PENDING" ? (
                    <p className="form-hint">
                      Карточка скрыта от других пользователей, пока модератор её не проверит.
                    </p>
                  ) : null}
                  {suggestion.status === "APPROVED" ? (
                    <Link
                      className="suggestion-card__link"
                      href={`/places/${suggestion.placeId}`}
                    >
                      Открыть опубликованную карточку
                    </Link>
                  ) : null}
                  {suggestion.status === "REJECTED" ? (
                    <AppealSection
                      token={authToken}
                      targetType="PLACE_SUGGESTION"
                      targetId={suggestion.id}
                      rejectionReason={suggestion.rejectionReason ?? null}
                      rejectionComment={suggestion.rejectionComment ?? null}
                      moderatedAt={suggestion.moderatedAt}
                      appeal={findAppeal("PLACE_SUGGESTION", suggestion.id)}
                      onAppealCreated={handleAppealCreated}
                    />
                  ) : null}
                </article>
              ))}
            </div>
          )}
        </section>
      </div>
    </Screen>
  );
}
