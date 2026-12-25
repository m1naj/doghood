package com.doghood.placecomments.api.dto;

import com.doghood.common.moderation.ModerationRejectionReason;
import com.doghood.placecomments.domain.PlaceComment;
import com.doghood.placecomments.domain.PlaceCommentStatus;

import java.time.Instant;
import java.util.UUID;

/**
 * Public-safe place comment view. Never includes the author's identity or
 * email. Rejection reason/comment are populated only for rejected own comments.
 */
public record PlaceCommentResponse(
        UUID id,
        UUID placeId,
        String body,
        PlaceCommentStatus moderationStatus,
        Instant createdAt,
        Instant updatedAt,
        Instant publishedAt,
        Instant moderatedAt,
        ModerationRejectionReason rejectionReason,
        String rejectionComment,
        boolean autoPublished
) {
    public static PlaceCommentResponse from(PlaceComment comment) {
        return new PlaceCommentResponse(
                comment.getId(),
                comment.getPlaceId(),
                comment.getBody(),
                comment.getModerationStatus(),
                comment.getCreatedAt(),
                comment.getUpdatedAt(),
                comment.getPublishedAt(),
                comment.getModeratedAt(),
                comment.getRejectionReason(),
                comment.getRejectionComment(),
                comment.isAutoPublished()
        );
    }
}
