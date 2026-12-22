package com.doghood.identity.service;

import com.doghood.identity.api.dto.CityResponse;
import com.doghood.identity.api.exception.InvalidCityFilterException;
import com.doghood.identity.domain.City;
import com.doghood.identity.repo.CityRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class CityService {

    public static final int DEFAULT_LIMIT = 20;
    public static final int MAX_LIMIT = 50;
    private static final int MAX_QUERY_LENGTH = 80;

    private final CityRepository cities;

    public CityService(CityRepository cities) {
        this.cities = cities;
    }

    /**
     * Without a query returns the featured test cities. With a query searches
     * all cities of Russia by name or region (LIKE wildcards are escaped).
     */
    @Transactional(readOnly = true)
    public List<CityResponse> list(String queryRaw, String limitRaw) {
        int limit = parseLimit(limitRaw);
        String query = queryRaw == null ? "" : queryRaw.trim();
        if (query.length() > MAX_QUERY_LENGTH) {
            throw new InvalidCityFilterException();
        }

        List<City> found;
        if (query.isEmpty()) {
            found = cities.findByFeaturedOrderIsNotNullOrderByFeaturedOrderAsc();
        } else {
            found = cities.searchByNameOrRegion("%" + escapeLike(query) + "%", limit);
        }
        return found.stream()
                .limit(limit)
                .map(CityResponse::from)
                .toList();
    }

    private static int parseLimit(String raw) {
        if (raw == null) {
            return DEFAULT_LIMIT;
        }
        try {
            int value = Integer.parseInt(raw.trim());
            if (value < 1 || value > MAX_LIMIT) {
                throw new InvalidCityFilterException();
            }
            return value;
        } catch (NumberFormatException exception) {
            throw new InvalidCityFilterException();
        }
    }

    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
