import type {
  AppealStatus,
  AppealTargetType,
  AdminPublicationState,
  ModerationRejectionReason,
  ModerationItemType,
  ReportReason,
  ReportStatus,
} from "@/lib/api";

export const REJECTION_REASON_OPTIONS: Array<{
  value: ModerationRejectionReason;
  label: string;
}> = [
  { value: "SPAM", label: "Спам или реклама" },
  { value: "OFF_TOPIC", label: "Не по теме" },
  { value: "INACCURATE", label: "Недостоверные сведения" },
  { value: "PERSONAL_DATA", label: "Персональные данные" },
  { value: "OFFENSIVE", label: "Оскорбления или агрессия" },
  { value: "DUPLICATE", label: "Дубликат" },
  { value: "OTHER", label: "Другая причина" },
];

const REJECTION_REASON_LABELS: Record<string, string> = Object.fromEntries(
  REJECTION_REASON_OPTIONS.map((option) => [option.value, option.label]),
);

export function rejectionReasonLabel(code: string | null | undefined): string {
  if (!code) return "Причина не указана";
  return REJECTION_REASON_LABELS[code] ?? code;
}

export const REPORT_REASON_OPTIONS: Array<{ value: ReportReason; label: string }> = [
  { value: "SPAM", label: "Спам или реклама" },
  { value: "OFF_TOPIC", label: "Не по теме" },
  { value: "INACCURATE", label: "Недостоверные сведения" },
  { value: "PERSONAL_DATA", label: "Персональные данные" },
  { value: "OFFENSIVE", label: "Оскорбления или агрессия" },
  { value: "OTHER", label: "Другая причина" },
];

const REPORT_REASON_LABELS: Record<string, string> = Object.fromEntries(
  REPORT_REASON_OPTIONS.map((option) => [option.value, option.label]),
);

export function reportReasonLabel(code: string | null | undefined): string {
  if (!code) return "Причина не указана";
  return REPORT_REASON_LABELS[code] ?? code;
}

export const REPORT_STATUS_LABELS: Record<ReportStatus, string> = {
  OPEN: "Открыта",
  RESOLVED: "Приняты меры",
  DISMISSED: "Отклонена",
};

export function reportStatusLabel(status: ReportStatus): string {
  return REPORT_STATUS_LABELS[status] ?? status;
}

export const REPORT_STATUS_BADGE: Record<ReportStatus, string> = {
  OPEN: "badge badge--warn",
  RESOLVED: "badge",
  DISMISSED: "badge badge--muted",
};

export const APPEAL_STATUS_LABELS: Record<AppealStatus, string> = {
  SUBMITTED: "На рассмотрении",
  UPHELD: "Отклонение оставлено в силе",
  OVERTURNED: "Отклонение отменено, публикация опубликована",
};

export function appealStatusLabel(status: AppealStatus): string {
  return APPEAL_STATUS_LABELS[status] ?? status;
}

export const APPEAL_STATUS_BADGE: Record<AppealStatus, string> = {
  SUBMITTED: "badge badge--warn",
  UPHELD: "badge badge--muted",
  OVERTURNED: "badge",
};

export const MODERATION_TYPE_LABELS: Record<ModerationItemType, string> = {
  PLACE_SUGGESTION: "Предложение места",
  PLACE_REVIEW: "Отзыв",
  PLACE_COMMENT: "Комментарий к месту",
  PLACE_PHOTO: "Фото места",
  LOST_PET_REPORT: "Объявление о потеряшке",
  COMMUNITY_POST: "Публикация сообщества",
  COMMUNITY_COMMENT: "Комментарий сообщества",
};

export function moderationTypeLabel(type: string): string {
  return MODERATION_TYPE_LABELS[type as ModerationItemType] ?? type;
}

export const AUDIT_TARGET_LABELS: Record<string, string> = {
  PLACE_SUGGESTION: "предложение места",
  PLACE_REVIEW: "отзыв",
  PLACE_COMMENT: "комментарий к месту",
  PLACE_PHOTO: "фото места",
  LOST_PET_REPORT: "объявление о потеряшке",
  COMMUNITY_POST: "публикация сообщества",
  COMMUNITY_COMMENT: "комментарий сообщества",
  PUBLIC_DOG_CARD: "публичная карточка собаки",
  USER: "пользователь",
  CONTENT_REPORT: "жалоба",
  QUARANTINE_FILE: "карантин файла",
};

export const QUARANTINE_STATUS_LABELS: Record<string, string> = {
  QUARANTINED: "В карантине",
  PURGED: "Удалён из карантина",
};

export const QUARANTINE_STATUS_BADGE: Record<string, string> = {
  QUARANTINED: "badge badge--danger",
  PURGED: "badge badge--muted",
};

export const ADMIN_PUBLICATION_STATE_LABELS: Record<AdminPublicationState, string> = {
  PENDING: "На модерации",
  PUBLISHED: "Опубликовано",
  REJECTED: "Отклонено",
};

export const ADMIN_PUBLICATION_STATE_BADGE: Record<AdminPublicationState, string> = {
  PENDING: "badge badge--warn",
  PUBLISHED: "badge",
  REJECTED: "badge badge--danger",
};

