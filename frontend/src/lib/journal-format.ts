import type {
  DogSex,
  HealthEventType,
  ReminderCategory,
  ReminderRecurrence,
  ReminderStatus,
} from "@/lib/api";

export const HEALTH_TYPE_LABELS: Record<HealthEventType, string> = {
  VACCINATION: "Вакцинация",
  TREATMENT: "Обработка",
  VISIT: "Визит к врачу",
  PROCEDURE: "Процедура",
  WEIGHT: "Вес",
  NOTE: "Заметка",
};

export const HEALTH_TYPES: HealthEventType[] = [
  "VACCINATION",
  "TREATMENT",
  "VISIT",
  "PROCEDURE",
  "WEIGHT",
  "NOTE",
];

export const RECURRENCE_LABELS: Record<ReminderRecurrence, string> = {
  NONE: "Один раз",
  DAILY: "Каждый день",
  WEEKLY: "Каждую неделю",
  MONTHLY: "Каждый месяц",
  YEARLY: "Каждый год",
};

export const RECURRENCES: ReminderRecurrence[] = [
  "NONE",
  "DAILY",
  "WEEKLY",
  "MONTHLY",
  "YEARLY",
];

export const REMINDER_STATUS_LABELS: Record<ReminderStatus, string> = {
  ACTIVE: "Активно",
  COMPLETED: "Выполнено",
};

export const REMINDER_CATEGORY_LABELS: Record<ReminderCategory, string> = {
  CARE: "Уход",
  VACCINATION: "Вакцинация",
  TREATMENT: "Обработка",
  MEDICATION: "Лекарство",
  GROOMING: "Груминг",
  WALK: "Прогулка",
  FEEDING: "Кормление",
  OTHER: "Другое",
};

export const REMINDER_CATEGORIES: ReminderCategory[] = [
  "CARE",
  "VACCINATION",
  "TREATMENT",
  "MEDICATION",
  "GROOMING",
  "WALK",
  "FEEDING",
  "OTHER",
];

export const SEX_LABELS: Record<DogSex, string> = {
  MALE: "Мальчик",
  FEMALE: "Девочка",
  UNKNOWN: "Пол не указан",
};

export const MAX_UPLOAD_BYTES = 10 * 1024 * 1024;

export function healthTypeLabel(type: HealthEventType): string {
  return HEALTH_TYPE_LABELS[type] ?? type;
}

export function recurrenceLabel(recurrence: ReminderRecurrence): string {
  return RECURRENCE_LABELS[recurrence] ?? recurrence;
}

export function reminderStatusLabel(status: ReminderStatus): string {
  return REMINDER_STATUS_LABELS[status] ?? status;
}

export function reminderCategoryLabel(category: ReminderCategory | undefined): string {
  return category ? REMINDER_CATEGORY_LABELS[category] ?? category : "Другое";
}

/** Formats a server calendar date without shifting it across time zones. */
export function formatCalendarDate(value: string): string {
  const date = new Date(`${value}T00:00:00Z`);
  if (Number.isNaN(date.getTime())) return value;
  return new Intl.DateTimeFormat("ru-RU", {
    day: "numeric",
    month: "long",
    year: "numeric",
    timeZone: "UTC",
  }).format(date);
}

export function formatWeight(weightKg: number): string {
  return `${new Intl.NumberFormat("ru-RU", { maximumFractionDigits: 2 }).format(weightKg)} кг`;
}

/**
 * Formats an instant in the reminder's captured owner-city time zone, not the
 * browser's time zone. Falls back gracefully if an unknown zone ever arrives.
 */
export function formatReminderDue(iso: string, timeZone: string): string {
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return iso;
  const options: Intl.DateTimeFormatOptions = {
    day: "numeric",
    month: "long",
    year: "numeric",
    hour: "2-digit",
    minute: "2-digit",
  };
  try {
    return new Intl.DateTimeFormat("ru-RU", { ...options, timeZone }).format(date);
  } catch {
    return new Intl.DateTimeFormat("ru-RU", options).format(date);
  }
}

export function formatCompletedAt(iso: string, timeZone: string): string {
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return iso;
  const options: Intl.DateTimeFormatOptions = {
    day: "numeric",
    month: "short",
    hour: "2-digit",
    minute: "2-digit",
  };
  try {
    return new Intl.DateTimeFormat("ru-RU", { ...options, timeZone }).format(date);
  } catch {
    return new Intl.DateTimeFormat("ru-RU", options).format(date);
  }
}

function pluralRu(value: number, one: string, few: string, many: string): string {
  const mod10 = value % 10;
  const mod100 = value % 100;
  if (mod10 === 1 && mod100 !== 11) return one;
  if (mod10 >= 2 && mod10 <= 4 && (mod100 < 12 || mod100 > 14)) return few;
  return many;
}

export function formatAgeMonths(ageMonths: number | null): string {
  if (ageMonths === null) return "Возраст не указан";
  if (ageMonths <= 0) return "Меньше месяца";
  const years = Math.floor(ageMonths / 12);
  const months = ageMonths % 12;
  const parts: string[] = [];
  if (years > 0) {
    parts.push(`${years} ${pluralRu(years, "год", "года", "лет")}`);
  }
  if (months > 0) {
    parts.push(`${months} мес.`);
  }
  return parts.join(" ");
}

export function formatFileSize(bytes: number): string {
  if (bytes >= 1024 * 1024) {
    return `${new Intl.NumberFormat("ru-RU", { maximumFractionDigits: 1 }).format(
      bytes / (1024 * 1024),
    )} МБ`;
  }
  return `${new Intl.NumberFormat("ru-RU", { maximumFractionDigits: 0 }).format(
    bytes / 1024,
  )} КБ`;
}

export function mimeLabel(mimeType: string): string {
  switch (mimeType) {
    case "image/jpeg":
      return "JPEG";
    case "image/png":
      return "PNG";
    case "image/webp":
      return "WebP";
    case "application/pdf":
      return "PDF";
    default:
      return "Файл";
  }
}

/** Client-side pre-check; the backend still validates the real file signature. */
export function validateUploadFile(file: File): string | null {
  if (file.size === 0) return "Файл пустой";
  if (file.size > MAX_UPLOAD_BYTES) return "Файл больше 10 МБ";
  return null;
}
