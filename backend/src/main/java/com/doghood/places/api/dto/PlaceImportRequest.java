package com.doghood.places.api.dto;

import java.util.List;

/**
 * ADMIN-only bulk import of real place candidates for the pilot launch city.
 * Rows reuse the same shape and validation rules as a user place suggestion.
 */
public record PlaceImportRequest(
        String sourceName,
        String sourceReference,
        List<PlaceSuggestionRequest> places
) {
}
