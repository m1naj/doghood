package com.doghood.owner.api.dto;

import java.util.UUID;

public record CitySummary(
        UUID id,
        String name,
        String region,
        String countryCode,
        String timeZone,
        boolean demo,
        Double centerLat,
        Double centerLon
) {
}
