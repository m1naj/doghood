package com.doghood.identity.service;

import com.doghood.identity.api.dto.CityResponse;
import com.doghood.identity.domain.City;
import com.doghood.identity.repo.CityRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class CityService {

    private final CityRepository cities;

    public CityService(CityRepository cities) {
        this.cities = cities;
    }

    @Transactional(readOnly = true)
    public List<CityResponse> list() {
        return cities.findAllByOrderByNameAsc().stream()
                .map(this::toResponse)
                .toList();
    }

    private CityResponse toResponse(City city) {
        return new CityResponse(
                city.getId(),
                city.getName(),
                city.getCountryCode(),
                city.getTimeZone(),
                city.isDemo(),
                city.getCenterLat(),
                city.getCenterLon()
        );
    }
}
