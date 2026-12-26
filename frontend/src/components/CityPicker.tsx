"use client";

import { useEffect, useState } from "react";
import { api, errorMessage, type City } from "@/lib/api";

type CityPickerProps = {
  token: string | null;
  selectedCityId: string | null;
  onSelect: (city: City) => void;
};

type LoadStatus = "loading" | "ready" | "error";

const SEARCH_DEBOUNCE_MS = 250;
const CITY_LIMIT = 20;

export function CityPicker({ token, selectedCityId, onSelect }: CityPickerProps) {
  const [query, setQuery] = useState("");
  const [cities, setCities] = useState<City[]>([]);
  const [status, setStatus] = useState<LoadStatus>("loading");
  const [error, setError] = useState<string | null>(null);
  const [reloadKey, setReloadKey] = useState(0);
  const trimmedQuery = query.trim();

  useEffect(() => {
    let cancelled = false;

    const timer = setTimeout(
      () => {
        setStatus("loading");
        setError(null);
        api
          .getCities(token, { q: trimmedQuery || undefined, limit: CITY_LIMIT })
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
      },
      trimmedQuery ? SEARCH_DEBOUNCE_MS : 0,
    );

    return () => {
      cancelled = true;
      clearTimeout(timer);
    };
  }, [token, trimmedQuery, reloadKey]);

  const reachedLimit = status === "ready" && cities.length >= CITY_LIMIT;

  return (
    <div className="city-picker">
      <div className="form-field">
        <label htmlFor="city-search">Поиск города</label>
        <input
          id="city-search"
          type="search"
          value={query}
          maxLength={80}
          placeholder="Начните вводить название"
          autoComplete="off"
          onChange={(event) => {
            setQuery(event.target.value);
            setStatus("loading");
            setError(null);
          }}
        />
        <p className="form-hint">
          Поиск идёт по всем городам России: например, Москва, Новосибирск, Владивосток.
        </p>
      </div>

      {status === "loading" ? (
        <p className="city-picker__status" role="status">
          Загружаем города…
        </p>
      ) : null}

      {status === "error" ? (
        <div className="city-picker__error">
          <p className="form-error" role="alert">
            {error ?? "Не удалось загрузить города."}
          </p>
          <button
            type="button"
            className="button button--secondary"
            onClick={() => {
              setStatus("loading");
              setError(null);
              setReloadKey((key) => key + 1);
            }}
          >
            Повторить
          </button>
        </div>
      ) : null}

      {status === "ready" && cities.length === 0 ? (
        <div className="state-panel state-panel--empty city-picker__empty">
          <p className="state-panel__title">Город не найден</p>
          <p className="state-panel__description">
            Проверьте написание или попробуйте другой запрос.
          </p>
        </div>
      ) : null}

      {status === "ready" && cities.length > 0 ? (
        <>
          <p className="city-picker__heading">
            {trimmedQuery ? "Результаты поиска" : "Города"}
          </p>
          <ul className="city-picker__list" aria-label="Города">
            {cities.map((city) => {
              const selected = selectedCityId === city.id;
              return (
                <li key={city.id}>
                  <button
                    type="button"
                    className={
                      selected
                        ? "city-option city-option--selected"
                        : "city-option"
                    }
                    aria-pressed={selected}
                    onClick={() => onSelect(city)}
                  >
                    <span className="city-option__name">{city.name}</span>
                    {city.region && city.region !== city.name ? (
                      <span className="city-option__region">{city.region}</span>
                    ) : null}
                    {city.isLaunchCity ? (
                      <span className="badge badge--trusted city-option__launch">
                        Пилотный город
                      </span>
                    ) : null}
                  </button>
                </li>
              );
            })}
          </ul>
          {reachedLimit ? (
            <p className="form-hint">
              Показаны первые {CITY_LIMIT} городов. Уточните запрос, если нужного города нет
              в списке.
            </p>
          ) : null}
          {!trimmedQuery ? (
            <p className="form-hint">
              Новосибирск — пилотный город Doghood; остальные города пока тестовые. Чтобы
              найти любой другой город России, начните вводить название.
            </p>
          ) : null}
        </>
      ) : null}
    </div>
  );
}
