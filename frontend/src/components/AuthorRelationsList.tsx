"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { AuthorLink } from "@/components/AuthorLink";
import { Screen } from "@/components/Screen";
import { StatePanel } from "@/components/StatePanel";
import { api, errorMessage, type AuthorListEntry } from "@/lib/api";

type LoadStatus = "loading" | "ready" | "error";
type RelationsMode = "followers" | "following";

const PAGE_SIZE = 20;

type AuthorRelationsListProps = {
  username: string;
  mode: RelationsMode;
  token: string | null;
};

/**
 * Public followers/following list for an author profile. Guests can browse;
 * authenticated viewers can follow/unfollow listed authors except themselves.
 * Deleted/disabled/blocked profiles are already filtered by the backend.
 */
export function AuthorRelationsList({ username, mode, token }: AuthorRelationsListProps) {
  const isFollowers = mode === "followers";
  const title = isFollowers ? "Подписчики" : "Подписки";
  const profileHref = `/u/${encodeURIComponent(username)}`;
  const loginHref = `/login?next=${encodeURIComponent(`${profileHref}/${mode}`)}`;

  const [items, setItems] = useState<AuthorListEntry[]>([]);
  const [total, setTotal] = useState(0);
  const [status, setStatus] = useState<LoadStatus>("loading");
  const [error, setError] = useState<string | null>(null);
  const [reloadKey, setReloadKey] = useState(0);
  const [loadingMore, setLoadingMore] = useState(false);
  const [loadMoreError, setLoadMoreError] = useState<string | null>(null);

  const [followPending, setFollowPending] = useState<string | null>(null);
  const [followErrors, setFollowErrors] = useState<Record<string, string>>({});
  const [notice, setNotice] = useState<string | null>(null);

  useEffect(() => {
    let cancelled = false;
    const request = isFollowers
      ? api.getProfileFollowers(token, username, { limit: PAGE_SIZE, offset: 0 })
      : api.getProfileFollowing(token, username, { limit: PAGE_SIZE, offset: 0 });
    request
      .then((page) => {
        if (cancelled) return;
        setItems(page.items);
        setTotal(page.total);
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
  }, [isFollowers, token, username, reloadKey]);

  function retry(): void {
    setStatus("loading");
    setError(null);
    setLoadMoreError(null);
    setNotice(null);
    setReloadKey((key) => key + 1);
  }

  async function handleLoadMore(): Promise<void> {
    setLoadingMore(true);
    setLoadMoreError(null);
    try {
      const page = isFollowers
        ? await api.getProfileFollowers(token, username, {
            limit: PAGE_SIZE,
            offset: items.length,
          })
        : await api.getProfileFollowing(token, username, {
            limit: PAGE_SIZE,
            offset: items.length,
          });
      setItems((previous) => [...previous, ...page.items]);
      setTotal(page.total);
    } catch (cause) {
      setLoadMoreError(errorMessage(cause));
    } finally {
      setLoadingMore(false);
    }
  }

  async function handleFollowToggle(entry: AuthorListEntry): Promise<void> {
    if (!token || entry.self || followPending) return;
    const rowUsername = entry.author.username;
    setFollowPending(rowUsername);
    setNotice(null);
    setFollowErrors((previous) => {
      const next = { ...previous };
      delete next[rowUsername];
      return next;
    });
    try {
      const state = entry.following
        ? await api.unfollowProfile(token, rowUsername)
        : await api.followProfile(token, rowUsername);
      setItems((previous) =>
        previous.map((item) =>
          item.author.username === rowUsername
            ? { ...item, following: state.following }
            : item,
        ),
      );
      setNotice(
        state.following
          ? `Вы подписались на @${rowUsername}.`
          : `Вы отписались от @${rowUsername}.`,
      );
    } catch (cause) {
      setFollowErrors((previous) => ({
        ...previous,
        [rowUsername]: errorMessage(cause),
      }));
    } finally {
      setFollowPending(null);
    }
  }

  return (
    <Screen title={title} subtitle={`Публичный профиль @${username}`}>
      <div className="author-relations">
        <div className="author-relations__header">
          <div>
            <h2 className="section-title">
              {isFollowers ? "Подписчики автора" : "Подписки автора"} @{username}
            </h2>
            <p className="form-hint">
              {isFollowers
                ? "Пользователи, которые следят за публикациями этого автора. Скрытые, удалённые и заблокированные профили не показываются."
                : "Авторы, на которых подписан этот пользователь. Скрытые, удалённые и заблокированные профили не показываются."}
            </p>
          </div>
          <Link className="button button--secondary" href={profileHref}>
            К профилю
          </Link>
        </div>

        {notice ? (
          <p className="success-note" role="status">
            {notice}
          </p>
        ) : null}

        {status === "loading" ? (
          <StatePanel
            kind="loading"
            title={isFollowers ? "Загружаем подписчиков" : "Загружаем подписки"}
            description="Подождите немного."
          />
        ) : null}

        {status === "error" ? (
          <>
            <StatePanel
              kind="error"
              title={isFollowers ? "Не удалось загрузить подписчиков" : "Не удалось загрузить подписки"}
              description={error ?? "Попробуйте ещё раз."}
            />
            <div className="section-actions">
              <button type="button" className="button button--secondary" onClick={retry}>
                Повторить
              </button>
            </div>
          </>
        ) : null}

        {status === "ready" && items.length === 0 ? (
          <StatePanel
            kind="empty"
            title={isFollowers ? "Подписчиков пока нет" : "Подписок пока нет"}
            description={
              isFollowers
                ? "Когда пользователи подпишутся на этого автора, они появятся здесь."
                : "Когда автор подпишется на других, они появятся здесь."
            }
            action={{ href: profileHref, label: "Открыть профиль" }}
          />
        ) : null}

        {status === "ready" && items.length > 0 ? (
          <>
            <p className="author-relations__summary" role="status">
              {isFollowers ? "Подписчиков" : "Подписок"}: {total}. Показано: {items.length}.
            </p>
            <ul className="author-relations__list" aria-label={title}>
              {items.map((entry) => {
                const rowUsername = entry.author.username;
                const pending = followPending === rowUsername;
                const rowError = followErrors[rowUsername];
                return (
                  <li key={rowUsername} className="author-relation-row card">
                    <AuthorLink author={entry.author} />
                    <div className="author-relation-row__action">
                      {entry.self ? (
                        <span className="badge badge--muted">Это вы</span>
                      ) : token ? (
                        <button
                          type="button"
                          className={`button ${
                            entry.following ? "button--secondary" : "button--primary"
                          }`}
                          onClick={() => void handleFollowToggle(entry)}
                          disabled={followPending !== null}
                        >
                          {pending
                            ? entry.following
                              ? "Отписываемся…"
                              : "Подписываемся…"
                            : entry.following
                              ? "Отписаться"
                              : "Подписаться"}
                        </button>
                      ) : null}
                      {rowError ? (
                        <p className="form-error author-relation-row__error" role="alert">
                          {rowError}
                        </p>
                      ) : null}
                    </div>
                  </li>
                );
              })}
            </ul>
            {items.length < total ? (
              <div className="author-relations__more">
                {loadMoreError ? (
                  <p className="form-error" role="alert">
                    {loadMoreError}
                  </p>
                ) : null}
                <button
                  type="button"
                  className="button button--secondary"
                  onClick={() => void handleLoadMore()}
                  disabled={loadingMore}
                >
                  {loadingMore ? "Загружаем…" : "Показать ещё"}
                </button>
              </div>
            ) : null}
          </>
        ) : null}

        {!token ? (
          <p className="form-hint author-relations__guest">
            Войдите, чтобы подписываться на авторов и отписываться от них.{" "}
            <Link href={loginHref}>Войти</Link>
          </p>
        ) : null}
      </div>
    </Screen>
  );
}
