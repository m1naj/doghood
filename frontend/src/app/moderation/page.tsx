"use client";

import { useEffect, useState } from "react";
import { Screen } from "@/components/Screen";
import { StatePanel } from "@/components/StatePanel";
import {
  api,
  errorMessage,
  type ModerationItem,
  type ModerationItemType,
} from "@/lib/api";
import { useAuth } from "@/lib/auth-store";
import {
  formatApproxCoordinates,
  lostPetTypeLabel,
} from "@/lib/lost-pet-format";
import { formatPlaceDate, formatRatingOutOfFive } from "@/lib/place-format";

type QueueStatus = "idle" | "loading" | "ready" | "error";
type TypeFilter = "ALL" | ModerationItemType;

const PAGE_SIZE = 10;

function itemKey(item: ModerationItem): string {
  return `${item.type}:${item.id}`;
}

export default function ModerationPage() {
  const { token, profile } = useAuth();
  const canModerate = Boolean(
    token &&
      profile &&
      (profile.role === "MODERATOR" || profile.role === "ADMIN"),
  );

  const [items, setItems] = useState<ModerationItem[]>([]);
  const [total, setTotal] = useState(0);
  const [fetchedCount, setFetchedCount] = useState(0);
  const [status, setStatus] = useState<QueueStatus>(canModerate ? "loading" : "idle");
  const [error, setError] = useState<string | null>(null);
  const [reloadKey, setReloadKey] = useState(0);
  const [typeFilter, setTypeFilter] = useState<TypeFilter>("ALL");

  const [loadingMore, setLoadingMore] = useState(false);
  const [loadMoreError, setLoadMoreError] = useState<string | null>(null);
  const [pending, setPending] = useState<string | null>(null);
  const [decisionErrors, setDecisionErrors] = useState<Record<string, string>>({});
  const [notice, setNotice] = useState<string | null>(null);

  useEffect(() => {
    if (!token || !canModerate) return;

    let cancelled = false;
    setStatus("loading");
    setError(null);
    setLoadMoreError(null);
    setFetchedCount(0);

    api
      .getModerationQueue(token, {
        type: typeFilter === "ALL" ? undefined : typeFilter,
        limit: PAGE_SIZE,
        offset: 0,
      })
      .then((response) => {
        if (cancelled) return;
        setItems(response.items);
        setTotal(response.total);
        setFetchedCount(response.items.length);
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
  }, [token, canModerate, typeFilter, reloadKey]);

  if (!token) {
    return (
      <Screen title="Модерация" subtitle="Очередь заявок на модерацию">
        <StatePanel
          kind="empty"
          title="Нужно войти в аккаунт"
          description="Очередь модерации доступна только модераторам и администраторам Doghood."
          action={{ href: "/login", label: "Войти" }}
        />
      </Screen>
    );
  }

  if (!profile) {
    return (
      <Screen title="Модерация" subtitle="Очередь заявок на модерацию">
        <StatePanel kind="loading" title="Загружаем профиль" description="Подождите немного." />
      </Screen>
    );
  }

  if (!profile.onboardingCompleted || !profile.city) {
    return (
      <Screen title="Модерация" subtitle="Очередь заявок на модерацию">
        <StatePanel
          kind="disabled"
          title="Сначала настройте профиль"
          description="Выберите город и язык, чтобы продолжить работу с очередью модерации."
          action={{ href: "/onboarding", label: "Настроить профиль" }}
        />
      </Screen>
    );
  }

  if (!canModerate) {
    return (
      <Screen title="Модерация" subtitle="Очередь заявок на модерацию">
        <StatePanel
          kind="disabled"
          title="Раздел только для модераторов"
          description="Ваш аккаунт не имеет роли модератора или администратора. Очередь проверяется на сервере при каждом запросе."
          action={{ href: "/", label: "На главную" }}
        />
      </Screen>
    );
  }

  const authToken = token;

  async function handleDecision(
    item: ModerationItem,
    decision: "approve" | "reject",
  ): Promise<void> {
    const key = itemKey(item);
    setPending(`${key}:${decision}`);
    setNotice(null);
    setDecisionErrors((previous) => {
      const next = { ...previous };
      delete next[key];
      return next;
    });

    try {
      let message: string;
      if (item.type === "PLACE_SUGGESTION") {
        await api.decidePlaceSuggestion(authToken, item.id, decision);
        message =
          decision === "approve"
            ? "Предложение места одобрено и опубликовано как проверенное модератором."
            : "Предложение места отклонено и не опубликовано.";
      } else if (item.type === "PLACE_REVIEW") {
        await api.decideReview(authToken, item.id, decision);
        message =
          decision === "approve"
            ? "Отзыв опубликован и виден пользователям."
            : "Отзыв отклонён и не показывается другим пользователям.";
      } else if (item.type === "LOST_PET_REPORT") {
        await api.decideLostPetReport(authToken, item.id, decision);
        message =
          decision === "approve"
            ? "Объявление о потеряшке опубликовано в ленте города."
            : "Объявление о потеряшке отклонено и не опубликовано.";
      } else {
        await api.decideCommunityPost(authToken, item.id, decision);
        message =
          decision === "approve"
            ? "Публикация опубликована в ленте города."
            : "Публикация отклонена и не опубликована.";
      }

      const remainingItems = items.filter((candidate) => itemKey(candidate) !== key);
      const remainingTotal = Math.max(0, total - 1);
      setItems(remainingItems);
      setTotal(remainingTotal);
      setNotice(message);

      if (remainingItems.length === 0 && remainingTotal > 0) {
        setReloadKey((value) => value + 1);
      }
    } catch (cause) {
      setDecisionErrors((previous) => ({ ...previous, [key]: errorMessage(cause) }));
    } finally {
      setPending(null);
    }
  }

  async function handleLoadMore(): Promise<void> {
    setLoadingMore(true);
    setLoadMoreError(null);
    try {
      const response = await api.getModerationQueue(authToken, {
        type: typeFilter === "ALL" ? undefined : typeFilter,
        limit: PAGE_SIZE,
        offset: fetchedCount,
      });
      setItems((previous) => [...previous, ...response.items]);
      setTotal(response.total);
      setFetchedCount((previous) => previous + response.items.length);
    } catch (cause) {
      setLoadMoreError(errorMessage(cause));
    } finally {
      setLoadingMore(false);
    }
  }

  return (
    <Screen title="Модерация" subtitle="Очередь заявок на модерацию">
      <div className="moderation-page">
        <div className="moderation-toolbar card">
          <div className="form-field">
            <label htmlFor="moderation-type">Тип заявки</label>
            <select
              id="moderation-type"
              value={typeFilter}
              onChange={(event) => {
                setTypeFilter(event.target.value as TypeFilter);
                setNotice(null);
              }}
            >
              <option value="ALL">Все заявки</option>
              <option value="PLACE_SUGGESTION">Предложения мест</option>
              <option value="PLACE_REVIEW">Отзывы</option>
              <option value="LOST_PET_REPORT">Объявления о потеряшках</option>
              <option value="COMMUNITY_POST">Публикации сообщества</option>
            </select>
          </div>
          <p className="form-hint">
            Заявки показываются от старых к новым. Каждое решение фиксируется в журнале
            модерации. Перед одобрением места проверьте название, адрес и координаты, а
            перед публикацией объявления о потеряшке или поста — текст и приблизительную
            зону.
          </p>
        </div>

        {notice ? (
          <p className="success-banner" role="status">
            {notice}
          </p>
        ) : null}

        {status === "idle" || status === "loading" ? (
          <StatePanel kind="loading" title="Загружаем очередь" description="Подождите немного." />
        ) : null}

        {status === "error" ? (
          <>
            <StatePanel
              kind="error"
              title="Не удалось загрузить очередь"
              description={error ?? "Попробуйте ещё раз."}
            />
            <div className="section-actions">
              <button
                type="button"
                className="button button--secondary"
                onClick={() => setReloadKey((value) => value + 1)}
              >
                Повторить
              </button>
            </div>
          </>
        ) : null}

        {status === "ready" && items.length === 0 && total === 0 ? (
          <StatePanel
            kind="empty"
            title="Очередь пуста"
            description="Новые предложения мест, отзывы, объявления о потеряшках и публикации появятся здесь после отправки пользователями."
          />
        ) : null}

        {status === "ready" && items.length > 0 ? (
          <>
            <p className="moderation-summary" role="status">
              В очереди: {total}. Показано: {items.length}.
            </p>
            <div className="moderation-list">
              {items.map((item) => {
                const key = itemKey(item);
                const activePending = pending?.startsWith(`${key}:`) ? pending : null;
                const pendingApprove = activePending === `${key}:approve`;
                const pendingReject = activePending === `${key}:reject`;
                const decisionError = decisionErrors[key];
                const isSuggestion = item.type === "PLACE_SUGGESTION";
                const isReview = item.type === "PLACE_REVIEW";
                const isLostPet = item.type === "LOST_PET_REPORT";
                const isCommunityPost = item.type === "COMMUNITY_POST";
                const lostPetCoords = isLostPet && item.lostPet
                  ? formatApproxCoordinates(item.lostPet.approxLat, item.lostPet.approxLon)
                  : null;
                return (
                  <article
                    key={key}
                    className="moderation-card card"
                    aria-label={
                      isSuggestion
                        ? `Предложение места: ${item.place?.name ?? ""}`
                        : isReview
                          ? `Отзыв о месте: ${item.review?.placeName ?? ""}`
                          : isLostPet
                            ? `Объявление о потеряшке: ${item.lostPet?.petName ?? "без клички"}`
                            : `Публикация сообщества: ${item.communityPost?.cityName ?? ""}`
                    }
                  >
                    <div className="moderation-card__header">
                      <span className="badge badge--muted">
                        {isSuggestion
                          ? "Предложение места"
                          : isReview
                            ? "Отзыв"
                            : isLostPet
                              ? "Объявление о потеряшке"
                              : "Публикация сообщества"}
                      </span>
                      <span className="moderation-card__date">
                        {formatPlaceDate(item.createdAt)}
                      </span>
                    </div>

                    {isSuggestion && item.place ? (
                      <>
                        <h3 className="moderation-card__title">{item.place.name}</h3>
                        <p className="moderation-card__meta">
                          {item.place.category.name} · {item.place.address}
                        </p>
                        <p className="moderation-card__meta">
                          Координаты: {item.place.lat}, {item.place.lon}
                        </p>
                        <dl className="moderation-facts">
                          <div className="moderation-facts__row">
                            <dt>Описание</dt>
                            <dd>{item.place.description ?? "Не указано"}</dd>
                          </div>
                          <div className="moderation-facts__row">
                            <dt>Правила посещения</dt>
                            <dd>{item.place.visitingRules ?? "Не указаны"}</dd>
                          </div>
                          <div className="moderation-facts__row">
                            <dt>Телефон</dt>
                            <dd>{item.place.phone ?? "Не указан"}</dd>
                          </div>
                          <div className="moderation-facts__row">
                            <dt>Сайт</dt>
                            <dd>{item.place.website ?? "Не указан"}</dd>
                          </div>
                          <div className="moderation-facts__row">
                            <dt>Часы работы</dt>
                            <dd>{item.place.openingHours ?? "Не указаны"}</dd>
                          </div>
                        </dl>
                        <p className="form-hint">
                          Одобрение опубликует карточку как проверенную модератором с текущей
                          датой — для пользователей из города карточки. Отклонение скроет её.
                        </p>
                      </>
                    ) : null}

                    {isReview && item.review ? (
                      <>
                        <h3 className="moderation-card__title">{item.review.placeName}</h3>
                        <p className="moderation-card__meta">
                          Оценка: {formatRatingOutOfFive(item.review.rating)}
                        </p>
                        <p className="moderation-card__text">{item.review.text}</p>
                        <p className="form-hint">
                          После публикации отзыв и оценка попадут в открытый список и средний
                          рейтинг места. До решения отзыв видит только его автор.
                        </p>
                      </>
                    ) : null}

                    {isLostPet && item.lostPet ? (
                      <>
                        <h3 className="moderation-card__title">
                          {item.lostPet.petName ?? "Кличка не указана"}
                        </h3>
                        <p className="moderation-card__meta">
                          {lostPetTypeLabel(item.lostPet.reportType)} · {item.lostPet.cityName}
                        </p>
                        <p className="moderation-card__meta">
                          Приблизительная зона: {item.lostPet.approximateArea}
                        </p>
                        <p className="moderation-card__meta">
                          {lostPetCoords
                            ? `Координаты (округлены до ~1 км): ${lostPetCoords}`
                            : "Координаты не указаны"}
                        </p>
                        <p className="moderation-card__text">{item.lostPet.description}</p>
                        <p className="form-hint">
                          Одобрение опубликует объявление в ленте города на срок действия
                          (по умолчанию 30 дней). Отклонение скроет его. Контакты автора в
                          очередь не передаются.
                        </p>
                      </>
                    ) : null}

                    {isCommunityPost && item.communityPost ? (
                      <>
                        <h3 className="moderation-card__title">
                          Публикация в ленте · {item.communityPost.cityName}
                        </h3>
                        <p className="moderation-card__meta">
                          Текстовая публикация жителя города; автор не раскрывается.
                        </p>
                        <p className="moderation-card__text">{item.communityPost.body}</p>
                        <p className="form-hint">
                          Одобрение опубликует пост в ленте города. До решения публикация
                          видна только автору. Комментариев, реакций и вложений в MVP нет.
                        </p>
                      </>
                    ) : null}

                    {decisionError ? (
                      <p className="form-error" role="alert">
                        {decisionError}
                      </p>
                    ) : null}

                    <div className="moderation-card__actions">
                      <button
                        type="button"
                        className="button button--primary"
                        onClick={() => handleDecision(item, "approve")}
                        disabled={Boolean(activePending)}
                      >
                        {pendingApprove
                          ? "Сохраняем…"
                          : isSuggestion
                            ? "Одобрить и проверить"
                            : isLostPet
                              ? "Опубликовать объявление"
                              : isCommunityPost
                                ? "Опубликовать пост"
                                : "Опубликовать"}
                      </button>
                      <button
                        type="button"
                        className="button button--danger"
                        onClick={() => handleDecision(item, "reject")}
                        disabled={Boolean(activePending)}
                      >
                        {pendingReject ? "Сохраняем…" : "Отклонить"}
                      </button>
                    </div>
                  </article>
                );
              })}
            </div>
            {items.length < total ? (
              <div className="moderation-more">
                {loadMoreError ? (
                  <p className="form-error" role="alert">
                    {loadMoreError}
                  </p>
                ) : null}
                <button
                  type="button"
                  className="button button--secondary"
                  onClick={handleLoadMore}
                  disabled={loadingMore}
                >
                  {loadingMore ? "Загружаем…" : "Показать ещё"}
                </button>
              </div>
            ) : null}
          </>
        ) : null}
      </div>
    </Screen>
  );
}
