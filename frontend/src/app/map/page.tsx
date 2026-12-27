"use client";

import Link from "next/link";
import { useEffect, useRef, useState, type FormEvent } from "react";
import { DogMap, type DogMapLostPet } from "@/components/DogMap";
import { PublicCityChooser } from "@/components/PublicCityChooser";
import { Screen } from "@/components/Screen";
import { StatePanel } from "@/components/StatePanel";
import {
  api,
  errorMessage,
  type City,
  type GeocodeResult,
  type PlaceAttributeKey,
  type PlaceCategory,
  type PlaceSummary,
} from "@/lib/api";
import { useAuth } from "@/lib/auth-store";
import {
  DEFAULT_PLACE_RADIUS_METERS,
  PLACE_ATTRIBUTE_DEFINITIONS,
  PLACE_RADIUS_OPTIONS,
  attributeLabel,
  attributeValueLabel,
  formatDistance,
  isPlaceVerified,
  placeStatusLabel,
} from "@/lib/place-format";

type LoadStatus = "idle" | "loading" | "ready" | "error";
type SearchStatus = "idle" | "loading" | "ready" | "error";
type GeoState = "idle" | "requesting" | "denied" | "unavailable";
type GeocodeStatus = "idle" | "loading" | "ready" | "error";

type Coordinates = {
  lat: number;
  lon: number;
};

type SearchAnchor = Coordinates & {
  kind: "geo" | "center" | "address";
};

type AttributeSelection = Partial<Record<PlaceAttributeKey, string>>;

type SearchSnapshot = {
  anchor: SearchAnchor;
  query: string;
  categorySlug: string;
  radiusMeters: number;
  attributeValues: AttributeSelection;
  onlyVerified: boolean;
};

const PAGE_SIZE = 10;

function attributesToQuery(attributeValues: AttributeSelection): string[] {
  return PLACE_ATTRIBUTE_DEFINITIONS.flatMap((definition) => {
    const value = attributeValues[definition.key];
    return value ? [`${definition.key}:${value}`] : [];
  });
}

function validateQuery(value: string): string | null {
  if (value.trim().length === 1) {
    return "Введите хотя бы 2 символа для поиска по названию или адресу.";
  }
  return null;
}

