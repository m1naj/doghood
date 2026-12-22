package com.doghood.identity.api.dto;

import java.util.UUID;

public record CityResponse(
        UUID id,
        String name,
        String countryCode,
        String timeZone,
        boolean demo,
        Double centerLat,
        Double centerLon
) {
}
