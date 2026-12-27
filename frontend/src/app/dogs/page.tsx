"use client";

import Link from "next/link";
import { useEffect, useState, type FormEvent } from "react";
import { AuthorLink } from "@/components/AuthorLink";
import { DogPhoto } from "@/components/DogPhoto";
import { PublicCityChooser } from "@/components/PublicCityChooser";
import { Screen } from "@/components/Screen";
import { StatePanel } from "@/components/StatePanel";
import {
  api,
  errorMessage,
  type City,
  type DogSex,
  type PublicDogProfile,
} from "@/lib/api";
import { useAuth } from "@/lib/auth-store";
import { formatAgeMonths, SEX_LABELS } from "@/lib/journal-format";

type LoadStatus = "idle" | "loading" | "ready" | "error";
type SexFilter = "ALL" | DogSex;

const PAGE_SIZE = 20;
const SEARCH_MAX_LENGTH = 80;

const SEX_FILTERS: Array<{ value: SexFilter; label: string }> = [
  { value: "ALL", label: "Любой" },
  { value: "MALE", label: SEX_LABELS.MALE },
  { value: "FEMALE", label: SEX_LABELS.FEMALE },
  { value: "UNKNOWN", label: SEX_LABELS.UNKNOWN },
];

function publicDogMeta(dog: PublicDogProfile): string {
  return [
    dog.breed ?? "Порода не указана",
    dog.sex ? SEX_LABELS[dog.sex] ?? SEX_LABELS.UNKNOWN : SEX_LABELS.UNKNOWN,
    formatAgeMonths(dog.ageMonths),
  ]
    .filter(Boolean)
    .join(" · ");
}