export const APPEAL_TARGET_LABELS: Record<AppealTargetType, string> = {
  PLACE_SUGGESTION: "Предложение места",
  PLACE_REVIEW: "Отзыв",
  PLACE_COMMENT: "Комментарий к месту",
  PLACE_PHOTO: "Фото места",
  LOST_PET_REPORT: "Объявление о потеряшке",
  COMMUNITY_POST: "Публикация сообщества",
  COMMUNITY_COMMENT: "Комментарий сообщества",
};

export const REPORT_TARGET_LABELS: Record<string, string> = {
  PLACE_REVIEW: "Отзыв",
  PLACE_COMMENT: "Комментарий к месту",
  LOST_PET_REPORT: "Объявление о потеряшке",
  COMMUNITY_POST: "Публикация сообщества",
  COMMUNITY_COMMENT: "Комментарий сообщества",
  PUBLIC_DOG_CARD: "Публичная карточка собаки",
};

export const AUDIT_ACTION_LABELS: Record<string, string> = {
  PLACE_APPROVED: "Предложение места одобрено",
  PLACE_REJECTED: "Предложение места отклонено",
  REVIEW_PUBLISHED: "Отзыв опубликован",
  REVIEW_REJECTED: "Отзыв отклонён",
  PLACE_COMMENT_PUBLISHED: "Комментарий к месту опубликован",
  PLACE_COMMENT_REJECTED: "Комментарий к месту отклонён",
  PLACE_PHOTO_PUBLISHED: "Фото места опубликовано",
  PLACE_PHOTO_REJECTED: "Фото места отклонено",
  LOST_PET_APPROVED: "Объявление о потеряшке опубликовано",
  LOST_PET_REJECTED: "Объявление о потеряшке отклонено",
  COMMUNITY_POST_PUBLISHED: "Публикация сообщества опубликована",
  COMMUNITY_POST_REJECTED: "Публикация сообщества отклонена",
  COMMUNITY_COMMENT_PUBLISHED: "Комментарий сообщества опубликован",
  COMMUNITY_COMMENT_REJECTED: "Комментарий сообщества отклонён",
  PLACE_APPEAL_UPHELD: "Апелляция по предложению места: отклонение оставлено в силе",
  PLACE_APPEAL_OVERTURNED: "Апелляция по предложению места: публикация опубликована",
  REVIEW_APPEAL_UPHELD: "Апелляция по отзыву: отклонение оставлено в силе",
  REVIEW_APPEAL_OVERTURNED: "Апелляция по отзыву: отзыв опубликован",
  PLACE_COMMENT_APPEAL_UPHELD: "Апелляция по комментарию к месту: отклонение оставлено в силе",
  PLACE_COMMENT_APPEAL_OVERTURNED: "Апелляция по комментарию к месту: комментарий опубликован",
  PLACE_PHOTO_APPEAL_UPHELD: "Апелляция по фото места: отклонение оставлено в силе",
  PLACE_PHOTO_APPEAL_OVERTURNED: "Апелляция по фото места: фото опубликовано",
  LOST_PET_APPEAL_UPHELD: "Апелляция по объявлению о потеряшке: отклонение оставлено в силе",
  LOST_PET_APPEAL_OVERTURNED: "Апелляция по объявлению о потеряшке: объявление опубликовано",
  COMMUNITY_POST_APPEAL_UPHELD: "Апелляция по публикации сообщества: отклонение оставлено в силе",
  COMMUNITY_POST_APPEAL_OVERTURNED: "Апелляция по публикации сообщества: публикация опубликована",
  COMMUNITY_COMMENT_APPEAL_UPHELD: "Апелляция по комментарию: отклонение оставлено в силе",
  COMMUNITY_COMMENT_APPEAL_OVERTURNED: "Апелляция по комментарию: комментарий опубликован",
  USER_ROLE_CHANGED: "Изменена роль пользователя",
  USER_BLOCKED: "Пользователь заблокирован",
  USER_UNBLOCKED: "Пользователь разблокирован",
  USER_TRUST_GRANTED: "Выдан флаг «Доверенный автор»",
  USER_TRUST_REVOKED: "Отозван флаг «Доверенный автор»",
  REPORT_RESOLVED: "Жалоба: приняты меры",
  REPORT_DISMISSED: "Жалоба отклонена",
  QUARANTINE_PURGED: "Файл удалён из карантина",
};

export function auditActionLabel(action: string): string {
  return AUDIT_ACTION_LABELS[action] ?? action;
}

/** Date + time in the local display timezone (ru-RU). */
export function formatDateTime(iso: string | null | undefined): string {
  if (!iso) return "—";
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return iso;
  return new Intl.DateTimeFormat("ru-RU", {
    day: "numeric",
    month: "short",
    year: "numeric",
    hour: "2-digit",
    minute: "2-digit",
  }).format(date);
}

export function moderationSlaText(item: {
  slaDueAt?: string | null;
  overdue?: boolean;
}): string | null {
  if (!item.slaDueAt) return null;
  const due = formatDateTime(item.slaDueAt);
  return item.overdue
    ? `Срок проверки истёк: ${due} · просрочено`
    : `Проверить до: ${due}`;
}
