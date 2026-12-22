package com.doghood.places.api.dto;

import com.doghood.places.domain.PlaceCategory;

import java.util.UUID;

public record PlaceCategoryResponse(
        UUID id,
        String slug,
        String name
) {
    public static PlaceCategoryResponse from(PlaceCategory category) {
        return new PlaceCategoryResponse(category.getId(), category.getSlug(), category.getName());
    }
}
