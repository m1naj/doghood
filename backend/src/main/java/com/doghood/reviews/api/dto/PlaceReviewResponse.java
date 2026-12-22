package com.doghood.reviews.api.dto;

import com.doghood.reviews.domain.PlaceReview;
import com.doghood.reviews.domain.ReviewModerationStatus;

import java.time.Instant;
import java.util.UUID;

/**
 * Public-safe review view. Never includes the author's identity or email.
 */
public record PlaceReviewResponse(
        UUID id,
        UUID placeId,
        int rating,
        String text,
        ReviewModerationStatus moderationStatus,
        Instant createdAt,
        Instant updatedAt
) {
    public static PlaceReviewResponse from(PlaceReview review) {
        return new PlaceReviewResponse(
                review.getId(),
                review.getPlaceId(),
                review.getRating(),
                review.getText(),
                review.getModerationStatus(),
                review.getCreatedAt(),
                review.getUpdatedAt()
        );
    }
}
