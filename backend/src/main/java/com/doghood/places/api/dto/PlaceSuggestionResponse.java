package com.doghood.places.api.dto;

import com.doghood.common.moderation.ModerationRejectionReason;
import com.doghood.places.domain.PlaceSuggestionStatus;

import java.time.Instant;
import java.util.UUID;

public record PlaceSuggestionResponse(
        UUID id,
        UUID placeId,
        PlaceSuggestionStatus status,
        String name,
        PlaceCategoryResponse category,
        String address,
        double lat,
        double lon,
        Instant createdAt,
        Instant updatedAt,
        Instant moderatedAt,
        ModerationRejectionReason rejectionReason,
        String rejectionComment
) {
}
