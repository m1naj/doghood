"use client";

import { useRouter } from "next/navigation";
import { useEffect, useState, type FormEvent } from "react";
import { Screen } from "@/components/Screen";
import { StatePanel } from "@/components/StatePanel";
import { api, errorMessage, type City } from "@/lib/api";
import { useAuth } from "@/lib/auth-store";

export default function OnboardingPage() {
  const router = useRouter();
  const { token, completeOnboarding } = useAuth();
  const [cities, setCities] = useState<City[]>([]);
  const [selectedCity, setSelectedCity] = useState("");
  const [status, setStatus] = useState<"idle" | "loading" | "ready" | "error">(
    token ? "loading" : "idle",
  );
  const [error, setError] = useState<string | null>(null);
  const [pending, setPending] = useState(false);

  useEffect(() => {
    if (!token) return;

    let cancelled = false;

    api.getCities(token)
      .then((items) => {
        if (cancelled) return;
        setCities(items);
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
  }, [token]);

  if (!token || status === "idle") {
    return (
      <Screen title="Настройка профиля" subtitle="Город и язык интерфейса">
        <StatePanel
          kind="error"
          title="Нужно войти в аккаунт"
          description="Мы сохраним город и язык после входа."
          action={{ href: "/login", label: "Войти" }}
        />
      </Screen>
    );
  }

  if (status === "loading") {
    return (
      <Screen title="Настройка профиля" subtitle="Город и язык интерфейса">
        <StatePanel kind="loading" title="Загружаем города" description="Подождите немного." />
      </Screen>
    );
  }

  if (error) {
    return (
      <Screen title="Настройка профиля" subtitle="Город и язык интерфейса">
        <StatePanel kind="error" title="Не удалось загрузить города" description={error} />
      </Screen>
    );
  }

  if (cities.length === 0) {
    return (
      <Screen title="Настройка профиля" subtitle="Город и язык интерфейса">
        <StatePanel
          kind="empty"
          title="Список городов пуст"
          description="Пилотный город ещё не выбран. Мы не показываем выдуманные локации."
        />
      </Screen>
    );
  }

  async function onSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();

    if (!selectedCity) {
      setError("Выберите город, чтобы продолжить.");
      return;
    }

    setPending(true);
    setError(null);

    try {
      await completeOnboarding(selectedCity, "ru");
      router.push("/profile");
    } catch (cause) {
      setError(errorMessage(cause));
    } finally {
      setPending(false);
    }
  }

  return (
    <Screen title="Настройка профиля" subtitle="Это влияние на список nearby и уведомления">
      <div className="auth-card card">
        <form onSubmit={onSubmit} noValidate>
          <div className="form-field">
            <label htmlFor="onboarding-city">Город</label>
            <select
              id="onboarding-city"
              name="cityId"
              value={selectedCity}
              onChange={(event) => setSelectedCity(event.target.value)}
              required
            >
              <option value="">Выберите город</option>
              {cities.map((city) => (
                <option key={city.id} value={city.id}>
                  {city.name}{city.demo ? " — демо" : ""}
                </option>
              ))}
            </select>
            <p className="form-hint">Сейчас доступен только явно помеченный демо-город.</p>
          </div>

          <div className="form-field">
            <label htmlFor="onboarding-locale">Язык интерфейса</label>
            <select id="onboarding-locale" name="locale" defaultValue="ru" disabled>
              <option value="ru">Русский</option>
            </select>
          </div>

          {error ? <p className="form-error" role="alert">{error}</p> : null}

          <button className="button button--primary" type="submit" disabled={pending}>
            {pending ? "Сохраняем…" : "Продолжить"}
          </button>
        </form>
      </div>
    </Screen>
  );
}
