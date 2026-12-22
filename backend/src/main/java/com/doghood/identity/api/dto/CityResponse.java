package com.doghood.identity.api.dto;

import com.doghood.identity.domain.City;

import java.util.UUID;

public record CityResponse(
        UUID id,
        String name,
        String region,
        String countryCode,
        String timeZone,
        boolean demo,
        Double centerLat,
        Double centerLon
) {
    public static CityResponse from(City city) {
        return new CityResponse(
                city.getId(),
                city.getName(),
                city.getRegion(),
                city.getCountryCode(),
                city.getTimeZone(),
                city.isDemo(),
                city.getCenterLat(),
                city.getCenterLon()
        );
    }
}
