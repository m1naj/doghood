"use client";

import Link from "next/link";
import { useEffect, useState, type FormEvent } from "react";
import { AppealSection } from "@/components/AppealSection";
import { AuthorLink } from "@/components/AuthorLink";
import { BlockAuthorAction } from "@/components/BlockAuthorAction";
import { LostPetPhotoControl } from "@/components/LostPetPhotoControl";
import { PublicCityChooser } from "@/components/PublicCityChooser";
import { ReportForm } from "@/components/ReportForm";
import { Screen } from "@/components/Screen";
import { StatePanel } from "@/components/StatePanel";
import {
  api,
  errorMessage,
  type Appeal,
  type AppealTargetType,
  type City,
  type LostPetReport,
  type LostPetReportType,
} from "@/lib/api";
import { useAuth } from "@/lib/auth-store";
import {
  dogSexLabel,
  formatApproxCoordinates,
  formatEventDateTime,
  lostPetStatusBadgeClass,
  lostPetStatusLabel,
  lostPetTypeBadgeClass,
  lostPetTypeLabel,
} from "@/lib/lost-pet-format";
import { formatPlaceDate } from "@/lib/place-format";

type LoadStatus = "idle" | "loading" | "ready" | "error";
type TypeFilter = "ALL" | LostPetReportType;

const PAGE_SIZE = 10;

function ReportFacts({ report }: { report: LostPetReport }) {
  const coords = formatApproxCoordinates(report.approxLat, report.approxLon);
  const eventAt = formatEventDateTime(report.eventAt);
  return (
    <div className="lost-pet-card__facts">
      {report.dog ? (
        <div className="lost-pet-dog">
          {report.dog.photo ? (
            // Signed URLs are short-lived remote URLs on the storage host, so a plain
            // <img> is intentional instead of the Next.js image optimizer.
            // eslint-disable-next-line @next/next/no-img-element
            <img
              className="lost-pet-dog__photo"
              src={report.dog.photo.downloadUrl}
              alt={`Фото собаки ${report.dog.name}`}
            />
          ) : (
            <div className="lost-pet-dog__photo lost-pet-dog__photo--empty" aria-hidden="true">
              Нет фото
            </div>
          )}
          <div className="lost-pet-dog__body">
            <p className="lost-pet-dog__name">{report.dog.name}</p>
            <p className="lost-pet-card__meta">
              {report.dog.breed ?? "Порода не указана"} · {dogSexLabel(report.dog.sex)}
            </p>
            <p className="form-hint">
              Данные из профиля собаки, привязанного автором объявления.
            </p>
          </div>
        </div>
      ) : report.photo ? (
        <div className="lost-pet-dog lost-pet-dog--report-photo">
          {/* Signed URLs are short-lived remote URLs on the storage host, so a plain
              <img> is intentional instead of the Next.js image optimizer. */}
          {/* eslint-disable-next-line @next/next/no-img-element */}
          <img
            className="lost-pet-dog__photo"
            src={report.photo.downloadUrl}
            alt={report.petName ? `Фото из объявления: ${report.petName}` : "Фото из объявления"}
          />
          <div className="lost-pet-dog__body">
            <p className="lost-pet-dog__name">Фото из объявления</p>
            <p className="form-hint">
              Загружено автором, проверено антивирусом; метаданные EXIF/GPS удалены.
            </p>
          </div>
        </div>
      ) : null}

      <p className="lost-pet-card__description">{report.description}</p>

      <dl className="lost-pet-facts">
        <div className="lost-pet-facts__row">
          <dt>Приблизительная зона</dt>
          <dd>{report.approximateArea}</dd>
        </div>
        <div className="lost-pet-facts__row">
          <dt>Город</dt>
          <dd>{report.cityName}</dd>
        </div>
        {eventAt ? (
          <div className="lost-pet-facts__row">
            <dt>{report.reportType === "LOST" ? "Пропала" : "Найдена"}</dt>
            <dd>{eventAt}</dd>
          </div>
        ) : null}
        {report.contact ? (
          <div className="lost-pet-facts__row">
            <dt>Контакт для связи</dt>
            <dd className="lost-pet-contact">{report.contact}</dd>
          </div>
        ) : null}
        {coords ? (
          <div className="lost-pet-facts__row">
            <dt>Координаты (округлены до ~1 км)</dt>
            <dd>{coords}</dd>
          </div>
        ) : (
          <div className="lost-pet-facts__row">
            <dt>Координаты</dt>
            <dd>Не указаны — достаточно текстового ориентира</dd>
          </div>
        )}
        {report.publishedAt ? (
          <div className="lost-pet-facts__row">
            <dt>Опубликовано</dt>
            <dd>{formatPlaceDate(report.publishedAt)}</dd>
          </div>
        ) : null}
        {report.expiresAt ? (
          <div className="lost-pet-facts__row">
            <dt>Действует до</dt>
            <dd>{formatPlaceDate(report.expiresAt)}</dd>
          </div>
        ) : null}
        {report.closedAt ? (
          <div className="lost-pet-facts__row">
            <dt>Закрыто</dt>
            <dd>{formatPlaceDate(report.closedAt)}</dd>
          </div>
        ) : null}
        {report.extendedAt ? (
          <div className="lost-pet-facts__row">
            <dt>Продлено</dt>
            <dd>{formatPlaceDate(report.extendedAt)}</dd>
          </div>
        ) : null}
      </dl>
      <p className="form-hint">
        Точное местоположение не публикуется и не сохраняется: координаты указаны с
        точностью примерно до 1 км.
      </p>
    </div>
  );
}

