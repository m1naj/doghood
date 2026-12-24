package com.doghood.owner.service;

import com.doghood.identity.domain.AppUser;
import com.doghood.identity.domain.City;
import com.doghood.identity.repo.CityRepository;
import com.doghood.owner.api.dto.ChangeCityRequest;
import com.doghood.owner.api.dto.CitySummary;
import com.doghood.owner.api.dto.OnboardingRequest;
import com.doghood.owner.api.dto.OwnerProfileResponse;
import com.doghood.owner.api.exception.CityNotFoundException;
import com.doghood.owner.api.exception.OwnerProfileNotFoundException;
import com.doghood.owner.api.exception.UnsupportedLocaleException;
import com.doghood.owner.domain.OwnerProfile;
import com.doghood.owner.repo.OwnerProfileRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class OwnerProfileService {

    private static final String DEFAULT_LOCALE = "ru";

    private final OwnerProfileRepository profiles;
    private final CityRepository cities;

    public OwnerProfileService(OwnerProfileRepository profiles, CityRepository cities) {
        this.profiles = profiles;
        this.cities = cities;
    }

    @Transactional
    public OwnerProfileResponse createFor(AppUser user) {
        OwnerProfile profile = new OwnerProfile(UUID.randomUUID(), user, DEFAULT_LOCALE, Instant.now());
        return toResponse(profiles.save(profile));
    }

    @Transactional(readOnly = true)
    public OwnerProfileResponse getForUser(UUID userId) {
        return toResponse(requireProfile(userId));
    }

    @Transactional
    public OwnerProfileResponse completeOnboarding(UUID userId, OnboardingRequest request) {
        if (!DEFAULT_LOCALE.equals(request.locale())) {
            throw new UnsupportedLocaleException();
        }

        OwnerProfile profile = requireProfile(userId);
        City city = cities.findById(request.cityId()).orElseThrow(CityNotFoundException::new);
        profile.complete(city, request.locale(), Instant.now());
        return toResponse(profile);
    }

    @Transactional
    public OwnerProfileResponse changeCity(UUID userId, ChangeCityRequest request) {
        OwnerProfile profile = requireProfile(userId);
        City city = cities.findById(request.cityId()).orElseThrow(CityNotFoundException::new);
        profile.changeCity(city);
        return toResponse(profile);
    }

    private OwnerProfile requireProfile(UUID userId) {
        return profiles.findByUserId(userId).orElseThrow(OwnerProfileNotFoundException::new);
    }

    private OwnerProfileResponse toResponse(OwnerProfile profile) {
        City city = profile.getCity();
        CitySummary citySummary = city == null ? null : new CitySummary(
                city.getId(),
                city.getName(),
                city.getRegion(),
                city.getCountryCode(),
                city.getTimeZone(),
                city.isDemo(),
                city.getCenterLat(),
                city.getCenterLon()
        );

        return new OwnerProfileResponse(
                profile.getId(),
                profile.getUser().getEmail(),
                citySummary,
                profile.getLocale(),
                profile.isOnboardingCompleted(),
                profile.getUser().getRole(),
                profile.getUser().isEmailVerified(),
                profile.getUser().getPhoneE164(),
                profile.getUser().isPhoneVerified(),
                profile.getUser().isTrustedPublisher(),
                profile.getUser().getTrustedSource()
        );
    }
}
