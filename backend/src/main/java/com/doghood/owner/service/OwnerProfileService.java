package com.doghood.owner.service;

import com.doghood.identity.domain.AppUser;
import com.doghood.identity.domain.City;
import com.doghood.identity.repo.CityRepository;
import com.doghood.owner.api.dto.ChangeCityRequest;
import com.doghood.owner.api.dto.CitySummary;
import com.doghood.owner.api.dto.OnboardingRequest;
import com.doghood.owner.api.dto.OwnerProfileResponse;
import com.doghood.owner.api.dto.ProfileAvatarResponse;
import com.doghood.owner.api.dto.UpdateAuthorProfileRequest;
import com.doghood.owner.api.exception.AuthorProfileValidationException;
import com.doghood.owner.api.exception.CityNotFoundException;
import com.doghood.owner.api.exception.OwnerProfileNotFoundException;
import com.doghood.owner.api.exception.UnsupportedLocaleException;
import com.doghood.owner.api.exception.UsernameTakenException;
import com.doghood.owner.domain.OwnerProfile;
import com.doghood.owner.repo.OwnerProfileRepository;
import com.doghood.platform.ratelimit.RateLimitRule;
import com.doghood.platform.ratelimit.RateLimitService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.UUID;

@Service
public class OwnerProfileService {

    private static final String DEFAULT_LOCALE = "ru";

    private final OwnerProfileRepository profiles;
    private final CityRepository cities;
    private final ProfileAvatarService avatars;
    private final RateLimitService rateLimits;

    public OwnerProfileService(
            OwnerProfileRepository profiles,
            CityRepository cities,
            ProfileAvatarService avatars,
            RateLimitService rateLimits
    ) {
        this.profiles = profiles;
        this.cities = cities;
        this.avatars = avatars;
        this.rateLimits = rateLimits;
    }

    @Transactional
    public OwnerProfileResponse createFor(AppUser user) {
        OwnerProfile profile = new OwnerProfile(
                UUID.randomUUID(),
                user,
                DEFAULT_LOCALE,
                Instant.now(),
                generateDefaultUsername()
        );
        OwnerProfile saved = profiles.saveAndFlush(profile);
        return toResponse(saved, null);
    }

    @Transactional(readOnly = true)
    public OwnerProfileResponse getForUser(UUID userId) {
        OwnerProfile profile = requireProfile(userId);
        return toResponse(profile, avatars.findForUser(userId));
    }

    @Transactional
    public OwnerProfileResponse completeOnboarding(UUID userId, OnboardingRequest request) {
        if (!DEFAULT_LOCALE.equals(request.locale())) {
            throw new UnsupportedLocaleException();
        }

        OwnerProfile profile = requireProfile(userId);
        City city = cities.findById(request.cityId()).orElseThrow(CityNotFoundException::new);
        profile.complete(city, request.locale(), Instant.now());
        OwnerProfile saved = profiles.saveAndFlush(profile);
        return toResponse(saved, avatars.findForUser(userId));
    }

    @Transactional
    public OwnerProfileResponse changeCity(UUID userId, ChangeCityRequest request) {
        OwnerProfile profile = requireProfile(userId);
        City city = cities.findById(request.cityId()).orElseThrow(CityNotFoundException::new);
        profile.changeCity(city);
        OwnerProfile saved = profiles.saveAndFlush(profile);
        return toResponse(saved, avatars.findForUser(userId));
    }

    @Transactional
    public OwnerProfileResponse updatePublicProfile(UUID userId, UpdateAuthorProfileRequest request) {
        rateLimits.enforce(RateLimitRule.PROFILE_UPDATE_USER, "user", userId.toString());
        OwnerProfile profile = requireProfile(userId);
        String username = request.username() == null ? "" : request.username().trim().toLowerCase(Locale.ROOT);
        if (username.length() < 3 || username.length() > 30
                || username.contains("..")
                || !username.matches("^[a-z0-9][a-z0-9._]{1,28}[a-z0-9]$")) {
            throw new AuthorProfileValidationException();
        }
        String displayName = cleanOptional(request.displayName(), 80, false);
        String bio = cleanOptional(request.bio(), 300, true);
        if (!username.equals(profile.getUsername())
                && profiles.existsByUsernameAndUserIdNot(username, userId)) {
            throw new UsernameTakenException();
        }
        profile.updatePublicProfile(username, displayName, bio, Instant.now().truncatedTo(ChronoUnit.MICROS));
        try {
            profiles.saveAndFlush(profile);
        } catch (DataIntegrityViolationException exception) {
            throw new UsernameTakenException();
        }
        return toResponse(profile, avatars.findForUser(userId));
    }

    @Transactional
    public OwnerProfileResponse uploadAvatar(UUID userId, MultipartFile file) {
        OwnerProfile profile = requireProfile(userId);
        ProfileAvatarResponse avatar = avatars.upload(userId, file);
        return toResponse(profile, avatar);
    }

    @Transactional
    public OwnerProfileResponse deleteAvatar(UUID userId) {
        OwnerProfile profile = requireProfile(userId);
        avatars.delete(userId);
        return toResponse(profile, null);
    }

    private OwnerProfile requireProfile(UUID userId) {
        return profiles.findByUserId(userId).orElseThrow(OwnerProfileNotFoundException::new);
    }

    private String generateDefaultUsername() {
        for (int attempt = 0; attempt < 8; attempt++) {
            String candidate = "user_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
            if (!profiles.existsByUsername(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Could not generate a unique default username");
    }

    private static String cleanOptional(String raw, int max, boolean allowNewlines) {
        if (raw == null) {
            return null;
        }
        String value = raw.trim();
        if (value.isEmpty()) {
            return null;
        }
        if (value.length() > max) {
            throw new AuthorProfileValidationException();
        }
        for (int index = 0; index < value.length(); index++) {
            char ch = value.charAt(index);
            if (ch == '\n' || ch == '\t') {
                if (!allowNewlines) {
                    throw new AuthorProfileValidationException();
                }
                continue;
            }
            if (Character.isISOControl(ch)) {
                throw new AuthorProfileValidationException();
            }
        }
        return value;
    }

    private OwnerProfileResponse toResponse(OwnerProfile profile, ProfileAvatarResponse avatar) {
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
                profile.getUsername(),
                profile.getDisplayName(),
                profile.getBio(),
                avatar,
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
