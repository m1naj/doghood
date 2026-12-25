"use client";

import Link from "next/link";
import { useEffect, useState, type FormEvent } from "react";
import { api, errorMessage, type CommunityComment } from "@/lib/api";
import { COMMUNITY_AUTHOR_LABEL } from "@/lib/community-format";
import { formatPlaceDate } from "@/lib/place-format";
import { BlockAuthorAction } from "@/components/BlockAuthorAction";
import { ReactionBar } from "@/components/ReactionBar";
import { ReportForm } from "@/components/ReportForm";

type LoadStatus = "idle" | "loading" | "ready" | "error";

const PAGE_SIZE = 10;

type CommunityCommentsProps = {
  token: string | null;
  postId: string;
  trusted: boolean;
  ownCommentIds: string[];
  refreshKey: number;
  onCommentCreated: (comment: CommunityComment) => void;
  onAuthorBlocked: (message: string) => void;
};

export function CommunityComments({
  token,
  postId,
  trusted,
  ownCommentIds,
  refreshKey,
  onCommentCreated,
  onAuthorBlocked,
}: CommunityCommentsProps) {
  const [open, setOpen] = useState(false);
  const [items, setItems] = useState<CommunityComment[]>([]);
  const [total, setTotal] = useState(0);
  const [fetched, setFetched] = useState(0);
  const [status, setStatus] = useState<LoadStatus>("idle");
  const [error, setError] = useState<string | null>(null);
  const [reloadTick, setReloadTick] = useState(0);
  const [loadingMore, setLoadingMore] = useState(false);
  const [loadMoreError, setLoadMoreError] = useState<string | null>(null);

  const [body, setBody] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [formError, setFormError] = useState<string | null>(null);
  const [success, setSuccess] = useState<string | null>(null);

  const listId = `comments-${postId}`;
  const inputId = `comment-input-${postId}`;

  useEffect(() => {
    if (!open) return;
    let cancelled = false;
    api
      .getCommunityComments(token, postId, { limit: PAGE_SIZE, offset: 0 })
      .then((response) => {
        if (cancelled) return;
        setItems(response.items);
        setTotal(response.total);
        setFetched(response.items.length);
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
  }, [open, postId, token, refreshKey, reloadTick]);

  function retry(): void {
    setStatus("loading");
    setError(null);
    setLoadMoreError(null);
    setReloadTick((tick) => tick + 1);
  }

  async function handleLoadMore(): Promise<void> {
    setLoadingMore(true);
    setLoadMoreError(null);
    try {
      const response = await api.getCommunityComments(token, postId, {
        limit: PAGE_SIZE,
        offset: fetched,
      });
      setItems((previous) => [...previous, ...response.items]);
      setTotal(response.total);
      setFetched((previous) => previous + response.items.length);
    } catch (cause) {
      setLoadMoreError(errorMessage(cause));
    } finally {
      setLoadingMore(false);
    }
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>): Promise<void> {
    event.preventDefault();
    if (!token) return;
    const trimmed = body.trim();
    if (!trimmed) {
      setFormError("Напишите текст комментария.");
      return;
    }
    if (trimmed.length > 1000) {
      setFormError("Комментарий не должен превышать 1000 символов.");
      return;
    }
    setSubmitting(true);
    setFormError(null);
    setSuccess(null);
    try {
      const created = await api.createCommunityComment(token, postId, trimmed);
      setBody("");
      onCommentCreated(created);
      if (created.status === "PUBLISHED") {
        if (status === "ready") {
          setItems((previous) => [...previous, created]);
          setTotal((previous) => previous + 1);
          setFetched((previous) => previous + 1);
        } else {
          setReloadTick((tick) => tick + 1);
        }
        setSuccess(
          created.autoPublished
            ? "Комментарий опубликован сразу — вы доверенный автор."
            : "Комментарий опубликован.",
        );
      } else {
        setSuccess("Комментарий отправлен на модерацию. Он появится после проверки.");
      }
    } catch (cause) {
      setFormError(errorMessage(cause));
    } finally {
      setSubmitting(false);
    }
  }

  const canSubmit = Boolean(token) && !submitting && body.trim().length > 0;

  return (
    <div className="comments">
      <div className="post-card__actions">
        <button
          type="button"
          className="button button--secondary"
          aria-expanded={open}
          aria-controls={listId}
          onClick={() => {
            const next = !open;
            setOpen(next);
            setSuccess(null);
            setFormError(null);
            if (next) {
              setStatus("loading");
              setError(null);
              setLoadMoreError(null);
            }
          }}
        >
          {open ? "Скрыть комментарии" : "Комментарии"}
        </button>
      </div>

      {open ? (
        <section className="comments-panel" id={listId} aria-label="Комментарии к публикации">
          {status === "idle" || status === "loading" ? (
            <p className="form-hint comments-status" role="status">
              Загружаем комментарии…
            </p>
          ) : null}

          {status === "error" ? (
            <div className="comments-error">
              <p className="form-error" role="alert">
                {error ?? "Не удалось загрузить комментарии."}
              </p>
              <button type="button" className="button button--secondary" onClick={retry}>
                Повторить
              </button>
            </div>
          ) : null}

          {status === "ready" && items.length === 0 ? (
            <p className="form-hint comments-empty">
              Комментариев пока нет. Напишите первый комментарий.
            </p>
          ) : null}

          {status === "ready" && items.length > 0 ? (
            <>
              <p className="comments-summary" role="status">
                Комментариев: {total}. Показано: {items.length}.
              </p>
              <ul className="comment-list">
                {items.map((comment) => {
                  const own = ownCommentIds.includes(comment.id);
                  return (
                    <li key={comment.id} className="comment-item">
                      <div className="comment-item__header">
                        <span className="badge badge--muted">{COMMUNITY_AUTHOR_LABEL}</span>
                        <span className="comment-item__date">
                          {formatPlaceDate(comment.publishedAt ?? comment.createdAt)}
                        </span>
                      </div>
                      <p className="comment-item__body">{comment.body}</p>
                      <ReactionBar
                        token={token}
                        targetType="COMMUNITY_COMMENT"
                        targetId={comment.id}
                        summary={comment.reactions}
                      />
                      {token && own ? (
                        <p className="form-hint">Это ваш комментарий.</p>
                      ) : null}
                      {token && !own ? (
                        <div className="comment-item__actions">
                          <ReportForm
                            token={token}
                            targetType="COMMUNITY_COMMENT"
                            targetId={comment.id}
                          />
                          <BlockAuthorAction
                            token={token}
                            targetType="COMMUNITY_COMMENT"
                            targetId={comment.id}
                            onBlocked={onAuthorBlocked}
                            confirmText="Скрыть комментарии этого автора? Вы тоже перестанете быть видимы для него в сообществе."
                            successMessage="Автор комментария заблокирован. Его комментарии скрыты из вашей ленты."
                          />
                        </div>
                      ) : null}
                    </li>
                  );
                })}
              </ul>
              {items.length < total ? (
                <div className="comments-more">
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
                    {loadingMore ? "Загружаем…" : "Показать ещё комментарии"}
                  </button>
                </div>
              ) : null}
            </>
          ) : null}

          {token ? (
            <form
              className="comment-form"
              onSubmit={handleSubmit}
              noValidate
              aria-label="Новый комментарий"
            >
              <div className="form-field">
                <label htmlFor={inputId}>Комментарий</label>
                <textarea
                  id={inputId}
                  value={body}
                  maxLength={1000}
                  rows={2}
                  placeholder="Ваш комментарий к публикации"
                  onChange={(event) => {
                    setBody(event.target.value);
                    setFormError(null);
                  }}
                />
                <p className="form-hint">
                  {trusted
                    ? "Вы доверенный автор: комментарий появится сразу."
                    : "Комментарий появится после проверки модератором."}
                </p>
              </div>
              {formError ? (
                <p className="form-error" role="alert">
                  {formError}
                </p>
              ) : null}
              {success ? (
                <p className="success-note" role="status">
                  {success}
                </p>
              ) : null}
              <div className="form-actions">
                <button className="button button--primary" type="submit" disabled={!canSubmit}>
                  {submitting ? "Отправляем…" : "Отправить комментарий"}
                </button>
              </div>
            </form>
          ) : (
            <p className="form-hint comments-guest-hint">
              Войдите, чтобы комментировать. <Link href="/login">Войти</Link>
            </p>
          )}
        </section>
      ) : null}
    </div>
  );
}
