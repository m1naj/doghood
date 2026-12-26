"use client";

import Link from "next/link";
import { useEffect, useRef, useState } from "react";
import { AppealSection } from "@/components/AppealSection";
import { PostPhotoGrid } from "@/components/PostPhotoGrid";
import {
  api,
  errorMessage,
  type Appeal,
  type PlacePhoto,
  type PlacePhotoStatus,
} from "@/lib/api";
import { useAuth } from "@/lib/auth-store";
import { formatPlaceDate } from "@/lib/place-format";

type LoadStatus = "idle" | "loading" | "ready" | "error";
const MAX_PHOTO_BYTES = 10 * 1024 * 1024;

function photoStatusLabel(status: PlacePhotoStatus): string {
  if (status === "PUBLISHED") return "Опубликовано";
  if (status === "REJECTED") return "Отклонено";
  return "На модерации";
}

function photoStatusBadgeClass(status: PlacePhotoStatus): string {
  if (status === "PUBLISHED") return "badge";
  if (status === "REJECTED") return "badge badge--danger";
  return "badge badge--warn";
}

/**
 * Place photo gallery: public published photos (signed URLs), plus for the
 * authenticated owner an upload picker and own photo statuses/appeals/delete.
 * Every uploaded photo starts on moderation; rejected photos stay visible only
 * to their author until deleted or overturned on appeal.
 */
