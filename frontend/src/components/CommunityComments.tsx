"use client";

import Link from "next/link";
import { useEffect, useRef, useState, type FormEvent } from "react";
import { api, errorMessage, type Attachment, type CommunityComment } from "@/lib/api";
import { formatPlaceDate } from "@/lib/place-format";
import { AuthorLink } from "@/components/AuthorLink";
import { BlockAuthorAction } from "@/components/BlockAuthorAction";
import { PostPhotoGrid } from "@/components/PostPhotoGrid";
import { ReactionBar } from "@/components/ReactionBar";
import { ReportForm } from "@/components/ReportForm";

type LoadStatus = "idle" | "loading" | "ready" | "error";

const PAGE_SIZE = 10;
const MAX_PHOTOS = 2;
const MAX_PHOTO_BYTES = 10 * 1024 * 1024;

type PhotoFailure = {
  name: string;
  message: string;
};

type PhotoProgress = {
  planned: number;
  uploaded: number;
  failures: PhotoFailure[];
  failedFiles: File[];
};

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
  const [selectedPhotos, setSelectedPhotos] = useState<File[]>([]);
  const [photoInputError, setPhotoInputError] = useState<string | null>(null);
  const [photoUploading, setPhotoUploading] = useState(false);
  const [photoProgress, setPhotoProgress] = useState<PhotoProgress | null>(null);
  const [createdComment, setCreatedComment] = useState<CommunityComment | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [formError, setFormError] = useState<string | null>(null);
  const [success, setSuccess] = useState<string | null>(null);
  const photoInputRef = useRef<HTMLInputElement>(null);

  const listId = `comments-${postId}`;
  const inputId = `comment-input-${postId}`;
  const photoInputId = `comment-photos-${postId}`;
  const busy = submitting || photoUploading;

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

  function clearPhotoInput(): void {
    setSelectedPhotos([]);
    setPhotoInputError(null);
    if (photoInputRef.current) photoInputRef.current.value = "";
  }

  function handlePhotoFiles(files: FileList | null): void {
    const list = Array.from(files ?? []);
    setPhotoInputError(null);
    if (list.length === 0) {
      setSelectedPhotos([]);
      return;
    }
    if (list.length > MAX_PHOTOS) {
      clearPhotoInput();
      setPhotoInputError("К комментарию можно приложить не больше 2 фото.");
      return;
    }
    const oversized = list.find((file) => file.size > MAX_PHOTO_BYTES);
    if (oversized) {
      clearPhotoInput();
      setPhotoInputError(`Фото «${oversized.name}» больше 10 МБ. Выберите файл меньше.`);
      return;
    }
    setSelectedPhotos(list);
  }

  async function uploadCommentPhotos(
    comment: CommunityComment,
    files: File[],
    alreadyUploaded: number,
  ): Promise<void> {
    if (!token || files.length === 0) return;
    const planned = alreadyUploaded + files.length;
    setPhotoUploading(true);
    setPhotoProgress({
      planned,
      uploaded: alreadyUploaded,
      failures: [],
      failedFiles: [],
    });
    const failedFiles: File[] = [];
    const failures: PhotoFailure[] = [];
    let current = comment;
    let uploaded = alreadyUploaded;
    try {
      for (const file of files) {
        try {
          const photo: Attachment = await api.uploadCommunityCommentPhoto(
            token,
            comment.id,
            file,
          );
          current = { ...current, photos: [...(current.photos ?? []), photo] };
          uploaded += 1;
          setCreatedComment(current);
          setPhotoProgress({ planned, uploaded, failures: [], failedFiles: [] });
          onCommentCreated(current);
          setItems((previous) =>
            previous.map((item) => (item.id === current.id ? current : item)),
          );
        } catch (cause) {
          failedFiles.push(file);
          failures.push({ name: file.name, message: errorMessage(cause) });
        }
      }
      setPhotoProgress({ planned, uploaded, failures, failedFiles });
    } finally {
      setPhotoUploading(false);
    }
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>): Promise<void> {
    event.preventDefault();
    if (!token || busy) return;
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
    setPhotoInputError(null);
    const filesToUpload = selectedPhotos;
    try {
      const created = await api.createCommunityComment(token, postId, trimmed);
      setBody("");
      setSelectedPhotos([]);
      setPhotoProgress(null);
      setCreatedComment(created);
      if (photoInputRef.current) photoInputRef.current.value = "";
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
      if (filesToUpload.length > 0) {
        await uploadCommentPhotos(created, filesToUpload, 0);
      }
    } catch (cause) {
      setFormError(errorMessage(cause));
    } finally {
      setSubmitting(false);
    }
  }

  async function handleRetryPhotos(): Promise<void> {
    if (!createdComment || !photoProgress || photoProgress.failedFiles.length === 0) return;
    if (busy) return;
    await uploadCommentPhotos(
      createdComment,
      photoProgress.failedFiles,
      photoProgress.uploaded,
    );
  }

  const canSubmit =
    Boolean(token) && !busy && body.trim().length > 0;

  return (
    <div className="comments">
      <div className="post-card__actions">
        <button
          type="button"
          className={open ? "post-icon-button post-icon-button--active" : "post-icon-button"}
          aria-label={open ? "Скрыть комментарии" : "Комментарии"}
          title={open ? "Скрыть комментарии" : "Комментарии"}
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
          <svg
            viewBox="0 0 24 24"
            width="20"
            height="20"
            fill="none"
            stroke="currentColor"
            strokeWidth="1.9"
            strokeLinecap="round"
            strokeLinejoin="round"
            aria-hidden="true"
          >
            <path d="M20.5 11.5a8.2 8.2 0 0 1-8.5 8.2 9 9 0 0 1-3.4-.7L3.5 20.5l1.3-4.3a7.8 7.8 0 0 1-1.3-4.7A8.2 8.2 0 0 1 12 3.3a8.2 8.2 0 0 1 8.5 8.2Z" />
          </svg>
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
                        <AuthorLink author={comment.author} compact />
                        <span className="comment-item__date">
                          {formatPlaceDate(comment.publishedAt ?? comment.createdAt)}
                        </span>
                      </div>
                      <p className="comment-item__body">{comment.body}</p>
                      <PostPhotoGrid
                        photos={comment.photos}
                        className="comment-item__photos"
                        ariaLabel="Фото комментария"
                        altPrefix="Фото комментария"
                      />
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
              <div className="form-field">
                <label htmlFor={photoInputId}>Фото к комментарию (необязательно, до 2)</label>
                <input
                  ref={photoInputRef}
                  id={photoInputId}
                  type="file"
                  accept="image/jpeg,image/png,image/webp"
                  multiple
                  disabled={busy}
                  onChange={(event) => handlePhotoFiles(event.target.files)}
                />
                <p className="form-hint">
                  JPEG, PNG или WebP, до 2 файлов и не больше 10 МБ каждый. Сервер проверит
                  файлы антивирусом и удалит EXIF/GPS и комментарии перед приватным хранением.
                  {selectedPhotos.length > 0 ? ` Выбрано: ${selectedPhotos.length}.` : ""}
                </p>
                {selectedPhotos.length > 0 ? (
                  <ul className="post-photo-files" aria-label="Выбранные фото к комментарию">
                    {selectedPhotos.map((file, index) => (
                      <li key={`${file.name}-${index}`}>
                        {file.name} · {(file.size / (1024 * 1024)).toFixed(2)} МБ
                      </li>
                    ))}
                  </ul>
                ) : null}
                {photoInputError ? (
                  <p className="form-error" role="alert">
                    {photoInputError}
                  </p>
                ) : null}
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
              {photoProgress ? (
                <div className="post-photo-status" role="status">
                  {photoUploading ? (
                    <p className="form-hint">
                      Загружаем фото к комментарию: {photoProgress.uploaded} из{" "}
                      {photoProgress.planned}…
                    </p>
                  ) : null}
                  {!photoUploading &&
                  photoProgress.planned > 0 &&
                  photoProgress.failures.length === 0 ? (
                    <p className="success-note">
                      Фото к комментарию загружено: {photoProgress.uploaded} из{" "}
                      {photoProgress.planned}.
                    </p>
                  ) : null}
                  {!photoUploading && photoProgress.failures.length > 0 ? (
                    <>
                      <p className="form-error" role="alert">
                        Не удалось загрузить фото: {photoProgress.failures.length} из{" "}
                        {photoProgress.planned}. Комментарий уже создан — можно повторить
                        загрузку.
                      </p>
                      <ul className="post-photo-failures">
                        {photoProgress.failures.map((failure, index) => (
                          <li key={`${failure.name}-${index}`}>
                            {failure.name}: {failure.message}
                          </li>
                        ))}
                      </ul>
                      <button
                        type="button"
                        className="button button--secondary"
                        onClick={() => void handleRetryPhotos()}
                        disabled={busy}
                      >
                        {photoUploading ? "Загружаем…" : "Повторить загрузку фото"}
                      </button>
                    </>
                  ) : null}
                </div>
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
