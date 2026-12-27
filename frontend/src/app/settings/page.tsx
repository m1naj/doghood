"use client";

import Link from "next/link";
import { useState, type FormEvent } from "react";
import { Screen } from "@/components/Screen";
import { api, errorMessage } from "@/lib/api";
import { useAuth } from "@/lib/auth-store";
import { useTheme, type ThemePreference } from "@/lib/theme-store";

const THEME_OPTIONS: Array<{
  value: ThemePreference;
  label: string;
  hint: string;
}> = [
  { value: "system", label: "Системная", hint: "Как на устройстве" },
  { value: "light", label: "Светлая", hint: "Дневной режим" },
  { value: "dark", label: "Тёмная", hint: "Для вечера" },
];

function ThemeGlyph({ value }: { value: ThemePreference }) {
  if (value === "light") {
    return (
      <svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" aria-hidden="true">
        <circle cx="12" cy="12" r="4" />
        <path d="M12 2.5v2.2M12 19.3v2.2M4.9 4.9l1.6 1.6M17.5 17.5l1.6 1.6M2.5 12h2.2M19.3 12h2.2M4.9 19.1l1.6-1.6M17.5 6.5l1.6-1.6" />
      </svg>
    );
  }
  if (value === "dark") {
    return (
      <svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
        <path d="M20.2 14.4A8.5 8.5 0 0 1 9.6 3.8 8.5 8.5 0 1 0 20.2 14.4Z" />
      </svg>
    );
  }
  return (
    <svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <rect x="3" y="4" width="18" height="13" rx="2.5" />
      <path d="M8 21h8M12 17v4" />
    </svg>
  );
}