export function PlacePhotos({ placeId }: { placeId: string }) {
  const { token } = useAuth();
  const uploadInputId = `place-photo-upload-${placeId}`;
  const fileInputRef = useRef<HTMLInputElement>(null);

  const [photos, setPhotos] = useState<PlacePhoto[]>([]);
  const [photosTotal, setPhotosTotal] = useState(0);
  const [photosStatus, setPhotosStatus] = useState<LoadStatus>("loading");
  const [photosError, setPhotosError] = useState<string | null>(null);
  const [photosReloadKey, setPhotosReloadKey] = useState(0);

  const [mine, setMine] = useState<PlacePhoto[]>([]);
  const [mineStatus, setMineStatus] = useState<LoadStatus>(token ? "loading" : "idle");
  const [mineError, setMineError] = useState<string | null>(null);
  const [mineReloadKey, setMineReloadKey] = useState(0);

  const [appeals, setAppeals] = useState<Appeal[]>([]);
  const [notice, setNotice] = useState<string | null>(null);
  const [uploading, setUploading] = useState(false);
  const [uploadError, setUploadError] = useState<string | null>(null);
  const [deletingId, setDeletingId] = useState<string | null>(null);
  const [actionErrors, setActionErrors] = useState<Record<string, string>>({});

  useEffect(() => {
    let cancelled = false;
    api
      .getPlacePhotos(token, placeId, 12, 0)
      .then((page) => {
        if (cancelled) return;
        setPhotos(page.items);
        setPhotosTotal(page.total);
        setPhotosStatus("ready");
      })
      .catch((cause: unknown) => {
        if (cancelled) return;
        setPhotosError(errorMessage(cause));
        setPhotosStatus("error");
      });
    return () => {
      cancelled = true;
    };
  }, [token, placeId, photosReloadKey]);

  useEffect(() => {
    if (!token) return;
    let cancelled = false;
    api
      .getMyPlacePhotos(token, placeId)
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
  }, [token, placeId, mineReloadKey]);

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

  function retryPhotos(): void {
    setPhotosStatus("loading");
    setPhotosError(null);
    setPhotosReloadKey((key) => key + 1);
  }

  function retryMine(): void {
    setMineStatus("loading");
    setMineError(null);
    setMineReloadKey((key) => key + 1);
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

  async function handleUpload(file: File | null): Promise<void> {
    if (!token || !file || uploading) return;
    setUploadError(null);
    setNotice(null);
    if (file.size > MAX_PHOTO_BYTES) {
      setUploadError("Фото больше 10 МБ. Выберите файл меньше.");
      if (fileInputRef.current) fileInputRef.current.value = "";
      return;
    }
    setUploading(true);
    try {
      const photo = await api.uploadPlacePhoto(token, placeId, file);
      setMine((previous) => [photo, ...previous.filter((item) => item.id !== photo.id)]);
      setMineStatus("ready");
      setNotice("Фото отправлено на модерацию. После проверки оно появится на карточке места.");
    } catch (cause) {
      setUploadError(errorMessage(cause));
    } finally {
      setUploading(false);
      if (fileInputRef.current) fileInputRef.current.value = "";
    }
  }

  async function handleDelete(photoId: string): Promise<void> {
    if (!token) return;
    setDeletingId(photoId);
    setNotice(null);
    setActionErrors((previous) => {
      const next = { ...previous };
      delete next[photoId];
      return next;
    });
    try {
      await api.deletePlacePhoto(token, placeId, photoId);
      const wasPublic = photos.some((photo) => photo.id === photoId);
      setMine((previous) => previous.filter((photo) => photo.id !== photoId));
      if (wasPublic) {
        setPhotos((previous) => previous.filter((photo) => photo.id !== photoId));
        setPhotosTotal((previous) => Math.max(0, previous - 1));
      }
      setNotice("Фото места удалено.");
    } catch (cause) {
      setActionErrors((previous) => ({ ...previous, [photoId]: errorMessage(cause) }));
    } finally {
      setDeletingId(null);
    }
  }

  const ownIds = new Set(mine.map((photo) => photo.id));

  return (
    <section className="place-detail__section card place-photos" aria-labelledby="place-photos-title">
      <div>
        <h2 className="section-title" id="place-photos-title">
          Фото места
        </h2>
        <p className="form-hint">
          Фотографии места от пользователей Doghood. Каждое фото проходит проверку
          модератором и антивирусом; EXIF/GPS и комментарии удаляются. Неизвестные сведения
          не додумываются — смотрите карточку и дату проверки.
        </p>
      </div>

      {notice ? (
        <p className="success-note" role="status">
          {notice}
        </p>
      ) : null}

      {photosStatus === "loading" ? (
        <p className="form-hint comments-status" role="status">
          Загружаем фото места…
        </p>
      ) : null}

      {photosStatus === "error" ? (
        <div className="comments-error">
          <p className="form-error" role="alert">
            {photosError ?? "Не удалось загрузить фото места."}
          </p>
          <button type="button" className="button button--secondary" onClick={retryPhotos}>
            Повторить
          </button>
        </div>
      ) : null}

      {photosStatus === "ready" && photos.length === 0 ? (
        <p className="form-hint comments-empty">
          Фото места пока нет.{" "}
          {token ? (
            "Добавьте первое фото в блоке ниже — после проверки оно появится здесь."
          ) : (
            <>
              <Link href="/login">Войдите</Link>, чтобы предложить первое фото.
            </>
          )}
        </p>
      ) : null}

      {photosStatus === "ready" && photos.length > 0 ? (
        <>
          <p className="comments-summary" role="status">
            Опубликовано фото: {photosTotal}. Показано: {photos.length}.
          </p>
          <PostPhotoGrid
            photos={photos}
            ariaLabel="Фото места"
            altPrefix="Фото места"
          />
        </>
      ) : null}

      {token ? (
        <div className="place-photos__mine">
          <h3 className="place-detail__subtitle">Добавить фото</h3>
          <div className="form-field">
            <label htmlFor={uploadInputId}>Фото места (JPEG, PNG или WebP до 10 МБ)</label>
            <input
              ref={fileInputRef}
              id={uploadInputId}
              type="file"
              accept="image/jpeg,image/png,image/webp"
              disabled={uploading || deletingId !== null}
              onChange={(event) => void handleUpload(event.target.files?.[0] ?? null)}
            />
            <p className="form-hint">
              Фото появится на карточке после проверки модератором. Сервер проверит файл
              антивирусом и удалит EXIF/GPS и комментарии перед приватным хранением.
              {uploading ? " Загружаем и проверяем фото…" : ""}
            </p>
            {uploadError ? (
              <p className="form-error" role="alert">
                {uploadError}
              </p>
            ) : null}
          </div>

          {mineStatus === "loading" ? (
            <p className="form-hint comments-status" role="status">
              Загружаем ваши фото…
            </p>
          ) : null}
          {mineStatus === "error" ? (
            <div className="comments-error">
              <p className="form-error" role="alert">
                {mineError ?? "Не удалось загрузить ваши фото."}
              </p>
              <button type="button" className="button button--secondary" onClick={retryMine}>
                Повторить
              </button>
            </div>
          ) : null}
          {mineStatus === "ready" && mine.length > 0 ? (
            <div className="place-photos__list">
              {mine.map((photo) => {
                const appeal =
                  appeals.find(
                    (item) => item.targetType === "PLACE_PHOTO" && item.targetId === photo.id,
                  ) ?? null;
                const actionError = actionErrors[photo.id];
                const deleting = deletingId === photo.id;
                return (
                  <article
                    key={photo.id}
                    className="place-photo-mine card"
                    aria-label={`Моё фото места: ${photoStatusLabel(photo.moderationStatus)}`}
                  >
                    <div className="post-card__header">
                      <span className={photoStatusBadgeClass(photo.moderationStatus)}>
                        {photoStatusLabel(photo.moderationStatus)}
                      </span>
                      <span className="post-card__date">
                        Отправлено {formatPlaceDate(photo.createdAt)}
                      </span>
                    </div>
                    <PostPhotoGrid
                      photos={[photo]}
                      ariaLabel="Ваше фото места"
                      altPrefix="Ваше фото места"
                    />
                    {ownIds.has(photo.id) && photo.moderationStatus === "NEEDS_REVIEW" ? (
                      <p className="form-hint">
                        Видно только вам, пока модератор не проверит фото.
                      </p>
                    ) : null}
                    {photo.moderationStatus === "PUBLISHED" ? (
                      <p className="form-hint">
                        Опубликовано на карточке места
                        {photo.publishedAt ? `, ${formatPlaceDate(photo.publishedAt)}` : ""}.
                      </p>
                    ) : null}
                    {photo.moderationStatus === "REJECTED" ? (
                      <AppealSection
                        token={token}
                        targetType="PLACE_PHOTO"
                        targetId={photo.id}
                        rejectionReason={photo.rejectionReason ?? null}
                        rejectionComment={photo.rejectionComment ?? null}
                        moderatedAt={photo.moderatedAt}
                        appeal={appeal}
                        onAppealCreated={handleAppealCreated}
                      />
                    ) : null}
                    {actionError ? (
                      <p className="form-error" role="alert">
                        {actionError}
                      </p>
                    ) : null}
                    <div className="post-card__actions">
                      <button
                        type="button"
                        className="button button--secondary"
                        onClick={() => void handleDelete(photo.id)}
                        disabled={deletingId !== null || uploading}
                      >
                        {deleting ? "Удаляем фото…" : "Удалить фото"}
                      </button>
                    </div>
                  </article>
                );
              })}
            </div>
          ) : null}
        </div>
      ) : (
        <p className="form-hint comments-guest-hint">
          Войдите, чтобы предложить фото места. <Link href="/login">Войти</Link>
        </p>
      )}
    </section>
  );
}
