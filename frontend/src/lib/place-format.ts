import type {
  AttributeSource,
  PlaceAttributeKey,
  PlaceSource,
  PlaceSuggestionStatus,
  PlaceVerificationStatus,
  ReviewModerationStatus,
} from "@/lib/api";

export type PlaceAttributeDefinition = {
  key: PlaceAttributeKey;
  label: string;
  options: Array<{ value: string; label: string }>;
};

/**
 * Mirrors the backend controlled vocabulary from V5__places.sql.
 * A missing attribute means "unknown"; the UI never invents a value.
 */
export const PLACE_ATTRIBUTE_DEFINITIONS: PlaceAttributeDefinition[] = [
  {
    key: "DOGS_ALLOWED",
    label: "Можно с собакой",
    options: [
      { value: "YES", label: "Да" },
      { value: "NO", label: "Нет" },
    ],
  },
  {
    key: "OFF_LEASH",
    label: "Без поводка",
    options: [
      { value: "ALLOWED", label: "Можно" },
      { value: "NOT_ALLOWED", label: "Только на поводке" },
      { value: "DESIGNATED_AREA", label: "Только в специальной зоне" },
    ],
  },
  {
    key: "WATER_BOWL",
    label: "Миска с водой",
    options: [
      { value: "YES", label: "Есть" },
      { value: "NO", label: "Нет" },
    ],
  },
  {
    key: "TERRACE_ALLOWED",
    label: "Терраса с собакой",
    options: [
      { value: "YES", label: "Можно" },
      { value: "NO", label: "Нельзя" },
    ],
  },
  {
    key: "ENTRY_FEE",
    label: "Вход для собаки",
    options: [
      { value: "FREE", label: "Бесплатно" },
      { value: "PAID", label: "Платно" },
    ],
  },
  {
    key: "APPOINTMENT_REQUIRED",
    label: "Нужна предварительная запись",
    options: [
      { value: "YES", label: "Да" },
      { value: "NO", label: "Нет" },
    ],
  },
  {
    key: "MUZZLE_REQUIRED",
    label: "Нужен намордник",
    options: [
      { value: "YES", label: "Да" },
      { value: "NO", label: "Нет" },
    ],
  },
];

const ATTRIBUTE_BY_KEY = new Map(
  PLACE_ATTRIBUTE_DEFINITIONS.map((definition) => [definition.key, definition]),
);

export const PLACE_VERIFICATION_LABELS: Record<PlaceVerificationStatus, string> = {
  USER_SUBMITTED: "Добавлено пользователем",
  BUSINESS_CLAIMED: "Заявлено бизнесом",
  MODERATOR_VERIFIED: "Проверено модератором",
  NEEDS_REVIEW: "На проверке",
  REJECTED: "Отклонено",
};

export const PLACE_SOURCE_LABELS: Record<PlaceSource, string> = {
  DEMO_FIXTURE: "Демо-данные (фикстура)",
  USER_SUGGESTION: "Предложено пользователем",
  BUSINESS_OWNER: "Заявлено владельцем бизнеса",
  MODERATOR_IMPORT: "Импорт модератора",
};

export const ATTRIBUTE_SOURCE_LABELS: Record<AttributeSource, string> = {
  DEMO_FIXTURE: "Демо-данные",
  MODERATOR: "Проверено модератором",
  BUSINESS_OWNER: "Заявлено бизнесом",
};

export const PLACE_RADIUS_OPTIONS = [
  { value: "500", label: "500 м" },
  { value: "1000", label: "1 км" },
  { value: "3000", label: "3 км" },
  { value: "5000", label: "5 км" },
  { value: "10000", label: "10 км" },
  { value: "25000", label: "25 км" },
];

export const DEFAULT_PLACE_RADIUS_METERS = 5000;

export type PlaceVerificationFields = {
  verificationStatus: PlaceVerificationStatus;
  demo: boolean;
  lastVerifiedAt: string | null;
};

/** A place is called verified only with an explicit moderator status AND date. */
export function isPlaceVerified(place: PlaceVerificationFields): boolean {
  return (
    !place.demo &&
    place.verificationStatus === "MODERATOR_VERIFIED" &&
    Boolean(place.lastVerifiedAt)
  );
}

export function formatPlaceDate(iso: string): string {
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return iso;
  return new Intl.DateTimeFormat("ru-RU", {
    day: "numeric",
    month: "long",
    year: "numeric",
  }).format(date);
}

export function placeStatusLabel(place: PlaceVerificationFields): string {
  if (place.demo) return "Демо-место · не проверено";
  const status = PLACE_VERIFICATION_LABELS[place.verificationStatus] ?? place.verificationStatus;
  if (isPlaceVerified(place) && place.lastVerifiedAt) {
    return `${status} · ${formatPlaceDate(place.lastVerifiedAt)}`;
  }
  return `${status} · не проверено`;
}

export function placeSourceLabel(source: PlaceSource): string {
  return PLACE_SOURCE_LABELS[source] ?? source;
}

export function attributeSourceLabel(source: AttributeSource): string {
  return ATTRIBUTE_SOURCE_LABELS[source] ?? source;
}

export function attributeLabel(key: PlaceAttributeKey): string {
  return ATTRIBUTE_BY_KEY.get(key)?.label ?? key;
}

export function attributeValueLabel(key: PlaceAttributeKey, value: string): string {
  return (
    ATTRIBUTE_BY_KEY.get(key)?.options.find((option) => option.value === value)?.label ??
    value
  );
}

export function formatDistance(meters: number): string {
  if (!Number.isFinite(meters) || meters < 0) return "Расстояние неизвестно";
  if (meters < 1000) return `${Math.round(meters)} м`;
  return `${new Intl.NumberFormat("ru-RU", { maximumFractionDigits: 1 }).format(
    meters / 1000,
  )} км`;
}

export const PLACE_SUGGESTION_STATUS_LABELS: Record<PlaceSuggestionStatus, string> = {
  PENDING: "На модерации",
  APPROVED: "Опубликовано · проверено модератором",
  REJECTED: "Отклонено",
};

export const REVIEW_MODERATION_LABELS: Record<ReviewModerationStatus, string> = {
  NEEDS_REVIEW: "На модерации",
  PUBLISHED: "Опубликован",
  REJECTED: "Отклонён",
};

export function placeSuggestionStatusLabel(status: PlaceSuggestionStatus): string {
  return PLACE_SUGGESTION_STATUS_LABELS[status] ?? status;
}

export function reviewStatusLabel(status: ReviewModerationStatus): string {
  return REVIEW_MODERATION_LABELS[status] ?? status;
}

/** Formats a rating without claiming more precision than the value has. */
export function formatRatingOutOfFive(rating: number): string {
  if (!Number.isFinite(rating)) return "Оценка неизвестна";
  const formatted = new Intl.NumberFormat("ru-RU", { maximumFractionDigits: 1 }).format(rating);
  return `${formatted} из 5`;
}

export function formatReviewDate(iso: string): string {
  return formatPlaceDate(iso);
}

export const REVIEW_RATING_OPTIONS = [5, 4, 3, 2, 1].map((value) => ({
  value: String(value),
  label: formatRatingOutOfFive(value),
}));
