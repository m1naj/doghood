import type { DogSex, LostPetReportStatus, LostPetReportType } from "@/lib/api";

export const LOST_PET_TYPE_LABELS: Record<LostPetReportType, string> = {
  LOST: "Пропала собака",
  FOUND: "Найдена собака",
};

export const LOST_PET_STATUS_LABELS: Record<LostPetReportStatus, string> = {
  NEEDS_REVIEW: "На модерации",
  ACTIVE: "Активно",
  CLOSED: "Закрыто",
  REJECTED: "Отклонено",
  EXPIRED: "Срок истёк",
};

const DOG_SEX_LABELS: Record<DogSex, string> = {
  MALE: "Кобель",
  FEMALE: "Сука",
  UNKNOWN: "Пол не указан",
};

export function lostPetTypeLabel(type: LostPetReportType): string {
  return LOST_PET_TYPE_LABELS[type] ?? type;
}

export function lostPetStatusLabel(status: LostPetReportStatus): string {
  return LOST_PET_STATUS_LABELS[status] ?? status;
}

export function lostPetTypeBadgeClass(type: LostPetReportType): string {
  return type === "LOST" ? "badge badge--lost" : "badge badge--found";
}

export function lostPetStatusBadgeClass(status: LostPetReportStatus): string {
  switch (status) {
    case "ACTIVE":
      return "badge";
    case "NEEDS_REVIEW":
    case "EXPIRED":
      return "badge badge--warn";
    case "REJECTED":
      return "badge badge--danger";
    case "CLOSED":
    default:
      return "badge badge--muted";
  }
}

export function dogSexLabel(sex: DogSex): string {
  return DOG_SEX_LABELS[sex] ?? "Пол не указан";
}

/** Shows the stored coarse zone (two decimals, roughly a 1 km grid). */
export function formatApproxCoordinates(lat: number | null, lon: number | null): string | null {
  if (lat === null || lon === null) return null;
  return `${lat.toFixed(2)}, ${lon.toFixed(2)}`;
}

/** Local date and time for the incident (stored as an instant on the server). */
export function formatEventDateTime(iso: string | null | undefined): string | null {
  if (!iso) return null;
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return null;
  return new Intl.DateTimeFormat("ru-RU", {
    day: "numeric",
    month: "long",
    year: "numeric",
    hour: "2-digit",
    minute: "2-digit",
  }).format(date);
}

/** Rounds coordinates to two decimals in the browser before they are ever sent. */
export function roundCoarseCoordinate(value: number): number {
  const rounded = Math.round(value * 100) / 100;
  return rounded === 0 ? 0 : rounded;
}
