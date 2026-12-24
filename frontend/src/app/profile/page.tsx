"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState, type FormEvent } from "react";
import { CityPicker } from "@/components/CityPicker";
import { Screen } from "@/components/Screen";
import { StatePanel } from "@/components/StatePanel";
import { api, errorMessage, type City } from "@/lib/api";
import { useAuth } from "@/lib/auth-store";

const DELETE_CONFIRMATION = "УДАЛИТЬ";

export default function ProfilePage() {
  const router = useRouter();
  const { token, profile, signOut, changeCity, deleteAccount, refreshProfile } = useAuth();
  const [pending, setPending] = useState(false);
  const [editingCity, setEditingCity] = useState(false);
  const [selectedCity, setSelectedCity] = useState<City | null>(null);
  const [cityPending, setCityPending] = useState(false);
  const [cityError, setCityError] = useState<string | null>(null);
  const [citySuccess, setCitySuccess] = useState<string | null>(null);
  const [exportPending, setExportPending] = useState(false);
  const [exportError, setExportError] = useState<string | null>(null);
  const [exportNotice, setExportNotice] = useState<string | null>(null);
  const [deleteOpen, setDeleteOpen] = useState(false);
  const [deletePassword, setDeletePassword] = useState("");
  const [deleteConfirmation, setDeleteConfirmation] = useState("");
  const [deletePending, setDeletePending] = useState(false);
  const [deleteError, setDeleteError] = useState<string | null>(null);
  const [deleted, setDeleted] = useState(false);

  const [phoneInput, setPhoneInput] = useState(profile?.phone ?? "");
  const [phoneSent, setPhoneSent] = useState(false);
  const [phoneSentTo, setPhoneSentTo] = useState<string | null>(null);
  const [phoneCode, setPhoneCode] = useState("");
  const [phonePending, setPhonePending] = useState(false);
  const [phoneVerifyPending, setPhoneVerifyPending] = useState(false);
  const [phoneError, setPhoneError] = useState<string | null>(null);
  const [phoneNotice, setPhoneNotice] = useState<string | null>(null);

  if (deleted) {
    return (
      <Screen title="Профиль" subtitle="Аккаунт, семья и приватность">
        <StatePanel
          kind="empty"
          title="Аккаунт удалён"
          description="Профиль, собаки, файлы, записи и публикации удалены. Исходный email снова можно использовать для новой регистрации."
          action={{ href: "/register", label: "Создать новый аккаунт" }}
        />
      </Screen>
    );
  }

  if (!token) {
    return (
      <Screen title="Профиль" subtitle="Аккаунт, семья и приватность">
        <StatePanel
          kind="empty"
          title="Войдите в аккаунт"
          description="После входа здесь появятся город, язык и настройки приватности."
          action={{ href: "/login", label: "Войти" }}
        />
      </Screen>
    );
  }

  if (!profile) {
    return (
      <Screen title="Профиль" subtitle="Аккаунт, семья и приватность">
        <StatePanel kind="loading" title="Загружаем профиль" description="Подождите немного." />
      </Screen>
    );
  }

  if (!profile.onboardingCompleted || !profile.city) {
    return (
      <Screen title="Профиль" subtitle="Аккаунт, семья и приватность">
        <StatePanel
          kind="disabled"
          title="Выберите город"
          description="Без города мы не сможем показывать релевантные места и напоминания."
          action={{ href: "/onboarding", label: "Настроить профиль" }}
        />
      </Screen>
    );
  }

  const authToken = token;
  const currentCity = profile.city;
  const canModerate = profile.role === "MODERATOR" || profile.role === "ADMIN";
  const cityChanged = Boolean(selectedCity && selectedCity.id !== currentCity.id);

  async function onLogout() {
    setPending(true);
    try {
      await signOut();
      router.push("/");
    } finally {
      setPending(false);
    }
  }

  function openCityEditor() {
    setSelectedCity(currentCity);
    setCityError(null);
    setCitySuccess(null);
    setEditingCity(true);
  }

  function closeCityEditor() {
    setEditingCity(false);
    setCityError(null);
    setSelectedCity(null);
  }

  async function onSaveCity() {
    if (!selectedCity) {
      setCityError("Выберите город из списка.");
      return;
    }
    if (selectedCity.id === currentCity.id) {
      setCityError("Этот город уже выбран.");
      return;
    }
    setCityPending(true);
    setCityError(null);
    setCitySuccess(null);
    try {
      const updated = await changeCity(selectedCity.id);
      setCitySuccess(
        `Город изменён: ${updated.city?.name ?? selectedCity.name}. Поиск мест теперь использует его центр.`,
      );
      setEditingCity(false);
      setSelectedCity(null);
    } catch (cause) {
      setCityError(errorMessage(cause));
    } finally {
      setCityPending(false);
    }
  }

  async function onRequestPhoneCode() {
    if (!authToken) return;
    if (!phoneInput.trim()) {
      setPhoneError("Укажите номер телефона.");
      return;
    }
    setPhonePending(true);
    setPhoneError(null);
    setPhoneNotice(null);
    try {
      const response = await api.requestPhoneCode(authToken, phoneInput.trim());
      setPhoneInput(response.phone);
      setPhoneSentTo(response.phone);
      setPhoneSent(true);
      setPhoneCode("");
      setPhoneNotice("Код подтверждения отправлен на вашу почту (тестовый режим).");
    } catch (cause) {
      setPhoneError(errorMessage(cause));
    } finally {
      setPhonePending(false);
    }
  }

  async function onVerifyPhoneCode(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!authToken) return;
    const code = phoneCode.trim();
    if (!/^[0-9]{6}$/.test(code)) {
      setPhoneError("Введите 6-значный код из письма.");
      return;
    }
    setPhoneVerifyPending(true);
    setPhoneError(null);
    setPhoneNotice(null);
    try {
      const result = await api.verifyPhoneCode(authToken, phoneInput.trim(), code);
      await refreshProfile();
      setPhoneSent(false);
      setPhoneCode("");
      setPhoneNotice(
        result.trustedPublisher
          ? "Телефон подтверждён. Вы стали доверенным автором — ваши публикации теперь выходят без модерации."
          : "Телефон подтверждён.",
      );
    } catch (cause) {
      setPhoneError(errorMessage(cause));
    } finally {
      setPhoneVerifyPending(false);
    }
  }

  async function onExport() {
    setExportPending(true);
    setExportError(null);
    setExportNotice(null);
    try {
      const { blob, filename } = await api.downloadAccountExport(authToken);
      const url = URL.createObjectURL(blob);
      const link = document.createElement("a");
      link.href = url;
      link.download = filename;
      link.rel = "noopener";
      document.body.appendChild(link);
      link.click();
      link.remove();
      window.setTimeout(() => URL.revokeObjectURL(url), 0);
      setExportNotice(
        `Файл ${filename} сохранён в загрузки. Ссылки на вложения внутри него действуют 1 час.`,
      );
    } catch (cause) {
      setExportError(errorMessage(cause));
    } finally {
      setExportPending(false);
    }
  }

  function openDeleteForm() {
    setDeletePassword("");
    setDeleteConfirmation("");
    setDeleteError(null);
    setDeleteOpen(true);
  }

  function closeDeleteForm() {
    if (deletePending) return;
    setDeleteOpen(false);
    setDeletePassword("");
    setDeleteConfirmation("");
    setDeleteError(null);
  }

  async function onDeleteAccount(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (deletePending) return;
    if (!deletePassword) {
      setDeleteError("Введите текущий пароль аккаунта.");
      return;
    }
    if (deleteConfirmation.trim() !== DELETE_CONFIRMATION) {
      setDeleteError("Для подтверждения введите слово УДАЛИТЬ заглавными буквами.");
      return;
    }
    setDeletePending(true);
    setDeleteError(null);
    try {
      await deleteAccount(deletePassword, deleteConfirmation.trim());
      setDeleted(true);
    } catch (cause) {
      setDeleteError(errorMessage(cause));
    } finally {
      setDeletePending(false);
    }
  }

  return (
    <Screen title="Профиль" subtitle="Аккаунт, семья и приватность">
      <div className="profile-stack">
        <div className="profile-card card">
          <dl className="profile-list">
            <div className="profile-list__row">
              <dt>Email</dt>
              <dd>{profile.email}</dd>
            </div>
            <div className="profile-list__row">
              <dt>Город</dt>
              <dd>
                <span>
                  {currentCity.name}
                  {currentCity.region && currentCity.region !== currentCity.name
                    ? ` · ${currentCity.region}`
                    : ""}
                </span>
                {currentCity.demo ? <span className="badge">демо</span> : null}
              </dd>
            </div>
            <div className="profile-list__row">
              <dt>Язык</dt>
              <dd>Русский</dd>
            </div>
          </dl>
          <div className="form-actions">
            {!editingCity ? (
              <button
                className="button button--secondary"
                type="button"
                onClick={openCityEditor}
                disabled={cityPending}
              >
                Сменить город
              </button>
            ) : null}
            <button
              className="button button--secondary"
              type="button"
              onClick={onLogout}
              disabled={pending}
            >
              {pending ? "Выходим…" : "Выйти"}
            </button>
          </div>
        </div>

        {citySuccess ? (
          <p className="success-note" role="status">
            {citySuccess}
          </p>
        ) : null}

        {editingCity ? (
          <section className="card city-form" aria-labelledby="profile-city-title">
            <h2 className="section-title" id="profile-city-title">
              Сменить город
            </h2>
            <p className="form-hint">
              Поиск мест рядом и новые предложения мест будут привязаны к выбранному городу.
              Уже созданные напоминания сохранят свой часовой пояс.
            </p>
            <CityPicker
              token={authToken}
              selectedCityId={selectedCity?.id ?? currentCity.id}
              onSelect={(city) => {
                setSelectedCity(city);
                setCityError(null);
              }}
            />
            <p className="city-selection" role="status">
              {selectedCity
                ? `Выбран город: ${selectedCity.name}${selectedCity.region && selectedCity.region !== selectedCity.name ? ` (${selectedCity.region})` : ""}.`
                : "Город пока не выбран."}
            </p>
            {cityError ? (
              <p className="form-error" role="alert">
                {cityError}
              </p>
            ) : null}
            <div className="form-actions">
              <button
                className="button button--primary"
                type="button"
                onClick={onSaveCity}
                disabled={cityPending || !cityChanged}
              >
                {cityPending ? "Сохраняем…" : "Сохранить город"}
              </button>
              <button
                className="button button--secondary"
                type="button"
                onClick={closeCityEditor}
                disabled={cityPending}
              >
                Отмена
              </button>
            </div>
          </section>
        ) : null}

        <section className="card profile-phone" aria-labelledby="profile-phone-title">
          <div className="profile-phone__header">
            <h2 className="section-title" id="profile-phone-title">
              Телефон и доверенный автор
            </h2>
            <span className={profile.trustedPublisher ? "badge" : "badge badge--muted"}>
              {profile.trustedPublisher ? "Доверенный автор" : "Обычный автор"}
            </span>
          </div>
          {profile.trustedPublisher ? (
            <p className="form-hint">
              Ваши посты в сообществе, объявления о потеряшках, отзывы и места публикуются
              сразу, без проверки модератором. Флаг выдан{" "}
              {profile.trustedSource === "MANUAL"
                ? "администратором"
                : "после подтверждения email и телефона"}
              .
            </p>
          ) : (
            <p className="form-hint">
              Подтвердите телефон вместе с email или попросите администратора выдать флаг
              «Доверенный автор». Доверенные авторы публикуют посты, объявления, отзывы и
              места сразу, без модерации.
            </p>
          )}
          {profile.phoneVerified ? (
            <p className="success-note" role="status">
              Телефон подтверждён: {profile.phone}
            </p>
          ) : !phoneSent ? (
            <div className="profile-phone__request">
              <div className="form-field">
                <label htmlFor="profile-phone-input">Номер телефона</label>
                <input
                  id="profile-phone-input"
                  type="tel"
                  inputMode="tel"
                  autoComplete="tel"
                  value={phoneInput}
                  maxLength={32}
                  placeholder="+7 999 123-45-67"
                  disabled={phonePending}
                  onChange={(event) => {
                    setPhoneInput(event.target.value);
                    setPhoneError(null);
                  }}
                />
                <p className="form-hint">
                  Пока SMS-шлюз не подключён, код приходит на вашу почту (тестовый режим).
                </p>
              </div>
              <button
                type="button"
                className="button button--secondary"
                onClick={() => void onRequestPhoneCode()}
                disabled={phonePending || !phoneInput.trim()}
              >
                {phonePending ? "Отправляем…" : "Получить код"}
              </button>
            </div>
          ) : (
            <form className="profile-phone__verify" onSubmit={onVerifyPhoneCode} noValidate>
              <p className="form-hint">
                Код отправлен на почту для номера {phoneSentTo}. Введите 6 цифр из письма.
              </p>
              <div className="form-field">
                <label htmlFor="profile-phone-code">Код из письма</label>
                <input
                  id="profile-phone-code"
                  type="text"
                  inputMode="numeric"
                  autoComplete="one-time-code"
                  maxLength={6}
                  value={phoneCode}
                  disabled={phoneVerifyPending}
                  onChange={(event) => {
                    setPhoneCode(event.target.value.replace(/[^0-9]/g, ""));
                    setPhoneError(null);
                  }}
                />
              </div>
              <div className="form-actions">
                <button
                  type="submit"
                  className="button button--primary"
                  disabled={phoneVerifyPending || phoneCode.length !== 6}
                >
                  {phoneVerifyPending ? "Проверяем…" : "Подтвердить телефон"}
                </button>
                <button
                  type="button"
                  className="button button--secondary"
                  disabled={phonePending || phoneVerifyPending}
                  onClick={() => void onRequestPhoneCode()}
                >
                  {phonePending ? "Отправляем…" : "Отправить код ещё раз"}
                </button>
              </div>
            </form>
          )}
          {phoneError ? (
            <p className="form-error" role="alert">
              {phoneError}
            </p>
          ) : null}
          {phoneNotice ? (
            <p className="success-note" role="status">
              {phoneNotice}
            </p>
          ) : null}
        </section>

        <section className="card profile-lifecycle" aria-labelledby="profile-export-title">
          <div>
            <h2 className="section-title" id="profile-export-title">
              Экспорт данных
            </h2>
            <p className="form-hint">
              Скачайте копию своих данных в формате JSON: профиль, собаки, вложения,
              медкарта, напоминания, публикации, отзывы, жалобы, апелляции и
              блокировки. Пароли, сессии и данные других пользователей в файл не
              попадают.
            </p>
          </div>
          <div className="form-actions">
            <button
              className="button button--secondary"
              type="button"
              onClick={onExport}
              disabled={exportPending || deletePending}
            >
              {exportPending ? "Готовим файл…" : "Скачать мои данные"}
            </button>
          </div>
          {exportNotice ? (
            <p className="success-note" role="status">
              {exportNotice}
            </p>
          ) : null}
          {exportError ? (
            <p className="form-error" role="alert">
              {exportError}
            </p>
          ) : null}
        </section>

        <section className="card profile-moderation-entry" aria-labelledby="profile-family-title">
          <div>
            <h2 className="section-title" id="profile-family-title">
              Семья и доступ
            </h2>
            <p className="form-hint">
              Пригласите близких к общим собакам: семейный администратор помогает с
              профилем, медкартой и напоминаниями, участник видит данные и отмечает
              напоминания.
            </p>
          </div>
          <Link className="button button--secondary" href="/family">
            Открыть семью и доступ
          </Link>
        </section>

        <section className="card profile-moderation-entry" aria-labelledby="profile-notifications-title">
          <div>
            <h2 className="section-title" id="profile-notifications-title">
              Уведомления
            </h2>
            <p className="form-hint">
              Выберите темы для писем и Web Push: напоминания, потеряшки, модерация
              и жизнь городского сообщества. Push подключается на устройстве.
            </p>
          </div>
          <Link className="button button--secondary" href="/notifications">
            Настроить уведомления
          </Link>
        </section>

        <section className="card profile-moderation-entry" aria-labelledby="profile-blocks-title">
          <div>
            <h2 className="section-title" id="profile-blocks-title">
              Заблокированные авторы
            </h2>
            <p className="form-hint">
              Управляйте авторами, чьи публикации, объявления, отзывы и публичные
              карточки скрыты от вас. Блокировка действует взаимно.
            </p>
          </div>
          <Link className="button button--secondary" href="/blocks">
            Открыть блокировки
          </Link>
        </section>

        {canModerate ? (
          <section className="card profile-moderation-entry" aria-labelledby="profile-moderation-title">
            <div>
              <h2 className="section-title" id="profile-moderation-title">
                Модерация
              </h2>
              <p className="form-hint">
                Очередь предложений мест и отзывов пользователей.
              </p>
            </div>
            <Link className="button button--secondary" href="/moderation">
              Открыть очередь модерации
            </Link>
          </section>
        ) : null}

        {profile.role === "ADMIN" ? (
          <section className="card profile-moderation-entry" aria-labelledby="profile-admin-title">
            <div>
              <h2 className="section-title" id="profile-admin-title">
                Админ-панель
              </h2>
              <p className="form-hint">
                Пользователи и модераторы, жалобы, апелляции, публикации, блокировки и
                журнал действий.
              </p>
            </div>
            <Link className="button button--secondary" href="/admin">
              Открыть админ-панель
            </Link>
          </section>
        ) : null}

        <section className="card profile-danger" aria-labelledby="profile-danger-title">
          <div>
            <h2 className="section-title" id="profile-danger-title">
              Удаление аккаунта
            </h2>
            <p className="form-hint">
              Действие необратимо. Профиль, собаки, фото и медкарта, напоминания,
              публикации, отзывы, жалобы, апелляции и блокировки удаляются сразу.
              Исходный email освобождается, войти в старый аккаунт больше нельзя.
            </p>
          </div>
          {deleteOpen ? (
            <form className="profile-delete-form" onSubmit={onDeleteAccount} noValidate>
              <div className="form-field">
                <label htmlFor="delete-account-password">Текущий пароль</label>
                <input
                  id="delete-account-password"
                  name="delete-password"
                  type="password"
                  autoComplete="current-password"
                  value={deletePassword}
                  onChange={(event) => {
                    setDeletePassword(event.target.value);
                    setDeleteError(null);
                  }}
                  disabled={deletePending}
                  required
                />
              </div>
              <div className="form-field">
                <label htmlFor="delete-account-confirmation">
                  Для подтверждения введите слово УДАЛИТЬ
                </label>
                <input
                  id="delete-account-confirmation"
                  name="delete-confirmation"
                  type="text"
                  autoComplete="off"
                  autoCapitalize="characters"
                  spellCheck={false}
                  value={deleteConfirmation}
                  onChange={(event) => {
                    setDeleteConfirmation(event.target.value);
                    setDeleteError(null);
                  }}
                  disabled={deletePending}
                  required
                />
              </div>
              {deleteError ? (
                <p className="form-error" role="alert">
                  {deleteError}
                </p>
              ) : null}
              <div className="form-actions">
                <button
                  className="button button--danger"
                  type="submit"
                  disabled={deletePending || exportPending}
                >
                  {deletePending ? "Удаляем аккаунт…" : "Удалить аккаунт навсегда"}
                </button>
                <button
                  className="button button--secondary"
                  type="button"
                  onClick={closeDeleteForm}
                  disabled={deletePending}
                >
                  Отмена
                </button>
              </div>
            </form>
          ) : (
            <div className="form-actions">
              <button
                className="button button--danger"
                type="button"
                onClick={openDeleteForm}
                disabled={pending || exportPending}
              >
                Удалить аккаунт
              </button>
            </div>
          )}
        </section>
      </div>
    </Screen>
  );
}
