"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { use, useEffect, useRef, useState, type FormEvent } from "react";
import { DogPhoto } from "@/components/DogPhoto";
import { DogTabs } from "@/components/DogTabs";
import { Screen } from "@/components/Screen";
import { StatePanel } from "@/components/StatePanel";
import { api, errorMessage, type DogProfile, type DogSex } from "@/lib/api";
import { dogSummary } from "@/lib/dog-format";
import { validateUploadFile } from "@/lib/journal-format";
import { useAuth } from "@/lib/auth-store";

type DogDetailStatus = "idle" | "loading" | "ready" | "error";

type DogFormState = {
  name: string;
  breed: string;
  birthDate: string;
  sex: DogSex;
  notes: string;
};

function formFromDog(dog: DogProfile): DogFormState {
  return {
    name: dog.name,
    breed: dog.breed ?? "",
    birthDate: dog.birthDate ?? "",
    sex: dog.sex,
    notes: dog.notes ?? "",
  };
}

function accessRoleLabel(role: DogProfile["accessRole"]): string {
  if (role === "FAMILY_ADMIN") return "Семейный администратор";
  if (role === "MEMBER") return "Участник";
  return "Владелец";
}

export default function DogDetailPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = use(params);
  const router = useRouter();
  const { token, profile } = useAuth();
  const photoInputRef = useRef<HTMLInputElement>(null);
  const [dog, setDog] = useState<DogProfile | null>(null);
  const [form, setForm] = useState<DogFormState>({
    name: "",
    breed: "",
    birthDate: "",
    sex: "UNKNOWN",
    notes: "",
  });
  const [status, setStatus] = useState<DogDetailStatus>(token ? "loading" : "idle");
  const [error, setError] = useState<string | null>(null);
  const [saved, setSaved] = useState(false);
  const [pending, setPending] = useState(false);
  const [confirmingDelete, setConfirmingDelete] = useState(false);
  const [photoFile, setPhotoFile] = useState<File | null>(null);
  const [photoPending, setPhotoPending] = useState(false);
  const [photoError, setPhotoError] = useState<string | null>(null);
  const [photoNotice, setPhotoNotice] = useState<string | null>(null);
  const [confirmingPhotoRemove, setConfirmingPhotoRemove] = useState(false);
  const [visibilityPending, setVisibilityPending] = useState(false);
  const [visibilityError, setVisibilityError] = useState<string | null>(null);
  const [visibilityNotice, setVisibilityNotice] = useState<string | null>(null);

  useEffect(() => {
    if (!token) return;

    let cancelled = false;

    api.getDog(token, id)
      .then((item) => {
        if (cancelled) return;
        setDog(item);
        setForm(formFromDog(item));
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
      <Screen title="Профиль собаки" subtitle="Основные данные и приватные заметки">
        <StatePanel
          kind="empty"
          title="Нужно войти в аккаунт"
          description="Профиль собаки доступен только владельцу."
          action={{ href: "/login", label: "Войти" }}
        />
      </Screen>
    );
  }

  const accessToken = token;

  if (profile && !profile.onboardingCompleted) {
    return (
      <Screen title="Профиль собаки" subtitle="Основные данные и приватные заметки">
        <StatePanel
          kind="disabled"
          title="Сначала настройте профиль"
          description="Выберите город и язык, затем добавьте собаку."
          action={{ href: "/onboarding", label: "Настроить профиль" }}
        />
      </Screen>
    );
  }

  if (status === "loading") {
    return (
      <Screen title="Профиль собаки" subtitle="Основные данные и приватные заметки">
        <StatePanel kind="loading" title="Загружаем профиль" description="Подождите немного." />
      </Screen>
    );
  }

  if (status === "error") {
    return (
      <Screen title="Профиль собаки" subtitle="Основные данные и приватные заметки">
        <StatePanel
          kind="error"
          title="Профиль недоступен"
          description={error ?? "Собака не найдена или доступ закрыт."}
          action={{ href: "/dog", label: "К списку собак" }}
        />
      </Screen>
    );
  }

  if (!dog) {
    return (
      <Screen title="Профиль собаки" subtitle="Основные данные и приватные заметки">
        <StatePanel kind="loading" title="Загружаем профиль" description="Подождите немного." />
      </Screen>
    );
  }

  const currentDog = dog;
  const accessRole = currentDog.accessRole ?? "OWNER";
  const isOwner = accessRole === "OWNER";
  const canEdit = isOwner || accessRole === "FAMILY_ADMIN";

  async function onSave(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setPending(true);
    setError(null);
    setSaved(false);

    try {
      const updated = await api.updateDog(accessToken, id, {
        name: form.name,
        breed: form.breed || null,
        birthDate: form.birthDate || null,
        sex: form.sex,
        notes: form.notes || null,
      });
      setDog(updated);
      setForm(formFromDog(updated));
      setSaved(true);
    } catch (cause) {
      setError(errorMessage(cause));
    } finally {
      setPending(false);
    }
  }

  async function onUploadPhoto(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setPhotoError(null);
    setPhotoNotice(null);

    if (!photoFile) {
      setPhotoError("Сначала выберите файл фото");
      return;
    }
    const validation = validateUploadFile(photoFile);
    if (validation) {
      setPhotoError(validation);
      return;
    }

    setPhotoPending(true);
    try {
      const updated = await api.uploadDogPhoto(accessToken, id, photoFile);
      setDog(updated);
      setPhotoFile(null);
      if (photoInputRef.current) {
        photoInputRef.current.value = "";
      }
      setConfirmingPhotoRemove(false);
      setPhotoNotice("Фото профиля обновлено");
    } catch (cause) {
      setPhotoError(errorMessage(cause));
    } finally {
      setPhotoPending(false);
    }
  }

  async function onRemovePhoto() {
    setPhotoPending(true);
    setPhotoError(null);
    setPhotoNotice(null);
    try {
      await api.deleteDogPhoto(accessToken, id);
      setDog((current) => (current ? { ...current, photo: null } : current));
      setConfirmingPhotoRemove(false);
      setPhotoNotice("Фото профиля удалено");
    } catch (cause) {
      setPhotoError(errorMessage(cause));
    } finally {
      setPhotoPending(false);
    }
  }

  async function onToggleVisibility() {
    setVisibilityPending(true);
    setVisibilityError(null);
    setVisibilityNotice(null);
    try {
      const updated = await api.updateDogVisibility(
        accessToken,
        id,
        !currentDog.publicProfile,
      );
      setDog(updated);
      setVisibilityNotice(
        updated.publicProfile
          ? "Публичная карточка открыта для других пользователей"
          : "Публичная карточка скрыта",
      );
    } catch (cause) {
      setVisibilityError(errorMessage(cause));
    } finally {
      setVisibilityPending(false);
    }
  }

  async function onDelete() {
    setPending(true);
    setError(null);

    try {
      await api.deleteDog(accessToken, id);
      router.push("/dog");
    } catch (cause) {
      setError(errorMessage(cause));
    } finally {
      setPending(false);
    }
  }

  return (
    <Screen title={currentDog.name} subtitle="Основные данные и приватные заметки">
      <DogTabs dogId={currentDog.id} active="profile" />

      {!isOwner ? (
        <p className="family-access-note card" role="note">
          <strong>Общий доступ семьи: {accessRoleLabel(accessRole)}.</strong>{" "}
          {canEdit
            ? "Вы можете вести профиль, фото, медкарту и напоминания; публичную карточку и удаление собаки контролирует владелец."
            : "Режим только чтения: можно смотреть профиль, медкарту и напоминания и отмечать напоминания выполненными."}
        </p>
      ) : null}

      <div className="dog-summary card">
        <div className="dog-summary__photo-row">
          <DogPhoto photo={currentDog.photo} name={currentDog.name} size="md" />
          <div className="dog-summary__body">
            <p className="dog-summary__meta">{dogSummary(currentDog)}</p>
            {currentDog.notes ? (
              <p className="dog-summary__notes">{currentDog.notes}</p>
            ) : null}
          </div>
        </div>
      </div>

      <div className="photo-card card">
        <h2 className="section-title">Фото профиля</h2>
        <div className="photo-card__layout">
          <DogPhoto photo={currentDog.photo} name={currentDog.name} size="lg" />
          <div className="photo-card__body">
            <p className="form-hint">
              JPEG, PNG или WebP до 10 МБ. Файл проверяется антивирусом, а метаданные
              (EXIF и GPS) удаляются перед сохранением. Файл хранится приватно; другие
              пользователи видят его только на открытой публичной карточке.
            </p>
            {canEdit ? (
              <form className="photo-form" onSubmit={onUploadPhoto} noValidate>
                <div className="form-field">
                  <label htmlFor="dog-photo">Выбрать фото</label>
                  <input
                    ref={photoInputRef}
                    id="dog-photo"
                    name="photo"
                    type="file"
                    accept="image/jpeg,image/png,image/webp"
                    onChange={(event) => {
                      setPhotoFile(event.target.files?.[0] ?? null);
                      setPhotoError(null);
                      setPhotoNotice(null);
                    }}
                    disabled={photoPending}
                  />
                </div>
                <div className="form-actions">
                  <button
                    className="button button--secondary"
                    type="submit"
                    disabled={photoPending || !photoFile}
                  >
                    {photoPending ? "Загружаем…" : currentDog.photo ? "Заменить фото" : "Загрузить фото"}
                  </button>
                </div>
              </form>
            ) : (
              <p className="form-hint">
                Только просмотр: загружать и удалять фото может владелец или семейный
                администратор.
              </p>
            )}

            {canEdit && currentDog.photo ? (
              confirmingPhotoRemove ? (
                <div className="danger-zone__confirm">
                  <button
                    className="button button--danger"
                    type="button"
                    onClick={onRemovePhoto}
                    disabled={photoPending}
                  >
                    {photoPending ? "Удаляем…" : "Да, удалить фото"}
                  </button>
                  <button
                    className="button button--secondary"
                    type="button"
                    onClick={() => setConfirmingPhotoRemove(false)}
                    disabled={photoPending}
                  >
                    Отмена
                  </button>
                </div>
              ) : (
                <button
                  className="button button--secondary"
                  type="button"
                  onClick={() => setConfirmingPhotoRemove(true)}
                  disabled={photoPending}
                >
                  Удалить фото
                </button>
              )
            ) : null}

            {photoError ? (
              <p className="form-error" role="alert">
                {photoError}
              </p>
            ) : null}
            {photoNotice ? (
              <p className="success-note" role="status">
                {photoNotice}
              </p>
            ) : null}
          </div>
        </div>
      </div>

      <div className="public-card card">
        <div className="public-card__header">
          <h2 className="section-title">Публичная карточка</h2>
          <span className={`badge ${currentDog.publicProfile ? "" : "badge--muted"}`}>
            {currentDog.publicProfile ? "Открыта" : "Скрыта"}
          </span>
        </div>
        <p className="form-hint">
          Публичная карточка видна всем посетителям по ссылке и может показываться в
          городском каталоге публичных карточек. Другие увидят имя, фото, породу, пол и
          возраст. Заметки, точная дата рождения, документы и контакты владельца остаются
          скрыты.
        </p>
        <div className="form-actions">
          {isOwner ? (
            <button
              className="button button--secondary"
              type="button"
              onClick={onToggleVisibility}
              disabled={visibilityPending}
            >
              {visibilityPending
                ? "Сохраняем…"
                : currentDog.publicProfile
                  ? "Скрыть от других"
                  : "Показывать другим"}
            </button>
          ) : null}
          {currentDog.publicProfile ? (
            <Link className="button button--secondary" href={`/dogs/${currentDog.id}`}>
              Открыть публичную карточку
            </Link>
          ) : (
            <Link className="button button--secondary" href="/dogs">
              Каталог публичных карточек
            </Link>
          )}
        </div>
        {!isOwner ? (
          <p className="form-hint">
            Публичную карточку и удаление собаки настраивает только владелец.
          </p>
        ) : null}
        {visibilityError ? (
          <p className="form-error" role="alert">
            {visibilityError}
          </p>
        ) : null}
        {visibilityNotice ? (
          <p className="success-note" role="status">
            {visibilityNotice}
          </p>
        ) : null}
      </div>

      {canEdit ? (
      <div className="dog-form card">
        <h2 className="section-title">Основные данные</h2>
        <form onSubmit={onSave} noValidate>
          <div className="form-field">
            <label htmlFor="dog-name">Имя</label>
            <input
              id="dog-name"
              name="name"
              type="text"
              value={form.name}
              onChange={(event) => {
                setForm((current) => ({ ...current, name: event.target.value }));
                setSaved(false);
              }}
              required
              maxLength={80}
            />
          </div>

          <div className="form-field">
            <label htmlFor="dog-breed">Порода или метис</label>
            <input
              id="dog-breed"
              name="breed"
              type="text"
              value={form.breed}
              onChange={(event) => {
                setForm((current) => ({ ...current, breed: event.target.value }));
                setSaved(false);
              }}
              maxLength={120}
            />
          </div>

          <div className="form-field">
            <label htmlFor="dog-birth-date">Дата рождения</label>
            <input
              id="dog-birth-date"
              name="birthDate"
              type="date"
              value={form.birthDate}
              onChange={(event) => {
                setForm((current) => ({ ...current, birthDate: event.target.value }));
                setSaved(false);
              }}
            />
          </div>

          <div className="form-field">
            <label htmlFor="dog-sex">Пол</label>
            <select
              id="dog-sex"
              name="sex"
              value={form.sex}
              onChange={(event) => {
                setForm((current) => ({ ...current, sex: event.target.value as DogSex }));
                setSaved(false);
              }}
            >
              <option value="UNKNOWN">Не указывать</option>
              <option value="MALE">Мальчик</option>
              <option value="FEMALE">Девочка</option>
            </select>
          </div>

          <div className="form-field">
            <label htmlFor="dog-notes">Заметки о поведении</label>
            <textarea
              id="dog-notes"
              name="notes"
              rows={4}
              value={form.notes}
              onChange={(event) => {
                setForm((current) => ({ ...current, notes: event.target.value }));
                setSaved(false);
              }}
              maxLength={1000}
            />
            <p className="form-hint">Заметки видны только владельцу и не попадают в публичную карточку.</p>
          </div>

          {error ? <p className="form-error" role="alert">{error}</p> : null}
          {saved ? (
            <p className="success-note" role="status">
              Профиль сохранён
            </p>
          ) : null}

          <div className="form-actions">
            <button className="button button--primary" type="submit" disabled={pending}>
              {pending ? "Сохраняем…" : "Сохранить"}
            </button>
            <Link className="button button--secondary" href="/dog">
              К списку
            </Link>
          </div>
        </form>
      </div>
      ) : (
        <div className="dog-form card">
          <h2 className="section-title">Основные данные</h2>
          <p className="form-hint">
            Только просмотр: изменять профиль собаки могут владелец и семейный администратор.
          </p>
          <div className="form-actions">
            <Link className="button button--secondary" href="/dog">
              К списку
            </Link>
          </div>
        </div>
      )}

      <div className="card">
        <h2 className="section-title">Паспорт и публичная карточка</h2>
        <p className="form-hint">
          Дополнительные сведения для ветеринара, микрочип, печатный паспорт и
          настройка того, какие поля видны в публичной карточке.
        </p>
        <div className="section-actions">
          <Link className="button button--secondary" href={`/dog/${dog.id}/passport`}>
            Открыть паспорт
          </Link>
          {dog.publicProfile ? (
            <Link className="button button--secondary" href={`/dogs/${dog.id}`}>
              Публичная карточка
            </Link>
          ) : null}
        </div>
      </div>

      {isOwner ? (
      <div className="danger-zone card">
        <h2 className="danger-zone__title">Удаление профиля</h2>
        <p className="danger-zone__description">
          Профиль, фото, журнал здоровья и напоминания будут удалены. Восстановить их нельзя.
        </p>

        {confirmingDelete ? (
          <div className="danger-zone__confirm">
            <button
              className="button button--danger"
              type="button"
              onClick={onDelete}
              disabled={pending}
            >
              {pending ? "Удаляем…" : "Да, удалить"}
            </button>
            <button
              className="button button--secondary"
              type="button"
              onClick={() => setConfirmingDelete(false)}
              disabled={pending}
            >
              Отмена
            </button>
          </div>
        ) : (
          <button
            className="button button--secondary"
            type="button"
            onClick={() => setConfirmingDelete(true)}
          >
            Удалить профиль собаки
          </button>
        )}
      </div>
      ) : null}
    </Screen>
  );
}
