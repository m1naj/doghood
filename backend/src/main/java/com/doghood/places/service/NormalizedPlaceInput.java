package com.doghood.places.service;

import com.doghood.places.domain.PlaceCategory;

/**
 * Validated, normalized place fields shared by user suggestions and admin imports.
 */
public record NormalizedPlaceInput(
        PlaceCategory category,
        String name,
        String address,
        double lat,
        double lon,
        String description,
        String visitingRules,
        String phone,
        String website,
        String openingHours
) {
}
