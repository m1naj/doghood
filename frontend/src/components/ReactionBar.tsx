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

/**
 * Reactions on a published community post or comment. Guests see read-only
 * counts; authenticated viewers can set, switch or remove their reaction.
 * The server enforces target visibility, blocks and the per-user rate limit,
 * and returns the updated aggregated summary.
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
                  {option.icon}
                </span>
                <span>{option.label}</span>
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
              aria-pressed={active}
              disabled={pending !== null}
              onClick={() => void toggle(option.value)}
            >
              <span className="reaction-button__icon" aria-hidden="true">
                {option.icon}
              </span>
              <span>{option.label}</span>
              <span className="reaction-button__count">{count}</span>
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
