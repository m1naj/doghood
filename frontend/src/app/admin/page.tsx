"use client";

import { useEffect, useState, type FormEvent } from "react";
import { Screen } from "@/components/Screen";
import { StatePanel } from "@/components/StatePanel";
import {
  api,
  errorMessage,
  type AdminAppealItem,
  type AdminAuditItem,
  type AdminOverview,
  type AdminPublicationItem,
  type AdminPublicationState,
  type AdminQuarantineItem,
  type AdminReportItem,
  type AdminUserItem,
  type AppealStatus,
  type LaunchReadiness,
  type LaunchReadinessCheck,
  type LaunchReadinessStatus,
  type ModerationItemType,
  type ModerationRejectionReason,
  type PlaceImportResult,
  type PlaceSuggestionInput,
  type QuarantineStatus,
  type ReportStatus,
  type UserRole,
} from "@/lib/api";
import { useAuth } from "@/lib/auth-store";
import { formatFileSize, mimeLabel } from "@/lib/journal-format";
import {
  ADMIN_PUBLICATION_STATE_BADGE,
  ADMIN_PUBLICATION_STATE_LABELS,
  APPEAL_STATUS_BADGE,
  APPEAL_TARGET_LABELS,
  appealStatusLabel,
  AUDIT_TARGET_LABELS,
  auditActionLabel,
  formatDateTime,
  moderationSlaText,
  moderationTypeLabel,
  QUARANTINE_STATUS_BADGE,
  QUARANTINE_STATUS_LABELS,
  REJECTION_REASON_OPTIONS,
  rejectionReasonLabel,
  REPORT_STATUS_BADGE,
  REPORT_TARGET_LABELS,
  reportReasonLabel,
  reportStatusLabel,
} from "@/lib/moderation-format";

type AdminTab =
  | "reports"
  | "appeals"
  | "publications"
  | "import"
  | "users"
  | "quarantine"
  | "audit"
  | "readiness";
type LoadState = "loading" | "ready" | "error";

const PAGE_SIZE = 10;

const TABS: Array<{ value: AdminTab; label: string }> = [
  { value: "reports", label: "Жалобы" },
  { value: "appeals", label: "Апелляции" },
  { value: "publications", label: "Публикации" },
  { value: "import", label: "Импорт мест" },
  { value: "users", label: "Пользователи" },
  { value: "quarantine", label: "Карантин" },
  { value: "audit", label: "Журнал" },
  { value: "readiness", label: "Готовность" },
];

const PLACE_IMPORT_CATEGORY_SLUGS = [
  "park",
  "dog_area",
  "cafe",
  "shop",
  "hotel",
  "clinic",
  "grooming",
  "trainer",
  "boarding",
];

const PLACE_IMPORT_JSON_TEMPLATE = `[
  {
    "name": "Название места",
    "categorySlug": "clinic",
    "address": "Город, улица, дом",
    "lat": 55.03,
    "lon": 82.92,
    "description": "необязательно",
    "visitingRules": "необязательно",
    "phone": "необязательно",
    "website": "https://example.com (необязательно)",
    "openingHours": "необязательно"
  }
]`;

function roleLabel(role: UserRole): string {
  if (role === "ADMIN") return "Администратор";
  if (role === "MODERATOR") return "Модератор";
  return "Пользователь";
}

function roleBadgeClass(role: UserRole): string {
  if (role === "ADMIN") return "badge badge--danger";
  if (role === "MODERATOR") return "badge";
  return "badge badge--muted";
}

export default function AdminPage() {
  const { token, profile } = useAuth();
  const canAdmin = Boolean(token && profile?.role === "ADMIN");

  const [tab, setTab] = useState<AdminTab>("reports");
  const [overview, setOverview] = useState<AdminOverview | null>(null);
  const [overviewError, setOverviewError] = useState<string | null>(null);
  const [overviewKey, setOverviewKey] = useState(0);

  useEffect(() => {
    if (!token || !canAdmin) return;
    let cancelled = false;
    api
      .getAdminOverview(token)
      .then((value) => {
        if (cancelled) return;
        setOverview(value);
        setOverviewError(null);
      })
      .catch((cause: unknown) => {
        if (cancelled) return;
        setOverviewError(errorMessage(cause));
      });
    return () => {
      cancelled = true;
    };
  }, [token, canAdmin, overviewKey]);

  if (!token) {
    return (
      <Screen title="Админ-панель" subtitle="Жалобы, апелляции, публикации и пользователи">
        <StatePanel
          kind="empty"
          title="Нужно войти в аккаунт"
          description="Админ-панель доступна только администраторам Doghood."
          action={{ href: "/login", label: "Войти" }}
        />
      </Screen>
    );
  }

  if (!profile) {
    return (
      <Screen title="Админ-панель" subtitle="Жалобы, апелляции, публикации и пользователи">
        <StatePanel kind="loading" title="Загружаем профиль" description="Подождите немного." />
      </Screen>
    );
  }

  if (!profile.onboardingCompleted || !profile.city) {
    return (
      <Screen title="Админ-панель" subtitle="Жалобы, апелляции, публикации и пользователи">
        <StatePanel
          kind="disabled"
          title="Сначала настройте профиль"
          description="Выберите город и язык, чтобы продолжить работу с админ-панелью."
          action={{ href: "/onboarding", label: "Настроить профиль" }}
        />
      </Screen>
    );
  }

  if (!canAdmin) {
    return (
      <Screen title="Админ-панель" subtitle="Жалобы, апелляции, публикации и пользователи">
        <StatePanel
          kind="disabled"
          title="Раздел только для администраторов"
          description="Ваш аккаунт не имеет роли администратора. Доступ проверяется на сервере при каждом запросе."
          action={{ href: "/", label: "На главную" }}
        />
      </Screen>
    );
  }

  const authToken = token;
  const currentEmail = profile.email;
  const refreshOverview = () => setOverviewKey((value) => value + 1);

  return (
    <Screen title="Админ-панель" subtitle="Жалобы, апелляции, публикации и пользователи">
      <div className="admin-page">
        <section aria-label="Сводка">
          {overviewError ? (
            <div className="admin-overview-error">
              <p className="form-error" role="alert">
                Не удалось загрузить сводку: {overviewError}
              </p>
              <button
                type="button"
                className="button button--secondary"
                onClick={refreshOverview}
              >
                Повторить
              </button>
            </div>
          ) : null}
          <dl className="admin-stats">
            <div className="admin-stat card">
              <dt>На модерации</dt>
              <dd>{overview ? overview.pendingPublications : "…"}</dd>
            </div>
            <div className="admin-stat card">
              <dt>Просрочено (SLA 24 ч)</dt>
              <dd>{overview ? overview.overduePublications : "…"}</dd>
            </div>
            <div className="admin-stat card">
              <dt>Открытые жалобы</dt>
              <dd>{overview ? overview.openReports : "…"}</dd>
            </div>
            <div className="admin-stat card">
              <dt>Апелляции на рассмотрении</dt>
              <dd>{overview ? overview.submittedAppeals : "…"}</dd>
            </div>
            <div className="admin-stat card">
              <dt>Заблокированные</dt>
              <dd>{overview ? overview.blockedUsers : "…"}</dd>
            </div>
            <div className="admin-stat card">
              <dt>В карантине</dt>
              <dd>{overview ? overview.quarantinedFiles : "…"}</dd>
            </div>
          </dl>
        </section>

        <div className="admin-tabs" role="tablist" aria-label="Разделы админ-панели">
          {TABS.map((item) => (
            <button
              key={item.value}
              type="button"
              role="tab"
              aria-selected={tab === item.value}
              className={
                tab === item.value ? "admin-tab admin-tab--active" : "admin-tab"
              }
              onClick={() => setTab(item.value)}
            >
              {item.label}
            </button>
          ))}
        </div>

        <div role="tabpanel" aria-label={TABS.find((item) => item.value === tab)?.label}>
          {tab === "reports" ? (
            <ReportsPanel token={authToken} onChanged={refreshOverview} />
          ) : null}
          {tab === "appeals" ? (
            <AppealsPanel token={authToken} onChanged={refreshOverview} />
          ) : null}
          {tab === "publications" ? (
            <PublicationsPanel token={authToken} onChanged={refreshOverview} />
          ) : null}
          {tab === "import" ? (
            <ImportPlacesPanel token={authToken} onChanged={refreshOverview} />
          ) : null}
          {tab === "users" ? (
            <UsersPanel
              token={authToken}
              currentEmail={currentEmail}
              onChanged={refreshOverview}
            />
          ) : null}
          {tab === "quarantine" ? (
            <QuarantinePanel token={authToken} onChanged={refreshOverview} />
          ) : null}
          {tab === "audit" ? <AuditPanel token={authToken} /> : null}
          {tab === "readiness" ? <LaunchReadinessPanel token={authToken} /> : null}
        </div>
      </div>
    </Screen>
  );
}

function hasControlChars(value: string): boolean {
  for (let index = 0; index < value.length; index += 1) {
    const code = value.charCodeAt(index);
    if (code < 32 || code === 127) return true;
  }
  return false;
}

function optionalImportText(
  candidate: Record<string, unknown>,
  key: string,
  maxLength: number,
  prefix: string,
): { value?: string; error?: string } {
  const raw = candidate[key];
  if (raw === undefined || raw === null) return {};
  if (typeof raw !== "string") {
    return { error: `${prefix}поле ${key} должно быть строкой.` };
  }
  const trimmed = raw.trim();
  if (trimmed.length === 0) return {};
  if (trimmed.length > maxLength) {
    return { error: `${prefix}поле ${key} не должно быть длиннее ${maxLength} символов.` };
  }
  return { value: trimmed };
}

