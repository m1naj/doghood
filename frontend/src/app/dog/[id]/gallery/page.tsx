"use client";

import Link from "next/link";
import { use, useEffect, useRef, useState, type FormEvent } from "react";
import { DogTabs } from "@/components/DogTabs";
import { Screen } from "@/components/Screen";
import { StatePanel } from "@/components/StatePanel";
import { api, errorMessage, type DogProfile, type GalleryPhoto } from "@/lib/api";
import { useAuth } from "@/lib/auth-store";
import { formatCalendarDate } from "@/lib/journal-format";

type LoadStatus = "idle" | "loading" | "ready" | "error";
type SortOrder = "new" | "old";

function sortPhotos(photos: GalleryPhoto[], order: SortOrder): GalleryPhoto[] {
  return [...photos].sort((a, b) => {
    const byDate = a.capturedOn.localeCompare(b.capturedOn);
    if (byDate !== 0) return order === "new" ? -byDate : byDate;
    const byCreated = a.createdAt.localeCompare(b.createdAt);
    return order === "new" ? -byCreated : byCreated;
  });
}

export default function DogGalleryPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = use(params);
  const { token, profile } = useAuth();
  const [dog, setDog] = useState<DogProfile | null>(null);
  const [photos, setPhotos] = useState<GalleryPhoto[]>([]);
  const [status, setStatus] = useState<LoadStatus>(token ? "loading" : "idle");
  const [error, setError] = useState<string | null>(null);
  const [sortOrder, setSortOrder] = useState<SortOrder>("new");

  const [file, setFile] = useState<File | null>(null);
  const [caption, setCaption] = useState("");
  const [capturedOn, setCapturedOn] = useState(() => new Date().toISOString().slice(0, 10));
  const [uploadPending, setUploadPending] = useState(false);
  const [uploadError, setUploadError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [deletingId, setDeletingId] = useState<string | null>(null);
  const fileInputRef = useRef<HTMLInputElement>(null);

  useEffect(() => {
    if (!token) return;
    let cancelled = false;
    Promise.all([api.getDog(token, id), api.getGalleryPhotos(token, id)])
      .then(([loadedDog, loadedPhotos]) => {
        if (cancelled) return;
        setDog(loadedDog);
        setPhotos(loadedPhotos);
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

  if (!token) {
    return (
      <Screen title="Галерея питомца" subtitle="Приватный фотоархив собаки">
        <StatePanel
          kind="empty"
          title="Нужно войти в аккаунт"
          description="Галерея доступна владельцу и участникам семьи."
          action={{ href: "/login", label: "Войти" }}
        />
      </Screen>
    );
  }

  if (profile && !profile.onboardingCompleted) {
    return (
      <Screen title="Галерея питомца" subtitle="Приватный фотоархив собаки">
        <StatePanel
          kind="disabled"
          title="Сначала настройте профиль"
          description="Выберите город и язык, затем откройте галерею собаки."
          action={{ href: "/onboarding", label: "Настроить профиль" }}
        />
      </Screen>
    );
  }

  if (status === "loading" || status === "idle") {
    return (
      <Screen title="Галерея питомца" subtitle="Приватный фотоархив собаки">
        <StatePanel kind="loading" title="Загружаем галерею" description="Подождите немного." />
      </Screen>
    );
  }

  if (status === "error" || !dog) {
    return (
      <Screen title="Галерея питомца" subtitle="Приватный фотоархив собаки">
        <StatePanel
          kind="error"
          title="Галерея недоступна"
          description={error ?? "Собака не найдена или доступ закрыт."}
          action={{ href: "/dog", label: "К списку собак" }}
        />
      </Screen>
    );
  }

  const authToken = token;
  const dogId = dog.id;
  const canEdit =
    (dog.accessRole ?? "OWNER") === "OWNER" || dog.accessRole === "FAMILY_ADMIN";
  const visiblePhotos = sortPhotos(photos, sortOrder);

  async function onUpload(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!file) {
      setUploadError("Выберите файл изображения (JPEG, PNG или WebP).");
      return;
    }
    setUploadPending(true);
    setUploadError(null);
    setNotice(null);
    try {
      const created = await api.uploadGalleryPhoto(authToken, dogId, file, caption, capturedOn);
      setPhotos((current) => [created, ...current]);
      setFile(null);
      setCaption("");
      if (fileInputRef.current) fileInputRef.current.value = "";
      setNotice("Фото добавлено в галерею.");
    } catch (cause) {
      setUploadError(errorMessage(cause));
    } finally {
      setUploadPending(false);
    }
  }

  async function onDelete(photoId: string) {
    setDeletingId(photoId);
    setUploadError(null);
    setNotice(null);
    try {
      await api.deleteGalleryPhoto(authToken, dogId, photoId);
      setPhotos((current) => current.filter((item) => item.id !== photoId));
      setNotice("Фото удалено из галереи.");
    } catch (cause) {
      setUploadError(errorMessage(cause));
    } finally {
      setDeletingId(null);
    }
  }

  return (
    <Screen
      title="Галерея питомца"
      subtitle={`Приватный фотоархив ${dog.name}`}
    >
      <DogTabs dogId={dog.id} active="gallery" />

      {canEdit ? (
        <form className="card gallery-upload" onSubmit={onUpload} noValidate>
          <h2 className="section-title">Добавить фото</h2>
          <p className="form-hint">
            Только изображения JPEG, PNG или WebP. Фото видны только владельцу и
            участникам семьи; они не публикуются в публичной карточке и каталоге.
          </p>
          <div className="form-field">
            <label htmlFor="gallery-file">Фото</label>
            <input
              id="gallery-file"
              ref={fileInputRef}
              type="file"
              accept="image/jpeg,image/png,image/webp"
              onChange={(event) => {
                setFile(event.target.files?.[0] ?? null);
                setUploadError(null);
              }}
              disabled={uploadPending}
            />
          </div>
          <div className="form-grid form-grid--two">
            <div className="form-field">
              <label htmlFor="gallery-captured-on">Дата снимка</label>
              <input
                id="gallery-captured-on"
                type="date"
                value={capturedOn}
                onChange={(event) => setCapturedOn(event.target.value)}
                disabled={uploadPending}
              />
            </div>
            <div className="form-field">
              <label htmlFor="gallery-caption">Подпись (необязательно)</label>
              <input
                id="gallery-caption"
                type="text"
                value={caption}
                maxLength={300}
                placeholder="Например, первая прогулка"
                onChange={(event) => setCaption(event.target.value)}
                disabled={uploadPending}
              />
            </div>
          </div>
          {uploadError ? (
            <p className="form-error" role="alert">
              {uploadError}
            </p>
          ) : null}
          <div className="form-actions">
            <button className="button button--primary" type="submit" disabled={uploadPending}>
              {uploadPending ? "Загружаем…" : "Добавить в галерею"}
            </button>
          </div>
        </form>
      ) : (
        <p className="form-hint card">
          Галерея доступна только для просмотра. Добавлять и удалять фото могут
          владелец и семейный администратор.
        </p>
      )}

      {notice ? (
        <p className="success-note" role="status">
          {notice}
        </p>
      ) : null}

      <section className="card" aria-labelledby="gallery-list-title">
        <div className="gallery-header">
          <h2 className="section-title" id="gallery-list-title">
            Фотоальбом
          </h2>
          {photos.length > 0 ? (
            <div className="form-field gallery-sort">
              <label htmlFor="gallery-sort">Сортировка</label>
              <select
                id="gallery-sort"
                value={sortOrder}
                onChange={(event) => setSortOrder(event.target.value as SortOrder)}
              >
                <option value="new">Сначала новые</option>
                <option value="old">Сначала старые</option>
              </select>
            </div>
          ) : null}
        </div>

        {photos.length === 0 ? (
          <p className="form-hint">
            Фото пока нет. {canEdit ? "Добавьте первый снимок выше." : ""}
          </p>
        ) : (
          <ul className="gallery-grid">
            {visiblePhotos.map((photo) => (
              <li key={photo.id} className="gallery-card">
                {/* Signed URLs are short-lived remote storage URLs. */}
                {/* eslint-disable-next-line @next/next/no-img-element */}
                <img
                  className="gallery-card__image"
                  src={photo.downloadUrl}
                  alt={photo.caption ? `Фото: ${photo.caption}` : `Фото питомца ${dog.name}`}
                />
                <div className="gallery-card__body">
                  <p className="gallery-card__date">
                    {formatCalendarDate(photo.capturedOn)}
                  </p>
                  {photo.caption ? (
                    <p className="gallery-card__caption">{photo.caption}</p>
                  ) : null}
                  {canEdit ? (
                    <div className="gallery-card__actions">
                      <button
                        type="button"
                        className="button button--secondary gallery-card__delete"
                        onClick={() => void onDelete(photo.id)}
                        disabled={deletingId === photo.id}
                      >
                        {deletingId === photo.id ? "Удаляем…" : "Удалить"}
                      </button>
                    </div>
                  ) : null}
                </div>
              </li>
            ))}
          </ul>
        )}
      </section>

      <div className="section-actions">
        <Link className="button button--secondary" href={`/dog/${dog.id}`}>
          К профилю собаки
        </Link>
      </div>
    </Screen>
  );
}
