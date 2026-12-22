package com.doghood.moderation.api.dto;

import java.time.Instant;
import java.util.UUID;

public record ModerationReviewView(
        UUID reviewId,
        UUID placeId,
        String placeName,
        int rating,
        String text,
        Instant createdAt
) {
}
