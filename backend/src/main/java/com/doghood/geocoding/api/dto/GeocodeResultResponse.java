package com.doghood.geocoding.api.dto;

public record GeocodeResultResponse(
        String displayName,
        double lat,
        double lon
) {
}
