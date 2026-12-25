package com.doghood.community.api.dto;

import com.doghood.common.moderation.ModerationRejectionReason;
import com.doghood.community.domain.CommunityCommentStatus;
import com.doghood.community.reaction.api.dto.ReactionSummaryResponse;

import java.time.Instant;
import java.util.UUID;

/**
 * Public-safe comment view. Never includes the author id, email or a display
 * name. Rejection reason/comment are populated only for rejected own comments.
 */
public record CommunityCommentResponse(
        UUID id,
        UUID postId,
        String body,
        CommunityCommentStatus status,
        Instant createdAt,
        Instant updatedAt,
        Instant publishedAt,
        Instant moderatedAt,
        ModerationRejectionReason rejectionReason,
        String rejectionComment,
        boolean autoPublished,
        ReactionSummaryResponse reactions
) {
}
