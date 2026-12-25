package com.doghood.community.reaction.api.dto;

import com.doghood.community.reaction.domain.ReactionTargetType;
import com.doghood.community.reaction.domain.ReactionType;

import java.util.Map;
import java.util.UUID;

/**
 * Aggregated reaction view. Counts already exclude authors hidden from the
 * viewer by P2-1/P2-2 blocks; myReaction is null for guests or when the viewer
 * has not reacted. No user ids or emails are included.
 */
public record ReactionSummaryResponse(
        UUID targetId,
        ReactionTargetType targetType,
        Map<ReactionType, Long> counts,
        long total,
        ReactionType myReaction
) {
}
