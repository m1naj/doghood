package com.doghood.reviews.service;

import com.doghood.reviews.domain.ReviewModerationStatus;

import java.time.Instant;
import java.util.UUID;

/**
 * Cross-module view for the moderation queue. Contains no author identity.
 */
public record ReviewModerationItem(
        UUID id,
        UUID placeId,
        int rating,
        String text,
        ReviewModerationStatus moderationStatus,
        Instant createdAt
) {
}
