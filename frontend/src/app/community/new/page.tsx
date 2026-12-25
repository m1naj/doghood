"use client";

import Link from "next/link";
import { useRef, useState, type FormEvent } from "react";
import { PostPhotoGrid } from "@/components/PostPhotoGrid";
import { Screen } from "@/components/Screen";
import { StatePanel } from "@/components/StatePanel";
import { api, errorMessage, type Attachment, type CommunityPost } from "@/lib/api";
import { useAuth } from "@/lib/auth-store";

const MAX_PHOTOS = 4;
const MAX_PHOTO_BYTES = 10 * 1024 * 1024;

type PhotoFailure = {
  name: string;
  message: string;
};

export default function NewCommunityPostPage() {
  const { token, profile } = useAuth();
  const needsOnboarding = Boolean(token && profile && (!profile.onboardingCompleted || !profile.city));
  const cityName = profile?.city?.name ?? "города";

  const [body, setBody] = useState("");
  const [selectedFiles, setSelectedFiles] = useState<File[]>([]);
  const [fileError, setFileError] = useState<string | null>(null);
  const [formError, setFormError] = useState<string | null>(null);
  const [submitError, setSubmitError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [uploadingPhotos, setUploadingPhotos] = useState(false);
  const [created, setCreated] = useState<CommunityPost | null>(null);
  const [createdPhotos, setCreatedPhotos] = useState<Attachment[]>([]);
  const [plannedPhotoCount, setPlannedPhotoCount] = useState(0);
  const [photoFailures, setPhotoFailures] = useState<PhotoFailure[]>([]);
  const [failedPhotoFiles, setFailedPhotoFiles] = useState<File[]>([]);
  const fileInputRef = useRef<HTMLInputElement>(null);

  if (!token) {
    return (
      <Screen title="Написать пост" subtitle="Лента вашего города">
        <StatePanel
          kind="empty"
          title="Нужно войти в аккаунт"
          description="Писать в ленту сообщества можно только авторизованным пользователям Doghood."
          action={{ href: "/login", label: "Войти" }}
        />
      </Screen>
    );
  }

  if (!profile) {
    return (
      <Screen title="Написать пост" subtitle="Лента вашего города">
        <StatePanel kind="loading" title="Загружаем профиль" description="Подождите немного." />
      </Screen>
    );
  }

  if (needsOnboarding || !profile.city) {
    return (
      <Screen title="Написать пост" subtitle="Лента вашего города">
        <StatePanel
          kind="disabled"
          title="Сначала выберите город"
          description="Публикация появится в ленте города из вашего профиля."
          action={{ href: "/onboarding", label: "Настроить профиль" }}
        />
      </Screen>
    );
  }

  const authToken = token;
  const busy = submitting || uploadingPhotos;

  function resetForm(): void {
    setBody("");
    setSelectedFiles([]);
    setFileError(null);
    setFormError(null);
    setSubmitError(null);
    setCreated(null);
    setCreatedPhotos([]);
    setPlannedPhotoCount(0);
    setPhotoFailures([]);
    setFailedPhotoFiles([]);
    if (fileInputRef.current) fileInputRef.current.value = "";
  }

  function handleFilesChange(files: FileList | null): void {
    const list = Array.from(files ?? []);
    setFileError(null);
    if (list.length > MAX_PHOTOS) {
      setSelectedFiles([]);
      if (fileInputRef.current) fileInputRef.current.value = "";
      setFileError("К публикации можно добавить не больше 4 фото.");
      return;
    }
    const oversized = list.find((file) => file.size > MAX_PHOTO_BYTES);
    if (oversized) {
      setSelectedFiles([]);
      if (fileInputRef.current) fileInputRef.current.value = "";
      setFileError(`Фото «${oversized.name}» больше 10 МБ. Выберите файл меньше.`);
      return;
    }
    setSelectedFiles(list);
  }

  async function uploadPhotoFiles(post: CommunityPost, files: File[]): Promise<void> {
    setPhotoFailures([]);
    setFailedPhotoFiles([]);
    const failedFiles: File[] = [];
    const failures: PhotoFailure[] = [];
    setUploadingPhotos(true);
    try {
      for (const file of files) {
        try {
          const photo = await api.uploadCommunityPostPhoto(authToken, post.id, file);
          setCreatedPhotos((previous) => [...previous, photo]);
        } catch (cause) {
          failedFiles.push(file);
          failures.push({ name: file.name, message: errorMessage(cause) });
        }
      }
      setFailedPhotoFiles(failedFiles);
      setPhotoFailures(failures);
    } finally {
      setUploadingPhotos(false);
    }
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>): Promise<void> {
    event.preventDefault();
    const trimmed = body.trim();
    if (trimmed.length < 10) {
      setFormError("Напишите текст публикации — минимум 10 символов.");
      setSubmitError(null);
      return;
    }

    setSubmitting(true);
    setFormError(null);
    setSubmitError(null);
    setCreatedPhotos([]);
    setPhotoFailures([]);
    setFailedPhotoFiles([]);
    const filesToUpload = selectedFiles;
    setPlannedPhotoCount(filesToUpload.length);
    try {
      const post = await api.createCommunityPost(authToken, { body: trimmed });
      setCreated(post);
      setBody("");
      setSelectedFiles([]);
      if (fileInputRef.current) fileInputRef.current.value = "";
      if (filesToUpload.length > 0) {
        await uploadPhotoFiles(post, filesToUpload);
      }
    } catch (cause) {
      setSubmitError(errorMessage(cause));
    } finally {
      setSubmitting(false);
    }
  }

  async function handleRetryPhotos(): Promise<void> {
    if (!created || failedPhotoFiles.length === 0) return;
    await uploadPhotoFiles(created, failedPhotoFiles);
  }

  const photosDone =
    plannedPhotoCount > 0 &&
    !uploadingPhotos &&
    photoFailures.length === 0 &&
    createdPhotos.length === plannedPhotoCount;

  return (
    <Screen title="Написать пост" subtitle="Лента вашего города">
      <div className="community-page">
        <div className="place-toolbar">
          <p className="form-hint">
            {profile.trustedPublisher ? (
              <>
                Вы доверенный автор: публикация будет привязана к городу{" "}
                <strong>{cityName}</strong> и сразу появится в ленте для всех пользователей
                города, без проверки модератором.
              </>
            ) : (
              <>
                Публикация будет привязана к городу <strong>{cityName}</strong> и после проверки
                модератором появится в ленте для всех пользователей города.
              </>
            )}{" "}
            К публикации можно приложить до 4 фото — их увидят вместе с текстом после
            публикации. Комментарии и реакции добавляются к уже опубликованному посту.
          </p>
          <Link className="button button--secondary" href="/community">
            К ленте
          </Link>
        </div>

        {created ? (
          <section className="post-success card" role="status" aria-labelledby="community-created-title">
            <h2 className="section-title" id="community-created-title">
              {created.status === "PUBLISHED"
                ? "Публикация опубликована"
                : "Публикация отправлена на модерацию"}
            </h2>
            <p className="form-hint">
              {created.status === "PUBLISHED"
                ? `Доверенный автор: публикация сразу появилась в ленте города ${cityName}.`
                : `После одобрения модератором публикация появится в ленте города ${cityName} для всех его жителей. Сейчас она видна только вам в разделе «Мои публикации».`}
            </p>

            {plannedPhotoCount > 0 ? (
              <div className="post-photo-status" role="status">
                {uploadingPhotos ? (
                  <p className="form-hint">
                    Загружаем фото: {createdPhotos.length} из {plannedPhotoCount}…
                  </p>
                ) : null}
                {photosDone ? (
                  <p className="success-banner" role="status">
                    Фото загружено: {createdPhotos.length} из {plannedPhotoCount}.
                  </p>
                ) : null}
                {!uploadingPhotos && photoFailures.length > 0 ? (
                  <>
                    <p className="form-error" role="alert">
                      Не удалось загрузить фото: {photoFailures.length} из {plannedPhotoCount}.
                      Публикация уже создана — можно повторить загрузку.
                    </p>
                    <ul className="post-photo-failures">
                      {photoFailures.map((failure, index) => (
                        <li key={`${failure.name}-${index}`}>
                          {failure.name}: {failure.message}
                        </li>
                      ))}
                    </ul>
                    <button
                      type="button"
                      className="button button--secondary"
                      onClick={handleRetryPhotos}
                      disabled={busy}
                    >
                      {uploadingPhotos ? "Загружаем…" : "Повторить загрузку фото"}
                    </button>
                  </>
                ) : null}
              </div>
            ) : null}

            <PostPhotoGrid
              photos={createdPhotos}
              ariaLabel="Фото созданной публикации"
              altPrefix="Фото созданной публикации"
            />

            {!uploadingPhotos ? (
              <div className="form-actions">
                <Link className="button button--primary" href="/community">
                  Перейти к ленте
                </Link>
                <button type="button" className="button button--secondary" onClick={resetForm}>
                  Написать ещё
                </button>
              </div>
            ) : null}
          </section>
        ) : (
          <form className="suggest-form card" onSubmit={handleSubmit} noValidate>
            <h2 className="section-title">Новая публикация</h2>
            <p className="form-hint">
              Не указывайте личные данные, телефоны, точный домашний адрес и другую
              чувствительную информацию. Автор публикации не раскрывается.
            </p>

            <div className="form-field">
              <label htmlFor="community-body">Текст публикации</label>
              <textarea
                id="community-body"
                value={body}
                maxLength={2000}
                placeholder="Например, где вы гуляете с собакой или ищете компанию для прогулки"
                onChange={(event) => setBody(event.target.value)}
                disabled={submitting}
              />
              <p className="form-hint">
                От 10 до 2000 символов. Сейчас: {body.trim().length}.
              </p>
            </div>

            <div className="form-field">
              <label htmlFor="community-photos">Фото к публикации (необязательно, до 4)</label>
              <input
                ref={fileInputRef}
                id="community-photos"
                type="file"
                accept="image/jpeg,image/png,image/webp"
                multiple
                disabled={submitting}
                onChange={(event) => handleFilesChange(event.target.files)}
              />
              <p className="form-hint">
                JPEG, PNG или WebP, до 4 файлов и не больше 10 МБ каждый. Сервер проверит
                файлы антивирусом и удалит EXIF/GPS и комментарии перед приватным хранением.
                {selectedFiles.length > 0 ? ` Выбрано: ${selectedFiles.length}.` : ""}
              </p>
              {fileError ? (
                <p className="form-error" role="alert">
                  {fileError}
                </p>
              ) : null}
              {selectedFiles.length > 0 ? (
                <ul className="post-photo-files" aria-label="Выбранные фото">
                  {selectedFiles.map((file, index) => (
                    <li key={`${file.name}-${index}`}>
                      {file.name} · {(file.size / (1024 * 1024)).toFixed(2)} МБ
                    </li>
                  ))}
                </ul>
              ) : null}
            </div>

            {formError ? (
              <p className="form-error" role="alert">
                {formError}
              </p>
            ) : null}
            {submitError ? (
              <p className="form-error" role="alert">
                {submitError}
              </p>
            ) : null}

            <div className="form-actions">
              <button type="submit" className="button button--primary" disabled={busy}>
                {busy
                  ? "Отправляем…"
                  : profile.trustedPublisher
                    ? "Опубликовать"
                    : "Отправить на модерацию"}
              </button>
              <button
                type="button"
                className="button button--secondary"
                onClick={() => {
                  setBody("");
                  setSelectedFiles([]);
                  setFileError(null);
                  setFormError(null);
                  setSubmitError(null);
                  if (fileInputRef.current) fileInputRef.current.value = "";
                }}
                disabled={busy}
              >
                Очистить
              </button>
            </div>
          </form>
        )}
      </div>
    </Screen>
  );
}
