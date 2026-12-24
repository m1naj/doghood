package com.doghood.geocoding.service;

import com.doghood.geocoding.api.dto.GeocodeSearchResponse;
import com.doghood.geocoding.api.exception.InvalidGeocodeQueryException;
import com.doghood.identity.domain.City;
import com.doghood.identity.repo.CityRepository;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class GeocodingService {

    private static final int MIN_QUERY_LENGTH = 3;
    private static final int MAX_QUERY_LENGTH = 160;

    private final NominatimGeocoder geocoder;
    private final CityRepository cities;

    public GeocodingService(NominatimGeocoder geocoder, CityRepository cities) {
        this.geocoder = geocoder;
        this.cities = cities;
    }

    public GeocodeSearchResponse search(String rawQuery, String rawCityId) {
        String query = rawQuery == null ? "" : rawQuery.trim();
        if (query.length() < MIN_QUERY_LENGTH || query.length() > MAX_QUERY_LENGTH
                || query.chars().anyMatch(Character::isISOControl)) {
            throw new InvalidGeocodeQueryException();
        }
        String cityName = null;
        if (rawCityId != null && !rawCityId.isBlank()) {
            UUID cityId;
            try {
                cityId = UUID.fromString(rawCityId.trim());
            } catch (IllegalArgumentException exception) {
                throw new InvalidGeocodeQueryException();
            }
            City city = cities.findById(cityId).orElseThrow(InvalidGeocodeQueryException::new);
            cityName = city.getName();
        }
        return new GeocodeSearchResponse(geocoder.search(query, cityName));
    }
}
