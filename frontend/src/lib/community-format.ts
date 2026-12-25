import type {
  BlockTargetType,
  CommunityCommentStatus,
  CommunityPostStatus,
} from "@/lib/api";

export const COMMUNITY_POST_STATUS_LABELS: Record<CommunityPostStatus, string> = {
  NEEDS_REVIEW: "На модерации",
  PUBLISHED: "Опубликовано",
  REJECTED: "Отклонено",
};

/** Neutral public author label: owner profiles have no display name yet. */
export const COMMUNITY_AUTHOR_LABEL = "Пользователь Doghood";

export const BLOCK_TARGET_LABELS: Record<BlockTargetType, string> = {
  COMMUNITY_POST: "Автор публикации в сообществе",
  COMMUNITY_COMMENT: "Автор комментария в сообществе",
  LOST_PET_REPORT: "Автор объявления о потеряшке",
  PLACE_REVIEW: "Автор отзыва о месте",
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
