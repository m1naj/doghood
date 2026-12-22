package com.doghood.reviews.api.dto;

import com.doghood.common.moderation.ModerationRejectionReason;
import com.doghood.reviews.domain.PlaceReview;
import com.doghood.reviews.domain.ReviewModerationStatus;

import java.time.Instant;
import java.util.UUID;

/**
 * Public-safe review view. Never includes the author's identity or email.
 * Rejection reason/comment are only populated for rejected own reviews.
 */
public record PlaceReviewResponse(
        UUID id,
        UUID placeId,
        int rating,
        String text,
        ReviewModerationStatus moderationStatus,
        Instant createdAt,
        Instant updatedAt,
        ModerationRejectionReason rejectionReason,
        String rejectionComment
) {
    public static PlaceReviewResponse from(PlaceReview review) {
        return new PlaceReviewResponse(
                review.getId(),
                review.getPlaceId(),
                review.getRating(),
                review.getText(),
                review.getModerationStatus(),
                review.getCreatedAt(),
                review.getUpdatedAt(),
                review.getRejectionReason(),
                review.getRejectionComment()
        );
    }
}
