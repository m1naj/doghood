import type { CommunityPostStatus } from "@/lib/api";

export const COMMUNITY_POST_STATUS_LABELS: Record<CommunityPostStatus, string> = {
  NEEDS_REVIEW: "На модерации",
  PUBLISHED: "Опубликовано",
  REJECTED: "Отклонено",
};

/** Neutral public author label: owner profiles have no display name yet. */
export const COMMUNITY_AUTHOR_LABEL = "Пользователь Doghood";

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