function parseImportPlaces(
  raw: string,
): { places: PlaceSuggestionInput[] } | { error: string } {
  let parsed: unknown;
  try {
    parsed = JSON.parse(raw);
  } catch {
    return { error: "Введите корректный JSON-массив мест." };
  }
  if (!Array.isArray(parsed)) {
    return { error: "JSON должен быть массивом мест." };
  }
  if (parsed.length < 1 || parsed.length > 100) {
    return { error: "Добавьте от 1 до 100 мест." };
  }
  const places: PlaceSuggestionInput[] = [];
  for (let index = 0; index < parsed.length; index += 1) {
    const prefix = `Место ${index + 1}: `;
    const item: unknown = parsed[index];
    if (item === null || typeof item !== "object" || Array.isArray(item)) {
      return { error: `${prefix}ожидается JSON-объект.` };
    }
    const candidate = item as Record<string, unknown>;
    if (typeof candidate.name !== "string") {
      return { error: `${prefix}укажите название (от 2 до 160 символов).` };
    }
    const name = candidate.name.trim();
    if (name.length < 2 || name.length > 160) {
      return { error: `${prefix}укажите название (от 2 до 160 символов).` };
    }
    if (typeof candidate.categorySlug !== "string") {
      return { error: `${prefix}укажите категорию из списка категорий.` };
    }
    const categorySlug = candidate.categorySlug.trim().toLowerCase();
    if (!PLACE_IMPORT_CATEGORY_SLUGS.includes(categorySlug)) {
      return { error: `${prefix}укажите категорию из списка категорий.` };
    }
    if (typeof candidate.address !== "string") {
      return { error: `${prefix}укажите адрес (от 2 до 240 символов).` };
    }
    const address = candidate.address.trim();
    if (address.length < 2 || address.length > 240) {
      return { error: `${prefix}укажите адрес (от 2 до 240 символов).` };
    }
    if (
      typeof candidate.lat !== "number" ||
      typeof candidate.lon !== "number" ||
      !Number.isFinite(candidate.lat) ||
      !Number.isFinite(candidate.lon) ||
      candidate.lat < -90 ||
      candidate.lat > 90 ||
      candidate.lon < -180 ||
      candidate.lon > 180
    ) {
      return { error: `${prefix}координаты lat/lon должны быть числами в допустимых пределах.` };
    }
    const description = optionalImportText(candidate, "description", 2000, prefix);
    if (description.error) return { error: description.error };
    const visitingRules = optionalImportText(candidate, "visitingRules", 2000, prefix);
    if (visitingRules.error) return { error: visitingRules.error };
    const phone = optionalImportText(candidate, "phone", 40, prefix);
    if (phone.error) return { error: phone.error };
    const website = optionalImportText(candidate, "website", 300, prefix);
    if (website.error) return { error: website.error };
    if (website.value && !/^https?:\/\/\S+$/.test(website.value)) {
      return { error: `${prefix}сайт должен начинаться с http:// или https:// и не содержать пробелов.` };
    }
    const openingHours = optionalImportText(candidate, "openingHours", 240, prefix);
    if (openingHours.error) return { error: openingHours.error };

    const place: PlaceSuggestionInput = {
      name,
      categorySlug,
      address,
      lat: candidate.lat,
      lon: candidate.lon,
    };
    if (description.value !== undefined) place.description = description.value;
    if (visitingRules.value !== undefined) place.visitingRules = visitingRules.value;
    if (phone.value !== undefined) place.phone = phone.value;
    if (website.value !== undefined) place.website = website.value;
    if (openingHours.value !== undefined) place.openingHours = openingHours.value;
    places.push(place);
  }
  return { places };
}

