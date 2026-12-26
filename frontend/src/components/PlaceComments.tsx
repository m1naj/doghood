"use client";

import Link from "next/link";
import { useEffect, useState, type FormEvent } from "react";
import { AppealSection } from "@/components/AppealSection";
import { AuthorLink } from "@/components/AuthorLink";
import { BlockAuthorAction } from "@/components/BlockAuthorAction";
import { ReportForm } from "@/components/ReportForm";
import {
  api,
  errorMessage,
  type Appeal,
  type PlaceComment,
} from "@/lib/api";
import { useAuth } from "@/lib/auth-store";
import {
  communityCommentStatusLabel,
  communityPostStatusBadgeClass,
} from "@/lib/community-format";
import { formatPlaceDate } from "@/lib/place-format";

type LoadStatus = "idle" | "loading" | "ready" | "error";

const PAGE_SIZE = 10;

/**
 * Place comments section: public newest-first list with block-aware filtering,
 * a moderation-aware form (trusted authors publish immediately), own comments
 * with statuses/appeals/delete, and report/block actions for other authors.
 * Comments never affect the place rating.
 */
export function PlaceComments({ placeId }: { placeId: string }) {
  const { token, profile } = useAuth();
  const trusted = Boolean(profile?.trustedPublisher);
  const inputId = `place-comment-input-${placeId}`;

  const [items, setItems] = useState<PlaceComment[]>([]);
  const [total, setTotal] = useState(0);
  const [fetched, setFetched] = useState(0);
  const [status, setStatus] = useState<LoadStatus>("loading");
  const [loadError, setLoadError] = useState<string | null>(null);
  const [reloadKey, setReloadKey] = useState(0);
  const [loadingMore, setLoadingMore] = useState(false);
  const [loadMoreError, setLoadMoreError] = useState<string | null>(null);

  const [ownComments, setOwnComments] = useState<PlaceComment[]>([]);
  const [ownStatus, setOwnStatus] = useState<LoadStatus>(token ? "loading" : "idle");
  const [ownError, setOwnError] = useState<string | null>(null);
  const [ownReloadKey, setOwnReloadKey] = useState(0);
  const [deletingId, setDeletingId] = useState<string | null>(null);
  const [actionErrors, setActionErrors] = useState<Record<string, string>>({});

  const [appeals, setAppeals] = useState<Appeal[]>([]);
  const [body, setBody] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [formError, setFormError] = useState<string | null>(null);
  const [success, setSuccess] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  useEffect(() => {
    let cancelled = false;
    api
      .getPlaceComments(token, placeId, PAGE_SIZE, 0)
      .then((page) => {
        if (cancelled) return;
        setItems(page.items);
        setTotal(page.total);
        setFetched(page.items.length);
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
  }, [token, placeId, reloadKey]);

  useEffect(() => {
    if (!token) return;
    let cancelled = false;
    api
      .getMyPlaceComments(token, placeId)
      .then((list) => {
        if (cancelled) return;
        setOwnComments(list);
        setOwnStatus("ready");
      })
      .catch((cause: unknown) => {
        if (cancelled) return;
        setOwnError(errorMessage(cause));
        setOwnStatus("error");
      });
    return () => {
      cancelled = true;
    };
  }, [token, placeId, ownReloadKey]);

  useEffect(() => {
    if (!token) return;
    let cancelled = false;
    api
      .getMyAppeals(token)
      .then((list) => {
        if (!cancelled) setAppeals(list);
      })
      .catch(() => undefined);
    return () => {
      cancelled = true;
    };
  }, [token]);

  function retryLoad(): void {
    setStatus("loading");
    setLoadError(null);
    setLoadMoreError(null);
    setReloadKey((key) => key + 1);
  }

  function retryOwn(): void {
    setOwnStatus("loading");
    setOwnError(null);
    setOwnReloadKey((key) => key + 1);
  }

  async function handleLoadMore(): Promise<void> {
    setLoadingMore(true);
    setLoadMoreError(null);
    try {
      const page = await api.getPlaceComments(token, placeId, PAGE_SIZE, fetched);
      setItems((previous) => [...previous, ...page.items]);
      setTotal(page.total);
      setFetched((previous) => previous + page.items.length);
    } catch (cause) {
      setLoadMoreError(errorMessage(cause));
    } finally {
      setLoadingMore(false);
    }
  }

  function handleAppealCreated(appeal: Appeal): void {
    setAppeals((previous) => [
      appeal,
      ...previous.filter(
        (item) =>
          item.id !== appeal.id &&
          !(item.targetType === appeal.targetType && item.targetId === appeal.targetId),
      ),
    ]);
  }

  function handleAuthorBlocked(message: string): void {
    setNotice(message);
    retryLoad();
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
      const created = await api.createPlaceComment(token, placeId, trimmed);
      setBody("");
      setOwnComments((previous) => [created, ...previous.filter((item) => item.id !== created.id)]);
      setOwnStatus("ready");
      setOwnError(null);
      if (created.moderationStatus === "PUBLISHED") {
        if (status === "ready") {
          setItems((previous) => [created, ...previous.filter((item) => item.id !== created.id)]);
          setTotal((previous) => previous + 1);
          setFetched((previous) => previous + 1);
        } else {
          setStatus("loading");
          setLoadError(null);
          setReloadKey((key) => key + 1);
        }
        setSuccess(
          created.autoPublished
            ? "Комментарий опубликован сразу — вы доверенный автор."
            : "Комментарий опубликован.",
        );
      } else {
        setSuccess("Комментарий отправлен на модерацию. Он появится в списке после проверки.");
      }
    } catch (cause) {
      setFormError(errorMessage(cause));
    } finally {
      setSubmitting(false);
    }
  }

  async function handleDelete(commentId: string): Promise<void> {
    if (!token) return;
    setDeletingId(commentId);
    setNotice(null);
    setActionErrors((previous) => {
      const next = { ...previous };
      delete next[commentId];
      return next;
    });
    try {
      await api.deletePlaceComment(token, commentId);
      setOwnComments((previous) => previous.filter((item) => item.id !== commentId));
      const wasPublic = items.some((item) => item.id === commentId);
      if (wasPublic) {
        const remaining = items.filter((item) => item.id !== commentId);
        const nextTotal = Math.max(0, total - 1);
        setItems(remaining);
        setTotal(nextTotal);
        setFetched((previous) => Math.max(0, previous - 1));
        if (remaining.length === 0 && nextTotal > 0) {
          setStatus("loading");
          setLoadError(null);
          setReloadKey((key) => key + 1);
        }
      }
      setNotice("Комментарий удалён.");
    } catch (cause) {
      setActionErrors((previous) => ({ ...previous, [commentId]: errorMessage(cause) }));
    } finally {
      setDeletingId(null);
    }
  }

  const ownIds = new Set(ownComments.map((comment) => comment.id));
  const canSubmit = Boolean(token) && !submitting && body.trim().length > 0;

  return (
    <section className="place-detail__section card place-comments" aria-labelledby="place-comments-title">
      <div>
        <h2 className="section-title" id="place-comments-title">
          Комментарии к месту
        </h2>
        <p className="form-hint">
          Короткие заметки и вопросы о месте. Комментарии не влияют на рейтинг. Публичные
          комментарии видны без входа; чтобы оставить комментарий, войдите в аккаунт.
        </p>
      </div>

      {notice ? (
        <p className="success-banner" role="status">
          {notice}
        </p>
      ) : null}

      {status === "idle" || status === "loading" ? (
        <p className="form-hint comments-status" role="status">
          Загружаем комментарии…
        </p>
      ) : null}

      {status === "error" ? (
        <div className="comments-error">
          <p className="form-error" role="alert">
            {loadError ?? "Не удалось загрузить комментарии."}
          </p>
          <button type="button" className="button button--secondary" onClick={retryLoad}>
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
              const own = ownIds.has(comment.id);
              return (
                <li key={comment.id} className="comment-item">
                  <div className="comment-item__header">
                    <AuthorLink author={comment.author} compact />
                    <span className="comment-item__date">
                      {formatPlaceDate(comment.publishedAt ?? comment.createdAt)}
                    </span>
                  </div>
                  <p className="comment-item__body">{comment.body}</p>
                  {token && own ? <p className="form-hint">Это ваш комментарий.</p> : null}
                  {token && !own ? (
                    <div className="comment-item__actions">
                      <ReportForm
                        token={token}
                        targetType="PLACE_COMMENT"
                        targetId={comment.id}
                      />
                      <BlockAuthorAction
                        token={token}
                        targetType="PLACE_COMMENT"
                        targetId={comment.id}
                        onBlocked={handleAuthorBlocked}
                        confirmText="Скрыть комментарии этого автора? Вы тоже перестанете быть видимы для него в сообществе."
                        successMessage="Автор комментария заблокирован. Его комментарии скрыты."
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
          aria-label="Новый комментарий к месту"
        >
          <div className="form-field">
            <label htmlFor={inputId}>Комментарий</label>
            <textarea
              id={inputId}
              value={body}
              maxLength={1000}
              rows={2}
              placeholder="Ваш комментарий о месте"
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

      {token ? (
        <div className="place-comments__mine">
          <h3 className="place-detail__subtitle">Мои комментарии к месту</h3>
          {ownStatus === "loading" ? (
            <p className="form-hint comments-status" role="status">
              Загружаем ваши комментарии…
            </p>
          ) : null}
          {ownStatus === "error" ? (
            <div className="comments-error">
              <p className="form-error" role="alert">
                {ownError ?? "Не удалось загрузить ваши комментарии."}
              </p>
              <button type="button" className="button button--secondary" onClick={retryOwn}>
                Повторить
              </button>
            </div>
          ) : null}
          {ownStatus === "ready" && ownComments.length === 0 ? (
            <p className="form-hint">Вы ещё не комментировали это место.</p>
          ) : null}
          {ownStatus === "ready" && ownComments.length > 0 ? (
            <div className="post-list">
              {ownComments.map((comment) => {
                const commentError = actionErrors[comment.id];
                const deleting = deletingId === comment.id;
                const appeal =
                  appeals.find(
                    (item) =>
                      item.targetType === "PLACE_COMMENT" && item.targetId === comment.id,
                  ) ?? null;
                return (
                  <article
                    key={comment.id}
                    className="post-card card post-card--mine"
                    aria-label="Мой комментарий к месту"
                  >
                    <div className="post-card__header">
                      <span className={communityPostStatusBadgeClass(comment.moderationStatus)}>
                        {communityCommentStatusLabel(comment.moderationStatus)}
                      </span>
                      <span className="post-card__date">
                        Отправлено {formatPlaceDate(comment.createdAt)}
                      </span>
                    </div>
                    <p className="post-card__body">{comment.body}</p>
                    {comment.moderationStatus === "NEEDS_REVIEW" ? (
                      <p className="form-hint">
                        Видно только вам, пока модератор не проверит комментарий.
                      </p>
                    ) : null}
                    {comment.moderationStatus === "PUBLISHED" ? (
                      <p className="form-hint">
                        Опубликовано
                        {comment.publishedAt
                          ? `, ${formatPlaceDate(comment.publishedAt)}`
                          : ""}
                        .
                      </p>
                    ) : null}
                    {comment.moderationStatus === "REJECTED" ? (
                      <AppealSection
                        token={token}
                        targetType="PLACE_COMMENT"
                        targetId={comment.id}
                        rejectionReason={comment.rejectionReason ?? null}
                        rejectionComment={comment.rejectionComment ?? null}
                        moderatedAt={comment.moderatedAt}
                        appeal={appeal}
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
                        onClick={() => handleDelete(comment.id)}
                        disabled={deletingId !== null}
                      >
                        {deleting ? "Удаляем…" : "Удалить комментарий"}
                      </button>
                    </div>
                  </article>
                );
              })}
            </div>
          ) : null}
        </div>
      ) : null}
    </section>
  );
}
