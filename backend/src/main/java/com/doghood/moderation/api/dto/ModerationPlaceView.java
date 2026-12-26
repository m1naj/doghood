package com.doghood.moderation.api.dto;

import com.doghood.places.api.dto.PlaceCategoryResponse;

import java.util.UUID;

public record ModerationPlaceView(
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