function ImportPlacesPanel({ token, onChanged }: { token: string; onChanged: () => void }) {
  const [sourceName, setSourceName] = useState("");
  const [sourceReference, setSourceReference] = useState("");
  const [placesJson, setPlacesJson] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [result, setResult] = useState<PlaceImportResult | null>(null);

  async function onSubmit(event: FormEvent<HTMLFormElement>): Promise<void> {
    event.preventDefault();
    setResult(null);
    const trimmedName = sourceName.trim();
    const trimmedReference = sourceReference.trim();
    if (!trimmedName || trimmedName.length > 160 || hasControlChars(trimmedName)) {
      setError("Укажите название источника: от 1 до 160 символов, без управляющих символов и переносов строк.");
      return;
    }
    if (!trimmedReference || trimmedReference.length > 500 || hasControlChars(trimmedReference)) {
      setError("Укажите ссылку или идентификатор источника: от 1 до 500 символов, без управляющих символов и переносов строк.");
      return;
    }
    const parsed = parseImportPlaces(placesJson);
    if ("error" in parsed) {
      setError(parsed.error);
      return;
    }

    setError(null);
    setSubmitting(true);
    try {
      const response = await api.importPlaces(token, {
        sourceName: trimmedName,
        sourceReference: trimmedReference,
        places: parsed.places,
      });
      setResult(response);
      onChanged();
    } catch (cause) {
      setError(errorMessage(cause));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="admin-panel">
      <section className="card admin-import-intro" aria-labelledby="admin-import-title">
        <h2 className="section-title" id="admin-import-title">
          Импорт реальных мест в пилотный город
        </h2>
        <p className="form-hint">
          Раздел только для администраторов. Загружайте сюда только проверенные реальные
          места из источников, условия использования и лицензия которых подтверждены
          (например, OpenStreetMap с атрибуцией ODbL или партнёрская выгрузка). Не
          придумывайте места, адреса, телефоны и часы работы: отсутствующие сведения
          оставляйте пустыми.
        </p>
        <ul className="admin-import-rules">
          <li>
            Каждая новая строка создаётся как предложение на модерации и скрытая карточка
            в Новосибирске (пилотный город). До ручного одобрения она не видна
            пользователям.
          </li>
          <li>
            Проверка и решение выполняются в существующей очереди: вкладка «Публикации»
            здесь или «Модерация». Одобрение публикует карточку как «Проверено
            модератором» с текущей датой; отклонение оставляет её скрытой.
          </li>
          <li>
            Точные дубли (то же название, адрес и категория в городе) пропускаются и
            учитываются в сводке. Если хотя бы одна строка некорректна, весь импорт
            отклоняется без частичной записи.
          </li>
          <li>
            Название источника и ссылка сохраняются в карточке и показываются в очереди
            модерации и публичной карточке места. Личность импортировавшего
            администратора публично не раскрывается.
          </li>
        </ul>
      </section>

      <form
        className="card admin-import-form"
        onSubmit={onSubmit}
        noValidate
        aria-label="Импорт мест"
      >
        <div className="form-field">
          <label htmlFor="admin-import-source-name">Название источника</label>
          <input
            id="admin-import-source-name"
            name="sourceName"
            type="text"
            value={sourceName}
            maxLength={160}
            disabled={submitting}
            placeholder="Например: OpenStreetMap (ODbL)"
            onChange={(event) => setSourceName(event.target.value)}
          />
          <p className="form-hint">От 1 до 160 символов, одна строка, без управляющих символов.</p>
        </div>

        <div className="form-field">
          <label htmlFor="admin-import-source-reference">
            Ссылка или идентификатор источника
          </label>
          <input
            id="admin-import-source-reference"
            name="sourceReference"
            type="text"
            value={sourceReference}
            maxLength={500}
            disabled={submitting}
            placeholder="URL набора данных, версия или идентификатор выгрузки"
            onChange={(event) => setSourceReference(event.target.value)}
          />
          <p className="form-hint">
            От 1 до 500 символов: ссылка на набор данных/лицензию или его идентификатор.
            Значение попадёт в публичную карточку как атрибуция.
          </p>
        </div>

        <div className="form-field">
          <label htmlFor="admin-import-places">Места (JSON-массив, 1–100 записей)</label>
          <textarea
            id="admin-import-places"
            name="places"
            className="admin-import-json"
            value={placesJson}
            rows={12}
            spellCheck={false}
            disabled={submitting}
            placeholder='[{"name":"…","categorySlug":"park","address":"…","lat":55.03,"lon":82.92}]'
            onChange={(event) => setPlacesJson(event.target.value)}
          />
          <p className="form-hint">
            Обязательные поля: name, categorySlug, address, lat, lon. Необязательные:
            description, visitingRules, phone, website (только http/https),
            openingHours.
          </p>
          <details className="admin-import-format">
            <summary>Показать формат JSON и коды категорий</summary>
            <pre>{PLACE_IMPORT_JSON_TEMPLATE}</pre>
            <p className="form-hint">
              Категории (categorySlug): {PLACE_IMPORT_CATEGORY_SLUGS.join(", ")}.
            </p>
          </details>
        </div>

        {error ? (
          <p className="form-error" role="alert">
            {error}
          </p>
        ) : null}

        {result ? (
          <div className="success-banner admin-import-result" role="status">
            <p className="success-banner__title">
              Импорт завершён: создано {result.created}, пропущено дублей {result.skipped}.
            </p>
            <p>
              {result.created > 0
                ? "Новые места добавлены в очередь модерации. Проверьте и одобрите их во вкладке «Публикации» или в очереди модерации — до решения они скрыты от пользователей."
                : "Новых предложений нет: все строки уже есть в базе или совпадают с существующими карточками."}
            </p>
            {result.suggestionIds.length > 0 ? (
              <>
                <p>ID созданных предложений:</p>
                <ul className="admin-import-result__ids">
                  {result.suggestionIds.map((id) => (
                    <li key={id}>
                      <code>{id}</code>
                    </li>
                  ))}
                </ul>
              </>
            ) : null}
          </div>
        ) : null}

        <div className="form-actions">
          <button type="submit" className="button button--primary" disabled={submitting}>
            {submitting ? "Импортируем…" : "Импортировать места"}
          </button>
        </div>
      </form>
    </div>
  );
}

function ReportsPanel({ token, onChanged }: { token: string; onChanged: () => void }) {
  const [status, setStatus] = useState<"ALL" | ReportStatus>("OPEN");
  const [items, setItems] = useState<AdminReportItem[]>([]);
  const [total, setTotal] = useState(0);
  const [fetched, setFetched] = useState(0);
  const [loadState, setLoadState] = useState<LoadState>("loading");
  const [error, setError] = useState<string | null>(null);
  const [reloadKey, setReloadKey] = useState(0);
  const [loadingMore, setLoadingMore] = useState(false);
  const [loadMoreError, setLoadMoreError] = useState<string | null>(null);
  const [pendingKey, setPendingKey] = useState<string | null>(null);
  const [actionErrors, setActionErrors] = useState<Record<string, string>>({});
  const [notes, setNotes] = useState<Record<string, string>>({});
  const [notice, setNotice] = useState<string | null>(null);

  useEffect(() => {
    let cancelled = false;
    api
      .getAdminReports(token, {
        status,
        limit: PAGE_SIZE,
        offset: 0,
      })
      .then((page) => {
        if (cancelled) return;
        setItems(page.items);
        setTotal(page.total);
        setFetched(page.items.length);
        setLoadState("ready");
      })
      .catch((cause: unknown) => {
        if (cancelled) return;
        setError(errorMessage(cause));
        setLoadState("error");
      });
    return () => {
      cancelled = true;
    };
  }, [token, status, reloadKey]);

  async function handleLoadMore(): Promise<void> {
    setLoadingMore(true);
    setLoadMoreError(null);
    try {
      const page = await api.getAdminReports(token, {
        status,
        limit: PAGE_SIZE,
        offset: fetched,
      });
      setItems((previous) => [...previous, ...page.items]);
      setTotal(page.total);
      setFetched((previous) => previous + page.items.length);
    } catch (cause) {
      setLoadMoreError(errorMessage(cause));
    } finally {
      setLoadingMore(false);
    }
  }

  async function decide(item: AdminReportItem, kind: "resolve" | "dismiss"): Promise<void> {
    const key = item.id;
    setPendingKey(`${key}:${kind}`);
    setNotice(null);
    setActionErrors((previous) => {
      const next = { ...previous };
      delete next[key];
      return next;
    });
    const note = (notes[key] ?? "").trim();
    try {
      if (kind === "resolve") {
        await api.resolveReport(token, item.id, note || undefined);
      } else {
        await api.dismissReport(token, item.id, note || undefined);
      }
      setNotice(kind === "resolve" ? "Жалоба закрыта: приняты меры." : "Жалоба отклонена.");
      setNotes((previous) => {
        const next = { ...previous };
        delete next[key];
        return next;
      });
      onChanged();
      if (status === "ALL") {
        setLoadState("loading");
        setError(null);
        setLoadMoreError(null);
        setFetched(0);
        setReloadKey((value) => value + 1);
      } else {
        const remaining = items.filter((candidate) => candidate.id !== item.id);
        const remainingTotal = Math.max(0, total - 1);
        setItems(remaining);
        setTotal(remainingTotal);
        setFetched((value) => Math.max(0, value - 1));
        if (remaining.length === 0 && remainingTotal > 0) {
          setLoadState("loading");
          setError(null);
          setLoadMoreError(null);
          setFetched(0);
          setReloadKey((value) => value + 1);
        }
      }
    } catch (cause) {
      setActionErrors((previous) => ({ ...previous, [key]: errorMessage(cause) }));
    } finally {
      setPendingKey(null);
    }
  }

  return (
    <div className="admin-panel">
      <div className="card moderation-toolbar">
        <div className="form-field">
          <label htmlFor="admin-report-status">Статус жалоб</label>
          <select
            id="admin-report-status"
            value={status}
            onChange={(event) => {
              setStatus(event.target.value as "ALL" | ReportStatus);
              setNotice(null);
              setLoadState("loading");
              setError(null);
              setLoadMoreError(null);
              setFetched(0);
            }}
          >
            <option value="OPEN">Открытые</option>
            <option value="RESOLVED">Приняты меры</option>
            <option value="DISMISSED">Отклонённые</option>
            <option value="ALL">Все жалобы</option>
          </select>
        </div>
        <p className="form-hint">
          Жалобы пользователей на опубликованные отзывы, объявления о потеряшках и
          публикации сообщества. Решение по жалобе закрывает её; сама публикация
          рассматривается отдельно в разделе «Публикации» или в очереди модерации.
        </p>
      </div>

      {notice ? (
        <p className="success-banner" role="status">
          {notice}
        </p>
      ) : null}

      {loadState === "loading" ? (
        <StatePanel kind="loading" title="Загружаем жалобы" description="Подождите немного." />
      ) : null}

      {loadState === "error" ? (
        <>
          <StatePanel
            kind="error"
            title="Не удалось загрузить жалобы"
            description={error ?? "Попробуйте ещё раз."}
          />
          <div className="section-actions">
            <button
              type="button"
              className="button button--secondary"
              onClick={() => {
                setLoadState("loading");
                setError(null);
                setLoadMoreError(null);
                setFetched(0);
                setReloadKey((value) => value + 1);
              }}
            >
              Повторить
            </button>
          </div>
        </>
      ) : null}

      {loadState === "ready" && items.length === 0 ? (
        <StatePanel
          kind="empty"
          title={status === "OPEN" ? "Открытых жалоб нет" : "Жалоб не найдено"}
          description="Когда пользователь пожалуется на опубликованный отзыв, объявление или пост, жалоба появится здесь."
        />
      ) : null}

      {loadState === "ready" && items.length > 0 ? (
        <>
          <p className="moderation-summary" role="status">
            Жалоб: {total}. Показано: {items.length}.
          </p>
          <div className="admin-list">
            {items.map((item) => {
              const key = item.id;
              const actionError = actionErrors[key];
              const resolvePending = pendingKey === `${key}:resolve`;
              const dismissPending = pendingKey === `${key}:dismiss`;
              const anyPending = pendingKey !== null;
              const targetLabel = REPORT_TARGET_LABELS[item.targetType] ?? item.targetType;
              return (
                <article
                  key={item.id}
                  className="admin-card card"
                  aria-label={`Жалоба: ${targetLabel}`}
                >
                  <div className="moderation-card__header">
                    <span className={REPORT_STATUS_BADGE[item.status]}>
                      {reportStatusLabel(item.status)}
                    </span>
                    <span className="badge badge--muted">{targetLabel}</span>
                    <span className="moderation-card__date">{formatDateTime(item.createdAt)}</span>
                  </div>
                  <h3 className="moderation-card__title">
                    {item.targetTitle ?? "Публикация удалена или недоступна"}
                  </h3>
                  {item.targetPreview ? (
                    <p className="moderation-card__text">{item.targetPreview}</p>
                  ) : null}
                  <dl className="moderation-facts">
                    <div className="moderation-facts__row">
                      <dt>Автор публикации</dt>
                      <dd>{item.targetAuthorEmail ?? "Недоступен (публикация удалена)"}</dd>
                    </div>
                    <div className="moderation-facts__row">
                      <dt>Заявитель</dt>
                      <dd>{item.reporterEmail}</dd>
                    </div>
                    <div className="moderation-facts__row">
                      <dt>Причина</dt>
                      <dd>{reportReasonLabel(item.reason)}</dd>
                    </div>
                    <div className="moderation-facts__row">
                      <dt>Комментарий заявителя</dt>
                      <dd>{item.comment ?? "Не указан"}</dd>
                    </div>
                    {item.status !== "OPEN" ? (
                      <div className="moderation-facts__row">
                        <dt>Решение</dt>
                        <dd>
                          {reportStatusLabel(item.status)} · {formatDateTime(item.resolvedAt)}
                          {item.resolvedByEmail ? ` · ${item.resolvedByEmail}` : ""}
                          {item.resolutionNote ? ` · ${item.resolutionNote}` : ""}
                        </dd>
                      </div>
                    ) : null}
                  </dl>

                  {actionError ? (
                    <p className="form-error" role="alert">
                      {actionError}
                    </p>
                  ) : null}

                  {item.status === "OPEN" ? (
                    <div className="admin-action-form">
                      <div className="form-field">
                        <label htmlFor={`report-note-${item.id}`}>
                          Комментарий к решению (необязательно)
                        </label>
                        <textarea
                          id={`report-note-${item.id}`}
                          value={notes[key] ?? ""}
                          maxLength={500}
                          disabled={anyPending}
                          placeholder="Например, какая мера принята по жалобе"
                          onChange={(event) =>
                            setNotes((previous) => ({
                              ...previous,
                              [key]: event.target.value,
                            }))
                          }
                        />
                      </div>
                      <div className="moderation-card__actions">
                        <button
                          type="button"
                          className="button button--primary"
                          disabled={anyPending}
                          onClick={() => void decide(item, "resolve")}
                        >
                          {resolvePending ? "Сохраняем…" : "Принять меры"}
                        </button>
                        <button
                          type="button"
                          className="button button--secondary"
                          disabled={anyPending}
                          onClick={() => void decide(item, "dismiss")}
                        >
                          {dismissPending ? "Сохраняем…" : "Отклонить жалобу"}
                        </button>
                      </div>
                    </div>
                  ) : null}
                </article>
              );
            })}
          </div>
          {items.length < total ? (
            <div className="moderation-more">
              {loadMoreError ? (
                <p className="form-error" role="alert">
                  {loadMoreError}
                </p>
              ) : null}
              <button
                type="button"
                className="button button--secondary"
                onClick={() => void handleLoadMore()}
                disabled={loadingMore}
              >
                {loadingMore ? "Загружаем…" : "Показать ещё"}
              </button>
            </div>
          ) : null}
        </>
      ) : null}
    </div>
  );
}

function AppealsPanel({ token, onChanged }: { token: string; onChanged: () => void }) {
  const [status, setStatus] = useState<"ALL" | AppealStatus>("SUBMITTED");
  const [items, setItems] = useState<AdminAppealItem[]>([]);
  const [total, setTotal] = useState(0);
  const [fetched, setFetched] = useState(0);
  const [loadState, setLoadState] = useState<LoadState>("loading");
  const [error, setError] = useState<string | null>(null);
  const [reloadKey, setReloadKey] = useState(0);
  const [loadingMore, setLoadingMore] = useState(false);
  const [loadMoreError, setLoadMoreError] = useState<string | null>(null);
  const [pendingKey, setPendingKey] = useState<string | null>(null);
  const [actionErrors, setActionErrors] = useState<Record<string, string>>({});
  const [notes, setNotes] = useState<Record<string, string>>({});
  const [notice, setNotice] = useState<string | null>(null);

  useEffect(() => {
    let cancelled = false;
    api
      .getAdminAppeals(token, { status, limit: PAGE_SIZE, offset: 0 })
      .then((page) => {
        if (cancelled) return;
        setItems(page.items);
        setTotal(page.total);
        setFetched(page.items.length);
        setLoadState("ready");
      })
      .catch((cause: unknown) => {
        if (cancelled) return;
        setError(errorMessage(cause));
        setLoadState("error");
      });
    return () => {
      cancelled = true;
    };
  }, [token, status, reloadKey]);

  async function handleLoadMore(): Promise<void> {
    setLoadingMore(true);
    setLoadMoreError(null);
    try {
      const page = await api.getAdminAppeals(token, {
        status,
        limit: PAGE_SIZE,
        offset: fetched,
      });
      setItems((previous) => [...previous, ...page.items]);
      setTotal(page.total);
      setFetched((previous) => previous + page.items.length);
    } catch (cause) {
      setLoadMoreError(errorMessage(cause));
    } finally {
      setLoadingMore(false);
    }
  }

  async function decide(item: AdminAppealItem, overturn: boolean): Promise<void> {
    const key = item.id;
    setPendingKey(`${key}:${overturn ? "overturn" : "uphold"}`);
    setNotice(null);
    setActionErrors((previous) => {
      const next = { ...previous };
      delete next[key];
      return next;
    });
    const note = (notes[key] ?? "").trim();
    try {
      if (overturn) {
        await api.overturnAppeal(token, item.id, note || undefined);
        setNotice("Апелляция удовлетворена: публикация опубликована.");
      } else {
        await api.upholdAppeal(token, item.id, note || undefined);
        setNotice("Апелляция оставлена без удовлетворения: отклонение в силе.");
      }
      setNotes((previous) => {
        const next = { ...previous };
        delete next[key];
        return next;
      });
      onChanged();
      if (status === "ALL") {
        setLoadState("loading");
        setError(null);
        setLoadMoreError(null);
        setFetched(0);
        setReloadKey((value) => value + 1);
      } else {
        const remaining = items.filter((candidate) => candidate.id !== item.id);
        const remainingTotal = Math.max(0, total - 1);
        setItems(remaining);
        setTotal(remainingTotal);
        setFetched((value) => Math.max(0, value - 1));
        if (remaining.length === 0 && remainingTotal > 0) {
          setLoadState("loading");
          setError(null);
          setLoadMoreError(null);
          setFetched(0);
          setReloadKey((value) => value + 1);
        }
      }
    } catch (cause) {
      setActionErrors((previous) => ({ ...previous, [key]: errorMessage(cause) }));
    } finally {
      setPendingKey(null);
    }
  }

  return (
    <div className="admin-panel">
      <div className="card moderation-toolbar">
        <div className="form-field">
          <label htmlFor="admin-appeal-status">Статус апелляций</label>
          <select
            id="admin-appeal-status"
            value={status}
            onChange={(event) => {
              setStatus(event.target.value as "ALL" | AppealStatus);
              setNotice(null);
              setLoadState("loading");
              setError(null);
              setLoadMoreError(null);
              setFetched(0);
            }}
          >
            <option value="SUBMITTED">На рассмотрении</option>
            <option value="UPHELD">Отклонение оставлено в силе</option>
            <option value="OVERTURNED">Отклонение отменено</option>
            <option value="ALL">Все апелляции</option>
          </select>
        </div>
        <p className="form-hint">
          Апелляции авторов отклонённых публикаций. Подать апелляцию можно один раз в течение
          14 дней после отклонения; решение принимает администратор. «Опубликовать по
          апелляции» отменяет отклонение и публикует материал.
        </p>
      </div>

      {notice ? (
        <p className="success-banner" role="status">
          {notice}
        </p>
      ) : null}

      {loadState === "loading" ? (
        <StatePanel kind="loading" title="Загружаем апелляции" description="Подождите немного." />
      ) : null}

      {loadState === "error" ? (
        <>
          <StatePanel
            kind="error"
            title="Не удалось загрузить апелляции"
            description={error ?? "Попробуйте ещё раз."}
          />
          <div className="section-actions">
            <button
              type="button"
              className="button button--secondary"
              onClick={() => {
                setLoadState("loading");
                setError(null);
                setLoadMoreError(null);
                setFetched(0);
                setReloadKey((value) => value + 1);
              }}
            >
              Повторить
            </button>
          </div>
        </>
      ) : null}

      {loadState === "ready" && items.length === 0 ? (
        <StatePanel
          kind="empty"
          title={status === "SUBMITTED" ? "Нет апелляций на рассмотрении" : "Апелляций не найдено"}
          description="Апелляции авторов отклонённых публикаций появятся здесь. Автор увидит решение в своём списке."
        />
      ) : null}

      {loadState === "ready" && items.length > 0 ? (
        <>
          <p className="moderation-summary" role="status">
            Апелляций: {total}. Показано: {items.length}.
          </p>
          <div className="admin-list">
            {items.map((item) => {
              const key = item.id;
              const actionError = actionErrors[key];
              const upholdPending = pendingKey === `${key}:uphold`;
              const overturnPending = pendingKey === `${key}:overturn`;
              const anyPending = pendingKey !== null;
              const targetLabel = APPEAL_TARGET_LABELS[item.targetType] ?? item.targetType;
              return (
                <article
                  key={item.id}
                  className="admin-card card"
                  aria-label={`Апелляция: ${targetLabel}`}
                >
                  <div className="moderation-card__header">
                    <span className={APPEAL_STATUS_BADGE[item.status]}>
                      {appealStatusLabel(item.status)}
                    </span>
                    <span className="badge badge--muted">{targetLabel}</span>
                    <span className="moderation-card__date">{formatDateTime(item.createdAt)}</span>
                  </div>
                  <h3 className="moderation-card__title">
                    {item.targetTitle ?? "Публикация удалена или недоступна"}
                  </h3>
                  {item.targetPreview ? (
                    <p className="moderation-card__text">{item.targetPreview}</p>
                  ) : null}
                  <dl className="moderation-facts">
                    <div className="moderation-facts__row">
                      <dt>Заявитель</dt>
                      <dd>{item.appellantEmail}</dd>
                    </div>
                    <div className="moderation-facts__row">
                      <dt>Текст апелляции</dt>
                      <dd>{item.text}</dd>
                    </div>
                    <div className="moderation-facts__row">
                      <dt>Подана</dt>
                      <dd>{formatDateTime(item.createdAt)}</dd>
                    </div>
                    {item.status !== "SUBMITTED" ? (
                      <div className="moderation-facts__row">
                        <dt>Решение</dt>
                        <dd>
                          {appealStatusLabel(item.status)} · {formatDateTime(item.decidedAt)}
                          {item.decidedByEmail ? ` · ${item.decidedByEmail}` : ""}
                          {item.decisionNote ? ` · ${item.decisionNote}` : ""}
                        </dd>
                      </div>
                    ) : null}
                  </dl>

                  {actionError ? (
                    <p className="form-error" role="alert">
                      {actionError}
                    </p>
                  ) : null}

                  {item.status === "SUBMITTED" ? (
                    <div className="admin-action-form">
                      <div className="form-field">
                        <label htmlFor={`appeal-note-${item.id}`}>
                          Комментарий к решению (необязательно)
                        </label>
                        <textarea
                          id={`appeal-note-${item.id}`}
                          value={notes[key] ?? ""}
                          maxLength={500}
                          disabled={anyPending}
                          placeholder="Автор увидит этот комментарий"
                          onChange={(event) =>
                            setNotes((previous) => ({
                              ...previous,
                              [key]: event.target.value,
                            }))
                          }
                        />
                      </div>
                      <div className="moderation-card__actions">
                        <button
                          type="button"
                          className="button button--secondary"
                          disabled={anyPending}
                          onClick={() => void decide(item, false)}
                        >
                          {upholdPending ? "Сохраняем…" : "Оставить отклонённой"}
                        </button>
                        <button
                          type="button"
                          className="button button--primary"
                          disabled={anyPending}
                          onClick={() => void decide(item, true)}
                        >
                          {overturnPending ? "Сохраняем…" : "Опубликовать по апелляции"}
                        </button>
                      </div>
                    </div>
                  ) : null}
                </article>
              );
            })}
          </div>
          {items.length < total ? (
            <div className="moderation-more">
              {loadMoreError ? (
                <p className="form-error" role="alert">
                  {loadMoreError}
                </p>
              ) : null}
              <button
                type="button"
                className="button button--secondary"
                onClick={() => void handleLoadMore()}
                disabled={loadingMore}
              >
                {loadingMore ? "Загружаем…" : "Показать ещё"}
              </button>
            </div>
          ) : null}
        </>
      ) : null}
    </div>
  );
}

function PublicationsPanel({ token, onChanged }: { token: string; onChanged: () => void }) {
  const [typeFilter, setTypeFilter] = useState<"ALL" | ModerationItemType>("ALL");
  const [stateFilter, setStateFilter] = useState<"ALL" | AdminPublicationState>("ALL");
  const [items, setItems] = useState<AdminPublicationItem[]>([]);
  const [total, setTotal] = useState(0);
  const [fetched, setFetched] = useState(0);
  const [loadState, setLoadState] = useState<LoadState>("loading");
  const [error, setError] = useState<string | null>(null);
  const [reloadKey, setReloadKey] = useState(0);
  const [loadingMore, setLoadingMore] = useState(false);
  const [loadMoreError, setLoadMoreError] = useState<string | null>(null);
  const [pendingKey, setPendingKey] = useState<string | null>(null);
  const [actionErrors, setActionErrors] = useState<Record<string, string>>({});
  const [notice, setNotice] = useState<string | null>(null);
  const [rejectingId, setRejectingId] = useState<string | null>(null);
  const [rejectReason, setRejectReason] = useState<ModerationRejectionReason | "">("");
  const [rejectComment, setRejectComment] = useState("");

  useEffect(() => {
    let cancelled = false;
    api
      .getAdminPublications(token, {
        type: typeFilter === "ALL" ? undefined : typeFilter,
        state: stateFilter === "ALL" ? undefined : stateFilter,
        limit: PAGE_SIZE,
        offset: 0,
      })
      .then((page) => {
        if (cancelled) return;
        setItems(page.items);
        setTotal(page.total);
        setFetched(page.items.length);
        setLoadState("ready");
      })
      .catch((cause: unknown) => {
        if (cancelled) return;
        setError(errorMessage(cause));
        setLoadState("error");
      });
    return () => {
      cancelled = true;
    };
  }, [token, typeFilter, stateFilter, reloadKey]);

  async function handleLoadMore(): Promise<void> {
    setLoadingMore(true);
    setLoadMoreError(null);
    try {
      const page = await api.getAdminPublications(token, {
        type: typeFilter === "ALL" ? undefined : typeFilter,
        state: stateFilter === "ALL" ? undefined : stateFilter,
        limit: PAGE_SIZE,
        offset: fetched,
      });
      setItems((previous) => [...previous, ...page.items]);
      setTotal(page.total);
      setFetched((previous) => previous + page.items.length);
    } catch (cause) {
      setLoadMoreError(errorMessage(cause));
    } finally {
      setLoadingMore(false);
    }
  }

  async function decide(
    item: AdminPublicationItem,
    decision: "approve" | "reject",
    rejectInput?: { reason: ModerationRejectionReason; comment?: string },
  ): Promise<void> {
    const key = item.id;
    setPendingKey(`${key}:${decision}`);
    setNotice(null);
    setActionErrors((previous) => {
      const next = { ...previous };
      delete next[key];
      return next;
    });
    try {
      if (item.type === "PLACE_SUGGESTION") {
        await api.decidePlaceSuggestion(
          token,
          item.id,
          decision,
          decision === "reject" ? rejectInput : undefined,
        );
      } else if (item.type === "PLACE_REVIEW") {
        await api.decideReview(
          token,
          item.id,
          decision,
          decision === "reject" ? rejectInput : undefined,
        );
      } else if (item.type === "LOST_PET_REPORT") {
        await api.decideLostPetReport(
          token,
          item.id,
          decision,
          decision === "reject" ? rejectInput : undefined,
        );
      } else if (item.type === "PLACE_COMMENT") {
        await api.decidePlaceComment(
          token,
          item.id,
          decision,
          decision === "reject" ? rejectInput : undefined,
        );
      } else if (item.type === "PLACE_PHOTO") {
        await api.decidePlacePhoto(
          token,
          item.id,
          decision,
          decision === "reject" ? rejectInput : undefined,
        );
      } else if (item.type === "COMMUNITY_COMMENT") {
        await api.decideCommunityComment(
          token,
          item.id,
          decision,
          decision === "reject" ? rejectInput : undefined,
        );
      } else {
        await api.decideCommunityPost(
          token,
          item.id,
          decision,
          decision === "reject" ? rejectInput : undefined,
        );
      }
      setNotice(
        decision === "approve"
          ? "Публикация одобрена."
          : "Публикация отклонена; причина будет видна автору.",
      );
      setRejectingId(null);
      setRejectReason("");
      setRejectComment("");
      onChanged();
      setLoadState("loading");
      setError(null);
      setLoadMoreError(null);
      setFetched(0);
      setReloadKey((value) => value + 1);
    } catch (cause) {
      setActionErrors((previous) => ({ ...previous, [key]: errorMessage(cause) }));
    } finally {
      setPendingKey(null);
    }
  }

  return (
    <div className="admin-panel">
      <div className="card moderation-toolbar admin-publication-filters">
        <div className="form-field">
          <label htmlFor="admin-publication-type">Тип публикации</label>
          <select
            id="admin-publication-type"
            value={typeFilter}
            onChange={(event) => {
              setTypeFilter(event.target.value as "ALL" | ModerationItemType);
              setRejectingId(null);
              setNotice(null);
              setLoadState("loading");
              setError(null);
              setLoadMoreError(null);
              setFetched(0);
            }}
          >
            <option value="ALL">Все типы</option>
            <option value="PLACE_SUGGESTION">Предложения мест</option>
            <option value="PLACE_REVIEW">Отзывы</option>
            <option value="PLACE_COMMENT">Комментарии к местам</option>
            <option value="PLACE_PHOTO">Фото мест</option>
            <option value="LOST_PET_REPORT">Объявления о потеряшках</option>
            <option value="COMMUNITY_POST">Публикации сообщества</option>
            <option value="COMMUNITY_COMMENT">Комментарии сообщества</option>
          </select>
        </div>
        <div className="form-field">
          <label htmlFor="admin-publication-state">Статус модерации</label>
          <select
            id="admin-publication-state"
            value={stateFilter}
            onChange={(event) => {
              setStateFilter(event.target.value as "ALL" | AdminPublicationState);
              setRejectingId(null);
              setNotice(null);
              setLoadState("loading");
              setError(null);
              setLoadMoreError(null);
              setFetched(0);
            }}
          >
            <option value="ALL">Все статусы</option>
            <option value="PENDING">На модерации</option>
            <option value="PUBLISHED">Опубликованные</option>
            <option value="REJECTED">Отклонённые</option>
          </select>
        </div>
        <p className="form-hint">
          Все публикации и комментарии города и их авторы. Ожидающие проверки можно одобрить
          или отклонить с обязательной причиной; причина и комментарий сохраняются для автора.
          SLA проверки — 24 часа, просроченные заявки подсвечиваются.
        </p>
      </div>

      {notice ? (
        <p className="success-banner" role="status">
          {notice}
        </p>
      ) : null}

      {loadState === "loading" ? (
        <StatePanel kind="loading" title="Загружаем публикации" description="Подождите немного." />
      ) : null}

      {loadState === "error" ? (
        <>
          <StatePanel
            kind="error"
            title="Не удалось загрузить публикации"
            description={error ?? "Попробуйте ещё раз."}
          />
          <div className="section-actions">
            <button
              type="button"
              className="button button--secondary"
              onClick={() => {
                setLoadState("loading");
                setError(null);
                setLoadMoreError(null);
                setFetched(0);
                setReloadKey((value) => value + 1);
              }}
            >
              Повторить
            </button>
          </div>
        </>
      ) : null}

      {loadState === "ready" && items.length === 0 ? (
        <StatePanel
          kind="empty"
          title="Публикаций не найдено"
          description="Измените фильтры типа или статуса — публикации появятся здесь после отправки пользователями."
        />
      ) : null}

      {loadState === "ready" && items.length > 0 ? (
        <>
          <p className="moderation-summary" role="status">
            Публикаций: {total}. Показано: {items.length}.
          </p>
          <div className="admin-list">
            {items.map((item) => {
              const key = item.id;
              const actionError = actionErrors[key];
              const approvePending = pendingKey === `${key}:approve`;
              const rejectPending = pendingKey === `${key}:reject`;
              const anyPending = pendingKey !== null;
              const rejectFormId = `admin-publication-reject-${item.id}`;
              const slaText = moderationSlaText(item);
              return (
                <article
                  key={item.id}
                  className="admin-card card"
                  aria-label={`Публикация: ${moderationTypeLabel(item.type)}`}
                >
                  <div className="moderation-card__header">
                    <span className={ADMIN_PUBLICATION_STATE_BADGE[item.state]}>
                      {ADMIN_PUBLICATION_STATE_LABELS[item.state]}
                    </span>
                    <span className="badge badge--muted">{moderationTypeLabel(item.type)}</span>
                    <span className="moderation-card__date">{formatDateTime(item.createdAt)}</span>
                  </div>
                  <h3 className="moderation-card__title">{item.title}</h3>
                  <p className="moderation-card__text">{item.preview}</p>
                  {slaText ? (
                    <p
                      className={
                        item.overdue
                          ? "moderation-card__sla moderation-card__sla--overdue"
                          : "moderation-card__sla"
                      }
                    >
                      {slaText}
                    </p>
                  ) : null}
                  <dl className="moderation-facts">
                    <div className="moderation-facts__row">
                      <dt>Автор</dt>
                      <dd>{item.authorEmail}</dd>
                    </div>
                    <div className="moderation-facts__row">
                      <dt>Статус</dt>
                      <dd>{item.status}</dd>
                    </div>
                    {item.moderatedAt ? (
                      <div className="moderation-facts__row">
                        <dt>Решение</dt>
                        <dd>{formatDateTime(item.moderatedAt)}</dd>
                      </div>
                    ) : null}
                    {item.state === "REJECTED" ? (
                      <>
                        <div className="moderation-facts__row">
                          <dt>Причина отклонения</dt>
                          <dd>{rejectionReasonLabel(item.rejectionReason)}</dd>
                        </div>
                        {item.rejectionComment ? (
                          <div className="moderation-facts__row">
                            <dt>Комментарий автору</dt>
                            <dd>{item.rejectionComment}</dd>
                          </div>
                        ) : null}
                      </>
                    ) : null}
                  </dl>

                  {actionError ? (
                    <p className="form-error" role="alert">
                      {actionError}
                    </p>
                  ) : null}

                  {item.state === "PENDING" ? (
                    <>
                      <div className="moderation-card__actions">
                        <button
                          type="button"
                          className="button button--primary"
                          disabled={anyPending}
                          onClick={() => void decide(item, "approve")}
                        >
                          {approvePending ? "Сохраняем…" : "Опубликовать"}
                        </button>
                        <button
                          type="button"
                          className="button button--danger"
                          disabled={anyPending}
                          onClick={() => {
                            if (rejectingId === key) {
                              setRejectingId(null);
                            } else {
                              setRejectingId(key);
                              setRejectReason("");
                              setRejectComment("");
                            }
                          }}
                        >
                          {rejectingId === key ? "Скрыть форму отклонения" : "Отклонить"}
                        </button>
                      </div>
                      {rejectingId === key ? (
                        <div className="moderation-reject-form">
                          <div className="form-field">
                            <label htmlFor={`${rejectFormId}-reason`}>Причина отклонения</label>
                            <select
                              id={`${rejectFormId}-reason`}
                              value={rejectReason}
                              disabled={anyPending}
                              onChange={(event) => {
                                setRejectReason(
                                  event.target.value as ModerationRejectionReason | "",
                                );
                                setActionErrors((previous) => {
                                  const next = { ...previous };
                                  delete next[key];
                                  return next;
                                });
                              }}
                            >
                              <option value="">Выберите причину</option>
                              {REJECTION_REASON_OPTIONS.map((option) => (
                                <option key={option.value} value={option.value}>
                                  {option.label}
                                </option>
                              ))}
                            </select>
                          </div>
                          <div className="form-field">
                            <label htmlFor={`${rejectFormId}-comment`}>
                              Комментарий для автора (необязательно)
                            </label>
                            <textarea
                              id={`${rejectFormId}-comment`}
                              value={rejectComment}
                              maxLength={500}
                              disabled={anyPending}
                              placeholder="Что именно нарушает правила?"
                              onChange={(event) => setRejectComment(event.target.value)}
                            />
                          </div>
                          <div className="form-actions">
                            <button
                              type="button"
                              className="button button--danger"
                              disabled={anyPending}
                              onClick={() => {
                                if (!rejectReason) {
                                  setActionErrors((previous) => ({
                                    ...previous,
                                    [key]: "Выберите причину отклонения.",
                                  }));
                                  return;
                                }
                                const trimmed = rejectComment.trim();
                                if (trimmed.length > 0 && trimmed.length < 3) {
                                  setActionErrors((previous) => ({
                                    ...previous,
                                    [key]: "Комментарий для автора: минимум 3 символа.",
                                  }));
                                  return;
                                }
                                void decide(item, "reject", {
                                  reason: rejectReason,
                                  ...(trimmed ? { comment: trimmed } : {}),
                                });
                              }}
                            >
                              {rejectPending ? "Сохраняем…" : "Подтвердить отклонение"}
                            </button>
                            <button
                              type="button"
                              className="button button--secondary"
                              disabled={anyPending}
                              onClick={() => {
                                setRejectingId(null);
                                setRejectReason("");
                                setRejectComment("");
                              }}
                            >
                              Отмена
                            </button>
                          </div>
                        </div>
                      ) : null}
                    </>
                  ) : null}
                </article>
              );
            })}
          </div>
          {items.length < total ? (
            <div className="moderation-more">
              {loadMoreError ? (
                <p className="form-error" role="alert">
                  {loadMoreError}
                </p>
              ) : null}
              <button
                type="button"
                className="button button--secondary"
                onClick={() => void handleLoadMore()}
                disabled={loadingMore}
              >
                {loadingMore ? "Загружаем…" : "Показать ещё"}
              </button>
            </div>
          ) : null}
        </>
      ) : null}
    </div>
  );
}

function UsersPanel({
  token,
  currentEmail,
  onChanged,
}: {
  token: string;
  currentEmail: string;
  onChanged: () => void;
}) {
  const [queryInput, setQueryInput] = useState("");
  const [statusInput, setStatusInput] = useState<"ALL" | "ACTIVE" | "BLOCKED">("ALL");
  const [roleInput, setRoleInput] = useState<"ALL" | UserRole>("ALL");
  const [filters, setFilters] = useState<{
    q: string;
    status: "ALL" | "ACTIVE" | "BLOCKED";
    role: "ALL" | UserRole;
  }>({ q: "", status: "ALL", role: "ALL" });

  const [items, setItems] = useState<AdminUserItem[]>([]);
  const [total, setTotal] = useState(0);
  const [fetched, setFetched] = useState(0);
  const [loadState, setLoadState] = useState<LoadState>("loading");
  const [error, setError] = useState<string | null>(null);
  const [reloadKey, setReloadKey] = useState(0);
  const [loadingMore, setLoadingMore] = useState(false);
  const [loadMoreError, setLoadMoreError] = useState<string | null>(null);
  const [pendingKey, setPendingKey] = useState<string | null>(null);
  const [actionErrors, setActionErrors] = useState<Record<string, string>>({});
  const [blockReasons, setBlockReasons] = useState<Record<string, string>>({});
  const [notice, setNotice] = useState<string | null>(null);

  useEffect(() => {
    let cancelled = false;
    api
      .getAdminUsers(token, {
        q: filters.q || undefined,
        status: filters.status === "ALL" ? undefined : filters.status,
        role: filters.role === "ALL" ? undefined : filters.role,
        limit: PAGE_SIZE,
        offset: 0,
      })
      .then((page) => {
        if (cancelled) return;
        setItems(page.items);
        setTotal(page.total);
        setFetched(page.items.length);
        setLoadState("ready");
      })
      .catch((cause: unknown) => {
        if (cancelled) return;
        setError(errorMessage(cause));
        setLoadState("error");
      });
    return () => {
      cancelled = true;
    };
  }, [token, filters, reloadKey]);

  function applyFilters(event: FormEvent<HTMLFormElement>): void {
    event.preventDefault();
    setNotice(null);
    setLoadState("loading");
    setError(null);
    setLoadMoreError(null);
    setFetched(0);
    setFilters({
      q: queryInput.trim(),
      status: statusInput,
      role: roleInput,
    });
    setReloadKey((value) => value + 1);
  }

  async function handleLoadMore(): Promise<void> {
    setLoadingMore(true);
    setLoadMoreError(null);
    try {
      const page = await api.getAdminUsers(token, {
        q: filters.q || undefined,
        status: filters.status === "ALL" ? undefined : filters.status,
        role: filters.role === "ALL" ? undefined : filters.role,
        limit: PAGE_SIZE,
        offset: fetched,
      });
      setItems((previous) => [...previous, ...page.items]);
      setTotal(page.total);
      setFetched((previous) => previous + page.items.length);
    } catch (cause) {
      setLoadMoreError(errorMessage(cause));
    } finally {
      setLoadingMore(false);
    }
  }

  function replaceItem(updated: AdminUserItem): void {
    setItems((previous) =>
      previous.map((candidate) => (candidate.id === updated.id ? updated : candidate)),
    );
  }

  async function changeRole(item: AdminUserItem): Promise<void> {
    const key = item.id;
    const nextRole: "USER" | "MODERATOR" = item.role === "MODERATOR" ? "USER" : "MODERATOR";
    setPendingKey(`${key}:role`);
    setNotice(null);
    setActionErrors((previous) => {
      const next = { ...previous };
      delete next[key];
      return next;
    });
    try {
      const updated = await api.changeUserRole(token, item.id, nextRole);
      replaceItem(updated);
      setNotice(`Роль изменена: ${item.email} — ${roleLabel(nextRole)}.`);
      onChanged();
    } catch (cause) {
      setActionErrors((previous) => ({ ...previous, [key]: errorMessage(cause) }));
    } finally {
      setPendingKey(null);
    }
  }

  async function changeTrust(item: AdminUserItem): Promise<void> {
    const key = item.id;
    const nextTrusted = !item.trustedPublisher;
    setPendingKey(`${key}:trust`);
    setNotice(null);
    setActionErrors((previous) => {
      const next = { ...previous };
      delete next[key];
      return next;
    });
    try {
      const updated = await api.changeUserTrust(token, item.id, nextTrusted);
      replaceItem(updated);
      setNotice(
        nextTrusted
          ? `Флаг «Доверенный автор» выдан: ${item.email}.`
          : `Флаг «Доверенный автор» отозван: ${item.email}.`,
      );
      onChanged();
    } catch (cause) {
      setActionErrors((previous) => ({ ...previous, [key]: errorMessage(cause) }));
    } finally {
      setPendingKey(null);
    }
  }

  async function block(item: AdminUserItem): Promise<void> {
    const key = item.id;
    const reason = (blockReasons[key] ?? "").trim();
    if (reason.length < 3 || reason.length > 500) {
      setActionErrors((previous) => ({
        ...previous,
        [key]: "Укажите причину блокировки (от 3 до 500 символов).",
      }));
      return;
    }
    setPendingKey(`${key}:block`);
    setNotice(null);
    setActionErrors((previous) => {
      const next = { ...previous };
      delete next[key];
      return next;
    });
    try {
      const updated = await api.blockUser(token, item.id, reason);
      replaceItem(updated);
      setBlockReasons((previous) => {
        const next = { ...previous };
        delete next[key];
        return next;
      });
      setNotice(`Пользователь заблокирован: ${item.email}.`);
      onChanged();
    } catch (cause) {
      setActionErrors((previous) => ({ ...previous, [key]: errorMessage(cause) }));
    } finally {
      setPendingKey(null);
    }
  }

  async function unblock(item: AdminUserItem): Promise<void> {
    const key = item.id;
    setPendingKey(`${key}:unblock`);
    setNotice(null);
    setActionErrors((previous) => {
      const next = { ...previous };
      delete next[key];
      return next;
    });
    try {
      const updated = await api.unblockUser(token, item.id);
      replaceItem(updated);
      setNotice(`Пользователь разблокирован: ${item.email}.`);
      onChanged();
    } catch (cause) {
      setActionErrors((previous) => ({ ...previous, [key]: errorMessage(cause) }));
    } finally {
      setPendingKey(null);
    }
  }

  return (
    <div className="admin-panel">
      <form className="card admin-user-filters" onSubmit={applyFilters} noValidate>
        <div className="form-field">
          <label htmlFor="admin-users-query">Поиск по email</label>
          <input
            id="admin-users-query"
            type="search"
            value={queryInput}
            maxLength={120}
            disabled={loadState === "loading"}
            placeholder="Например, owner@example.com"
            onChange={(event) => setQueryInput(event.target.value)}
          />
        </div>
        <div className="form-field">
          <label htmlFor="admin-users-status">Статус аккаунта</label>
          <select
            id="admin-users-status"
            value={statusInput}
            onChange={(event) =>
              setStatusInput(event.target.value as "ALL" | "ACTIVE" | "BLOCKED")
            }
          >
            <option value="ALL">Все</option>
            <option value="ACTIVE">Активные</option>
            <option value="BLOCKED">Заблокированные</option>
          </select>
        </div>
        <div className="form-field">
          <label htmlFor="admin-users-role">Роль</label>
          <select
            id="admin-users-role"
            value={roleInput}
            onChange={(event) => setRoleInput(event.target.value as "ALL" | UserRole)}
          >
            <option value="ALL">Все роли</option>
            <option value="USER">Пользователи</option>
            <option value="MODERATOR">Модераторы</option>
            <option value="ADMIN">Администраторы</option>
          </select>
        </div>
        <button type="submit" className="button button--secondary">
          Найти
        </button>
      </form>

      {notice ? (
        <p className="success-banner" role="status">
          {notice}
        </p>
      ) : null}

      {loadState === "loading" ? (
        <StatePanel kind="loading" title="Загружаем пользователей" description="Подождите немного." />
      ) : null}

      {loadState === "error" ? (
        <>
          <StatePanel
            kind="error"
            title="Не удалось загрузить пользователей"
            description={error ?? "Попробуйте ещё раз."}
          />
          <div className="section-actions">
            <button
              type="button"
              className="button button--secondary"
              onClick={() => {
                setLoadState("loading");
                setError(null);
                setLoadMoreError(null);
                setFetched(0);
                setReloadKey((value) => value + 1);
              }}
            >
              Повторить
            </button>
          </div>
        </>
      ) : null}

      {loadState === "ready" && items.length === 0 ? (
        <StatePanel
          kind="empty"
          title="Пользователей не найдено"
          description="Проверьте запрос или измените фильтры статуса и роли."
        />
      ) : null}

      {loadState === "ready" && items.length > 0 ? (
        <>
          <p className="moderation-summary" role="status">
            Пользователей: {total}. Показано: {items.length}.
          </p>
          <div className="admin-list">
            {items.map((item) => {
              const key = item.id;
              const actionError = actionErrors[key];
              const rolePending = pendingKey === `${key}:role`;
              const trustPending = pendingKey === `${key}:trust`;
              const blockPending = pendingKey === `${key}:block`;
              const unblockPending = pendingKey === `${key}:unblock`;
              const anyPending = pendingKey !== null;
              const isSelf = item.email === currentEmail;
              const readOnly = item.role === "ADMIN" || isSelf;
              return (
                <article key={item.id} className="admin-card card" aria-label={`Пользователь ${item.email}`}>
                  <div className="moderation-card__header">
                    <span className={roleBadgeClass(item.role)}>{roleLabel(item.role)}</span>
                    <span className={item.enabled ? "badge" : "badge badge--danger"}>
                      {item.enabled ? "Активен" : "Заблокирован"}
                    </span>
                    {item.trustedPublisher ? (
                      <span className="badge">Доверенный автор</span>
                    ) : null}
                    {item.phoneVerified ? (
                      <span className="badge badge--muted">Телефон подтверждён</span>
                    ) : null}
                    <span className="moderation-card__date">
                      {formatDateTime(item.createdAt)}
                    </span>
                  </div>
                  <h3 className="moderation-card__title admin-user-email">{item.email}</h3>
                  <dl className="moderation-facts">
                    <div className="moderation-facts__row">
                      <dt>Email подтверждён</dt>
                      <dd>{item.emailVerified ? "Да" : "Нет"}</dd>
                    </div>
                    <div className="moderation-facts__row">
                      <dt>Телефон подтверждён</dt>
                      <dd>{item.phoneVerified ? "Да" : "Нет"}</dd>
                    </div>
                    <div className="moderation-facts__row">
                      <dt>Доверенный автор</dt>
                      <dd>
                        {item.trustedPublisher
                          ? `Да · ${
                              item.trustedSource === "ROLE"
                                ? "автоматически по роли"
                                : item.trustedSource === "MANUAL"
                                  ? "выдан администратором"
                                  : "email + телефон"
                            }${item.trustedSource !== "ROLE" && item.trustedAt ? ` · ${formatDateTime(item.trustedAt)}` : ""}`
                          : "Нет"}
                      </dd>
                    </div>
                    {!item.enabled ? (
                      <>
                        <div className="moderation-facts__row">
                          <dt>Причина блокировки</dt>
                          <dd>{item.blockReason ?? "Не указана"}</dd>
                        </div>
                        <div className="moderation-facts__row">
                          <dt>Заблокирован</dt>
                          <dd>
                            {formatDateTime(item.blockedAt)}
                            {item.blockedByEmail ? ` · ${item.blockedByEmail}` : ""}
                          </dd>
                        </div>
                      </>
                    ) : null}
                  </dl>

                  {readOnly ? (
                    <p className="form-hint">
                      {item.role === "ADMIN"
                        ? "Роль ADMIN управляется только через SQL; действия в панели недоступны."
                        : "Нельзя менять роль или блокировать собственный аккаунт."}
                    </p>
                  ) : (
                    <>
                      {actionError ? (
                        <p className="form-error" role="alert">
                          {actionError}
                        </p>
                      ) : null}
                      <div className="moderation-card__actions">
                        <button
                          type="button"
                          className="button button--secondary"
                          disabled={anyPending}
                          onClick={() => void changeRole(item)}
                        >
                          {rolePending
                            ? "Сохраняем…"
                            : item.role === "MODERATOR"
                              ? "Снять модератора"
                              : "Сделать модератором"}
                        </button>
                        <button
                          type="button"
                          className="button button--secondary"
                          disabled={anyPending || item.role === "MODERATOR"}
                          onClick={() => void changeTrust(item)}
                        >
                          {trustPending
                            ? "Сохраняем…"
                            : item.role === "MODERATOR"
                              ? "Доверенный по роли"
                              : item.trustedPublisher
                                ? "Отозвать доверенного"
                                : "Выдать доверенного"}
                        </button>
                        {item.enabled ? null : (
                          <button
                            type="button"
                            className="button button--primary"
                            disabled={anyPending}
                            onClick={() => void unblock(item)}
                          >
                            {unblockPending ? "Сохраняем…" : "Разблокировать"}
                          </button>
                        )}
                      </div>
                      {item.enabled ? (
                        <div className="moderation-reject-form">
                          <div className="form-field">
                            <label htmlFor={`block-reason-${item.id}`}>Причина блокировки</label>
                            <input
                              id={`block-reason-${item.id}`}
                              type="text"
                              value={blockReasons[key] ?? ""}
                              maxLength={500}
                              disabled={anyPending}
                              placeholder="Например, спам и оскорбления"
                              onChange={(event) =>
                                setBlockReasons((previous) => ({
                                  ...previous,
                                  [key]: event.target.value,
                                }))
                              }
                            />
                          </div>
                          <div className="form-actions">
                            <button
                              type="button"
                              className="button button--danger"
                              disabled={anyPending}
                              onClick={() => void block(item)}
                            >
                              {blockPending ? "Сохраняем…" : "Заблокировать"}
                            </button>
                          </div>
                        </div>
                      ) : null}
                    </>
                  )}
                </article>
              );
            })}
          </div>
          {items.length < total ? (
            <div className="moderation-more">
              {loadMoreError ? (
                <p className="form-error" role="alert">
                  {loadMoreError}
                </p>
              ) : null}
              <button
                type="button"
                className="button button--secondary"
                onClick={() => void handleLoadMore()}
                disabled={loadingMore}
              >
                {loadingMore ? "Загружаем…" : "Показать ещё"}
              </button>
            </div>
          ) : null}
        </>
      ) : null}
    </div>
  );
}

function QuarantinePanel({ token, onChanged }: { token: string; onChanged: () => void }) {
  const [status, setStatus] = useState<"ALL" | QuarantineStatus>("QUARANTINED");
  const [items, setItems] = useState<AdminQuarantineItem[]>([]);
  const [total, setTotal] = useState(0);
  const [fetched, setFetched] = useState(0);
  const [loadState, setLoadState] = useState<LoadState>("loading");
  const [error, setError] = useState<string | null>(null);
  const [reloadKey, setReloadKey] = useState(0);
  const [loadingMore, setLoadingMore] = useState(false);
  const [loadMoreError, setLoadMoreError] = useState<string | null>(null);
  const [pendingKey, setPendingKey] = useState<string | null>(null);
  const [actionErrors, setActionErrors] = useState<Record<string, string>>({});
  const [confirmingId, setConfirmingId] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  useEffect(() => {
    let cancelled = false;
    api
      .getAdminQuarantine(token, {
        status: status === "ALL" ? undefined : status,
        limit: PAGE_SIZE,
        offset: 0,
      })
      .then((page) => {
        if (cancelled) return;
        setItems(page.items);
        setTotal(page.total);
        setFetched(page.items.length);
        setLoadState("ready");
      })
      .catch((cause: unknown) => {
        if (cancelled) return;
        setError(errorMessage(cause));
        setLoadState("error");
      });
    return () => {
      cancelled = true;
    };
  }, [token, status, reloadKey]);

  function reloadList(): void {
    setLoadState("loading");
    setError(null);
    setLoadMoreError(null);
    setFetched(0);
    setConfirmingId(null);
    setReloadKey((value) => value + 1);
  }

  async function handleLoadMore(): Promise<void> {
    setLoadingMore(true);
    setLoadMoreError(null);
    try {
      const page = await api.getAdminQuarantine(token, {
        status: status === "ALL" ? undefined : status,
        limit: PAGE_SIZE,
        offset: fetched,
      });
      setItems((previous) => [...previous, ...page.items]);
      setTotal(page.total);
      setFetched((previous) => previous + page.items.length);
    } catch (cause) {
      setLoadMoreError(errorMessage(cause));
    } finally {
      setLoadingMore(false);
    }
  }

  async function purge(item: AdminQuarantineItem): Promise<void> {
    const key = item.id;
    setPendingKey(`${key}:purge`);
    setNotice(null);
    setActionErrors((previous) => {
      const next = { ...previous };
      delete next[key];
      return next;
    });
    try {
      await api.purgeQuarantineFile(token, item.id);
      setNotice("Файл удалён из карантина.");
      setConfirmingId(null);
      onChanged();
      reloadList();
    } catch (cause) {
      setActionErrors((previous) => ({ ...previous, [key]: errorMessage(cause) }));
    } finally {
      setPendingKey(null);
    }
  }

  return (
    <div className="admin-panel">
      <div className="card moderation-toolbar">
        <div className="form-field">
          <label htmlFor="admin-quarantine-status">Статус карантина</label>
          <select
            id="admin-quarantine-status"
            value={status}
            onChange={(event) => {
              setStatus(event.target.value as "ALL" | QuarantineStatus);
              setNotice(null);
              setLoadState("loading");
              setError(null);
              setLoadMoreError(null);
              setFetched(0);
              setConfirmingId(null);
            }}
          >
            <option value="QUARANTINED">В карантине</option>
            <option value="PURGED">Удалённые</option>
            <option value="ALL">Все</option>
          </select>
        </div>
        <p className="form-hint">
          Файлы, отклонённые антивирусом при загрузке. Они хранятся в приватном префиксе и
          никогда не выдаются по ссылкам; здесь доступны только метаданные. Очистка удаляет
          объект из хранилища и фиксируется в журнале действий.
        </p>
      </div>

      {notice ? (
        <p className="success-banner" role="status">
          {notice}
        </p>
      ) : null}

      {loadState === "loading" ? (
        <StatePanel kind="loading" title="Загружаем карантин" description="Подождите немного." />
      ) : null}

      {loadState === "error" ? (
        <>
          <StatePanel
            kind="error"
            title="Не удалось загрузить карантин"
            description={error ?? "Попробуйте ещё раз."}
          />
          <div className="section-actions">
            <button type="button" className="button button--secondary" onClick={reloadList}>
              Повторить
            </button>
          </div>
        </>
      ) : null}

      {loadState === "ready" && items.length === 0 ? (
        <StatePanel
          kind="empty"
          title={
            status === "QUARANTINED"
              ? "Карантин пуст"
              : status === "PURGED"
                ? "Удалённых файлов нет"
                : "Файлов нет"
          }
          description="Сюда попадают только загрузки, отклонённые антивирусной проверкой."
        />
      ) : null}

      {loadState === "ready" && items.length > 0 ? (
        <>
          <p className="moderation-summary" role="status">
            Файлов: {total}. Показано: {items.length}.
          </p>
          <div className="admin-list">
            {items.map((item) => {
              const key = item.id;
              const actionError = actionErrors[key];
              const purgePending = pendingKey === `${key}:purge`;
              const anyPending = pendingKey !== null;
              return (
                <article
                  key={item.id}
                  className="admin-card card"
                  aria-label={`Файл в карантине: ${item.ownerEmail}`}
                >
                  <div className="moderation-card__header">
                    <span className={QUARANTINE_STATUS_BADGE[item.status]}>
                      {QUARANTINE_STATUS_LABELS[item.status] ?? item.status}
                    </span>
                    <span className="badge badge--muted">{mimeLabel(item.mimeType)}</span>
                    <span className="moderation-card__date">
                      {formatDateTime(item.createdAt)}
                    </span>
                  </div>
                  <h3 className="moderation-card__title admin-user-email">
                    Файл от {item.ownerEmail}
                  </h3>
                  <dl className="moderation-facts">
                    <div className="moderation-facts__row">
                      <dt>Владелец</dt>
                      <dd>{item.ownerEmail}</dd>
                    </div>
                    {item.dogId ? (
                      <div className="moderation-facts__row">
                        <dt>Профиль собаки</dt>
                        <dd>{item.dogId}</dd>
                      </div>
                    ) : item.lostPetReportId ? (
                      <div className="moderation-facts__row">
                        <dt>Объявление о потеряшке</dt>
                        <dd>{item.lostPetReportId}</dd>
                      </div>
                    ) : null}
                    <div className="moderation-facts__row">
                      <dt>Тип и размер</dt>
                      <dd>
                        {mimeLabel(item.mimeType)} · {formatFileSize(item.sizeBytes)}
                      </dd>
                    </div>
                    <div className="moderation-facts__row">
                      <dt>Сигнатура сканера</dt>
                      <dd>{item.signature ?? "Не передана"}</dd>
                    </div>
                    {item.status === "PURGED" ? (
                      <div className="moderation-facts__row">
                        <dt>Удалён</dt>
                        <dd>
                          {formatDateTime(item.purgedAt)}
                          {item.purgedByEmail ? ` · ${item.purgedByEmail}` : ""}
                        </dd>
                      </div>
                    ) : null}
                  </dl>

                  {actionError ? (
                    <p className="form-error" role="alert">
                      {actionError}
                    </p>
                  ) : null}

                  {item.status === "QUARANTINED" ? (
                    <div className="moderation-card__actions">
                      {confirmingId === key ? (
                        <>
                          <button
                            type="button"
                            className="button button--danger"
                            disabled={anyPending}
                            onClick={() => void purge(item)}
                          >
                            {purgePending ? "Удаляем…" : "Да, удалить файл"}
                          </button>
                          <button
                            type="button"
                            className="button button--secondary"
                            disabled={anyPending}
                            onClick={() => setConfirmingId(null)}
                          >
                            Отмена
                          </button>
                        </>
                      ) : (
                        <button
                          type="button"
                          className="button button--danger"
                          disabled={anyPending}
                          onClick={() => setConfirmingId(key)}
                        >
                          Удалить из карантина
                        </button>
                      )}
                    </div>
                  ) : null}
                </article>
              );
            })}
          </div>
          {items.length < total ? (
            <div className="moderation-more">
              {loadMoreError ? (
                <p className="form-error" role="alert">
                  {loadMoreError}
                </p>
              ) : null}
              <button
                type="button"
                className="button button--secondary"
                onClick={() => void handleLoadMore()}
                disabled={loadingMore}
              >
                {loadingMore ? "Загружаем…" : "Показать ещё"}
              </button>
            </div>
          ) : null}
        </>
      ) : null}
    </div>
  );
}

function AuditPanel({ token }: { token: string }) {
  const [items, setItems] = useState<AdminAuditItem[]>([]);
  const [total, setTotal] = useState(0);
  const [fetched, setFetched] = useState(0);
  const [loadState, setLoadState] = useState<LoadState>("loading");
  const [error, setError] = useState<string | null>(null);
  const [reloadKey, setReloadKey] = useState(0);
  const [loadingMore, setLoadingMore] = useState(false);
  const [loadMoreError, setLoadMoreError] = useState<string | null>(null);

  useEffect(() => {
    let cancelled = false;
    api
      .getAdminAudit(token, { limit: PAGE_SIZE, offset: 0 })
      .then((page) => {
        if (cancelled) return;
        setItems(page.items);
        setTotal(page.total);
        setFetched(page.items.length);
        setLoadState("ready");
      })
      .catch((cause: unknown) => {
        if (cancelled) return;
        setError(errorMessage(cause));
        setLoadState("error");
      });
    return () => {
      cancelled = true;
    };
  }, [token, reloadKey]);

  async function handleLoadMore(): Promise<void> {
    setLoadingMore(true);
    setLoadMoreError(null);
    try {
      const page = await api.getAdminAudit(token, {
        limit: PAGE_SIZE,
        offset: fetched,
      });
      setItems((previous) => [...previous, ...page.items]);
      setTotal(page.total);
      setFetched((previous) => previous + page.items.length);
    } catch (cause) {
      setLoadMoreError(errorMessage(cause));
    } finally {
      setLoadingMore(false);
    }
  }

  return (
    <div className="admin-panel">
      <div className="card moderation-toolbar">
        <p className="form-hint">
          Журнал действий модераторов и администраторов: решения по публикациям, апелляциям,
          жалобам, ролям и блокировкам. Хранятся только коды и идентификаторы без переписки
          и персональных данных.
        </p>
      </div>

      {loadState === "loading" ? (
        <StatePanel kind="loading" title="Загружаем журнал" description="Подождите немного." />
      ) : null}

      {loadState === "error" ? (
        <>
          <StatePanel
            kind="error"
            title="Не удалось загрузить журнал"
            description={error ?? "Попробуйте ещё раз."}
          />
          <div className="section-actions">
            <button
              type="button"
              className="button button--secondary"
              onClick={() => {
                setLoadState("loading");
                setError(null);
                setLoadMoreError(null);
                setFetched(0);
                setReloadKey((value) => value + 1);
              }}
            >
              Повторить
            </button>
          </div>
        </>
      ) : null}

      {loadState === "ready" && items.length === 0 ? (
        <StatePanel
          kind="empty"
          title="Журнал пуст"
          description="Здесь появятся действия модераторов и администраторов."
        />
      ) : null}

      {loadState === "ready" && items.length > 0 ? (
        <>
          <p className="moderation-summary" role="status">
            Записей: {total}. Показано: {items.length}.
          </p>
          <div className="admin-list">
            {items.map((item) => (
              <article key={item.id} className="admin-card card" aria-label="Запись журнала">
                <div className="moderation-card__header">
                  <span className="badge badge--muted">{auditActionLabel(item.action)}</span>
                  <span className="moderation-card__date">{formatDateTime(item.createdAt)}</span>
                </div>
                <dl className="moderation-facts">
                  <div className="moderation-facts__row">
                    <dt>Кто</dt>
                    <dd>
                      {item.actorEmail} · {roleLabel(item.actorRole)}
                    </dd>
                  </div>
                  <div className="moderation-facts__row">
                    <dt>Объект</dt>
                    <dd>
                      {AUDIT_TARGET_LABELS[item.targetType] ?? item.targetType} · {item.targetId}
                      {item.targetEmail ? ` · ${item.targetEmail}` : ""}
                    </dd>
                  </div>
                  {item.details ? (
                    <div className="moderation-facts__row">
                      <dt>Детали</dt>
                      <dd>{item.details}</dd>
                    </div>
                  ) : null}
                </dl>
              </article>
            ))}
          </div>
          {items.length < total ? (
            <div className="moderation-more">
              {loadMoreError ? (
                <p className="form-error" role="alert">
                  {loadMoreError}
                </p>
              ) : null}
              <button
                type="button"
                className="button button--secondary"
                onClick={() => void handleLoadMore()}
                disabled={loadingMore}
              >
                {loadingMore ? "Загружаем…" : "Показать ещё"}
              </button>
            </div>
          ) : null}
        </>
      ) : null}
    </div>
  );
}

const READINESS_STATUS_BADGE: Record<LaunchReadinessStatus, string> = {
  PASS: "badge badge--found",
  WARN: "badge badge--warn",
  FAIL: "badge badge--danger",
};

const READINESS_STATUS_LABELS: Record<LaunchReadinessStatus, string> = {
  PASS: "Пройдено",
  WARN: "Предупреждение",
  FAIL: "Ошибка",
};

function LaunchReadinessPanel({ token }: { token: string }) {
  const [status, setStatus] = useState<LoadState>("loading");
  const [report, setReport] = useState<LaunchReadiness | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    let cancelled = false;
    api
      .getLaunchReadiness(token)
      .then((value) => {
        if (cancelled) return;
        setReport(value);
        setError(null);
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
  }, [token, reloadKey]);

  function reload(): void {
    setStatus("loading");
    setError(null);
    setReloadKey((value) => value + 1);
  }

  return (
    <div className="admin-panel admin-readiness">
      <section className="card admin-readiness__intro" aria-labelledby="admin-readiness-title">
        <h2 className="section-title" id="admin-readiness-title">
          Готовность к production-запуску
        </h2>
        <p className="form-hint">
          Проверка эффективной конфигурации backend без показа секретов: база данных,
          приватное S3-хранилище, антивирус, лимиты, SMTP, публичные URL, CORS,
          документация API, геокодер, Telegram и Web Push. В профиле prod ошибки
          блокируют запуск приложения; предупреждения означают выключенную
          необязательную интеграцию.
        </p>
      </section>

      {status === "loading" ? (
        <StatePanel
          kind="loading"
          title="Проверяем конфигурацию"
          description="Запрашиваем отчёт о готовности к запуску."
        />
      ) : null}

      {status === "error" ? (
        <>
          <StatePanel
            kind="error"
            title="Не удалось получить отчёт о готовности"
            description={error ?? "Повторите попытку чуть позже."}
          />
          <div className="section-actions">
            <button type="button" className="button button--secondary" onClick={reload}>
              Повторить
            </button>
          </div>
        </>
      ) : null}

      {status === "ready" && report ? (
        <>
          <section
            className={
              report.ready
                ? "card admin-readiness__summary admin-readiness__summary--ready"
                : "card admin-readiness__summary admin-readiness__summary--blocked"
            }
            role="status"
          >
            <p className="admin-readiness__summary-title">
              {report.ready
                ? report.warnings > 0
                  ? "Конфигурация готова с предупреждениями"
                  : "Конфигурация готова к запуску"
                : "Конфигурация не готова к запуску"}
            </p>
            <p className="admin-readiness__counts">
              Пройдено: {report.passed}. Предупреждений: {report.warnings}. Ошибок:{" "}
              {report.failed}.
            </p>
            <p className="form-hint">
              Активный профиль: {report.profile}. В production запускайте с
              SPRING_PROFILES_ACTIVE=prod — при ошибках приложение не стартует.
            </p>
            <div className="section-actions">
              <button
                type="button"
                className="button button--secondary"
                onClick={reload}
              >
                Обновить проверку
              </button>
            </div>
          </section>

          <ol className="admin-readiness__list">
            {report.checks.map((check: LaunchReadinessCheck) => (
              <li
                key={check.id}
                className={`admin-readiness__check admin-readiness__check--${check.status.toLowerCase()}`}
              >
                <span className={READINESS_STATUS_BADGE[check.status]}>
                  {READINESS_STATUS_LABELS[check.status]}
                </span>
                <div className="admin-readiness__check-body">
                  <p className="admin-readiness__check-title">{check.title}</p>
                  <p className="form-hint">{check.detail}</p>
                  <code className="admin-readiness__check-id">{check.id}</code>
                </div>
              </li>
            ))}
          </ol>
        </>
      ) : null}
    </div>
  );
}
