"use client";

import Link from "next/link";
import { use, useEffect, useState, type FormEvent } from "react";
import { AppealSection } from "@/components/AppealSection";
import { AuthorLink } from "@/components/AuthorLink";
import { ReportForm } from "@/components/ReportForm";
import { BlockAuthorAction } from "@/components/BlockAuthorAction";
import { PlaceComments } from "@/components/PlaceComments";
import { PlacePhotos } from "@/components/PlacePhotos";
import { Screen } from "@/components/Screen";
import { StatePanel } from "@/components/StatePanel";
import {
  ApiError,
  api,
  errorMessage,
  type Appeal,
  type AppealTargetType,
  type PlaceDetail,
  type PlaceReview,
} from "@/lib/api";
import { useAuth } from "@/lib/auth-store";
import {
  REVIEW_RATING_OPTIONS,
  attributeLabel,
  attributeSourceLabel,
  attributeValueLabel,
  formatPlaceDate,
  formatRatingOutOfFive,
  formatReviewDate,
  isPlaceVerified,
  placeSourceLabel,
  placeStatusLabel,
  reviewStatusLabel,
} from "@/lib/place-format";

type DetailStatus = "idle" | "loading" | "ready" | "error";
type ReviewsStatus = "idle" | "loading" | "ready" | "error";
type OwnReviewStatus = "idle" | "loading" | "ready" | "error";

const ROUTE_URL_TEMPLATE = process.env.NEXT_PUBLIC_ROUTE_URL_TEMPLATE ?? "";
const REVIEW_PAGE_SIZE = 5;

function buildRouteUrl(template: string, lat: number, lon: number): string | null {
  if (!template.includes("{lat}") || !template.includes("{lon}")) return null;
  const url = template
    .replaceAll("{lat}", encodeURIComponent(String(lat)))
    .replaceAll("{lon}", encodeURIComponent(String(lon)));
  return /^https?:\/\//i.test(url) ? url : null;
}

function safeHttpUrl(raw: string | null): string | null {
  if (!raw) return null;
  try {
    const url = new URL(raw);
    return url.protocol === "http:" || url.protocol === "https:" ? url.toString() : null;
  } catch {
    return null;
  }
}

function ownReviewBadgeClass(review: PlaceReview): string {
  if (review.moderationStatus === "PUBLISHED") return "badge";
  if (review.moderationStatus === "REJECTED") return "badge badge--danger";
  return "badge badge--warn";
}

