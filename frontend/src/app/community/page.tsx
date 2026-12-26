"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { AppealSection } from "@/components/AppealSection";
import { AuthorLink } from "@/components/AuthorLink";
import { BlockAuthorAction } from "@/components/BlockAuthorAction";
import { CommunityComments } from "@/components/CommunityComments";
import { PostMenu } from "@/components/PostMenu";
import { PostPhotoGrid } from "@/components/PostPhotoGrid";
import { ReactionBar } from "@/components/ReactionBar";
import { ReportForm } from "@/components/ReportForm";
import { PublicCityChooser } from "@/components/PublicCityChooser";
import { Screen } from "@/components/Screen";
import { StatePanel } from "@/components/StatePanel";
import {
  api,
  errorMessage,
  type Appeal,
  type AppealTargetType,
  type City,
  type CommunityComment,
  type CommunityPost,
} from "@/lib/api";
import { useAuth } from "@/lib/auth-store";
import {
  communityCommentStatusLabel,
  communityPostStatusBadgeClass,
  communityPostStatusLabel,
  feedSourceLabel,
} from "@/lib/community-format";
import { formatPlaceDate } from "@/lib/place-format";

type LoadStatus = "idle" | "loading" | "ready" | "error";

const PAGE_SIZE = 10;

export default function CommunityPage() {
  const { token, profile } = useAuth();
  const [publicCity, setPublicCity] = useState<City | null>(null);
  const needsOnboarding = Boolean(token && profile && (!profile.onboardingCompleted || !profile.city));
  const activeCity = token ? (profile?.city ?? null) : publicCity;
  const activeCityId = activeCity?.id ?? null;
  const canLoad = Boolean(!needsOnboarding && activeCity);
  const cityName = activeCity?.name ?? "города";

  const [feedItems, setFeedItems] = useState<CommunityPost[]>([]);
  const [feedTotal, setFeedTotal] = useState(0);
  const [feedFetched, setFeedFetched] = useState(0);
  const [feedStatus, setFeedStatus] = useState<LoadStatus>(canLoad ? "loading" : "idle");
  const [feedError, setFeedError] = useState<string | null>(null);
  const [feedReloadKey, setFeedReloadKey] = useState(0);
  const [loadingMore, setLoadingMore] = useState(false);
  const [loadMoreError, setLoadMoreError] = useState<string | null>(null);

  const [mine, setMine] = useState<CommunityPost[]>([]);
  const [mineStatus, setMineStatus] = useState<LoadStatus>(
    token && canLoad ? "loading" : "idle",
  );
  const [mineError, setMineError] = useState<string | null>(null);
  const [mineReloadKey, setMineReloadKey] = useState(0);

  const [deletingId, setDeletingId] = useState<string | null>(null);
  const [deletingPhotoId, setDeletingPhotoId] = useState<string | null>(null);
  const [photoErrors, setPhotoErrors] = useState<Record<string, string>>({});
  const [actionErrors, setActionErrors] = useState<Record<string, string>>({});
  const [notice, setNotice] = useState<string | null>(null);
  const [reportOpenId, setReportOpenId] = useState<string | null>(null);
  const [blockOpenId, setBlockOpenId] = useState<string | null>(null);
  const [appeals, setAppeals] = useState<Appeal[]>([]);
  const [commentsRefreshKey, setCommentsRefreshKey] = useState(0);

  const [myComments, setMyComments] = useState<CommunityComment[]>([]);
  const [myCommentsStatus, setMyCommentsStatus] = useState<LoadStatus>(
    token && canLoad ? "loading" : "idle",
  );
  const [myCommentsError, setMyCommentsError] = useState<string | null>(null);
  const [myCommentsReloadKey, setMyCommentsReloadKey] = useState(0);
  const [deletingCommentId, setDeletingCommentId] = useState<string | null>(null);
  const [deletingCommentPhotoId, setDeletingCommentPhotoId] = useState<string | null>(null);
  const [commentActionErrors, setCommentActionErrors] = useState<Record<string, string>>({});
  const [commentPhotoErrors, setCommentPhotoErrors] = useState<Record<string, string>>({});

  useEffect(() => {
    if (!token || !canLoad) return;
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
  }, [token, canLoad]);

  useEffect(() => {
    if (!canLoad || !activeCityId) return;

    let cancelled = false;
    setFeedStatus("loading");
    setFeedError(null);
    const feedRequest = token
      ? api.getCommunityFeed(token, { limit: PAGE_SIZE, offset: 0 })
      : api.getCommunityPosts(null, { cityId: activeCityId, limit: PAGE_SIZE, offset: 0 });
    feedRequest
      .then((response) => {
        if (cancelled) return;
        setFeedItems(response.items);
        setFeedTotal(response.total);
        setFeedFetched(response.items.length);
        setFeedStatus("ready");
      })
      .catch((cause: unknown) => {
        if (cancelled) return;
        setFeedError(errorMessage(cause));
        setFeedStatus("error");
      });

    return () => {
      cancelled = true;
    };
  }, [token, canLoad, activeCityId, feedReloadKey]);

  useEffect(() => {
    if (!token || !canLoad) return;

    let cancelled = false;
    api
      .getMyCommunityPosts(token)
      .then((items) => {
        if (cancelled) return;
        setMine(items);
        setMineStatus("ready");
      })
      .catch((cause: unknown) => {
        if (cancelled) return;
        setMineError(errorMessage(cause));
        setMineStatus("error");
      });

    return () => {
      cancelled = true;
    };
  }, [token, canLoad, mineReloadKey]);

  useEffect(() => {
    if (!token || !canLoad) return;

    let cancelled = false;
    api
      .getMyCommunityComments(token)
      .then((items) => {
        if (cancelled) return;
        setMyComments(items);
        setMyCommentsStatus("ready");
      })
      .catch((cause: unknown) => {
        if (cancelled) return;
        setMyCommentsError(errorMessage(cause));
        setMyCommentsStatus("error");
      });

    return () => {
      cancelled = true;
    };
  }, [token, canLoad, myCommentsReloadKey]);

  if (token && !profile) {
    return (
      <Screen title="Сообщество" subtitle="Лента вашего города">
        <StatePanel kind="loading" title="Загружаем профиль" description="Подождите немного." />
      </Screen>
    );
  }

  if (token && (needsOnboarding || !profile?.city)) {
    return (
      <Screen title="Сообщество" subtitle="Лента вашего города">
        <StatePanel
          kind="disabled"
          title="Сначала выберите город"
          description="Лента сообщества локальная: публикации показываются жителям города из вашего профиля."
          action={{ href: "/onboarding", label: "Настроить профиль" }}
        />
      </Screen>
    );
  }

  const authToken = token;

  function findAppeal(targetType: AppealTargetType, targetId: string): Appeal | null {
    return appeals.find((item) => item.targetType === targetType && item.targetId === targetId) ?? null;
  }

  function handleAppealCreated(appeal: Appeal): void {
    setAppeals((previous) => [
      appeal,
      ...previous.filter((item) => item.id !== appeal.id && !(item.targetType === appeal.targetType && item.targetId === appeal.targetId)),
    ]);
  }

  function retryFeed(): void {
    setFeedStatus("loading");
    setFeedError(null);
    setLoadMoreError(null);
    setFeedReloadKey((key) => key + 1);
  }

  function retryMine(): void {
    setMineStatus("loading");
    setMineError(null);
    setMineReloadKey((key) => key + 1);
  }

  function retryMyComments(): void {
    setMyCommentsStatus("loading");
    setMyCommentsError(null);
    setMyCommentsReloadKey((key) => key + 1);
  }

  function handleAuthorBlocked(message: string): void {
    setNotice(message);
    setReportOpenId(null);
    setBlockOpenId(null);
    setCommentsRefreshKey((key) => key + 1);
    retryFeed();
  }

  function isOwnPost(post: CommunityPost): boolean {
    if (!authToken) return false;
    if (mine.some((own) => own.id === post.id)) return true;
    return Boolean(
      profile?.username &&
        post.author?.username &&
        post.author.username.toLowerCase() === profile.username.toLowerCase(),
    );
  }

  function handleCommentCreated(comment: CommunityComment): void {
    setMyComments((previous) => [
      comment,
      ...previous.filter((item) => item.id !== comment.id),
    ]);
  }

  async function handleDeleteComment(commentId: string): Promise<void> {
    if (!authToken) return;
    setDeletingCommentId(commentId);
    setNotice(null);
    setCommentActionErrors((previous) => {
      const next = { ...previous };
      delete next[commentId];
      return next;
    });
    try {
      await api.deleteCommunityComment(authToken, commentId);
      setMyComments((previous) => previous.filter((item) => item.id !== commentId));
      setCommentsRefreshKey((key) => key + 1);
      setNotice("Комментарий удалён.");
    } catch (cause) {
      setCommentActionErrors((previous) => ({ ...previous, [commentId]: errorMessage(cause) }));
    } finally {
      setDeletingCommentId(null);
    }
  }

  async function handleDeleteCommentPhoto(commentId: string, photoId: string): Promise<void> {
    if (!authToken) return;
    const key = `${commentId}:${photoId}`;
    setDeletingCommentPhotoId(photoId);
    setNotice(null);
    setCommentPhotoErrors((previous) => {
      const next = { ...previous };
      delete next[key];
      return next;
    });
    try {
      await api.deleteCommunityCommentPhoto(authToken, commentId, photoId);
      setMyComments((previous) =>
        previous.map((item) =>
          item.id === commentId
            ? { ...item, photos: (item.photos ?? []).filter((photo) => photo.id !== photoId) }
            : item,
        ),
      );
      setCommentsRefreshKey((keyValue) => keyValue + 1);
      setNotice("Фото комментария удалено.");
    } catch (cause) {
      setCommentPhotoErrors((previous) => ({ ...previous, [key]: errorMessage(cause) }));
    } finally {
      setDeletingCommentPhotoId(null);
    }
  }

  async function handleLoadMore(): Promise<void> {
    setLoadingMore(true);
    setLoadMoreError(null);
    try {
      const response = authToken
        ? await api.getCommunityFeed(authToken, {
            limit: PAGE_SIZE,
            offset: feedFetched,
          })
        : await api.getCommunityPosts(null, {
            cityId: activeCityId ?? undefined,
            limit: PAGE_SIZE,
            offset: feedFetched,
          });
      setFeedItems((previous) => [...previous, ...response.items]);
      setFeedTotal(response.total);
      setFeedFetched((previous) => previous + response.items.length);
    } catch (cause) {
      setLoadMoreError(errorMessage(cause));
    } finally {
      setLoadingMore(false);
    }
  }

  async function handleDeletePhoto(postId: string, photoId: string): Promise<void> {
    if (!authToken) return;
    const key = `${postId}:${photoId}`;
    setDeletingPhotoId(photoId);
    setNotice(null);
    setPhotoErrors((previous) => {
      const next = { ...previous };
      delete next[key];
      return next;
    });
    try {
      await api.deleteCommunityPostPhoto(authToken, postId, photoId);
      const withoutPhoto = (photos: CommunityPost["photos"] | undefined) =>
        (photos ?? []).filter((photo) => photo.id !== photoId);
      setMine((previous) =>
        previous.map((item) =>
          item.id === postId ? { ...item, photos: withoutPhoto(item.photos) } : item,
        ),
      );
      setFeedItems((previous) =>
        previous.map((item) =>
          item.id === postId ? { ...item, photos: withoutPhoto(item.photos) } : item,
        ),
      );
      setNotice("Фото удалено.");
    } catch (cause) {
      setPhotoErrors((previous) => ({ ...previous, [key]: errorMessage(cause) }));
    } finally {
      setDeletingPhotoId(null);
    }
  }

  async function handleDelete(postId: string): Promise<void> {
    if (!authToken) return;
    setDeletingId(postId);
    setNotice(null);
    setActionErrors((previous) => {
      const next = { ...previous };
      delete next[postId];
      return next;
    });
    try {
      await api.deleteCommunityPost(authToken, postId);
      setMine((previous) => previous.filter((item) => item.id !== postId));
      setNotice("Публикация удалена.");

      const wasInFeed = feedItems.some((item) => item.id === postId);
      if (wasInFeed) {
        const remaining = feedItems.filter((item) => item.id !== postId);
        const nextTotal = Math.max(0, feedTotal - 1);
        setFeedItems(remaining);
        setFeedTotal(nextTotal);
        if (remaining.length === 0 && nextTotal > 0) {
          setFeedStatus("loading");
          setFeedReloadKey((key) => key + 1);
        }
      }
    } catch (cause) {
      setActionErrors((previous) => ({ ...previous, [postId]: errorMessage(cause) }));
    } finally {
      setDeletingId(null);
    }
  }

  return (
    <Screen title="Сообщество" subtitle="Лента вашего города">
      <div className="community-page">
        <div className="place-toolbar">
          <p className="form-hint">
            {token ? (
              <>
                Публикации и комментарии жителей города <strong>{cityName}</strong> о жизни с
                собакой: к посту можно приложить до 4 фото, к комментарию — до 2. Публикации и
                комментарии появляются в ленте после проверки модератором, доверенные авторы
                публикуют сразу. Личные сообщения и реклама пока не входят в MVP.
              </>
            ) : (
              <>
                Публичная лента сообщества Doghood: публикации и комментарии горожан о жизни с
                собакой после проверки модератором. Выберите город ниже, чтобы читать
                публикации. Создавать посты и комментарии, жаловаться и блокировать авторов
                могут только авторизованные пользователи.
              </>
            )}
          </p>
          <Link
            className="button button--primary"
            href={token ? "/community/new" : "/login"}
          >
            {token ? "Написать пост" : "Войти, чтобы написать"}
          </Link>
        </div>

        {!token ? (
          <PublicCityChooser
            titleId="community-public-city-title"
            title="Город ленты"
            description="Лента сообщества локальная: публикации показываются по выбранному городу. Войдите, чтобы публиковать посты, писать отзывы и отправлять жалобы."
            selectedCity={publicCity}
            onSelect={(nextCity) => {
              setPublicCity(nextCity);
              setNotice(null);
              setActionErrors({});
            }}
          />
        ) : null}

        <section className="card community-entry" aria-labelledby="community-lost-pets-title">
          <div>
            <h2 className="section-title" id="community-lost-pets-title">
              Потеряшки
            </h2>
            <p className="form-hint">
              Пропала или нашлась собака? Объявления с приблизительной зоной живут на
              отдельной доске вашего города.
            </p>
          </div>
          <Link className="button button--secondary" href="/lost-pets">
            Открыть доску объявлений
          </Link>
        </section>

        {notice ? (
          <p className="success-banner" role="status">
            {notice}
          </p>
        ) : null}

        <section className="card community-feed" aria-labelledby="community-feed-title">
          <div>
            <h2 className="section-title" id="community-feed-title">
              Лента города {cityName}
            </h2>
            <p className="form-hint">
              {token
                ? "Персональная лента: сначала новые публикации авторов из ваших подписок, затем рекомендации по городу. Открывайте профиль автора, чтобы подписаться или отписаться. К записям можно прикладывать до 4 фото."
                : "Опубликованные публикации жителей выбранного города. Зарегистрируйтесь, чтобы подписываться на авторов и получать персональную ленту."}
            </p>
          </div>

          {!canLoad ? (
            <StatePanel
              kind="disabled"
              title="Выберите город"
              description="Публичная лента сообщества показывается по выбранному городу. Выберите город в блоке выше."
            />
          ) : null}

          {canLoad && (feedStatus === "idle" || feedStatus === "loading") ? (
            <StatePanel kind="loading" title="Загружаем ленту" description="Подождите немного." />
          ) : null}

          {feedStatus === "error" ? (
            <>
              <StatePanel
                kind="error"
                title="Не удалось загрузить ленту"
                description={feedError ?? "Попробуйте ещё раз."}
              />
              <div className="section-actions">
                <button type="button" className="button button--secondary" onClick={retryFeed}>
                  Повторить
                </button>
              </div>
            </>
          ) : null}

          {feedStatus === "ready" && feedItems.length === 0 ? (
            <StatePanel
              kind="empty"
              title="В ленте пока нет публикаций"
              description="Станьте первым: напишите пост о жизни с собакой в вашем городе — после проверки модератором он появится здесь."
              action={
                token
                  ? { href: "/community/new", label: "Написать первый пост" }
                  : { href: "/login", label: "Войти и написать пост" }
              }
            />
          ) : null}

          {feedStatus === "ready" && feedItems.length > 0 ? (
            <>
              <p className="community-summary" role="status">
                Опубликовано постов: {feedTotal}. Показано: {feedItems.length}.
              </p>
              <div className="post-list">
                {feedItems.map((post) => {
                  const own = isOwnPost(post);
                  const reportOpen = reportOpenId === post.id;
                  const blockOpen = blockOpenId === post.id;
                  const deleting = deletingId === post.id;
                  const postError = actionErrors[post.id];
                  return (
                    <article
                      key={post.id}
                      className="post-card card"
                      aria-label={`Публикация в ленте города ${post.cityName}`}
                    >
                      <div className="post-card__header">
                        <AuthorLink author={post.author} />
                        <div className="post-card__meta">
                          {post.feedSource && post.feedSource !== "CITY" ? (
                            <span className={`badge feed-source feed-source--${post.feedSource.toLowerCase()}`}>
                              {feedSourceLabel(post.feedSource)}
                            </span>
                          ) : null}
                          <span className="post-card__date">
                            {formatPlaceDate(post.publishedAt ?? post.createdAt)}
                          </span>
                          {authToken ? (
                            <PostMenu
                              actions={
                                own
                                  ? [
                                      {
                                        key: "delete",
                                        label: deleting ? "Удаляем…" : "Удалить публикацию",
                                        danger: true,
                                        disabled: deletingId !== null,
                                        onSelect: () => void handleDelete(post.id),
                                      },
                                    ]
                                  : [
                                      {
                                        key: "report",
                                        label: "Пожаловаться",
                                        onSelect: () => {
                                          setBlockOpenId(null);
                                          setReportOpenId(post.id);
                                        },
                                      },
                                      {
                                        key: "block",
                                        label: "Заблокировать автора",
                                        onSelect: () => {
                                          setReportOpenId(null);
                                          setBlockOpenId(post.id);
                                        },
                                      },
                                    ]
                              }
                            />
                          ) : null}
                        </div>
                      </div>
                      <p className="post-card__body">{post.body}</p>
                      <PostPhotoGrid
                        photos={post.photos}
                        ariaLabel={`Фото к публикации в ленте города ${post.cityName}`}
                        altPrefix="Фото к публикации"
                      />
                      <div className="post-engagement">
                        <ReactionBar
                          token={authToken}
                          targetType="COMMUNITY_POST"
                          targetId={post.id}
                          summary={post.reactions}
                        />
                        <CommunityComments
                          token={authToken}
                          postId={post.id}
                          trusted={Boolean(profile?.trustedPublisher)}
                          ownCommentIds={myComments.map((comment) => comment.id)}
                          refreshKey={commentsRefreshKey}
                          onCommentCreated={handleCommentCreated}
                          onAuthorBlocked={handleAuthorBlocked}
                        />
                      </div>
                      {authToken && !own && reportOpen ? (
                        <div className="post-inline-panel">
                          <ReportForm
                            token={authToken}
                            targetType="COMMUNITY_POST"
                            targetId={post.id}
                            open
                            hideTrigger
                            onOpenChange={(open) => setReportOpenId(open ? post.id : null)}
                          />
                        </div>
                      ) : null}
                      {authToken && !own && blockOpen ? (
                        <div className="post-inline-panel">
                          <BlockAuthorAction
                            token={authToken}
                            targetType="COMMUNITY_POST"
                            targetId={post.id}
                            onBlocked={handleAuthorBlocked}
                            open
                            hideTrigger
                            onOpenChange={(open) => setBlockOpenId(open ? post.id : null)}
                          />
                        </div>
                      ) : null}
                      {postError ? (
                        <p className="form-error" role="alert">
                          {postError}
                        </p>
                      ) : null}
                    </article>
                  );
                })}
              </div>
              {feedItems.length < feedTotal ? (
                <div className="post-more">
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
        </section>

        {token ? (
        <section aria-labelledby="community-mine-title">
          <div className="section-header">
            <h2 className="section-title" id="community-mine-title">
              Мои публикации
            </h2>
          </div>
          <p className="form-hint community-mine-hint">
            До одобрения модератором публикация видна только вам. Удалить можно любую свою
            публикацию и любое прикреплённое к ней фото.
          </p>

          {mineStatus === "idle" || mineStatus === "loading" ? (
            <StatePanel
              kind="loading"
              title="Загружаем ваши публикации"
              description="Подождите немного."
            />
          ) : null}

          {mineStatus === "error" ? (
            <>
              <StatePanel
                kind="error"
                title="Не удалось загрузить ваши публикации"
                description={mineError ?? "Попробуйте ещё раз."}
              />
              <div className="section-actions">
                <button type="button" className="button button--secondary" onClick={retryMine}>
                  Повторить
                </button>
              </div>
            </>
          ) : null}

          {mineStatus === "ready" && mine.length === 0 ? (
            <StatePanel
              kind="empty"
              title="Вы ещё не писали в ленту"
              description="Поделитесь новостями о жизни с собакой в вашем городе — публикация появится здесь после отправки на модерацию."
              action={{ href: "/community/new", label: "Создать пост" }}
            />
          ) : null}

          {mineStatus === "ready" && mine.length > 0 ? (
            <div className="post-list">
              {mine.map((post) => {
                const actionError = actionErrors[post.id];
                const deleting = deletingId === post.id;
                const published = post.status === "PUBLISHED";
                return (
                  <article
                    key={post.id}
                    className={
                      published
                        ? "post-card card post-card--mine post-card--published"
                        : "post-card card post-card--mine"
                    }
                    aria-label="Моя публикация в сообществе"
                  >
                    <PostMenu
                      actions={[
                        {
                          key: "delete",
                          label: deleting ? "Удаляем…" : "Удалить публикацию",
                          danger: true,
                          disabled: deletingId !== null,
                          onSelect: () => void handleDelete(post.id),
                        },
                      ]}
                    />
                    {!published ? (
                      <div className="post-card__header">
                        <span className={communityPostStatusBadgeClass(post.status)}>
                          {communityPostStatusLabel(post.status)}
                        </span>
                        <span className="post-card__date">
                          Отправлено {formatPlaceDate(post.createdAt)}
                        </span>
                      </div>
                    ) : null}
                    <p className="post-card__body">{post.body}</p>
                    <PostPhotoGrid
                      photos={post.photos}
                      ariaLabel="Фото вашей публикации"
                      altPrefix="Фото вашей публикации"
                    />
                    {post.photos && post.photos.length > 0 ? (
                      <div className="post-photo-actions" role="group" aria-label="Удаление фото публикации">
                        {post.photos.map((photo, index) => {
                          const photoKey = `${post.id}:${photo.id}`;
                          const photoError = photoErrors[photoKey];
                          return (
                            <div className="post-photo-actions__item" key={photo.id}>
                              <button
                                type="button"
                                className="button button--secondary"
                                onClick={() => handleDeletePhoto(post.id, photo.id)}
                                disabled={deletingPhotoId !== null}
                              >
                                {deletingPhotoId === photo.id
                                  ? "Удаляем фото…"
                                  : `Удалить фото ${index + 1}`}
                              </button>
                              {photoError ? (
                                <p className="form-error" role="alert">
                                  {photoError}
                                </p>
                              ) : null}
                            </div>
                          );
                        })}
                      </div>
                    ) : null}

                    {post.status === "NEEDS_REVIEW" ? (
                      <p className="form-hint">
                        Видно только вам, пока модератор не проверит публикацию.
                      </p>
                    ) : null}
                    {post.status === "REJECTED" ? (
                      <AppealSection
                        token={authToken ?? ""}
                        targetType="COMMUNITY_POST"
                        targetId={post.id}
                        rejectionReason={post.rejectionReason ?? null}
                        rejectionComment={post.rejectionComment ?? null}
                        moderatedAt={post.moderatedAt}
                        appeal={findAppeal("COMMUNITY_POST", post.id)}
                        onAppealCreated={handleAppealCreated}
                      />
                    ) : null}

                    {published ? (
                      <div className="post-engagement">
                        <ReactionBar
                          token={authToken}
                          targetType="COMMUNITY_POST"
                          targetId={post.id}
                          summary={post.reactions}
                        />
                        <CommunityComments
                          token={authToken}
                          postId={post.id}
                          trusted={Boolean(profile?.trustedPublisher)}
                          ownCommentIds={myComments.map((comment) => comment.id)}
                          refreshKey={commentsRefreshKey}
                          onCommentCreated={handleCommentCreated}
                          onAuthorBlocked={handleAuthorBlocked}
                        />
                      </div>
                    ) : null}

                    {actionError ? (
                      <p className="form-error" role="alert">
                        {actionError}
                      </p>
                    ) : null}
                  </article>
                );
              })}
            </div>
          ) : null}
        </section>
        ) : null}

        {token ? (
          <section aria-labelledby="community-comments-mine-title">
            <div className="section-header">
              <h2 className="section-title" id="community-comments-mine-title">
                Мои комментарии
              </h2>
            </div>
            <p className="form-hint community-mine-hint">
              До одобрения модератором комментарий виден только вам. Доверенные авторы
              публикуют комментарии сразу. Удалить можно любой свой комментарий и любое
              прикреплённое к нему фото.
            </p>

            {myCommentsStatus === "idle" || myCommentsStatus === "loading" ? (
              <StatePanel
                kind="loading"
                title="Загружаем ваши комментарии"
                description="Подождите немного."
              />
            ) : null}

            {myCommentsStatus === "error" ? (
              <>
                <StatePanel
                  kind="error"
                  title="Не удалось загрузить ваши комментарии"
                  description={myCommentsError ?? "Попробуйте ещё раз."}
                />
                <div className="section-actions">
                  <button type="button" className="button button--secondary" onClick={retryMyComments}>
                    Повторить
                  </button>
                </div>
              </>
            ) : null}

            {myCommentsStatus === "ready" && myComments.length === 0 ? (
              <StatePanel
                kind="empty"
                title="Вы ещё не комментировали"
                description="Откройте публикацию в ленте города и напишите первый комментарий — он появится здесь."
                action={{ href: "#community-feed-title", label: "К ленте города" }}
              />
            ) : null}

            {myCommentsStatus === "ready" && myComments.length > 0 ? (
              <div className="post-list">
                {myComments.map((comment) => {
                  const commentError = commentActionErrors[comment.id];
                  const deletingComment = deletingCommentId === comment.id;
                  return (
                    <article
                      key={comment.id}
                      className="post-card card post-card--mine"
                      aria-label="Мой комментарий в сообществе"
                    >
                      <div className="post-card__header">
                        <span className={communityPostStatusBadgeClass(comment.status)}>
                          {communityCommentStatusLabel(comment.status)}
                        </span>
                        <span className="post-card__date">
                          Отправлено {formatPlaceDate(comment.createdAt)}
                        </span>
                      </div>
                      <p className="post-card__body">{comment.body}</p>
                      <PostPhotoGrid
                        photos={comment.photos}
                        className="comment-item__photos"
                        ariaLabel="Фото вашего комментария"
                        altPrefix="Фото вашего комментария"
                      />
                      {comment.photos && comment.photos.length > 0 ? (
                        <div
                          className="post-photo-actions"
                          role="group"
                          aria-label="Удаление фото комментария"
                        >
                          {comment.photos.map((photo, index) => {
                            const photoKey = `${comment.id}:${photo.id}`;
                            const photoError = commentPhotoErrors[photoKey];
                            return (
                              <div className="post-photo-actions__item" key={photo.id}>
                                <button
                                  type="button"
                                  className="button button--secondary"
                                  onClick={() =>
                                    void handleDeleteCommentPhoto(comment.id, photo.id)
                                  }
                                  disabled={deletingCommentPhotoId !== null}
                                >
                                  {deletingCommentPhotoId === photo.id
                                    ? "Удаляем фото…"
                                    : `Удалить фото ${index + 1}`}
                                </button>
                                {photoError ? (
                                  <p className="form-error" role="alert">
                                    {photoError}
                                  </p>
                                ) : null}
                              </div>
                            );
                          })}
                        </div>
                      ) : null}

                      {comment.status === "NEEDS_REVIEW" ? (
                        <p className="form-hint">
                          Видно только вам, пока модератор не проверит комментарий.
                        </p>
                      ) : null}
                      {comment.status === "PUBLISHED" ? (
                        <p className="form-hint">
                          Опубликовано в ленте города
                          {comment.publishedAt
                            ? `, ${formatPlaceDate(comment.publishedAt)}`
                            : ""}
                          .
                        </p>
                      ) : null}
                      {comment.status === "REJECTED" ? (
                        <AppealSection
                          token={authToken ?? ""}
                          targetType="COMMUNITY_COMMENT"
                          targetId={comment.id}
                          rejectionReason={comment.rejectionReason ?? null}
                          rejectionComment={comment.rejectionComment ?? null}
                          moderatedAt={comment.moderatedAt}
                          appeal={findAppeal("COMMUNITY_COMMENT", comment.id)}
                          onAppealCreated={handleAppealCreated}
                        />
                      ) : null}

                      {commentError ? (
                        <p className="form-error" role="alert">
                          {commentError}
                        </p>
                      ) : null}

                      <div className="post-card__actions">
                        <button
                          type="button"
                          className="button button--secondary"
                          onClick={() => handleDeleteComment(comment.id)}
                          disabled={deletingCommentId !== null}
                        >
                          {deletingComment ? "Удаляем…" : "Удалить комментарий"}
                        </button>
                      </div>
                    </article>
                  );
                })}
              </div>
            ) : null}
          </section>
        ) : null}
      </div>
    </Screen>
  );
}
