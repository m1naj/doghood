"use client";

import { useState } from "react";
import {
  api,
  errorMessage,
  type ReactionSummary,
  type ReactionTargetType,
  type ReactionType,
} from "@/lib/api";
import {
  normalizeReactionSummary,
  REACTION_OPTIONS,
} from "@/lib/community-format";

type ReactionBarProps = {
  token: string | null;
  targetType: ReactionTargetType;
  targetId: string;
  summary?: ReactionSummary | null;
};

function ReactionIcon({ type }: { type: ReactionType }) {
  if (type === "SUPPORT") {
    return (
      <svg
        className="reaction-svg reaction-svg--heart"
        viewBox="0 0 24 24"
        width="19"
        height="19"
        fill="none"
        stroke="currentColor"
        strokeWidth="1.9"
        strokeLinecap="round"
        strokeLinejoin="round"
        aria-hidden="true"
      >
        <path d="M20.4 5.7a5.2 5.2 0 0 0-7.3 0L12 6.8l-1.1-1.1a5.2 5.2 0 0 0-7.3 7.4L12 21l8.4-7.9a5.2 5.2 0 0 0 0-7.4Z" />
      </svg>
    );
  }
  return (
    <svg
      className="reaction-svg reaction-svg--paw"
      viewBox="0 0 24 24"
      width="19"
      height="19"
      fill="currentColor"
      aria-hidden="true"
    >
      <ellipse cx="6.2" cy="10.4" rx="2.2" ry="2.7" transform="rotate(-18 6.2 10.4)" />
      <ellipse cx="10.1" cy="6.3" rx="2" ry="2.6" transform="rotate(-6 10.1 6.3)" />
      <ellipse cx="15.1" cy="6.4" rx="2" ry="2.6" transform="rotate(8 15.1 6.4)" />
      <ellipse cx="18.8" cy="10.7" rx="2" ry="2.5" transform="rotate(20 18.8 10.7)" />
      <path d="M12.3 11.1c-2.7 0-5.5 2.2-5.5 5.1 0 1.8 1.3 3 3 3 1 0 1.7-.4 2.5-.4s1.5.4 2.5.4c1.7 0 3-1.2 3-3 0-2.9-2.8-5.1-5.5-5.1Z" />
    </svg>
  );
}

/**
 * Reactions on a published community post or comment. Icons only (heart/paw)
 * with numeric counts — no visible text labels next to them. Guests see
 * read-only counts; authenticated viewers can set, switch or remove.
 */
export function ReactionBar({ token, targetType, targetId, summary }: ReactionBarProps) {
  const [current, setCurrent] = useState<ReactionSummary>(() =>
    normalizeReactionSummary(summary, targetType, targetId),
  );
  const [pending, setPending] = useState<ReactionType | null>(null);
  const [error, setError] = useState<string | null>(null);

  async function toggle(reaction: ReactionType): Promise<void> {
    if (!token || pending) return;
    setPending(reaction);
    setError(null);
    try {
      const active = current.myReaction === reaction;
      let next: ReactionSummary;
      if (targetType === "COMMUNITY_POST") {
        next = active
          ? await api.removePostReaction(token, targetId)
          : await api.setPostReaction(token, targetId, reaction);
      } else {
        next = active
          ? await api.removeCommentReaction(token, targetId)
          : await api.setCommentReaction(token, targetId, reaction);
      }
      setCurrent(normalizeReactionSummary(next, targetType, targetId));
    } catch (cause) {
      setError(errorMessage(cause));
    } finally {
      setPending(null);
    }
  }

  return (
    <div className="reactions" role="group" aria-label="Реакции" aria-busy={pending !== null}>
      <div className="reactions__row">
        {REACTION_OPTIONS.map((option) => {
          const count = current.counts[option.value] ?? 0;
          const active = current.myReaction === option.value;
          if (!token) {
            return (
              <span
                key={option.value}
                className="reaction-chip"
                aria-label={`${option.label}: ${count}`}
              >
                <span className="reaction-chip__icon" aria-hidden="true">
                  <ReactionIcon type={option.value} />
                </span>
                <span className="reaction-chip__count" aria-hidden="true">
                  {count}
                </span>
              </span>
            );
          }
          return (
            <button
              key={option.value}
              type="button"
              className={
                active
                  ? "reaction-button reaction-button--active"
                  : "reaction-button"
              }
              aria-label={`${option.label}: ${count}`}
              aria-pressed={active}
              disabled={pending !== null}
              onClick={() => void toggle(option.value)}
            >
              <span className="reaction-button__icon" aria-hidden="true">
                <ReactionIcon type={option.value} />
              </span>
              <span className="reaction-button__count" aria-hidden="true">
                {count}
              </span>
            </button>
          );
        })}
      </div>
      {error ? (
        <p className="form-error reactions__error" role="alert">
          {error}
        </p>
      ) : null}
    </div>
  );
}
