package com.doghood.places.api.dto;

import java.util.List;

public record PlaceSearchResponse(
        List<PlaceSummaryResponse> items,
        long total,
        int limit,
        int offset
) {
}
