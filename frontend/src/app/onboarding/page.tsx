"use client";

import { useRouter } from "next/navigation";
import { useState, type FormEvent } from "react";
import { CityPicker } from "@/components/CityPicker";
import { Screen } from "@/components/Screen";
import { StatePanel } from "@/components/StatePanel";
import { errorMessage, type City } from "@/lib/api";
import { useAuth } from "@/lib/auth-store";

export default function OnboardingPage() {
  const router = useRouter();
  const { token, completeOnboarding } = useAuth();
  const [selectedCity, setSelectedCity] = useState<City | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [pending, setPending] = useState(false);

  if (!token) {
    return (
      <Screen title="Настройка профиля" subtitle="Город и язык интерфейса">
        <StatePanel
          kind="empty"
          title="Нужно войти в аккаунт"
          description="Мы сохраним город и язык после входа."
          action={{ href: "/login", label: "Войти" }}
        />
      </Screen>
    );
  }

  const authToken = token;

  async function onSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();

    if (!selectedCity) {
      setError("Выберите город, чтобы продолжить.");
      return;
    }

    setPending(true);
    setError(null);

    try {
      await completeOnboarding(selectedCity.id, "ru");
      router.push("/profile");
    } catch (cause) {
      setError(errorMessage(cause));
    } finally {
      setPending(false);
    }
  }

  return (
    <Screen title="Настройка профиля" subtitle="Город и язык интерфейса">
      <div className="auth-card card city-form">
        <p className="form-hint">
          Город нужен для поиска мест рядом, центра города как запасной точки поиска и
          часового пояса напоминаний. Позже его можно изменить в профиле.
        </p>
        <form onSubmit={onSubmit} noValidate>
          <CityPicker
            token={authToken}
            selectedCityId={selectedCity?.id ?? null}
            onSelect={(city) => {
              setSelectedCity(city);
              setError(null);
            }}
          />

          <p className="city-selection" role="status">
            {selectedCity
              ? `Выбран город: ${selectedCity.name}${selectedCity.region && selectedCity.region !== selectedCity.name ? ` (${selectedCity.region})` : ""}.`
              : "Город пока не выбран."}
          </p>

          <div className="form-field">
            <label htmlFor="onboarding-locale">Язык интерфейса</label>
            <select id="onboarding-locale" name="locale" defaultValue="ru" disabled>
              <option value="ru">Русский</option>
            </select>
            <p className="form-hint">Пока доступен только русский язык.</p>
          </div>

          {error ? (
            <p className="form-error" role="alert">
              {error}
            </p>
          ) : null}

          <button className="button button--primary" type="submit" disabled={pending}>
            {pending ? "Сохраняем…" : "Продолжить"}
          </button>
        </form>
      </div>
    </Screen>
  );
}
