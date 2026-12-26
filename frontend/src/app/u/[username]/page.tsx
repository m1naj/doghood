"use client";

import Link from "next/link";
import { use, useEffect, useState } from "react";
import { AuthorAvatar, authorDisplayName } from "@/components/AuthorLink";
import { PostPhotoGrid } from "@/components/PostPhotoGrid";
import { Screen } from "@/components/Screen";
import { SettingsGearLink } from "@/components/SettingsGearLink";
import { StatePanel } from "@/components/StatePanel";
import {
  ApiError,
  api,
  errorMessage,
  type CommunityPost,
  type PublicAuthorProfile,
} from "@/lib/api";
import { useAuth } from "@/lib/auth-store";
import { formatPlaceDate } from "@/lib/place-format";

type LoadStatus = "loading" | "ready" | "error";
const PAGE_SIZE = 12;

export default function PublicAuthorProfilePage({
  params,
}: {
  params: Promise<{ username: string }>;
}) {
  const { username: rawUsername } = use(params);
  const username = decodeURIComponent(rawUsername);
  const { token } = useAuth();
  return (
    <PublicAuthorProfileView
      key={`${username}:${token ?? "guest"}`}
      username={username}
      token={token}
    />
  );
}

function PublicAuthorProfileView({
  username,
  token,
}: {
  username: string;
  token: string | null;
}) {
  const [profile, setProfile] = useState<PublicAuthorProfile | null>(null);
  const [profileStatus, setProfileStatus] = useState<LoadStatus>("loading");
  const [profileError, setProfileError] = useState<string | null>(null);
  const [profileReloadKey, setProfileReloadKey] = useState(0);

  const [posts, setPosts] = useState<CommunityPost[]>([]);
  const [postsTotal, setPostsTotal] = useState(0);
  const [postsStatus, setPostsStatus] = useState<LoadStatus>("loading");
  const [postsError, setPostsError] = useState<string | null>(null);
  const [postsReloadKey, setPostsReloadKey] = useState(0);
  const [loadingMore, setLoadingMore] = useState(false);
  const [loadMoreError, setLoadMoreError] = useState<string | null>(null);

  const [followPending, setFollowPending] = useState(false);
  const [followError, setFollowError] = useState<string | null>(null);
  const [followNotice, setFollowNotice] = useState<string | null>(null);

  useEffect(() => {
    let cancelled = false;
    api
      .getPublicProfile(token, username)
      .then((result) => {
        if (cancelled) return;
        setProfile(result);
        setProfileStatus("ready");
      })
      .catch((cause: unknown) => {
        if (cancelled) return;
        setProfileError(errorMessage(cause));
        setProfileStatus("error");
      });
    return () => {
      cancelled = true;
    };
  }, [token, username, profileReloadKey]);

  useEffect(() => {
    let cancelled = false;
    api
      .getProfilePosts(token, username, { limit: PAGE_SIZE, offset: 0 })
      .then((response) => {
        if (cancelled) return;
        setPosts(response.items);
        setPostsTotal(response.total);
        setPostsStatus("ready");
      })
      .catch((cause: unknown) => {
        if (cancelled) return;
        setPostsError(errorMessage(cause));
        setPostsStatus("error");
      });
    return () => {
      cancelled = true;
    };
  }, [token, username, postsReloadKey]);

  async function handleLoadMore(): Promise<void> {
    if (!profile) return;
    setLoadingMore(true);
    setLoadMoreError(null);
    try {
      const response = await api.getProfilePosts(token, username, {
        limit: PAGE_SIZE,
        offset: posts.length,
      });
      setPosts((previous) => [...previous, ...response.items]);
      setPostsTotal(response.total);
    } catch (cause) {
      setLoadMoreError(errorMessage(cause));
    } finally {
      setLoadingMore(false);
    }
  }

  async function handleFollowToggle(): Promise<void> {
    if (!token || !profile || followPending) return;
    setFollowPending(true);
    setFollowError(null);
    setFollowNotice(null);
    try {
      const state = profile.following
        ? await api.unfollowProfile(token, profile.username)
        : await api.followProfile(token, profile.username);
      setProfile({
        ...profile,
        following: state.following,
        followersCount: state.followersCount,
        followingCount: state.followingCount,
      });
      setFollowNotice(
        state.following
          ? `Вы подписались на @${profile.username}. Публикации автора появятся в разделе «Подписки» вашей ленты.`
          : `Вы отписались от @${profile.username}.`,
      );
    } catch (cause) {
      setFollowError(errorMessage(cause));
      if (cause instanceof ApiError && cause.code === "profile_not_found") {
        setProfileStatus("error");
        setProfileError(errorMessage(cause));
      }
    } finally {
      setFollowPending(false);
    }
  }

  if (profileStatus === "loading") {
    return (
      <Screen title="Профиль автора" subtitle="Публикации и подписки сообщества">
        <StatePanel kind="loading" title="Загружаем профиль" description="Подождите немного." />
      </Screen>
    );
  }

  if (profileStatus === "error" || !profile) {
    return (
      <Screen title="Профиль автора" subtitle="Публикации и подписки сообщества">
        <StatePanel
          kind="error"
          title="Профиль недоступен"
          description={profileError ?? "Профиль не найден или недоступен."}
          action={{ href: "/community", label: "К ленте сообщества" }}
        />
        <div className="section-actions">
          <button
            type="button"
            className="button button--secondary"
            onClick={() => {
              setProfileStatus("loading");
              setProfileError(null);
              setProfile(null);
              setFollowError(null);
              setFollowNotice(null);
              setProfileReloadKey((key) => key + 1);
            }}
          >
            Повторить
          </button>
        </div>
      </Screen>
    );
  }

  const displayName = authorDisplayName({
    username: profile.username,
    displayName: profile.displayName,
    avatarUrl: profile.avatar?.downloadUrl ?? null,
    avatarUrlExpiresAt: profile.avatar?.downloadUrlExpiresAt ?? null,
    trustedPublisher: profile.trustedPublisher,
  });
  const authorSummary = {
    username: profile.username,
    displayName: profile.displayName,
    avatarUrl: profile.avatar?.downloadUrl ?? null,
    avatarUrlExpiresAt: profile.avatar?.downloadUrlExpiresAt ?? null,
    trustedPublisher: profile.trustedPublisher,
  };
  const loginHref = `/login?next=${encodeURIComponent(`/u/${profile.username}`)}`;

  return (
    <Screen
      title={displayName}
      subtitle="Публичный профиль автора"
      action={profile.self ? <SettingsGearLink /> : undefined}
    >
      <div className="author-profile-page">
        <section className="author-profile card" aria-label="Профиль автора">
          <div className="author-profile__top">
            <AuthorAvatar author={authorSummary} size="large" />
            <div className="author-profile__identity">
              <p className="author-profile__handle">@{profile.username}</p>
              <div className="author-profile__badges">
                {profile.trustedPublisher ? (
                  <span className="badge badge--trusted">Доверенный автор</span>
                ) : (
                  <span className="badge badge--muted">Автор сообщества</span>
                )}
                {profile.self ? <span className="badge badge--muted">Это вы</span> : null}
              </div>
            </div>
          </div>

          {profile.bio ? <p className="author-profile__bio">{profile.bio}</p> : null}

          <dl className="author-profile__stats">
            <div>
              <dt>Публикаций</dt>
              <dd>{profile.postsCount}</dd>
            </div>
            <div>
              <dt>Подписчиков</dt>
              <dd>
                <Link
                  href={`/u/${encodeURIComponent(profile.username)}/followers`}
                  aria-label={`Подписчики: ${profile.followersCount}`}
                >
                  {profile.followersCount}
                </Link>
              </dd>
            </div>
            <div>
              <dt>Подписок</dt>
              <dd>
                <Link
                  href={`/u/${encodeURIComponent(profile.username)}/following`}
                  aria-label={`Подписки: ${profile.followingCount}`}
                >
                  {profile.followingCount}
                </Link>
              </dd>
            </div>
          </dl>

          <div className="author-profile__actions">
            {profile.self ? (
              <Link className="button button--secondary" href="/profile">
                Редактировать профиль
              </Link>
            ) : token ? (
              <button
                type="button"
                className={`button ${profile.following ? "button--secondary" : "button--primary"}`}
                onClick={handleFollowToggle}
                disabled={followPending}
              >
                {followPending
                  ? profile.following
                    ? "Отписываемся…"
                    : "Подписываемся…"
                  : profile.following
                    ? "Отписаться"
                    : "Подписаться"}
              </button>
            ) : (
              <Link className="button button--primary" href={loginHref}>
                Войти, чтобы подписаться
              </Link>
            )}
            <Link className="button button--secondary" href="/community">
              В ленту сообщества
            </Link>
          </div>

          {followError ? (
            <p className="form-error" role="alert">
              {followError}
            </p>
          ) : null}
          {followNotice ? (
            <p className="success-banner" role="status">
              {followNotice}
            </p>
          ) : null}
        </section>

        <section className="author-profile__posts" aria-labelledby="author-profile-posts-title">
          <div className="section-header">
            <h2 className="section-title" id="author-profile-posts-title">
              Публикации
            </h2>
          </div>
          <p className="form-hint">
            В публичном профиле видны только опубликованные посты сообщества. Посты на
            модерации и отклонённые записи остаются приватными для их автора.
          </p>

          {postsStatus === "loading" ? (
            <StatePanel kind="loading" title="Загружаем публикации" description="Подождите немного." />
          ) : null}

          {postsStatus === "error" ? (
            <>
              <StatePanel
                kind="error"
                title="Не удалось загрузить публикации"
                description={postsError ?? "Попробуйте ещё раз."}
              />
              <div className="section-actions">
                <button
                  type="button"
                  className="button button--secondary"
                  onClick={() => {
                    setPostsStatus("loading");
                    setPostsError(null);
                    setLoadMoreError(null);
                    setPosts([]);
                    setPostsReloadKey((key) => key + 1);
                  }}
                >
                  Повторить
                </button>
              </div>
            </>
          ) : null}

          {postsStatus === "ready" && posts.length === 0 ? (
            <StatePanel
              kind="empty"
              title="Публикаций пока нет"
              description="Автор ещё не опубликовал записи в ленте сообщества."
            />
          ) : null}

          {postsStatus === "ready" && posts.length > 0 ? (
            <>
              <p className="community-summary" role="status">
                Опубликовано постов: {postsTotal}. Показано: {posts.length}.
              </p>
              <div className="profile-post-grid">
                {posts.map((post) => (
                  <article
                    key={post.id}
                    className="post-card card profile-post-card"
                    aria-label="Публикация автора в профиле"
                  >
                    <div className="post-card__header">
                      <span className="post-card__date">
                        {formatPlaceDate(post.publishedAt ?? post.createdAt)}
                      </span>
                      <span className="badge badge--muted">{post.cityName}</span>
                    </div>
                    <PostPhotoGrid
                      photos={post.photos}
                      ariaLabel="Фото публикации в профиле"
                      altPrefix="Фото публикации в профиле"
                    />
                    <p className="post-card__body">{post.body}</p>
                  </article>
                ))}
              </div>
              {posts.length < postsTotal ? (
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
      </div>
    </Screen>
  );
}