export default function PublicDogsPage() {
  const { token, profile } = useAuth();
  const [publicCity, setPublicCity] = useState<City | null>(null);
  const needsOnboarding = Boolean(
    token && profile && (!profile.onboardingCompleted || !profile.city),
  );
  const activeCity = token ? (profile?.city ?? null) : publicCity;
  const activeCityId = activeCity?.id ?? null;
  const activeCityName = activeCity?.name ?? null;
  const canLoad = Boolean(!needsOnboarding && activeCity);

  const [queryInput, setQueryInput] = useState("");
  const [appliedQuery, setAppliedQuery] = useState("");
  const [sexFilter, setSexFilter] = useState<SexFilter>("ALL");
  const [items, setItems] = useState<PublicDogProfile[]>([]);
  const [total, setTotal] = useState(0);
  const [fetched, setFetched] = useState(0);
  const [status, setStatus] = useState<LoadStatus>(canLoad ? "loading" : "idle");
  const [error, setError] = useState<string | null>(null);
  const [reloadKey, setReloadKey] = useState(0);
  const [loadingMore, setLoadingMore] = useState(false);
  const [loadMoreError, setLoadMoreError] = useState<string | null>(null);

  useEffect(() => {
    if (!canLoad || !activeCityId) return;

    let cancelled = false;
    api
      .searchPublicDogs(token, {
        cityId: activeCityId,
        q: appliedQuery || undefined,
        sex: sexFilter === "ALL" ? undefined : sexFilter,
        limit: PAGE_SIZE,
        offset: 0,
      })
      .then((response) => {
        if (cancelled) return;
        setItems(response.items);
        setTotal(response.total);
        setFetched(response.items.length);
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
  }, [token, canLoad, activeCityId, appliedQuery, sexFilter, reloadKey]);

  if (token && !profile) {
    return (
      <Screen title="Публичные карточки" subtitle="Каталог собак, открытых владельцами">
        <StatePanel kind="loading" title="Загружаем профиль" description="Подождите немного." />
      </Screen>
    );
  }

  if (token && (needsOnboarding || !profile?.city)) {
    return (
      <Screen title="Публичные карточки" subtitle="Каталог собак, открытых владельцами">
        <StatePanel
          kind="disabled"
          title="Сначала выберите город"
          description="Каталог публичных карточек локальный: показываются карточки собак из города в вашем профиле."
          action={{ href: "/onboarding", label: "Настроить профиль" }}
        />
      </Screen>
    );
  }

  const hasActiveFilters = appliedQuery.length > 0 || sexFilter !== "ALL";
  const hasDraftFilters = queryInput.trim().length > 0 || hasActiveFilters;

  function prepareLoading(): void {
    setStatus("loading");
    setError(null);
    setLoadMoreError(null);
  }

  function handleSearch(event: FormEvent<HTMLFormElement>): void {
    event.preventDefault();
    const nextQuery = queryInput.trim();
    prepareLoading();
    if (nextQuery === appliedQuery) {
      setReloadKey((key) => key + 1);
      return;
    }
    setAppliedQuery(nextQuery);
  }

  function handleSexChange(next: SexFilter): void {
    prepareLoading();
    setSexFilter(next);
  }

  function handleCitySelect(nextCity: City): void {
    setPublicCity(nextCity);
    setQueryInput("");
    setAppliedQuery("");
    setSexFilter("ALL");
    prepareLoading();
  }

  function resetFilters(): void {
    const hadCommittedFilter = appliedQuery.length > 0 || sexFilter !== "ALL";
    setQueryInput("");
    if (!hadCommittedFilter) {
      setLoadMoreError(null);
      return;
    }
    prepareLoading();
    setSexFilter("ALL");
    if (appliedQuery === "") {
      setReloadKey((key) => key + 1);
      return;
    }
    setAppliedQuery("");
  }

  function retry(): void {
    prepareLoading();
    setReloadKey((key) => key + 1);
  }

  async function handleLoadMore(): Promise<void> {
    if (!activeCityId) return;
    setLoadingMore(true);
    setLoadMoreError(null);
    try {
      const response = await api.searchPublicDogs(token, {
        cityId: activeCityId,
        q: appliedQuery || undefined,
        sex: sexFilter === "ALL" ? undefined : sexFilter,
        limit: PAGE_SIZE,
        offset: fetched,
      });
      setItems((previous) => [...previous, ...response.items]);
      setTotal(response.total);
      setFetched((previous) => previous + response.items.length);
    } catch (cause) {
      setLoadMoreError(errorMessage(cause));
    } finally {
      setLoadingMore(false);
    }
  }

  return (
    <Screen title="Публичные карточки" subtitle="Каталог собак, открытых владельцами">
      <div className="dogs-page">
        <div className="place-toolbar">
          <p className="form-hint">
            {token ? (
              <>
                Публичные карточки собак города <strong>{activeCityName}</strong>. В каталог
                попадают только карточки, которые владелец открыл публично; заметки, документы
                и контакты остаются скрыты.
              </>
            ) : (
              <>
                Публичный каталог Doghood: только карточки собак, которые владельцы открыли
                для других. Выберите город ниже, чтобы искать по кличке, породе и полу.
                Жаловаться на карточки могут только авторизованные пользователи.
              </>
            )}
          </p>
          <Link
            className="button button--primary"
            href={token ? "/dog" : "/login"}
          >
            {token ? "Мои собаки" : "Войти"}
          </Link>
        </div>

        {!token ? (
          <PublicCityChooser
            titleId="dogs-public-city-title"
            title="Город каталога"
            description="Каталог публичных карточек локальный: показываются только карточки собак выбранного города, открытые их владельцами. Заметки, документы и контакты не публикуются."
            selectedCity={publicCity}
            onSelect={handleCitySelect}
          />
        ) : null}

        <section className="card public-dog-directory" aria-labelledby="public-dogs-title">
          <div>
            <h2 className="section-title" id="public-dogs-title">
              Каталог публичных карточек
            </h2>
            <p className="form-hint">
              {activeCityName
                ? `Город: ${activeCityName}. Показываются только публичные карточки этого города. Владелец может в любой момент скрыть карточку — тогда она исчезнет из каталога.`
                : "Выберите город выше — после этого появятся доступные карточки. Владелец может в любой момент скрыть карточку — тогда она исчезнет из каталога."}
            </p>
          </div>

          <form
            className="dogs-filters"
            role="search"
            aria-label="Поиск публичных карточек"
            onSubmit={handleSearch}
          >
            <div className="form-field">
              <label htmlFor="dogs-search">Кличка или порода</label>
              <input
                id="dogs-search"
                type="search"
                value={queryInput}
                maxLength={SEARCH_MAX_LENGTH}
                placeholder="Например, Бим или корги"
                autoComplete="off"
                disabled={!canLoad}
                onChange={(event) => setQueryInput(event.target.value)}
              />
            </div>
            <div className="form-field">
              <label htmlFor="dogs-sex">Пол</label>
              <select
                id="dogs-sex"
                value={sexFilter}
                disabled={!canLoad}
                onChange={(event) => handleSexChange(event.target.value as SexFilter)}
              >
                {SEX_FILTERS.map((option) => (
                  <option key={option.value} value={option.value}>
                    {option.label}
                  </option>
                ))}
              </select>
            </div>
            <div className="dogs-filters__actions">
              <button
                type="submit"
                className="button button--primary"
                disabled={!canLoad}
              >
                Найти
              </button>
              {hasDraftFilters ? (
                <button
                  type="button"
                  className="button button--secondary"
                  disabled={!canLoad}
                  onClick={resetFilters}
                >
                  Сбросить
                </button>
              ) : null}
            </div>
          </form>

          {!canLoad ? (
            <StatePanel
              kind="disabled"
              title="Выберите город"
              description="Публичные карточки показываются по выбранному городу. Выберите город в блоке выше."
            />
          ) : null}

          {canLoad && (status === "idle" || status === "loading") ? (
            <StatePanel kind="loading" title="Загружаем карточки" description="Подождите немного." />
          ) : null}

          {canLoad && status === "error" ? (
            <>
              <StatePanel
                kind="error"
                title="Не удалось загрузить карточки"
                description={error ?? "Попробуйте ещё раз."}
              />
              <div className="section-actions">
                <button type="button" className="button button--secondary" onClick={retry}>
                  Повторить
                </button>
              </div>
            </>
          ) : null}

          {canLoad && status === "ready" && items.length === 0 ? (
            <StatePanel
              kind="empty"
              title={hasActiveFilters ? "Ничего не найдено" : "Публичных карточек пока нет"}
              description={
                hasActiveFilters
                  ? "Попробуйте изменить запрос или сбросить фильтры. Поиск идёт только по кличке и породе среди публичных карточек выбранного города."
                  : token
                    ? "В вашем городе пока никто не открыл публичную карточку. Владелец может включить публичную карточку в профиле собаки."
                    : "В выбранном городе пока нет публичных карточек. Загляните позже или выберите другой город."
              }
              action={
                hasActiveFilters
                  ? undefined
                  : token
                    ? { href: "/dog", label: "Мои собаки" }
                    : { href: "/login", label: "Войти" }
              }
            />
          ) : null}

          {canLoad && status === "ready" && items.length > 0 ? (
            <>
              <p className="public-dog-directory__summary" role="status">
                Найдено карточек: {total}. Показано: {items.length}.
              </p>
              {hasActiveFilters ? (
                <p className="form-hint">
                  Фильтры:{" "}
                  {[
                    appliedQuery ? `запрос «${appliedQuery}»` : null,
                    sexFilter !== "ALL" ? `пол — ${SEX_LABELS[sexFilter]}` : null,
                  ]
                    .filter(Boolean)
                    .join(", ")}
                  .
                </p>
              ) : null}
              <div className="public-dog-list">
                {items.map((dog) => (
                  <article
                    key={dog.id}
                    className="public-dog-tile card"
                    aria-label={`Публичная карточка: ${dog.name}`}
                  >
                    <DogPhoto photo={dog.photo} name={dog.name} size="md" />
                    <h3 className="public-dog-tile__name">
                      <Link className="public-dog-tile__link" href={`/dogs/${dog.id}`}>
                        {dog.name}
                      </Link>
                    </h3>
                    <p className="public-dog-tile__meta">{publicDogMeta(dog)}</p>
                    <div className="public-dog-tile__author">
                      <AuthorLink author={dog.author} compact />
                    </div>
                    <p className="public-dog-tile__note">Карточка открыта владельцем</p>
                  </article>
                ))}
              </div>
              {items.length < total ? (
                <div className="public-dog-directory__more">
                  {loadMoreError ? (
                    <p className="form-error" role="alert">
                      {loadMoreError}
                    </p>
                  ) : null}
                  <button
                    type="button"
                    className="button button--secondary"
                    onClick={handleLoadMore}
                    disabled={loadingMore}
                  >
                    {loadingMore ? "Загружаем…" : "Показать ещё"}
                  </button>
                </div>
              ) : null}
            </>
          ) : null}
        </section>
      </div>
    </Screen>
  );
}
