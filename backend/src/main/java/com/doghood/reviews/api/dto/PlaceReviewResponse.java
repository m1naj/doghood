package com.doghood.reviews.api.dto;

import com.doghood.common.moderation.ModerationRejectionReason;
import com.doghood.owner.api.dto.AuthorSummaryResponse;
import com.doghood.reviews.domain.PlaceReview;
import com.doghood.reviews.domain.ReviewModerationStatus;

import java.time.Instant;
import java.util.UUID;

/**
 * Public-safe review view. Never includes the author's account id or email;
 * the optional public author summary links to the author's profile and is
 * omitted for hidden/disabled/deleted accounts.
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
        String rejectionComment,
        AuthorSummaryResponse author
) {
    public static PlaceReviewResponse from(PlaceReview review, AuthorSummaryResponse author) {
        return new PlaceReviewResponse(
                review.getId(),
                review.getPlaceId(),
                review.getRating(),
                review.getText(),
                review.getModerationStatus(),
                review.getCreatedAt(),
                review.getUpdatedAt(),
                review.getRejectionReason(),
                review.getRejectionComment(),
                author
        );
    }
}
