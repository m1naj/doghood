package com.doghood.places.service;

import com.doghood.places.api.dto.PlaceCategoryResponse;

import java.time.Instant;
import java.util.UUID;

/**
 * Cross-module view for the moderation queue. Contains no submitter identity.
 */
public record PlaceSuggestionModerationItem(
        UUID suggestionId,
        Instant createdAt,
        UUID placeId,
        PlaceCategoryResponse category,
        String name,
        String address,
        double lat,
        double lon,
        String description,
        String visitingRules,
        String phone,
        String website,
        String openingHours,
        String sourceName,
        String sourceReference
) {
}
