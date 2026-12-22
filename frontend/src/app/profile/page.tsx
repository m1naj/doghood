"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { CityPicker } from "@/components/CityPicker";
import { Screen } from "@/components/Screen";
import { StatePanel } from "@/components/StatePanel";
import { errorMessage, type City } from "@/lib/api";
import { useAuth } from "@/lib/auth-store";

export default function ProfilePage() {
  const router = useRouter();
  const { token, profile, signOut, changeCity } = useAuth();
  const [pending, setPending] = useState(false);
  const [editingCity, setEditingCity] = useState(false);
  const [selectedCity, setSelectedCity] = useState<City | null>(null);
  const [cityPending, setCityPending] = useState(false);
  const [cityError, setCityError] = useState<string | null>(null);
  const [citySuccess, setCitySuccess] = useState<string | null>(null);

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
      </div>
    </Screen>
  );
}