export default function SettingsPage() {
  const { token, profile } = useAuth();
  const { theme, resolvedTheme, setTheme } = useTheme();
  const canModerate = profile?.role === "MODERATOR" || profile?.role === "ADMIN";
  const isAdmin = profile?.role === "ADMIN";

  const [currentPassword, setCurrentPassword] = useState("");
  const [newPassword, setNewPassword] = useState("");
  const [confirmPassword, setConfirmPassword] = useState("");
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  async function onChangePassword(event: FormEvent<HTMLFormElement>): Promise<void> {
    event.preventDefault();
    if (saving || !token) return;
    setError(null);
    setNotice(null);
    if (!currentPassword) {
      setError("Введите текущий пароль.");
      return;
    }
    if (newPassword.length < 8) {
      setError("Новый пароль должен содержать минимум 8 символов.");
      return;
    }
    if (newPassword.length > 128) {
      setError("Новый пароль слишком длинный.");
      return;
    }
    if (newPassword === currentPassword) {
      setError("Новый пароль должен отличаться от текущего.");
      return;
    }
    if (confirmPassword !== newPassword) {
      setError("Пароли не совпадают. Повторите новый пароль.");
      return;
    }
    setSaving(true);
    try {
      await api.changePassword(token, { currentPassword, newPassword });
      setCurrentPassword("");
      setNewPassword("");
      setConfirmPassword("");
      setNotice("Пароль изменён. Другие сеансы завершены.");
    } catch (cause) {
      setError(errorMessage(cause));
    } finally {
      setSaving(false);
    }
  }

  return (
    <Screen title="Настройки" subtitle="Внешний вид, безопасность и уведомления">
      <div className="settings-page">
        <section className="settings-section card" aria-labelledby="settings-appearance-title">
          <div className="settings-section__head">
            <div>
              <h2 className="section-title" id="settings-appearance-title">
                Оформление
              </h2>
              <p className="form-hint">
                Выберите тему приложения. «Системная» следует настройке iOS или Android.
              </p>
            </div>
            <span className="settings-current-pill">
              {resolvedTheme === "dark" ? "Тёмная" : "Светлая"}
            </span>
          </div>
          <div className="theme-options" role="group" aria-label="Тема оформления">
            {THEME_OPTIONS.map((option) => {
              const active = theme === option.value;
              return (
                <button
                  key={option.value}
                  type="button"
                  className={active ? "theme-option theme-option--active" : "theme-option"}
                  aria-pressed={active}
                  onClick={() => setTheme(option.value)}
                >
                  <span className="theme-option__icon">
                    <ThemeGlyph value={option.value} />
                  </span>
                  <span className="theme-option__label">{option.label}</span>
                  <span className="theme-option__hint">{option.hint}</span>
                </button>
              );
            })}
          </div>
        </section>

        <section className="settings-section card" aria-labelledby="settings-security-title">
          <div className="settings-section__head">
            <div>
              <h2 className="section-title" id="settings-security-title">
                Безопасность
              </h2>
              <p className="form-hint">
                Смена пароля завершит сеансы на других устройствах. Текущее устройство останется в аккаунте.
              </p>
            </div>
          </div>
          {!token ? (
            <div className="settings-inline-cta">
              <p className="form-hint">Войдите в аккаунт, чтобы сменить пароль.</p>
              <Link className="button button--secondary" href="/login?next=/settings">
                Войти
              </Link>
            </div>
          ) : (
            <form className="settings-form" onSubmit={onChangePassword} noValidate>
              <div className="form-field">
                <label htmlFor="settings-current-password">Текущий пароль</label>
                <input
                  id="settings-current-password"
                  name="current-password"
                  type="password"
                  autoComplete="current-password"
                  value={currentPassword}
                  onChange={(event) => {
                    setCurrentPassword(event.target.value);
                    setError(null);
                    setNotice(null);
                  }}
                  disabled={saving}
                  required
                />
              </div>
              <div className="settings-form__grid">
                <div className="form-field">
                  <label htmlFor="settings-new-password">Новый пароль</label>
                  <input
                    id="settings-new-password"
                    name="new-password"
                    type="password"
                    autoComplete="new-password"
                    value={newPassword}
                    onChange={(event) => {
                      setNewPassword(event.target.value);
                      setError(null);
                      setNotice(null);
                    }}
                    disabled={saving}
                    minLength={8}
                    maxLength={128}
                    required
                  />
                  <p className="form-hint">Минимум 8 символов.</p>
                </div>
                <div className="form-field">
                  <label htmlFor="settings-confirm-password">Повторите новый пароль</label>
                  <input
                    id="settings-confirm-password"
                    name="confirm-password"
                    type="password"
                    autoComplete="new-password"
                    value={confirmPassword}
                    onChange={(event) => {
                      setConfirmPassword(event.target.value);
                      setError(null);
                      setNotice(null);
                    }}
                    disabled={saving}
                    maxLength={128}
                    required
                  />
                </div>
              </div>
              {error ? (
                <p className="form-error" role="alert">
                  {error}
                </p>
              ) : null}
              {notice ? (
                <p className="success-banner" role="status">
                  {notice}
                </p>
              ) : null}
              <div className="form-actions">
                <button type="submit" className="button button--primary" disabled={saving}>
                  {saving ? "Сохраняем…" : "Изменить пароль"}
                </button>
              </div>
            </form>
          )}
        </section>

        <section className="settings-section card" aria-labelledby="settings-notifications-title">
          <div className="settings-list">
            <Link className="settings-row" href={token ? "/notifications" : "/login?next=/notifications"}>
              <span className="settings-row__icon" aria-hidden="true">
                <svg viewBox="0 0 24 24" width="21" height="21" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round">
                  <path d="M18 8a6 6 0 0 0-12 0c0 7-3 7-3 9h18c0-2-3-2-3-9Z" />
                  <path d="M10 21h4" />
                </svg>
              </span>
              <span className="settings-row__body">
                <span className="settings-row__title" id="settings-notifications-title">
                  Уведомления
                </span>
                <span className="settings-row__hint">
                  Напоминания, потеряшки, модерация и сообщество — email и push
                </span>
              </span>
              <span className="settings-row__chevron" aria-hidden="true">›</span>
            </Link>
            {token ? (
              <Link className="settings-row" href="/profile">
                <span className="settings-row__icon" aria-hidden="true">
                  <svg viewBox="0 0 24 24" width="21" height="21" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round">
                    <circle cx="12" cy="8" r="3.5" />
                    <path d="M5 20c0-3.6 3.1-6 7-6s7 2.4 7 6" />
                  </svg>
                </span>
                <span className="settings-row__body">
                  <span className="settings-row__title">Аккаунт и профиль</span>
                  <span className="settings-row__hint">
                    {profile?.email ?? "Публичный профиль, город, экспорт и удаление данных"}
                  </span>
                </span>
                <span className="settings-row__chevron" aria-hidden="true">›</span>
              </Link>
            ) : null}
            {canModerate ? (
              <Link
                className="settings-row"
                href="/moderation"
                aria-label="Открыть очередь модерации"
              >
                <span className="settings-row__icon" aria-hidden="true">
                  <svg viewBox="0 0 24 24" width="21" height="21" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round">
                    <path d="M12 3.5 5 6v5.5c0 4.2 2.8 7.5 7 9 4.2-1.5 7-4.8 7-9V6l-7-2.5Z" />
                    <path d="m9 12 2 2 4-4" />
                  </svg>
                </span>
                <span className="settings-row__body">
                  <span className="settings-row__title">Модерация</span>
                  <span className="settings-row__hint">
                    Очередь публикаций, отзывов, комментариев и фото
                  </span>
                </span>
                <span className="settings-row__chevron" aria-hidden="true">›</span>
              </Link>
            ) : null}
            {isAdmin ? (
              <Link
                className="settings-row"
                href="/admin"
                aria-label="Открыть админ-панель"
              >
                <span className="settings-row__icon" aria-hidden="true">
                  <svg viewBox="0 0 24 24" width="21" height="21" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round">
                    <rect x="4" y="4" width="6.5" height="6.5" rx="1.5" />
                    <rect x="13.5" y="4" width="6.5" height="6.5" rx="1.5" />
                    <rect x="4" y="13.5" width="6.5" height="6.5" rx="1.5" />
                    <rect x="13.5" y="13.5" width="6.5" height="6.5" rx="1.5" />
                  </svg>
                </span>
                <span className="settings-row__body">
                  <span className="settings-row__title">Админ-панель</span>
                  <span className="settings-row__hint">
                    Пользователи, жалобы, апелляции, публикации и журнал
                  </span>
                </span>
                <span className="settings-row__chevron" aria-hidden="true">›</span>
              </Link>
            ) : null}
            <Link className="settings-row" href="/rules">
              <span className="settings-row__icon" aria-hidden="true">
                <svg viewBox="0 0 24 24" width="21" height="21" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round">
                  <path d="M7 4h10a1.5 1.5 0 0 1 1.5 1.5V20l-6.5-3-6.5 3V5.5A1.5 1.5 0 0 1 7 4Z" />
                  <path d="M9 8.5h6M9 12h6" />
                </svg>
              </span>
              <span className="settings-row__body">
                <span className="settings-row__title">Правила площадки</span>
                <span className="settings-row__hint">
                  Публикации, потеряшки, модерация, жалобы и блокировки
                </span>
              </span>
              <span className="settings-row__chevron" aria-hidden="true">›</span>
            </Link>
            <Link className="settings-row" href="/blocks">
              <span className="settings-row__icon" aria-hidden="true">
                <svg viewBox="0 0 24 24" width="21" height="21" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round">
                  <circle cx="12" cy="12" r="8.5" />
                  <path d="m6 6 12 12" />
                </svg>
              </span>
              <span className="settings-row__body">
                <span className="settings-row__title">Заблокированные авторы</span>
                <span className="settings-row__hint">Кого не видно в ленте, отзывах и карточках</span>
              </span>
              <span className="settings-row__chevron" aria-hidden="true">›</span>
            </Link>
          </div>
        </section>

        <p className="settings-footnote">
          Doghood · тема применяется сразу и запоминается на этом устройстве
        </p>
      </div>
    </Screen>
  );
}
