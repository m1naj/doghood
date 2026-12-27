"use client";

import { useEffect, useState } from "react";
import { PostPhotoGrid } from "@/components/PostPhotoGrid";
import { Screen } from "@/components/Screen";
import { StatePanel } from "@/components/StatePanel";
import {
  api,
  errorMessage,
  type ModerationItem,
  type ModerationItemType,
  type ModerationRejectInput,
  type ModerationRejectionReason,
} from "@/lib/api";
import { useAuth } from "@/lib/auth-store";
import {
  formatApproxCoordinates,
  formatEventDateTime,
  lostPetTypeLabel,
} from "@/lib/lost-pet-format";
import {
  moderationSlaText,
  REJECTION_REASON_OPTIONS,
} from "@/lib/moderation-format";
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
  const [rejectingKey, setRejectingKey] = useState<string | null>(null);
  const [rejectReason, setRejectReason] = useState<ModerationRejectionReason | "">("");
  const [rejectComment, setRejectComment] = useState("");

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
    rejectInput?: ModerationRejectInput,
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
        await api.decidePlaceSuggestion(
          authToken,
          item.id,
          decision,
          decision === "reject" ? rejectInput : undefined,
        );
        message =
          decision === "approve"
            ? "Предложение места одобрено и опубликовано как проверенное модератором."
            : "Предложение места отклонено и не опубликовано.";
      } else if (item.type === "PLACE_REVIEW") {
        await api.decideReview(
          authToken,
          item.id,
          decision,
          decision === "reject" ? rejectInput : undefined,
        );
        message =
          decision === "approve"
            ? "Отзыв опубликован и виден пользователям."
            : "Отзыв отклонён и не показывается другим пользователям.";
      } else if (item.type === "LOST_PET_REPORT") {
        await api.decideLostPetReport(
          authToken,
          item.id,
          decision,
          decision === "reject" ? rejectInput : undefined,
        );
        message =
          decision === "approve"
            ? "Объявление о потеряшке опубликовано в ленте города."
            : "Объявление о потеряшке отклонено и не опубликовано.";
      } else if (item.type === "PLACE_COMMENT") {
        await api.decidePlaceComment(
          authToken,
          item.id,
          decision,
          decision === "reject" ? rejectInput : undefined,
        );
        message =
          decision === "approve"
            ? "Комментарий к месту опубликован и виден на карточке места."
            : "Комментарий к месту отклонён и не показывается другим пользователям.";
      } else if (item.type === "PLACE_PHOTO") {
        await api.decidePlacePhoto(
          authToken,
          item.id,
          decision,
          decision === "reject" ? rejectInput : undefined,
        );
        message =
          decision === "approve"
            ? "Фото места опубликовано на карточке места."
            : "Фото места отклонено и не показывается другим пользователям.";
      } else if (item.type === "COMMUNITY_COMMENT") {
        await api.decideCommunityComment(
          authToken,
          item.id,
          decision,
          decision === "reject" ? rejectInput : undefined,
        );
        message =
          decision === "approve"
            ? "Комментарий опубликован и виден под публикацией."
            : "Комментарий отклонён и не показывается другим пользователям.";
      } else {
        await api.decideCommunityPost(
          authToken,
          item.id,
          decision,
          decision === "reject" ? rejectInput : undefined,
        );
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
      if (decision === "reject") {
        setRejectingKey(null);
        setRejectReason("");
        setRejectComment("");
      }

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
                setRejectingKey(null);
              }}
            >
              <option value="ALL">Все заявки</option>
              <option value="PLACE_SUGGESTION">Предложения мест</option>
              <option value="PLACE_REVIEW">Отзывы</option>
              <option value="PLACE_COMMENT">Комментарии к местам</option>
              <option value="PLACE_PHOTO">Фото мест</option>
              <option value="LOST_PET_REPORT">Объявления о потеряшках</option>
              <option value="COMMUNITY_POST">Публикации сообщества</option>
              <option value="COMMUNITY_COMMENT">Комментарии сообщества</option>
            </select>
          </div>
          <p className="form-hint">
            Заявки показываются от старых к новым. Цель — проверить новую публикацию в
            течение 24 часов; просроченные заявки помечаются в карточке. Отклонение
            требует причины и комментария для автора, его можно обжаловать в течение 14
            дней. Каждое решение фиксируется в журнале модерации. Перед одобрением места
            проверьте название, адрес и координаты, а перед публикацией объявления о
            потеряшке, поста или комментария — текст и приблизительную зону.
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
            description="Новые предложения мест, отзывы, объявления о потеряшках, публикации и комментарии появятся здесь после отправки пользователями."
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
                const isCommunityComment = item.type === "COMMUNITY_COMMENT";
                const isPlaceComment = item.type === "PLACE_COMMENT";
                const isPlacePhoto = item.type === "PLACE_PHOTO";
                const lostPetCoords = isLostPet && item.lostPet
                  ? formatApproxCoordinates(item.lostPet.approxLat, item.lostPet.approxLon)
                  : null;
                const lostPetEventAt = isLostPet && item.lostPet
                  ? formatEventDateTime(item.lostPet.eventAt)
                  : null;
                const slaText = moderationSlaText(item);
                const rejectFormId = `reject-${item.type}-${item.id}`;
                return (
                  <article
                    key={key}
                    className="moderation-card card"
                    aria-label={
                      isSuggestion
                        ? `Предложение места: ${item.place?.name ?? ""}`
                        : isReview
                          ? `Отзыв о месте: ${item.review?.placeName ?? ""}`
                          : isPlaceComment
                            ? `Комментарий к месту: ${item.placeComment?.placeName ?? ""}`
                            : isPlacePhoto
                              ? `Фото места: ${item.placePhoto?.placeName ?? ""}`
                            : isLostPet
                            ? `Объявление о потеряшке: ${item.lostPet?.petName ?? "без клички"}`
                            : isCommunityComment
                              ? "Комментарий к публикации в сообществе"
                              : `Публикация сообщества: ${item.communityPost?.cityName ?? ""}`
                    }
                  >
                    <div className="moderation-card__header">
                      <span className="badge badge--muted">
                        {isSuggestion
                          ? "Предложение места"
                          : isReview
                            ? "Отзыв"
                            : isPlaceComment
                              ? "Комментарий к месту"
                              : isPlacePhoto
                                ? "Фото места"
                              : isLostPet
                                ? "Объявление о потеряшке"
                                : isCommunityComment
                                  ? "Комментарий сообщества"
                                  : "Публикация сообщества"}
                      </span>
                      <span className="moderation-card__date">
                        {formatPlaceDate(item.createdAt)}
                      </span>
                    </div>
                    {slaText ? (
                      <p
                        className={
                          item.overdue
                            ? "moderation-card__sla moderation-card__sla--overdue"
                            : "moderation-card__sla"
                        }
                      >
                        {slaText}
                      </p>
                    ) : null}

                    {isSuggestion && item.place ? (
                      <>
                        <h3 className="moderation-card__title">{item.place.name}</h3>
                        <p className="moderation-card__meta">
                          {item.place.category.name} · {item.place.address}
                        </p>
                        <p className="moderation-card__meta">
                          Координаты: {item.place.lat}, {item.place.lon}
                        </p>
                        {item.place.sourceName || item.place.sourceReference ? (
                          <p className="moderation-card__meta">
                            Источник импорта: {item.place.sourceName ?? "не указан"}
                            {item.place.sourceReference
                              ? ` · ${item.place.sourceReference}`
                              : ""}
                          </p>
                        ) : null}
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
                          {item.place.sourceReference
                            ? " Перед одобрением сверьте название, адрес и координаты с указанным источником импорта."
                            : ""}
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

                    {isPlaceComment && item.placeComment ? (
                      <>
                        <h3 className="moderation-card__title">{item.placeComment.placeName}</h3>
                        <p className="moderation-card__meta">
                          Комментарий к карточке места; автор не раскрывается.
                        </p>
                        <p className="moderation-card__text">{item.placeComment.body}</p>
                        <p className="form-hint">
                          Одобрение опубликует комментарий на карточке места. До решения
                          комментарий виден только автору. Комментарии не влияют на рейтинг
                          места.
                        </p>
                      </>
                    ) : null}

                    {isPlacePhoto && item.placePhoto ? (
                      <>
                        <h3 className="moderation-card__title">{item.placePhoto.placeName}</h3>
                        <p className="moderation-card__meta">
                          Фото к карточке места; автор не раскрывается.
                        </p>
                        <PostPhotoGrid
                          photos={[item.placePhoto.photo]}
                          ariaLabel="Фото места в очереди модерации"
                          altPrefix="Фото места"
                        />
                        <p className="form-hint">
                          Фото проверено антивирусом, EXIF/GPS и комментарии удалены. До решения
                          оно видно только автору и модераторам. Одобрение опубликует фото на
                          карточке места.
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
                        {lostPetEventAt ? (
                          <p className="moderation-card__meta">
                            {item.lostPet.reportType === "LOST"
                              ? "Пропала"
                              : "Найдена"}
                            : {lostPetEventAt}
                          </p>
                        ) : null}
                        <p className="moderation-card__meta">
                          Контакт для связи в объявлении:{" "}
                          {item.lostPet.contact ?? "не указан (старое объявление)"}
                        </p>
                        <p className="moderation-card__text">{item.lostPet.description}</p>
                        {item.lostPet.photo ? (
                          <div className="moderation-lost-pet-photo">
                            {/* eslint-disable-next-line @next/next/no-img-element */}
                            <img
                              className="moderation-lost-pet-photo__image"
                              src={item.lostPet.photo.downloadUrl}
                              alt={
                                item.lostPet.petName
                                  ? `Фото из объявления: ${item.lostPet.petName}`
                                  : "Фото из объявления о потеряшке"
                              }
                            />
                            <p className="form-hint">
                              Фото из объявления: проверено антивирусом, метаданные EXIF/GPS
                              удалены. До решения видно только автору и модераторам.
                            </p>
                          </div>
                        ) : null}
                        <p className="form-hint">
                          Одобрение опубликует объявление в ленте города на срок действия
                          (по умолчанию 30 дней). Отклонение скроет его. Email и аккаунт
                          автора в очередь не передаются; контакт из объявления станет
                          виден в активной публикации.
                        </p>
                      </>
                    ) : null}

                    {isCommunityPost && item.communityPost ? (
                      <>
                        <h3 className="moderation-card__title">
                          Публикация в ленте · {item.communityPost.cityName}
                        </h3>
                        <p className="moderation-card__meta">
                          Публикация жителя города; автор не раскрывается.
                        </p>
                        <p className="moderation-card__text">{item.communityPost.body}</p>
                        <PostPhotoGrid
                          photos={item.communityPost.photos}
                          ariaLabel="Фото публикации в очереди модерации"
                          altPrefix="Фото публикации"
                        />
                        {item.communityPost.photos && item.communityPost.photos.length > 0 ? (
                          <p className="form-hint">
                            Фото проверены антивирусом, EXIF/GPS и комментарии удалены. До
                            решения видны только автору и модераторам.
                          </p>
                        ) : null}
                        <p className="form-hint">
                          Одобрение опубликует пост и его фото в ленте города. До решения
                          публикация и фото видны только автору. Комментарии к публикации
                          проходят отдельную проверку.
                        </p>
                      </>
                    ) : null}

                    {isCommunityComment && item.communityComment ? (
                      <>
                        <h3 className="moderation-card__title">Комментарий к публикации</h3>
                        <p className="moderation-card__meta">
                          Публикация: {item.communityComment.postPreview || "текст недоступен"}
                        </p>
                        <p className="moderation-card__text">{item.communityComment.body}</p>
                        <PostPhotoGrid
                          photos={item.communityComment.photos}
                          className="comment-item__photos"
                          ariaLabel="Фото комментария в очереди модерации"
                          altPrefix="Фото комментария"
                        />
                        {item.communityComment.photos &&
                        item.communityComment.photos.length > 0 ? (
                          <p className="form-hint">
                            Фото комментария проверены антивирусом, EXIF/GPS и комментарии
                            удалены. До решения видны только автору и модераторам.
                          </p>
                        ) : null}
                        <p className="form-hint">
                          Одобрение опубликует комментарий под публикацией. До решения
                          комментарий и его фото видны только автору; автор не раскрывается.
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
                              : isPlacePhoto
                                ? "Опубликовать фото"
                              : isCommunityPost
                                ? "Опубликовать пост"
                                : isCommunityComment || isPlaceComment
                                  ? "Опубликовать комментарий"
                                  : "Опубликовать"}
                      </button>
                      <button
                        type="button"
                        className="button button--danger"
                        onClick={() => {
                          if (rejectingKey === key) {
                            setRejectingKey(null);
                          } else {
                            setRejectingKey(key);
                            setRejectReason("");
                            setRejectComment("");
                          }
                        }}
                        disabled={Boolean(activePending)}
                      >
                        {pendingReject
                          ? "Сохраняем…"
                          : rejectingKey === key
                            ? "Скрыть форму отклонения"
                            : "Отклонить"}
                      </button>
                    </div>

                    {rejectingKey === key ? (
                      <div className="moderation-reject-form">
                        <div className="form-field">
                          <label htmlFor={`${rejectFormId}-reason`}>Причина отклонения</label>
                          <select
                            id={`${rejectFormId}-reason`}
                            value={rejectReason}
                            disabled={Boolean(activePending)}
                            onChange={(event) => {
                              setRejectReason(
                                event.target.value as ModerationRejectionReason | "",
                              );
                              setDecisionErrors((previous) => {
                                const next = { ...previous };
                                delete next[key];
                                return next;
                              });
                            }}
                          >
                            <option value="">Выберите причину</option>
                            {REJECTION_REASON_OPTIONS.map((option) => (
                              <option key={option.value} value={option.value}>
                                {option.label}
                              </option>
                            ))}
                          </select>
                        </div>
                        <div className="form-field">
                          <label htmlFor={`${rejectFormId}-comment`}>
                            Комментарий для автора (необязательно)
                          </label>
                          <textarea
                            id={`${rejectFormId}-comment`}
                            value={rejectComment}
                            maxLength={500}
                            disabled={Boolean(activePending)}
                            placeholder="Что именно нарушает правила?"
                            onChange={(event) => setRejectComment(event.target.value)}
                          />
                        </div>
                        <p className="form-hint">
                          Автор увидит причину и комментарий. Отклонение можно обжаловать в
                          течение 14 дней; апелляцию рассматривает администратор.
                        </p>
                        <div className="form-actions">
                          <button
                            type="button"
                            className="button button--danger"
                            disabled={Boolean(activePending)}
                            onClick={() => {
                              if (!rejectReason) {
                                setDecisionErrors((previous) => ({
                                  ...previous,
                                  [key]: "Выберите причину отклонения.",
                                }));
                                return;
                              }
                              const trimmedComment = rejectComment.trim();
                              if (trimmedComment.length > 0 && trimmedComment.length < 3) {
                                setDecisionErrors((previous) => ({
                                  ...previous,
                                  [key]: "Комментарий для автора: минимум 3 символа.",
                                }));
                                return;
                              }
                              void handleDecision(item, "reject", {
                                reason: rejectReason,
                                ...(trimmedComment ? { comment: trimmedComment } : {}),
                              });
                            }}
                          >
                            {pendingReject ? "Сохраняем…" : "Подтвердить отклонение"}
                          </button>
                          <button
                            type="button"
                            className="button button--secondary"
                            disabled={Boolean(activePending)}
                            onClick={() => {
                              setRejectingKey(null);
                              setRejectReason("");
                              setRejectComment("");
                            }}
                          >
                            Отмена
                          </button>
                        </div>
                      </div>
                    ) : null}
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