export default function LostPetsPage() {
  const { token, profile } = useAuth();
  const [publicCity, setPublicCity] = useState<City | null>(null);
  const needsOnboarding = Boolean(token && profile && (!profile.onboardingCompleted || !profile.city));
  const activeCity = token ? (profile?.city ?? null) : publicCity;
  const activeCityId = activeCity?.id ?? null;
  const canLoad = Boolean(!needsOnboarding && activeCity);
  const cityName = activeCity?.name ?? "города";

  const [typeFilter, setTypeFilter] = useState<TypeFilter>("ALL");
  const [searchInput, setSearchInput] = useState("");
  const [appliedQuery, setAppliedQuery] = useState("");
  const [searchError, setSearchError] = useState<string | null>(null);
  const [feedItems, setFeedItems] = useState<LostPetReport[]>([]);
  const [feedTotal, setFeedTotal] = useState(0);
  const [feedFetched, setFeedFetched] = useState(0);
  const [feedStatus, setFeedStatus] = useState<LoadStatus>(canLoad ? "loading" : "idle");
  const [feedError, setFeedError] = useState<string | null>(null);
  const [feedReloadKey, setFeedReloadKey] = useState(0);
  const [loadingMore, setLoadingMore] = useState(false);
  const [loadMoreError, setLoadMoreError] = useState<string | null>(null);

  const [mine, setMine] = useState<LostPetReport[]>([]);
  const [mineStatus, setMineStatus] = useState<LoadStatus>(
    token && canLoad ? "loading" : "idle",
  );
  const [mineError, setMineError] = useState<string | null>(null);
  const [mineReloadKey, setMineReloadKey] = useState(0);

  const [closingId, setClosingId] = useState<string | null>(null);
  const [extendingId, setExtendingId] = useState<string | null>(null);
  const [actionErrors, setActionErrors] = useState<Record<string, string>>({});
  const [notice, setNotice] = useState<string | null>(null);
  const [appeals, setAppeals] = useState<Appeal[]>([]);

  useEffect(() => {
    if (!token || !canLoad) return;
    let cancelled = false;
    api
      .getMyAppeals(token)
      .then((items) => {
        if (!cancelled) setAppeals(items);
      })
      .catch(() => undefined);
    return () => {
      cancelled = true;
    };
  }, [token, canLoad]);

  useEffect(() => {
    if (!canLoad || !activeCityId) return;

    let cancelled = false;
    setFeedStatus("loading");
    setFeedError(null);
    api
      .getLostPetReports(token, {
        type: typeFilter === "ALL" ? undefined : typeFilter,
        cityId: activeCityId,
        q: appliedQuery || undefined,
        limit: PAGE_SIZE,
        offset: 0,
      })
      .then((response) => {
        if (cancelled) return;
        setFeedItems(response.items);
        setFeedTotal(response.total);
        setFeedFetched(response.items.length);
        setFeedStatus("ready");
      })
      .catch((cause: unknown) => {
        if (cancelled) return;
        setFeedError(errorMessage(cause));
        setFeedStatus("error");
      });

    return () => {
      cancelled = true;
    };
  }, [token, canLoad, activeCityId, typeFilter, appliedQuery, feedReloadKey]);

  useEffect(() => {
    if (!token || !canLoad) return;

    let cancelled = false;
    api
      .getMyLostPetReports(token)
      .then((items) => {
        if (cancelled) return;
        setMine(items);
        setMineStatus("ready");
      })
      .catch((cause: unknown) => {
        if (cancelled) return;
        setMineError(errorMessage(cause));
        setMineStatus("error");
      });

    return () => {
      cancelled = true;
    };
  }, [token, canLoad, mineReloadKey]);

  if (token && !profile) {
    return (
      <Screen title="Потеряшки" subtitle="Пропавшие и найденные собаки">
        <StatePanel kind="loading" title="Загружаем профиль" description="Подождите немного." />
      </Screen>
    );
  }

  if (token && (needsOnboarding || !profile?.city)) {
    return (
      <Screen title="Потеряшки" subtitle="Пропавшие и найденные собаки">
        <StatePanel
          kind="disabled"
          title="Сначала выберите город"
          description="Лента объявлений локальная: показываются объявления города из вашего профиля."
          action={{ href: "/onboarding", label: "Настроить профиль" }}
        />
      </Screen>
    );
  }

  const authToken = token;

  function findAppeal(targetType: AppealTargetType, targetId: string): Appeal | null {
    return appeals.find((item) => item.targetType === targetType && item.targetId === targetId) ?? null;
  }

  function handleAppealCreated(appeal: Appeal): void {
    setAppeals((previous) => [
      appeal,
      ...previous.filter((item) => item.id !== appeal.id && !(item.targetType === appeal.targetType && item.targetId === appeal.targetId)),
    ]);
  }

  function changeTypeFilter(next: TypeFilter): void {
    setTypeFilter(next);
    setFeedStatus("loading");
    setFeedError(null);
    setLoadMoreError(null);
  }

  function retryFeed(): void {
    setFeedStatus("loading");
    setFeedError(null);
    setLoadMoreError(null);
    setFeedReloadKey((key) => key + 1);
  }

  function applySearch(event: FormEvent<HTMLFormElement>): void {
    event.preventDefault();
    const query = searchInput.trim().replace(/\s+/g, " ");
    if (query.length === 1) {
      setSearchError("Введите минимум 2 символа для поиска.");
      return;
    }
    if (query.length > 80) {
      setSearchError("Поисковый запрос не длиннее 80 символов.");
      return;
    }
    setSearchError(null);
    setLoadedQuery(query);
  }

  function setLoadedQuery(query: string): void {
    if (query === appliedQuery) {
      retryFeed();
      return;
    }
    setAppliedQuery(query);
  }

  function resetSearch(): void {
    setSearchInput("");
    setSearchError(null);
    setLoadedQuery("");
  }

  function handleAuthorBlocked(message: string): void {
    setNotice(message);
    retryFeed();
  }

  function retryMine(): void {
    setMineStatus("loading");
    setMineError(null);
    setMineReloadKey((key) => key + 1);
  }

  async function handleLoadMore(): Promise<void> {
    setLoadingMore(true);
    setLoadMoreError(null);
    try {
      const response = await api.getLostPetReports(authToken, {
        type: typeFilter === "ALL" ? undefined : typeFilter,
        cityId: activeCityId ?? undefined,
        q: appliedQuery || undefined,
        limit: PAGE_SIZE,
        offset: feedFetched,
      });
      setFeedItems((previous) => [...previous, ...response.items]);
      setFeedTotal(response.total);
      setFeedFetched((previous) => previous + response.items.length);
    } catch (cause) {
      setLoadMoreError(errorMessage(cause));
    } finally {
      setLoadingMore(false);
    }
  }

  async function handleClose(reportId: string): Promise<void> {
    if (!authToken) return;
    setClosingId(reportId);
    setNotice(null);
    setActionErrors((previous) => {
      const next = { ...previous };
      delete next[reportId];
      return next;
    });
    try {
      const closed = await api.closeLostPetReport(authToken, reportId);
      setMine((previous) =>
        previous.map((item) => (item.id === reportId ? closed : item)),
      );
      setNotice("Объявление закрыто и больше не показывается в активных.");

      const wasInFeed = feedItems.some((item) => item.id === reportId);
      if (wasInFeed) {
        const remaining = feedItems.filter((item) => item.id !== reportId);
        const nextTotal = Math.max(0, feedTotal - 1);
        setFeedItems(remaining);
        setFeedTotal(nextTotal);
        if (remaining.length === 0 && nextTotal > 0) {
          setFeedStatus("loading");
          setFeedReloadKey((key) => key + 1);
        }
      }
    } catch (cause) {
      setActionErrors((previous) => ({ ...previous, [reportId]: errorMessage(cause) }));
    } finally {
      setClosingId(null);
    }
  }

  function replaceReport(updated: LostPetReport): void {
    setMine((previous) =>
      previous.map((item) => (item.id === updated.id ? updated : item)),
    );
    setFeedItems((previous) =>
      previous.map((item) => (item.id === updated.id ? updated : item)),
    );
  }

  async function handleExtend(reportId: string): Promise<void> {
    if (!authToken) return;
    setExtendingId(reportId);
    setNotice(null);
    setActionErrors((previous) => {
      const next = { ...previous };
      delete next[reportId];
      return next;
    });
    try {
      const extended = await api.extendLostPetReport(authToken, reportId);
      replaceReport(extended);
      setNotice(
        `Объявление продлено на 30 дней — действует до ${formatPlaceDate(extended.expiresAt ?? extended.updatedAt)}.`,
      );
    } catch (cause) {
      setActionErrors((previous) => ({ ...previous, [reportId]: errorMessage(cause) }));
    } finally {
      setExtendingId(null);
    }
  }

  return (
    <Screen title="Потеряшки" subtitle="Пропавшие и найденные собаки">
      <div className="lost-pet-page">
        <div className="place-toolbar">
          <p className="form-hint">
            {token ? (
              <>
                Указывайте только приблизительную зону: район и ориентир. Точные координаты не
                публикуются и не сохраняются — если указать их, они округляются примерно до 1 км.
                Объявления города <strong>{cityName}</strong> появляются в ленте после проверки
                модератором.
              </>
            ) : (
              <>
                Публичная доска потеряшек Doghood: активные объявления о пропавших и найденных
                собаках с приблизительной зоной вместо точных координат. Выберите город ниже,
                чтобы смотреть объявления. Подавать объявления и жаловаться могут только
                авторизованные пользователи.
              </>
            )}
          </p>
          <Link
            className="button button--primary"
            href={token ? "/lost-pets/new" : "/login"}
          >
            {token ? "Подать объявление" : "Войти, чтобы подать"}
          </Link>
        </div>

        {!token ? (
          <PublicCityChooser
            titleId="lost-pets-public-city-title"
            title="Город объявлений"
            description="Объявления показываются локально по выбранному городу. Точное местоположение собаки не публикуется и не сохраняется."
            selectedCity={publicCity}
            onSelect={(nextCity) => {
              setPublicCity(nextCity);
              setNotice(null);
              setActionErrors({});
            }}
          />
        ) : null}

        {notice ? (
          <p className="success-banner" role="status">
            {notice}
          </p>
        ) : null}

        <section className="card lost-pet-feed" aria-labelledby="lost-pet-feed-title">
          <div className="lost-pet-feed__header">
            <div>
              <h2 className="section-title" id="lost-pet-feed-title">
                Активные объявления
              </h2>
              <p className="form-hint">
                Город: {cityName}. Показываются только одобренные и неистёкшие объявления.
              </p>
            </div>
            <div className="lost-pet-feed__tools">
              <form className="lost-pet-search" onSubmit={applySearch} role="search">
                <div className="form-field lost-pet-search__field">
                  <label htmlFor="lost-pet-search">Поиск по объявлениям</label>
                  <input
                    id="lost-pet-search"
                    name="q"
                    type="search"
                    value={searchInput}
                    maxLength={80}
                    placeholder="Кличка, описание или район"
                    onChange={(event) => {
                      setSearchInput(event.target.value);
                      setSearchError(null);
                    }}
                  />
                </div>
                <button className="button button--secondary" type="submit">
                  Найти
                </button>
                {appliedQuery ? (
                  <button className="button button--secondary" type="button" onClick={resetSearch}>
                    Сбросить
                  </button>
                ) : null}
              </form>
              <div className="form-field lost-pet-feed__filter">
                <label htmlFor="lost-pet-type">Тип объявления</label>
                <select
                  id="lost-pet-type"
                  value={typeFilter}
                  onChange={(event) => changeTypeFilter(event.target.value as TypeFilter)}
                >
                  <option value="ALL">Все объявления</option>
                  <option value="LOST">Пропала собака</option>
                  <option value="FOUND">Найдена собака</option>
                </select>
              </div>
            </div>
          </div>
          {searchError ? (
            <p className="form-error" role="alert">
              {searchError}
            </p>
          ) : null}
          {appliedQuery ? (
            <p className="form-hint" role="status">
              Поиск: «{appliedQuery}». Показаны только активные объявления города, где
              совпали кличка, описание или район.
            </p>
          ) : null}

          {!canLoad ? (
            <StatePanel
              kind="disabled"
              title="Выберите город"
              description="Публичная доска потеряшек показывается по выбранному городу. Выберите город в блоке выше."
            />
          ) : null}

          {canLoad && (feedStatus === "idle" || feedStatus === "loading") ? (
            <StatePanel
              kind="loading"
              title="Загружаем объявления"
              description="Подождите немного."
            />
          ) : null}

          {feedStatus === "error" ? (
            <>
              <StatePanel
                kind="error"
                title="Не удалось загрузить объявления"
                description={feedError ?? "Попробуйте ещё раз."}
              />
              <div className="section-actions">
                <button type="button" className="button button--secondary" onClick={retryFeed}>
                  Повторить
                </button>
              </div>
            </>
          ) : null}

          {feedStatus === "ready" && feedItems.length === 0 ? (
            <StatePanel
              kind="empty"
              title="Активных объявлений нет"
              description={
                appliedQuery
                  ? "По этому запросу активных объявлений не найдено. Измените запрос, тип объявления или сбросьте поиск."
                  : typeFilter === "ALL"
                    ? "В выбранном городе сейчас нет активных объявлений о пропавших или найденных собаках. Если у вас потерялась собака, подайте объявление."
                    : "Сейчас нет активных объявлений этого типа. Попробуйте выбрать другой тип или загляните позже."
              }
            />
          ) : null}

          {feedStatus === "ready" && feedItems.length > 0 ? (
            <>
              <p className="lost-pet-summary" role="status">
                Найдено объявлений: {feedTotal}. Показано: {feedItems.length}.
              </p>
              <div className="lost-pet-list">
                {feedItems.map((report) => (
                  <article
                    key={report.id}
                    className="lost-pet-card card"
                    aria-label={`${lostPetTypeLabel(report.reportType)}: ${report.petName ?? report.approximateArea}`}
                  >
                    <div className="lost-pet-card__top">
                      <span className={lostPetTypeBadgeClass(report.reportType)}>
                        {lostPetTypeLabel(report.reportType)}
                      </span>
                      <span className="lost-pet-card__date">
                        {report.publishedAt
                          ? formatPlaceDate(report.publishedAt)
                          : formatPlaceDate(report.createdAt)}
                      </span>
                    </div>
                    <div className="lost-pet-card__author">
                      <AuthorLink author={report.author} compact />
                    </div>
                    <h3 className="lost-pet-card__title">
                      {report.petName ?? "Кличка не указана"}
                    </h3>
                    <ReportFacts report={report} />
                    {authToken && !mine.some((own) => own.id === report.id) ? (
                      <div className="lost-pet-card__actions">
                        <ReportForm
                          token={authToken}
                          targetType="LOST_PET_REPORT"
                          targetId={report.id}
                        />
                        <BlockAuthorAction
                          token={authToken}
                          targetType="LOST_PET_REPORT"
                          targetId={report.id}
                          confirmText="Скрыть объявления этого автора из вашей ленты? Вы тоже перестанете быть видимы для него в сообществе и на доске объявлений."
                          successMessage="Автор объявления заблокирован. Его объявления скрыты из вашей ленты."
                          onBlocked={handleAuthorBlocked}
                        />
                      </div>
                    ) : null}
                  </article>
                ))}
              </div>
              {feedItems.length < feedTotal ? (
                <div className="reviews-more">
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

        {token ? (
        <section aria-labelledby="lost-pet-mine-title">
          <div className="section-header">
            <h2 className="section-title" id="lost-pet-mine-title">
              Мои объявления
            </h2>
          </div>
          <p className="form-hint lost-pet-mine-hint">
            Закрывайте объявление, когда собака нашлась или хозяин найден. До одобрения
            модератором объявление видно только вам.
          </p>

          {mineStatus === "idle" || mineStatus === "loading" ? (
            <StatePanel
              kind="loading"
              title="Загружаем ваши объявления"
              description="Подождите немного."
            />
          ) : null}

          {mineStatus === "error" ? (
            <>
              <StatePanel
                kind="error"
                title="Не удалось загрузить ваши объявления"
                description={mineError ?? "Попробуйте ещё раз."}
              />
              <div className="section-actions">
                <button type="button" className="button button--secondary" onClick={retryMine}>
                  Повторить
                </button>
              </div>
            </>
          ) : null}

          {mineStatus === "ready" && mine.length === 0 ? (
            <StatePanel
              kind="empty"
              title="Вы ещё не подавали объявлений"
              description="Если пропала или нашлась собака, создайте объявление с приблизительной зоной — оно появится здесь со статусом модерации."
              action={{ href: "/lost-pets/new", label: "Создать объявление" }}
            />
          ) : null}

          {mineStatus === "ready" && mine.length > 0 ? (
            <div className="lost-pet-list">
              {mine.map((report) => {
                const actionError = actionErrors[report.id];
                const closing = closingId === report.id;
                return (
                  <article
                    key={report.id}
                    className="lost-pet-card card lost-pet-card--mine"
                    aria-label={`Моё объявление: ${lostPetTypeLabel(report.reportType)}: ${report.petName ?? report.approximateArea}`}
                  >
                    <div className="lost-pet-card__top">
                      <span className={lostPetTypeBadgeClass(report.reportType)}>
                        {lostPetTypeLabel(report.reportType)}
                      </span>
                      <span className={lostPetStatusBadgeClass(report.status)}>
                        {lostPetStatusLabel(report.status)}
                      </span>
                    </div>
                    <h3 className="lost-pet-card__title">
                      {report.petName ?? "Кличка не указана"}
                    </h3>
                    <p className="lost-pet-card__meta">
                      Отправлено {formatPlaceDate(report.createdAt)}
                    </p>
                    <ReportFacts report={report} />

                    {report.status === "NEEDS_REVIEW" ? (
                      <p className="form-hint">
                        Видно только вам, пока модератор не проверит объявление.
                      </p>
                    ) : null}
                    {(report.status === "NEEDS_REVIEW" ||
                      (report.status === "ACTIVE" && report.autoPublished)) &&
                    !report.dog &&
                    authToken ? (
                      <LostPetPhotoControl
                        token={authToken}
                        report={report}
                        onUpdated={replaceReport}
                        onRemoved={replaceReport}
                        onNotice={(message) => {
                          setNotice(message);
                          setActionErrors((previous) => {
                            const next = { ...previous };
                            delete next[report.id];
                            return next;
                          });
                        }}
                      />
                    ) : null}
                    {report.status === "ACTIVE" ? (
                      <p className="form-hint">
                        Объявление опубликовано в ленте города {report.cityName}.
                      </p>
                    ) : null}
                    {report.status === "REJECTED" ? (
                      <AppealSection
                        token={authToken ?? ""}
                        targetType="LOST_PET_REPORT"
                        targetId={report.id}
                        rejectionReason={report.rejectionReason ?? null}
                        rejectionComment={report.rejectionComment ?? null}
                        moderatedAt={report.moderatedAt}
                        appeal={findAppeal("LOST_PET_REPORT", report.id)}
                        onAppealCreated={handleAppealCreated}
                      />
                    ) : null}
                    {report.status === "EXPIRED" ? (
                      <p className="form-hint">
                        Срок действия объявления истёк — в активной ленте оно не показывается.
                      </p>
                    ) : null}
                    {report.status === "CLOSED" ? (
                      <p className="form-hint">
                        Объявление закрыто и не показывается в активной ленте.
                      </p>
                    ) : null}

                    {actionError ? (
                      <p className="form-error" role="alert">
                        {actionError}
                      </p>
                    ) : null}

                    {report.status === "ACTIVE" ? (
                      <div className="lost-pet-card__actions">
                        {!report.extendedAt ? (
                          <button
                            type="button"
                            className="button button--secondary"
                            onClick={() => handleExtend(report.id)}
                            disabled={extendingId !== null || closingId !== null}
                          >
                            {extendingId === report.id
                              ? "Продлеваем…"
                              : "Продлить на 30 дней"}
                          </button>
                        ) : null}
                        <button
                          type="button"
                          className="button button--secondary"
                          onClick={() => handleClose(report.id)}
                          disabled={closingId !== null || extendingId !== null}
                        >
                          {closing ? "Закрываем…" : "Закрыть объявление"}
                        </button>
                      </div>
                    ) : null}
                  </article>
                );
              })}
            </div>
          ) : null}
        </section>
        ) : null}
      </div>
    </Screen>
  );
}