export default function MapPage() {
  const { token, profile } = useAuth();
  const needsOnboarding = Boolean(token && profile && !profile.onboardingCompleted);
  const [publicCity, setPublicCity] = useState<City | null>(null);
  const activeCity = profile?.city ?? (token ? null : publicCity);
  const activeCityId = activeCity?.id ?? null;
  const city = activeCity;
  const center: Coordinates | null =
    city && city.centerLat !== null && city.centerLon !== null
      ? { lat: city.centerLat, lon: city.centerLon }
      : null;
  const cityName = city?.name ?? "города";

  const [categories, setCategories] = useState<PlaceCategory[]>([]);
  const [categoriesStatus, setCategoriesStatus] = useState<LoadStatus>("loading");
  const [categoriesError, setCategoriesError] = useState<string | null>(null);
  const [categoriesReloadKey, setCategoriesReloadKey] = useState(0);

  const [query, setQuery] = useState("");
  const [categorySlug, setCategorySlug] = useState("");
  const [radiusMeters, setRadiusMeters] = useState(String(DEFAULT_PLACE_RADIUS_METERS));
  const [attributeValues, setAttributeValues] = useState<AttributeSelection>({});
  const [onlyVerified, setOnlyVerified] = useState(false);
  const [formError, setFormError] = useState<string | null>(null);

  const [anchor, setAnchor] = useState<SearchAnchor | null>(null);
  const [activeSearch, setActiveSearch] = useState<SearchSnapshot | null>(null);
  const [geoState, setGeoState] = useState<GeoState>("idle");
  const [geoMessage, setGeoMessage] = useState<string | null>(null);
  const geoRequestSeq = useRef(0);

  const [geocodeQuery, setGeocodeQuery] = useState("");
  const [geocodeStatus, setGeocodeStatus] = useState<GeocodeStatus>("idle");
  const [geocodeResults, setGeocodeResults] = useState<GeocodeResult[]>([]);
  const [geocodeError, setGeocodeError] = useState<string | null>(null);
  const [geocodeFormError, setGeocodeFormError] = useState<string | null>(null);
  const geocodeRequestSeq = useRef(0);

  const [showLostPets, setShowLostPets] = useState(false);
  const [lostPets, setLostPets] = useState<DogMapLostPet[]>([]);
  const [lostPetsStatus, setLostPetsStatus] = useState<LoadStatus>("idle");
  const [lostPetsError, setLostPetsError] = useState<string | null>(null);
  const [lostPetsReloadKey, setLostPetsReloadKey] = useState(0);

  const [results, setResults] = useState<PlaceSummary[]>([]);
  const [total, setTotal] = useState(0);
  const [searchStatus, setSearchStatus] = useState<SearchStatus>("idle");
  const [searchError, setSearchError] = useState<string | null>(null);
  const [isLoadingMore, setIsLoadingMore] = useState(false);
  const [loadMoreError, setLoadMoreError] = useState<string | null>(null);
  const searchRequestSeq = useRef(0);

  useEffect(() => {
    if (needsOnboarding) return;

    let cancelled = false;

    api.getPlaceCategories(token)
      .then((items) => {
        if (cancelled) return;
        setCategories(items);
        setCategoriesStatus("ready");
      })
      .catch((cause: unknown) => {
        if (cancelled) return;
        setCategoriesError(errorMessage(cause));
        setCategoriesStatus("error");
      });

    return () => {
      cancelled = true;
    };
  }, [token, needsOnboarding, categoriesReloadKey]);

  useEffect(() => {
    if (!showLostPets || !activeCityId) return;
    let cancelled = false;
    api
      .getLostPetReports(token, { cityId: activeCityId, limit: 50, offset: 0 })
      .then((response) => {
        if (cancelled) return;
        setLostPets(
          response.items.flatMap((report) =>
            report.approxLat !== null && report.approxLon !== null
              ? [
                  {
                    id: report.id,
                    reportType: report.reportType,
                    petName: report.petName,
                    approximateArea: report.approximateArea,
                    lat: report.approxLat,
                    lon: report.approxLon,
                  },
                ]
              : [],
          ),
        );
        setLostPetsStatus("ready");
      })
      .catch((cause: unknown) => {
        if (cancelled) return;
        setLostPetsError(errorMessage(cause));
        setLostPetsStatus("error");
      });
    return () => {
      cancelled = true;
    };
  }, [showLostPets, activeCityId, token, lostPetsReloadKey]);

  async function executeSearch(
    snapshot: SearchSnapshot,
    offset: number,
    append: boolean,
  ): Promise<void> {
    const requestId = ++searchRequestSeq.current;

    if (append) {
      setIsLoadingMore(true);
      setLoadMoreError(null);
    } else {
      setSearchStatus("loading");
      setSearchError(null);
      setLoadMoreError(null);
      setIsLoadingMore(false);
      setResults([]);
      setTotal(0);
    }

    try {
      const response = await api.searchPlaces(token, {
        lat: snapshot.anchor.lat,
        lon: snapshot.anchor.lon,
        radiusMeters: snapshot.radiusMeters,
        category: snapshot.categorySlug || undefined,
        q: snapshot.query || undefined,
        attributes: attributesToQuery(snapshot.attributeValues),
        onlyVerified: snapshot.onlyVerified,
        limit: PAGE_SIZE,
        offset,
      });
      if (requestId !== searchRequestSeq.current) return;

      if (append) {
        setResults((previous) => [...previous, ...response.items]);
        setTotal(response.total);
        setIsLoadingMore(false);
      } else {
        setResults(response.items);
        setTotal(response.total);
        setSearchStatus("ready");
      }
    } catch (cause: unknown) {
      if (requestId !== searchRequestSeq.current) return;
      if (append) {
        setLoadMoreError(errorMessage(cause));
        setIsLoadingMore(false);
      } else {
        setSearchError(errorMessage(cause));
        setSearchStatus("error");
      }
    }
  }

  function searchFromAnchor(nextAnchor: SearchAnchor): void {
    const validation = validateQuery(query);
    if (validation) {
      setFormError(validation);
      return;
    }
    setFormError(null);
    const nextSnapshot: SearchSnapshot = {
      anchor: nextAnchor,
      query: query.trim(),
      categorySlug,
      radiusMeters: Number(radiusMeters),
      attributeValues: { ...attributeValues },
      onlyVerified,
    };
    setActiveSearch(nextSnapshot);
    void executeSearch(nextSnapshot, 0, false);
  }

  function handleGeolocate(): void {
    if (typeof navigator === "undefined" || !("geolocation" in navigator)) {
      setGeoState("unavailable");
      setGeoMessage("Браузер не поддерживает геолокацию. Можно искать от центра города.");
      return;
    }

    const requestId = ++geoRequestSeq.current;
    setGeoState("requesting");
    setGeoMessage(null);

    navigator.geolocation.getCurrentPosition(
      (position) => {
        if (requestId !== geoRequestSeq.current) return;
        setGeoState("idle");
        const nextAnchor: SearchAnchor = {
          kind: "geo",
          lat: position.coords.latitude,
          lon: position.coords.longitude,
        };
        setAnchor(nextAnchor);
        searchFromAnchor(nextAnchor);
      },
      (error) => {
        if (requestId !== geoRequestSeq.current) return;
        if (error.code === error.PERMISSION_DENIED) {
          setGeoState("denied");
          setGeoMessage("Доступ к геолокации не разрешён. Можно искать от центра города.");
        } else {
          setGeoState("unavailable");
          setGeoMessage(
            "Не удалось определить местоположение. Попробуйте ещё раз или ищите от центра города.",
          );
        }
      },
      { enableHighAccuracy: false, timeout: 10000, maximumAge: 0 },
    );
  }

  function handleCenterSearch(): void {
    if (!center) return;
    // Cancel a pending geolocation callback so it cannot overwrite this choice.
    geoRequestSeq.current += 1;
    setGeoState("idle");
    setGeoMessage(null);
    const nextAnchor: SearchAnchor = { kind: "center", ...center };
    setAnchor(nextAnchor);
    searchFromAnchor(nextAnchor);
  }

  async function handleGeocodeSubmit(event: FormEvent<HTMLFormElement>): Promise<void> {
    event.preventDefault();
    const q = geocodeQuery.trim();
    if (q.length < 3) {
      setGeocodeFormError("Введите адрес: минимум 3 символа.");
      setGeocodeError(null);
      return;
    }
    if (!activeCityId) {
      setGeocodeFormError("Сначала выберите город, чтобы искать по адресу.");
      return;
    }
    setGeocodeFormError(null);
    setGeocodeError(null);
    setGeocodeResults([]);
    setGeocodeStatus("loading");
    const requestId = ++geocodeRequestSeq.current;
    try {
      const response = await api.searchAddress(token, { q, cityId: activeCityId });
      if (requestId !== geocodeRequestSeq.current) return;
      setGeocodeResults(response.results);
      setGeocodeStatus("ready");
    } catch (cause) {
      if (requestId !== geocodeRequestSeq.current) return;
      setGeocodeError(errorMessage(cause));
      setGeocodeStatus("error");
    }
  }

  function selectGeocodeResult(result: GeocodeResult): void {
    // Cancel any pending geolocation callback so it cannot overwrite this choice.
    geoRequestSeq.current += 1;
    setGeoState("idle");
    setGeoMessage(null);
    const nextAnchor: SearchAnchor = {
      kind: "address",
      lat: result.lat,
      lon: result.lon,
    };
    setAnchor(nextAnchor);
    searchFromAnchor(nextAnchor);
  }

  function handleSubmit(event: FormEvent<HTMLFormElement>): void {
    event.preventDefault();
    if (!anchor) {
      setFormError("Сначала выберите точку поиска: «Искать рядом», центр города или адрес.");
      return;
    }
    searchFromAnchor(anchor);
  }

  function handleReset(): void {
    setQuery("");
    setCategorySlug("");
    setRadiusMeters(String(DEFAULT_PLACE_RADIUS_METERS));
    setAttributeValues({});
    setOnlyVerified(false);
    setFormError(null);

    if (!anchor) return;
    const resetSnapshot: SearchSnapshot = {
      anchor,
      query: "",
      categorySlug: "",
      radiusMeters: DEFAULT_PLACE_RADIUS_METERS,
      attributeValues: {},
      onlyVerified: false,
    };
    setActiveSearch(resetSnapshot);
    void executeSearch(resetSnapshot, 0, false);
  }

  function reloadCategories(): void {
    setCategoriesStatus("loading");
    setCategoriesError(null);
    setCategoriesReloadKey((key) => key + 1);
  }

  function handleLoadMore(): void {
    if (!activeSearch) return;
    void executeSearch(activeSearch, results.length, true);
  }

  function handleRetry(): void {
    if (!activeSearch) return;
    void executeSearch(activeSearch, 0, false);
  }

  const mapFocus: Coordinates | null = anchor
    ? { lat: anchor.lat, lon: anchor.lon }
    : center;

  if (needsOnboarding) {
    return (
      <Screen title="Карта" subtitle="Поиск мест, дружелюбных к собакам">
        <StatePanel
          kind="disabled"
          title="Сначала настройте профиль"
          description="Выберите город и язык — центр города понадобится для запасной точки поиска."
          action={{ href: "/onboarding", label: "Настроить профиль" }}
        />
      </Screen>
    );
  }

  if (categoriesStatus === "idle" || categoriesStatus === "loading") {
    return (
      <Screen title="Карта" subtitle="Поиск мест, дружелюбных к собакам">
        <StatePanel
          kind="loading"
          title="Загружаем категории мест"
          description="Подождите немного."
        />
      </Screen>
    );
  }

  if (categoriesStatus === "error") {
    return (
      <Screen title="Карта" subtitle="Поиск мест, дружелюбных к собакам">
        <StatePanel
          kind="error"
          title="Не удалось загрузить категории"
          description={categoriesError ?? "Попробуйте ещё раз."}
        />
        <div className="section-actions">
          <button
            type="button"
            className="button button--secondary"
            onClick={reloadCategories}
          >
            Повторить
          </button>
        </div>
      </Screen>
    );
  }

  return (
    <Screen title="Карта" subtitle="Поиск мест, дружелюбных к собакам">
      <aside className="place-demo-note" aria-label="О данных на этой странице">
        <strong>Демо-режим.</strong> Карточки с пометкой «Демо-место» — вымышленные
        примеры для проверки поиска, а не реальные организации. Они не проверены;
        рейтинги, отзывы, цены и часы работы не выдумываются.
      </aside>
      <p className="form-hint place-provider-note">
        Карта OpenStreetMap показывает точку поиска и найденные места; список ниже остаётся
        основным способом выбрать место. Данные карты и поиска адресов — OpenStreetMap (ODbL).
      </p>

      {!token ? (
        <PublicCityChooser
          titleId="map-public-city-title"
          title="Город для поиска"
          description="Публичный поиск мест доступен без входа. Выберите город, чтобы искать от его центра, или используйте геолокацию."
          selectedCity={publicCity}
          onSelect={(nextCity) => {
            setPublicCity(nextCity);
            if (showLostPets) {
              setLostPets([]);
              setLostPetsStatus("loading");
              setLostPetsError(null);
            }
            setAnchor(null);
            setActiveSearch(null);
            setResults([]);
            setTotal(0);
            setSearchStatus("idle");
            setGeoState("idle");
            setGeoMessage(null);
            geocodeRequestSeq.current += 1;
            setGeocodeQuery("");
            setGeocodeResults([]);
            setGeocodeStatus("idle");
            setGeocodeError(null);
            setGeocodeFormError(null);
          }}
        />
      ) : null}

      <div className="place-toolbar">
        <p className="form-hint">
          Знаете место, которого нет в списке? Предложите его — после проверки модератором
          карточку увидят пользователи вашего города.
        </p>
        <Link className="button button--secondary" href="/places/suggest">
          Предложить место
        </Link>
      </div>

      <section className="place-anchor card" aria-labelledby="place-anchor-title">
        <h2 className="section-title" id="place-anchor-title">
          Точка поиска
        </h2>
        <p className="form-hint">
          Точное местоположение запрашивается только после нажатия «Искать рядом»
          и используется только для этого поиска. В профиле координаты не сохраняются.
        </p>
        <div className="place-anchor__actions">
          <button
            type="button"
            className="button button--primary"
            onClick={handleGeolocate}
            disabled={geoState === "requesting"}
          >
            {geoState === "requesting" ? "Определяем местоположение…" : "Искать рядом"}
          </button>
          <button
            type="button"
            className="button button--secondary"
            onClick={handleCenterSearch}
            disabled={!center}
          >
            {center ? `Искать в центре города ${cityName}` : "Центр города не задан"}
          </button>
        </div>
        {geoMessage ? (
          <p className="form-error" role="alert">
            {geoMessage}
          </p>
        ) : null}
        {!center ? (
          <p className="form-hint">
            {token
              ? "В профиле не указаны координаты центра города, поэтому запасная точка недоступна. Можно использовать геолокацию."
              : "Выберите город выше, чтобы искать от его центра, или используйте геолокацию без выбора города."}
          </p>
        ) : null}
        {anchor ? (
          <p className="place-anchor__current" role="status">
            {anchor.kind === "geo"
              ? "Поиск от вашего местоположения. Координаты не сохраняются."
              : anchor.kind === "address"
                ? "Поиск от выбранного адреса. Координаты взяты из OpenStreetMap."
                : `Поиск от центра города ${cityName}.`}
          </p>
        ) : (
          <p className="form-hint">Точка поиска ещё не выбрана.</p>
        )}
      </section>

      <section className="card geocode card" aria-labelledby="geocode-title">
        <div>
          <h2 className="section-title" id="geocode-title">
            Поиск по адресу
          </h2>
          <p className="form-hint">
            Введите улицу и дом в выбранном городе. Геокодер OpenStreetMap найдёт точку
            только по нажатию кнопки; результаты можно выбрать списком. Адрес не сохраняется
            в профиле и не используется для автодополнения.
          </p>
        </div>
        <form className="geocode-form" onSubmit={handleGeocodeSubmit} noValidate>
          <div className="form-field">
            <label htmlFor="geocode-query">Адрес в городе {cityName}</label>
            <input
              id="geocode-query"
              type="search"
              value={geocodeQuery}
              maxLength={160}
              placeholder="Например, Красный проспект 1"
              autoComplete="off"
              onChange={(event) => {
                setGeocodeQuery(event.target.value);
                setGeocodeFormError(null);
                setGeocodeError(null);
              }}
              disabled={geocodeStatus === "loading" || !activeCity}
            />
          </div>
          {!activeCity ? (
            <p className="form-hint">Выберите город выше, чтобы искать по адресу.</p>
          ) : null}
          {geocodeFormError ? (
            <p className="form-error" role="alert">
              {geocodeFormError}
            </p>
          ) : null}
          <div className="form-actions">
            <button
              className="button button--secondary"
              type="submit"
              disabled={geocodeStatus === "loading" || !activeCity}
            >
              {geocodeStatus === "loading" ? "Ищем адрес…" : "Найти адрес"}
            </button>
          </div>
        </form>
        {geocodeStatus === "error" ? (
          <p className="form-error" role="alert">
            {geocodeError ?? "Не удалось выполнить поиск по адресу."}
          </p>
        ) : null}
        {geocodeStatus === "ready" && geocodeResults.length === 0 ? (
          <p className="form-hint" role="status">
            Адрес не найден. Уточните запрос или выберите точку на карте другим способом.
          </p>
        ) : null}
        {geocodeStatus === "ready" && geocodeResults.length > 0 ? (
          <div>
            <p className="form-hint" role="status">
              Найдено адресов: {geocodeResults.length}. Выберите адрес, чтобы искать места рядом.
            </p>
            <ul className="geocode-results" aria-label="Результаты поиска адреса">
              {geocodeResults.map((item, index) => (
                <li key={`${item.lat}-${item.lon}-${index}`}>
                  <button
                    type="button"
                    className="geocode-result"
                    onClick={() => selectGeocodeResult(item)}
                  >
                    {item.displayName}
                  </button>
                </li>
              ))}
            </ul>
          </div>
        ) : null}
      </section>

      {mapFocus ? (
        <section className="card map-section" aria-labelledby="map-view-title">
          <div>
            <h2 className="section-title" id="map-view-title">
              Карта OpenStreetMap
            </h2>
            <p className="form-hint">
              Маркеры показывают точку поиска, найденные места и — по желанию — активные
              объявления о потеряшках. Нажмите на маркер, чтобы открыть карточку. Масштаб
              меняется кнопками карты; прокрутка страницы не перехватывается.
            </p>
            <div className="map-lost-toggle">
              <label className="checkbox-field">
                <input
                  type="checkbox"
                  checked={showLostPets}
                  onChange={(event) => {
                    const checked = event.target.checked;
                    setShowLostPets(checked);
                    setLostPetsError(null);
                    if (!checked) {
                      setLostPets([]);
                      setLostPetsStatus("idle");
                    } else if (activeCityId) {
                      setLostPets([]);
                      setLostPetsStatus("loading");
                    } else {
                      setLostPetsStatus("idle");
                    }
                  }}
                />
                <span>Показать активные объявления о потеряшках</span>
              </label>
              {showLostPets && !activeCityId ? (
                <p className="form-hint">Сначала выберите город.</p>
              ) : null}
              {showLostPets && activeCityId && lostPetsStatus === "loading" ? (
                <p className="form-hint" role="status">Загружаем объявления…</p>
              ) : null}
              {showLostPets && activeCityId && lostPetsStatus === "error" ? (
                <p className="form-error" role="alert">
                  Не удалось загрузить объявления: {lostPetsError ?? "попробуйте ещё раз."}{" "}
                  <button
                    type="button"
                    className="button button--secondary"
                    onClick={() => {
                      setLostPetsError(null);
                      setLostPetsStatus("loading");
                      setLostPetsReloadKey((key) => key + 1);
                    }}
                  >
                    Повторить
                  </button>
                </p>
              ) : null}
              {showLostPets && activeCityId && lostPetsStatus === "ready" ? (
                <p className="form-hint" role="status">
                  На карте объявлений: {lostPets.length}. Показаны только объявления с
                  приблизительными координатами; точное местоположение не публикуется.
                </p>
              ) : null}
            </div>
          </div>
          <DogMap
            center={mapFocus}
            anchor={anchor ? { lat: anchor.lat, lon: anchor.lon } : null}
            results={results.map((place) => ({
              id: place.id,
              name: place.name,
              address: place.address,
              lat: place.lat,
              lon: place.lon,
            }))}
            lostPets={showLostPets ? lostPets : []}
          />
          <p className="form-hint map-meta">
            Карта и поиск адресов: OpenStreetMap (ODbL).{" "}
            <a
              href="https://www.openstreetmap.org/fixthemap"
              target="_blank"
              rel="noreferrer"
            >
              Сообщить об ошибке на карте
            </a>
            .
          </p>
        </section>
      ) : (
        <section className="card map-section" aria-labelledby="map-view-title">
          <h2 className="section-title" id="map-view-title">
            Карта OpenStreetMap
          </h2>
          <p className="form-hint">
            Карта появится после выбора города, поиска по адресу или геолокации. Данные
            карты и поиска адресов — OpenStreetMap (ODbL).
          </p>
        </section>
      )}

      <form className="place-filters card" onSubmit={handleSubmit} noValidate>
        <h2 className="section-title">Фильтры</h2>
        <div className="place-filter-grid">
          <div className="form-field">
            <label htmlFor="place-query">Название или адрес</label>
            <input
              id="place-query"
              type="search"
              value={query}
              maxLength={100}
              placeholder="Например, парк или кафе"
              onChange={(event) => setQuery(event.target.value)}
            />
            <p className="form-hint">Минимум 2 символа, если поле заполнено.</p>
          </div>
          <div className="form-field">
            <label htmlFor="place-category">Категория</label>
            <select
              id="place-category"
              value={categorySlug}
              onChange={(event) => setCategorySlug(event.target.value)}
            >
              <option value="">Все категории</option>
              {categories.map((category) => (
                <option key={category.id} value={category.slug}>
                  {category.name}
                </option>
              ))}
            </select>
          </div>
          <div className="form-field">
            <label htmlFor="place-radius">Радиус поиска</label>
            <select
              id="place-radius"
              value={radiusMeters}
              onChange={(event) => setRadiusMeters(event.target.value)}
            >
              {PLACE_RADIUS_OPTIONS.map((option) => (
                <option key={option.value} value={option.value}>
                  {option.label}
                </option>
              ))}
            </select>
          </div>
        </div>

        <fieldset className="place-attributes">
          <legend className="place-attributes__legend">
            Характеристики <span className="form-hint">— выбранные условия применяются одновременно</span>
          </legend>
          <div className="place-filter-grid">
            {PLACE_ATTRIBUTE_DEFINITIONS.map((definition) => (
              <div className="form-field" key={definition.key}>
                <label htmlFor={`place-attr-${definition.key}`}>{definition.label}</label>
                <select
                  id={`place-attr-${definition.key}`}
                  value={attributeValues[definition.key] ?? ""}
                  onChange={(event) =>
                    setAttributeValues((previous) => ({
                      ...previous,
                      [definition.key]: event.target.value || undefined,
                    }))
                  }
                >
                  <option value="">Не важно</option>
                  {definition.options.map((option) => (
                    <option key={option.value} value={option.value}>
                      {option.label}
                    </option>
                  ))}
                </select>
              </div>
            ))}
          </div>
        </fieldset>

        <label className="checkbox-field" htmlFor="place-only-verified">
          <input
            id="place-only-verified"
            type="checkbox"
            checked={onlyVerified}
            onChange={(event) => setOnlyVerified(event.target.checked)}
          />
          <span>
            <strong>Только проверенные модератором</strong>
            <span className="form-hint">
              Непроверенные и демо-места не попадут в результаты.
            </span>
          </span>
        </label>

        {formError ? (
          <p className="form-error" role="alert">
            {formError}
          </p>
        ) : null}

        <div className="form-actions">
          <button
            type="submit"
            className="button button--primary"
            disabled={!anchor || searchStatus === "loading"}
          >
            {searchStatus === "loading" ? "Ищем…" : "Найти места"}
          </button>
          <button
            type="button"
            className="button button--secondary"
            onClick={handleReset}
            disabled={searchStatus === "loading"}
          >
            Сбросить фильтры
          </button>
        </div>
      </form>

      <section className="place-results" aria-labelledby="place-results-title">
        <h2 className="section-title" id="place-results-title">
          Результаты
        </h2>

        {searchStatus === "idle" ? (
          <StatePanel
            kind="disabled"
            title="Поиск ещё не запущен"
            description="Нажмите «Искать рядом» или выберите центр города — результаты появятся здесь."
          />
        ) : null}

        {searchStatus === "loading" ? (
          <StatePanel
            kind="loading"
            title="Ищем места рядом"
            description="Запрос выполняется по выбранной точке и фильтрам."
          />
        ) : null}

        {searchStatus === "error" ? (
          <>
            <StatePanel
              kind="error"
              title="Не удалось найти места"
              description={searchError ?? "Попробуйте ещё раз."}
            />
            <div className="section-actions">
              <button
                type="button"
                className="button button--secondary"
                onClick={handleRetry}
                disabled={!activeSearch}
              >
                Повторить поиск
              </button>
            </div>
          </>
        ) : null}

        {searchStatus === "ready" && results.length === 0 ? (
          <StatePanel
            kind="empty"
            title="Места не найдены"
            description={
              activeSearch?.onlyVerified
                ? "Проверенных модератором мест по этим условиям нет. Демо-места не считаются проверенными — снимите этот фильтр или измените остальные условия."
                : "В выбранном радиусе и фильтрах ничего нет. Увеличьте радиус, измените фильтры или выберите другую точку поиска."
            }
          />
        ) : null}

        {searchStatus === "ready" && results.length > 0 ? (
          <>
            <p className="place-results__summary" role="status">
              Найдено мест: {total}. Показано: {results.length}.
            </p>
            <div className="place-list">
              {results.map((place) => (
                <article key={place.id} className="place-card card">
                  <div className="place-card__top">
                    <span className="badge badge--muted">{place.category.name}</span>
                    <span className="place-card__distance">
                      {formatDistance(place.distanceMeters)}
                    </span>
                  </div>
                  <h3 className="place-card__title">{place.name}</h3>
                  <p className="place-card__address">{place.address}</p>
                  <p
                    className={
                      isPlaceVerified(place)
                        ? "place-status place-status--verified"
                        : "place-status place-status--unverified"
                    }
                  >
                    {placeStatusLabel(place)}
                  </p>
                  {place.attributes.length > 0 ? (
                    <ul className="place-tags" aria-label="Характеристики места">
                      {place.attributes.slice(0, 3).map((attribute) => (
                        <li key={attribute.key} className="place-tag">
                          {attributeLabel(attribute.key)}:{" "}
                          {attributeValueLabel(attribute.key, attribute.value)}
                        </li>
                      ))}
                    </ul>
                  ) : (
                    <p className="form-hint">Характеристики не указаны.</p>
                  )}
                  <Link
                    className="place-card__link"
                    href={`/places/${place.id}`}
                    aria-label={`Подробнее: ${place.name}`}
                  >
                    Подробнее о месте
                  </Link>
                </article>
              ))}
            </div>
            {results.length < total ? (
              <div className="place-results__more">
                {loadMoreError ? (
                  <p className="form-error" role="alert">
                    {loadMoreError}
                  </p>
                ) : null}
                <button
                  type="button"
                  className="button button--secondary"
                  onClick={handleLoadMore}
                  disabled={isLoadingMore}
                >
                  {isLoadingMore ? "Загружаем…" : "Показать ещё"}
                </button>
              </div>
            ) : null}
          </>
        ) : null}
      </section>
    </Screen>
  );
}
