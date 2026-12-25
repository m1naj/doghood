import type {
  BlockTargetType,
  CommunityCommentStatus,
  CommunityFeedSource,
  CommunityPostStatus,
  ReactionSummary,
  ReactionTargetType,
  ReactionType,
} from "@/lib/api";

export const COMMUNITY_POST_STATUS_LABELS: Record<CommunityPostStatus, string> = {
  NEEDS_REVIEW: "На модерации",
  PUBLISHED: "Опубликовано",
  REJECTED: "Отклонено",
};

/** Neutral fallback label when a legacy response/mock has no author summary. */
export const COMMUNITY_AUTHOR_LABEL = "Пользователь Doghood";

export const FEED_SOURCE_LABELS: Record<CommunityFeedSource, string> = {
  FOLLOWING: "Подписки",
  CITY_RECOMMENDED: "Рекомендации города",
  CITY: "Город",
  PROMOTED: "Реклама",
};

export function feedSourceLabel(source: CommunityFeedSource | null | undefined): string | null {
  if (!source) return null;
  return FEED_SOURCE_LABELS[source] ?? null;
}

export const BLOCK_TARGET_LABELS: Record<BlockTargetType, string> = {
  COMMUNITY_POST: "Автор публикации в сообществе",
  COMMUNITY_COMMENT: "Автор комментария в сообществе",
  LOST_PET_REPORT: "Автор объявления о потеряшке",
  PLACE_REVIEW: "Автор отзыва о месте",
  PLACE_COMMENT: "Автор комментария к месту",
  PUBLIC_DOG_CARD: "Владелец публичной карточки собаки",
};

export function blockTargetLabel(type: string): string {
  return BLOCK_TARGET_LABELS[type as BlockTargetType] ?? type;
}

export function communityPostStatusLabel(status: CommunityPostStatus): string {
  return COMMUNITY_POST_STATUS_LABELS[status] ?? status;
}

export function communityPostStatusBadgeClass(status: CommunityPostStatus): string {
  switch (status) {
    case "PUBLISHED":
      return "badge";
    case "NEEDS_REVIEW":
      return "badge badge--warn";
    case "REJECTED":
    default:
      return "badge badge--danger";
  }
}

export function communityCommentStatusLabel(status: CommunityCommentStatus): string {
  return COMMUNITY_POST_STATUS_LABELS[status] ?? status;
}

export const REACTION_OPTIONS: Array<{
  value: ReactionType;
  label: string;
  icon: string;
}> = [
  { value: "SUPPORT", label: "Поддержать", icon: "❤️" },
  { value: "PAW", label: "Лапа", icon: "🐾" },
];

/**
 * Normalizes a reaction summary from the API and tolerates older fixtures
 * that do not include the additive `reactions` object yet.
 */
export function normalizeReactionSummary(
  raw: ReactionSummary | null | undefined,
  targetType: ReactionTargetType,
  targetId: string,
): ReactionSummary {
  const support = raw?.counts?.SUPPORT ?? 0;
  const paw = raw?.counts?.PAW ?? 0;
  const myReaction =
    raw?.myReaction === "SUPPORT" || raw?.myReaction === "PAW" ? raw.myReaction : null;
  return {
    targetId: raw?.targetId ?? targetId,
    targetType: raw?.targetType ?? targetType,
    counts: { SUPPORT: support, PAW: paw },
    total: support + paw,
    myReaction,
  };
}