export default function PlaceDetailPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = use(params);
  const { token } = useAuth();
  const [place, setPlace] = useState<PlaceDetail | null>(null);
  const [status, setStatus] = useState<DetailStatus>("loading");
  const [error, setError] = useState<string | null>(null);

  const [reviews, setReviews] = useState<PlaceReview[]>([]);
  const [reviewsTotal, setReviewsTotal] = useState(0);
  const [averageRating, setAverageRating] = useState<number | null>(null);
  const [reviewsStatus, setReviewsStatus] = useState<ReviewsStatus>("idle");
  const [reviewsError, setReviewsError] = useState<string | null>(null);
  const [reviewsReloadKey, setReviewsReloadKey] = useState(0);
  const [reviewsLoadingMore, setReviewsLoadingMore] = useState(false);
  const [reviewsLoadMoreError, setReviewsLoadMoreError] = useState<string | null>(null);
  const [reviewsNotice, setReviewsNotice] = useState<string | null>(null);

  const [ownReview, setOwnReview] = useState<PlaceReview | null>(null);
  const [ownReviewStatus, setOwnReviewStatus] = useState<OwnReviewStatus>("idle");
  const [ownReviewError, setOwnReviewError] = useState<string | null>(null);

  const [rating, setRating] = useState("");
  const [reviewText, setReviewText] = useState("");
  const [reviewFormError, setReviewFormError] = useState<string | null>(null);
  const [reviewSubmitError, setReviewSubmitError] = useState<string | null>(null);
  const [reviewSubmitting, setReviewSubmitting] = useState(false);
  const [reviewSuccess, setReviewSuccess] = useState<string | null>(null);
  const [appeals, setAppeals] = useState<Appeal[]>([]);

  useEffect(() => {
    if (!token) return;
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
  }, [token]);

  useEffect(() => {
    let cancelled = false;
    api.getPlace(token, id)
      .then((item) => {
        if (cancelled) return;
        setPlace(item);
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

  useEffect(() => {
    if (!place || place.demo) return;

    const placeId = place.id;
    let cancelled = false;

    api.getPlaceReviews(token, placeId, REVIEW_PAGE_SIZE, 0)
      .then((page) => {
        if (cancelled) return;
        setReviews(page.items);
        setReviewsTotal(page.total);
        setAverageRating(page.averageRating);
        setReviewsStatus("ready");
      })
      .catch((cause: unknown) => {
        if (cancelled) return;
        setReviewsError(errorMessage(cause));
        setReviewsStatus("error");
      });

    if (!token) {
      return () => {
        cancelled = true;
      };
    }

    api.getMyPlaceReview(token, placeId)
      .then((review) => {
        if (cancelled) return;
        setOwnReview(review);
        setOwnReviewStatus("ready");
      })
      .catch((cause: unknown) => {
        if (cancelled) return;
        if (cause instanceof ApiError && cause.code === "review_not_found") {
          setOwnReview(null);
          setOwnReviewStatus("ready");
        } else {
          setOwnReviewError(errorMessage(cause));
          setOwnReviewStatus("error");
        }
      });

    return () => {
      cancelled = true;
    };
  }, [token, place, reviewsReloadKey]);

  if (status === "idle" || status === "loading") {
    return (
      <Screen title="Карточка места" subtitle="Статус, источник и условия для собаки">
        <StatePanel kind="loading" title="Загружаем карточку места" description="Подождите немного." />
      </Screen>
    );
  }

  if (status === "error" || !place) {
    return (
      <Screen title="Карточка места" subtitle="Статус, источник и условия для собаки">
        <StatePanel
          kind="error"
          title="Карточка недоступна"
          description={error ?? "Место не найдено или карточка ещё не опубликована."}
          action={{ href: "/map", label: "К поиску мест" }}
        />
      </Screen>
    );
  }

  const authToken = token;
  const currentPlace = place;
  const verified = isPlaceVerified(place);
  const routeUrl = buildRouteUrl(ROUTE_URL_TEMPLATE, place.lat, place.lon);
  const websiteUrl = safeHttpUrl(place.website);

  function findAppeal(targetType: AppealTargetType, targetId: string): Appeal | null {
    return appeals.find((item) => item.targetType === targetType && item.targetId === targetId) ?? null;
  }

  function handleAppealCreated(appeal: Appeal): void {
    setAppeals((previous) => [
      appeal,
      ...previous.filter((item) => item.id !== appeal.id && !(item.targetType === appeal.targetType && item.targetId === appeal.targetId)),
    ]);
  }

  function retryReviews(): void {
    setReviewsStatus("loading");
    setReviewsError(null);
    setReviewsLoadMoreError(null);
    setOwnReviewStatus("loading");
    setOwnReviewError(null);
    setReviewsReloadKey((key) => key + 1);
  }

  function handleAuthorBlocked(message: string): void {
    setReviewsNotice(message);
    retryReviews();
  }

  async function handleLoadMoreReviews(): Promise<void> {
    setReviewsLoadingMore(true);
    setReviewsLoadMoreError(null);
    try {
      const page = await api.getPlaceReviews(
        authToken,
        currentPlace.id,
        REVIEW_PAGE_SIZE,
        reviews.length,
      );
      setReviews((previous) => [...previous, ...page.items]);
      setReviewsTotal(page.total);
      setAverageRating(page.averageRating);
    } catch (cause) {
      setReviewsLoadMoreError(errorMessage(cause));
    } finally {
      setReviewsLoadingMore(false);
    }
  }

  async function handleReviewSubmit(event: FormEvent<HTMLFormElement>): Promise<void> {
    event.preventDefault();
    if (!authToken) return;
    const numericRating = Number(rating);
    if (!rating || !Number.isInteger(numericRating) || numericRating < 1 || numericRating > 5) {
      setReviewFormError("Выберите оценку от 1 до 5.");
      setReviewSubmitError(null);
      return;
    }
    const text = reviewText.trim();
    if (text.length < 10) {
      setReviewFormError("Расскажите о месте: минимум 10 символов.");
      setReviewSubmitError(null);
      return;
    }
    if (text.length > 2000) {
      setReviewFormError("Текст отзыва не должен превышать 2000 символов.");
      setReviewSubmitError(null);
      return;
    }

    setReviewSubmitting(true);
    setReviewFormError(null);
    setReviewSubmitError(null);
    setReviewSuccess(null);
    try {
      const created = await api.createPlaceReview(authToken, currentPlace.id, {
        rating: numericRating,
        text,
      });
      setOwnReview(created);
      setOwnReviewStatus("ready");
      setRating("");
      setReviewText("");
      if (created.moderationStatus === "PUBLISHED") {
        setReviewSuccess("Отзыв опубликован и сразу появился в списке.");
        setReviewsStatus("loading");
        setReviewsReloadKey((key) => key + 1);
      } else {
        setReviewSuccess(
          "Отзыв отправлен на модерацию. Он появится в общем списке после проверки модератором.",
        );
      }
    } catch (cause) {
      setReviewSubmitError(errorMessage(cause));
    } finally {
      setReviewSubmitting(false);
    }
  }

  return (
    <Screen title={place.name} subtitle={place.category.name}>
      <article className="place-detail">
        <section
          className={
            verified
              ? "place-status-card place-status-card--verified card"
              : "place-status-card card"
          }
          aria-labelledby="place-status-title"
        >
          <div className="place-card__top">
            <span className="badge badge--muted">{place.category.name}</span>
            {place.demo ? (
              <span className="badge badge--demo">Демо-место</span>
            ) : verified ? (
              <span className="badge">Проверено модератором</span>
            ) : (
              <span className="badge badge--muted">Не проверено</span>
            )}
          </div>
          <h2 className="section-title" id="place-status-title">
            Статус и источник
          </h2>
          <dl className="place-facts">
            <div className="place-facts__row">
              <dt>Статус проверки</dt>
              <dd>{placeStatusLabel(place)}</dd>
            </div>
            <div className="place-facts__row">
              <dt>Последняя проверка</dt>
              <dd>
                {verified && place.lastVerifiedAt
                  ? formatPlaceDate(place.lastVerifiedAt)
                  : "Не проводилась"}
              </dd>
            </div>
            <div className="place-facts__row">
              <dt>Источник карточки</dt>
              <dd>{placeSourceLabel(place.source)}</dd>
            </div>
            {place.sourceName || place.sourceReference ? (
              <div className="place-facts__row">
                <dt>Источник импорта</dt>
                <dd>
                  {place.sourceName ?? "Источник не указан"}
                  {place.sourceReference ? ` · ${place.sourceReference}` : ""}
                </dd>
              </div>
            ) : null}
          </dl>
          {place.demo ? (
            <p className="form-hint">
              Это вымышленная демо-карточка для проверки поиска, а не реальная организация.
              Она не считается проверенной; контакты и часы работы намеренно не указаны.
            </p>
          ) : verified ? (
            <p className="form-hint">
              Модератор подтвердил карточку {place.lastVerifiedAt ? formatPlaceDate(place.lastVerifiedAt) : ""}.
              Перед визитом проверяйте актуальность условий.
            </p>
          ) : (
            <p className="form-hint">
              Карточка ещё не проверена модератором. Статус и источник показаны как есть.
            </p>
          )}
        </section>

        <section className="place-detail__section card" aria-labelledby="place-address-title">
          <h2 className="section-title" id="place-address-title">
            Адрес и маршрут
          </h2>
          <p className="place-detail__address">{place.address}</p>
          <p className="form-hint">
            Координаты карточки: {place.lat}, {place.lon}. Они используются для расчёта
            расстояния от выбранной вами точки поиска.
          </p>
          <div className="place-route">
            {routeUrl ? (
              <a
                className="button button--secondary"
                href={routeUrl}
                target="_blank"
                rel="noreferrer"
              >
                Открыть маршрут во внешнем приложении
              </a>
            ) : (
              <button type="button" className="button button--secondary" disabled>
                Маршрут недоступен
              </button>
            )}
            <p className="form-hint">
              {routeUrl
                ? "Откроется внешний сервис, настроенный администратором."
                : "Построение маршрута появится после выбора картографического провайдера (открытый вопрос №2). Пока можно скопировать координаты вручную."}
            </p>
          </div>
        </section>

        <section className="place-detail__section card" aria-labelledby="place-description-title">
          <h2 className="section-title" id="place-description-title">
            Описание и правила
          </h2>
          {place.description ? (
            <p className="place-detail__text">{place.description}</p>
          ) : (
            <p className="form-hint">Описание не указано.</p>
          )}
          {place.visitingRules ? (
            <>
              <h3 className="place-detail__subtitle">Правила посещения</h3>
              <p className="place-detail__text">{place.visitingRules}</p>
            </>
          ) : (
            <p className="form-hint">Правила посещения не указаны.</p>
          )}
        </section>

        <section className="place-detail__section card" aria-labelledby="place-contacts-title">
          <h2 className="section-title" id="place-contacts-title">
            Контакты и часы
          </h2>
          <dl className="place-facts">
            <div className="place-facts__row">
              <dt>Телефон</dt>
              <dd>{place.phone ?? "Телефон не указан"}</dd>
            </div>
            <div className="place-facts__row">
              <dt>Сайт</dt>
              <dd>
                {websiteUrl ? (
                  <a href={websiteUrl} target="_blank" rel="noreferrer">
                    {websiteUrl}
                  </a>
                ) : place.website ? (
                  <span>{place.website} (ссылка недоступна)</span>
                ) : (
                  "Сайт не указан"
                )}
              </dd>
            </div>
            <div className="place-facts__row">
              <dt>Часы работы</dt>
              <dd>{place.openingHours ?? "Часы работы не указаны"}</dd>
            </div>
          </dl>
        </section>

        <section className="place-detail__section card" aria-labelledby="place-attributes-title">
          <h2 className="section-title" id="place-attributes-title">
            Условия для собаки
          </h2>
          {place.attributes.length === 0 ? (
            <p className="form-hint">
              Характеристики не указаны. Отсутствие значения означает «неизвестно»,
              а не «нельзя».
            </p>
          ) : (
            <dl className="place-attribute-list">
              {place.attributes.map((attribute) => (
                <div key={attribute.key} className="place-attribute">
                  <dt>{attributeLabel(attribute.key)}</dt>
                  <dd>
                    {attributeValueLabel(attribute.key, attribute.value)}
                    <span className="place-attribute__source">
                      Источник: {attributeSourceLabel(attribute.source)}
                    </span>
                  </dd>
                </div>
              ))}
            </dl>
          )}
        </section>

        {!place.demo ? <PlacePhotos placeId={place.id} /> : null}

        <section className="place-detail__section card" aria-labelledby="place-reviews-title">
          <h2 className="section-title" id="place-reviews-title">
            Отзывы
          </h2>

          {place.demo ? (
            <StatePanel
              kind="disabled"
              title="Отзывы недоступны"
              description="Это демо-место — вымышленный пример для проверки поиска. Оценивать его нельзя, отзывы о нём не публикуются."
            />
          ) : (
            <>
              <p className="form-hint">
                Отзывы оставляют пользователи Doghood. Мы не проверяем достоверность каждого
                отзыва; перед визитом смотрите статус и дату проверки карточки.
              </p>

              {reviewsNotice ? (
                <p className="success-note" role="status">
                  {reviewsNotice}
                </p>
              ) : null}

              {reviewsStatus === "idle" || reviewsStatus === "loading" ? (
                <StatePanel
                  kind="loading"
                  title="Загружаем отзывы"
                  description="Подождите немного."
                />
              ) : null}

              {reviewsStatus === "error" ? (
                <>
                  <StatePanel
                    kind="error"
                    title="Не удалось загрузить отзывы"
                    description={reviewsError ?? "Попробуйте ещё раз."}
                  />
                  <div className="section-actions">
                    <button
                      type="button"
                      className="button button--secondary"
                      onClick={retryReviews}
                    >
                      Повторить
                    </button>
                  </div>
                </>
              ) : null}

              {reviewsStatus === "ready" && reviewsTotal === 0 ? (
                <StatePanel
                  kind="empty"
                  title="Отзывов пока нет"
                  description="Никто ещё не оставил отзыв об этом месте. Ваш отзыв появится в списке после проверки модератором."
                />
              ) : null}

              {reviewsStatus === "ready" && reviewsTotal > 0 ? (
                <>
                  <p className="reviews-summary" role="status">
                    Опубликовано отзывов: {reviewsTotal}. Средняя оценка:{" "}
                    {averageRating !== null
                      ? formatRatingOutOfFive(averageRating)
                      : "нет данных"}{" "}
                    — только по опубликованным отзывам.
                  </p>
                  <div className="review-list">
                    {reviews.map((review) => (
                      <article key={review.id} className="review-card">
                        <div className="review-card__header">
                          <span className="review-card__rating">
                            {formatRatingOutOfFive(review.rating)}
                          </span>
                          <span className="review-card__date">
                            {formatReviewDate(review.createdAt)}
                          </span>
                        </div>
                        <div className="review-card__author">
                          <AuthorLink author={review.author} compact />
                        </div>
                        <p className="review-card__text">{review.text}</p>
                        {authToken && ownReview?.id !== review.id ? (
                          <div className="review-card__actions">
                            <ReportForm
                              token={authToken}
                              targetType="PLACE_REVIEW"
                              targetId={review.id}
                            />
                            <BlockAuthorAction
                              token={authToken}
                              targetType="PLACE_REVIEW"
                              targetId={review.id}
                              confirmText="Скрыть отзывы этого автора? Вы перестанете видеть его отзывы, а он — ваши."
                              successMessage="Автор отзыва заблокирован. Его отзывы скрыты из списка."
                              onBlocked={handleAuthorBlocked}
                            />
                          </div>
                        ) : null}
                      </article>
                    ))}
                  </div>
                  {reviews.length < reviewsTotal ? (
                    <div className="reviews-more">
                      {reviewsLoadMoreError ? (
                        <p className="form-error" role="alert">
                          {reviewsLoadMoreError}
                        </p>
                      ) : null}
                      <button
                        type="button"
                        className="button button--secondary"
                        onClick={handleLoadMoreReviews}
                        disabled={reviewsLoadingMore}
                      >
                        {reviewsLoadingMore ? "Загружаем…" : "Показать ещё отзывы"}
                      </button>
                    </div>
                  ) : null}
                </>
              ) : null}

              {authToken ? (
              <div className="review-own">
                <h3 className="place-detail__subtitle">Ваш отзыв</h3>
                {reviewSuccess ? (
                  <p className="success-note" role="status">
                    {reviewSuccess}
                  </p>
                ) : null}

                {ownReviewStatus === "idle" || ownReviewStatus === "loading" ? (
                  <p className="form-hint" role="status">
                    Проверяем, оставляли ли вы отзыв…
                  </p>
                ) : null}

                {ownReviewStatus === "error" ? (
                  <>
                    <p className="form-error" role="alert">
                      {ownReviewError ?? "Не удалось проверить ваш отзыв."}
                    </p>
                    <div className="section-actions">
                      <button
                        type="button"
                        className="button button--secondary"
                        onClick={retryReviews}
                      >
                        Повторить
                      </button>
                    </div>
                  </>
                ) : null}

                {ownReviewStatus === "ready" && ownReview ? (
                  <div className="review-card review-card--own" aria-label="Ваш отзыв">
                    <div className="review-card__header">
                      <span className="review-card__rating">
                        {formatRatingOutOfFive(ownReview.rating)}
                      </span>
                      <span className={ownReviewBadgeClass(ownReview)}>
                        {reviewStatusLabel(ownReview.moderationStatus)}
                      </span>
                    </div>
                    <p className="review-card__text">{ownReview.text}</p>
                    <p className="form-hint">
                      {ownReview.moderationStatus === "NEEDS_REVIEW"
                        ? "Отзыв виден только вам, пока модератор его не проверит."
                        : ownReview.moderationStatus === "PUBLISHED"
                          ? "Отзыв опубликован и виден другим пользователям."
                          : "Отзыв отклонён модератором и не показывается другим пользователям."}
                    </p>
                    {ownReview.moderationStatus === "REJECTED" ? (
                      <AppealSection
                        token={authToken}
                        targetType="PLACE_REVIEW"
                        targetId={ownReview.id}
                        rejectionReason={ownReview.rejectionReason ?? null}
                        rejectionComment={ownReview.rejectionComment ?? null}
                        moderatedAt={ownReview.updatedAt}
                        appeal={findAppeal("PLACE_REVIEW", ownReview.id)}
                        onAppealCreated={handleAppealCreated}
                      />
                    ) : null}
                  </div>
                ) : null}

                {ownReviewStatus === "ready" && !ownReview ? (
                  <form className="review-form" onSubmit={handleReviewSubmit} noValidate>
                    <div className="form-field">
                      <label htmlFor="review-rating">Оценка</label>
                      <select
                        id="review-rating"
                        value={rating}
                        onChange={(event) => setRating(event.target.value)}
                      >
                        <option value="">Выберите оценку</option>
                        {REVIEW_RATING_OPTIONS.map((option) => (
                          <option key={option.value} value={option.value}>
                            {option.label}
                          </option>
                        ))}
                      </select>
                    </div>
                    <div className="form-field">
                      <label htmlFor="review-text">Текст отзыва</label>
                      <textarea
                        id="review-text"
                        value={reviewText}
                        maxLength={2000}
                        placeholder="Что важно знать о месте и условиях для собаки"
                        onChange={(event) => setReviewText(event.target.value)}
                      />
                      <p className="form-hint">
                        От 10 до 2000 символов. Не указывайте личные данные. Отзыв появится
                        на странице после проверки модератором.
                      </p>
                    </div>
                    {reviewFormError ? (
                      <p className="form-error" role="alert">
                        {reviewFormError}
                      </p>
                    ) : null}
                    {reviewSubmitError ? (
                      <p className="form-error" role="alert">
                        {reviewSubmitError}
                      </p>
                    ) : null}
                    <button
                      type="submit"
                      className="button button--primary"
                      disabled={reviewSubmitting}
                    >
                      {reviewSubmitting ? "Отправляем…" : "Отправить отзыв на модерацию"}
                    </button>
                  </form>
                ) : null}
              </div>
              ) : (
                <div className="review-own">
                  <h3 className="place-detail__subtitle">Ваш отзыв</h3>
                  <p className="form-hint">
                    Публичные отзывы видны без входа. Чтобы оставить отзыв или пожаловаться
                    на чужой отзыв, войдите в аккаунт.
                  </p>
                  <div className="section-actions">
                    <Link className="button button--secondary" href="/login">
                      Войти
                    </Link>
                  </div>
                </div>
              )}
            </>
          )}
        </section>

        {!place.demo ? <PlaceComments placeId={place.id} /> : null}

        <div className="section-actions">
          <Link className="button button--primary" href="/map">
            К поиску мест
          </Link>
        </div>
      </article>
    </Screen>
  );
}
