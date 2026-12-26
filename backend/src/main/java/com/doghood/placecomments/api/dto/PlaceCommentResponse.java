package com.doghood.placecomments.api.dto;

import com.doghood.common.moderation.ModerationRejectionReason;
import com.doghood.owner.api.dto.AuthorSummaryResponse;
import com.doghood.placecomments.domain.PlaceComment;
import com.doghood.placecomments.domain.PlaceCommentStatus;

import java.time.Instant;
import java.util.UUID;

/**
 * Public-safe place comment view. Never includes the author's account id or
 * email; the optional public author summary links to the author's profile and
 * is omitted for hidden/disabled/deleted accounts.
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
        boolean autoPublished,
        AuthorSummaryResponse author
) {
    public static PlaceCommentResponse from(PlaceComment comment, AuthorSummaryResponse author) {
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
                comment.isAutoPublished(),
                author
        );
    }
}
