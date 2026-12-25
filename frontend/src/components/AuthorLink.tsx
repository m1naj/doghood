"use client";

import Link from "next/link";
import type { AuthorSummary } from "@/lib/api";
import { COMMUNITY_AUTHOR_LABEL } from "@/lib/community-format";

type AuthorLinkProps = {
  author?: AuthorSummary | null;
  compact?: boolean;
};

export function authorDisplayName(author: AuthorSummary | null | undefined): string {
  if (!author) return COMMUNITY_AUTHOR_LABEL;
  const name = author.displayName?.trim();
  return name && name.length > 0 ? name : `@${author.username}`;
}

export function authorInitials(name: string): string {
  const parts = name.replace(/^@/, "").trim().split(/[\s._-]+/).filter(Boolean);
  if (parts.length === 0) return "D";
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase();
  return `${parts[0][0]}${parts[1][0]}`.toUpperCase();
}

export function AuthorAvatar({
  author,
  size = "medium",
}: {
  author?: AuthorSummary | null;
  size?: "small" | "medium" | "large";
}) {
  const label = authorDisplayName(author);
  if (author?.avatarUrl) {
    return (
      // eslint-disable-next-line @next/next/no-img-element
      <img
        className={`author-avatar author-avatar--${size}`}
        src={author.avatarUrl}
        alt={`Аватар ${label}`}
        loading="lazy"
      />
    );
  }
  return (
    <span
      className={`author-avatar author-avatar--${size} author-avatar--fallback`}
      aria-hidden="true"
    >
      {authorInitials(label)}
    </span>
  );
}

/**
 * Links a community post/comment to its public author profile. Falls back to
 * the neutral legacy label when an older API/mock has no author summary.
 */
export function AuthorLink({ author, compact = false }: AuthorLinkProps) {
  if (!author?.username) {
    return <span className="badge badge--muted">{COMMUNITY_AUTHOR_LABEL}</span>;
  }
  const name = authorDisplayName(author);
  return (
    <Link
      className={`author-chip${compact ? " author-chip--compact" : ""}`}
      href={`/u/${encodeURIComponent(author.username)}`}
      aria-label={`Профиль автора ${name}`}
    >
      <AuthorAvatar author={author} size={compact ? "small" : "medium"} />
      <span className="author-chip__text">
        <span className="author-chip__name">{name}</span>
        <span className="author-chip__handle">@{author.username}</span>
      </span>
      {author.trustedPublisher ? (
        <span className="badge badge--trusted author-chip__badge">Доверенный автор</span>
      ) : null}
    </Link>
  );
}
