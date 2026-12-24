package com.doghood.places.service;

import com.doghood.common.moderation.AppealTargetInfo;
import com.doghood.common.moderation.ModerationRejectionReason;
import com.doghood.identity.domain.City;
import com.doghood.identity.service.PublisherTrustService;
import com.doghood.moderation.domain.ModerationTargetType;
import com.doghood.notifications.service.NotificationService;
import com.doghood.owner.domain.OwnerProfile;
import com.doghood.owner.repo.OwnerProfileRepository;
import com.doghood.platform.ratelimit.RateLimitRule;
import com.doghood.platform.ratelimit.RateLimitService;
import com.doghood.places.api.dto.PlaceCategoryResponse;
import com.doghood.places.api.dto.PlaceSuggestionRequest;
import com.doghood.places.api.dto.PlaceSuggestionResponse;
import com.doghood.places.api.exception.InvalidPlaceSuggestionException;
import com.doghood.places.api.exception.PlaceSuggestionConflictException;
import com.doghood.places.api.exception.PlaceSuggestionContextException;
import com.doghood.places.api.exception.PlaceSuggestionNotFoundException;
import com.doghood.places.domain.Place;
import com.doghood.places.domain.PlaceCategory;
import com.doghood.places.domain.PlaceSuggestion;
import com.doghood.places.domain.PlaceSuggestionStatus;
import com.doghood.places.domain.PlaceSource;
import com.doghood.places.domain.PlaceVerificationStatus;
import com.doghood.places.repo.PlaceCategoryRepository;
import com.doghood.places.repo.PlaceRepository;
import com.doghood.places.repo.PlaceSuggestionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class PlaceSuggestionService {

    private static final Pattern WEBSITE = Pattern.compile("^https?://\\S+$");

    private final PlaceSuggestionRepository suggestions;
    private final PlaceRepository places;
    private final PlaceCategoryRepository categories;
    private final OwnerProfileRepository profiles;
    private final RateLimitService rateLimits;
    private final NotificationService notifications;
    private final PublisherTrustService trust;

    public PlaceSuggestionService(
            PlaceSuggestionRepository suggestions,
            PlaceRepository places,
            PlaceCategoryRepository categories,
            OwnerProfileRepository profiles,
            RateLimitService rateLimits,
            NotificationService notifications,
            PublisherTrustService trust
    ) {
        this.suggestions = suggestions;
        this.places = places;
        this.categories = categories;
        this.profiles = profiles;
        this.rateLimits = rateLimits;
        this.notifications = notifications;
        this.trust = trust;
    }

    @Transactional
    public PlaceSuggestionResponse create(UUID userId, PlaceSuggestionRequest request) {
        rateLimits.enforce(RateLimitRule.PLACE_SUGGESTION_USER, "user", userId.toString());
        OwnerProfile profile = profiles.findByUserId(userId)
                .filter(OwnerProfile::isOnboardingCompleted)
                .filter(candidate -> candidate.getCity() != null)
                .orElseThrow(PlaceSuggestionContextException::new);
        City city = profile.getCity();

        String categorySlug = request.categorySlug() == null
                ? ""
                : request.categorySlug().trim().toLowerCase(Locale.ROOT);
        PlaceCategory category = categories.findBySlug(categorySlug)
                .orElseThrow(InvalidPlaceSuggestionException::new);

        String name = normalizedRequired(request.name());
        String address = normalizedRequired(request.address());
        if (name.length() < 2 || name.length() > 160 || address.length() < 2 || address.length() > 240) {
            throw new InvalidPlaceSuggestionException();
        }
        double lat = request.lat();
        double lon = request.lon();
        if (!Double.isFinite(lat) || !Double.isFinite(lon)) {
            throw new InvalidPlaceSuggestionException();
        }
        String description = trimToNull(request.description());
        String visitingRules = trimToNull(request.visitingRules());
        String phone = trimToNull(request.phone());
        String website = trimToNull(request.website());
        String openingHours = trimToNull(request.openingHours());
        if (website != null && !WEBSITE.matcher(website).matches()) {
            throw new InvalidPlaceSuggestionException();
        }

        Instant now = Instant.now();
        boolean trusted = trust.isTrusted(userId);
        UUID placeId = UUID.randomUUID();
        Place place = new Place(
                placeId,
                city.getId(),
                category.getId(),
                name,
                address,
                lat,
                lon,
                description,
                visitingRules,
                phone,
                website,
                openingHours,
                PlaceSource.USER_SUGGESTION,
                trusted ? PlaceVerificationStatus.USER_SUBMITTED : PlaceVerificationStatus.NEEDS_REVIEW,
                false,
                null,
                now,
                now
        );
        places.save(place);

        PlaceSuggestion suggestion = new PlaceSuggestion(UUID.randomUUID(), placeId, userId, now);
        if (trusted) {
            suggestion.publishByTrusted(now);
        }
        suggestions.save(suggestion);
        return toResponse(suggestion, place, category);
    }

    @Transactional(readOnly = true)
    public List<PlaceSuggestionResponse> listMine(UUID userId) {
        List<PlaceSuggestion> mine = suggestions.findAllBySuggestedByOrderByCreatedAtDescIdDesc(userId);
        if (mine.isEmpty()) {
            return List.of();
        }
        Map<UUID, Place> placeById = places.findAllById(
                        mine.stream().map(PlaceSuggestion::getPlaceId).toList())
                .stream()
                .collect(Collectors.toMap(Place::getId, Function.identity()));
        Map<UUID, PlaceCategory> categoryById = categories.findAll().stream()
                .collect(Collectors.toMap(PlaceCategory::getId, Function.identity()));
        return mine.stream()
                .map(suggestion -> {
                    Place place = placeById.get(suggestion.getPlaceId());
                    if (place == null) {
                        return null;
                    }
                    PlaceCategory category = categoryById.get(place.getCategoryId());
                    if (category == null) {
                        return null;
                    }
                    return toResponse(suggestion, place, category);
                })
                .filter(Objects::nonNull)
                .toList();
    }

    @Transactional
    public Instant approve(UUID suggestionId, UUID moderatorId) {
        return decide(suggestionId, moderatorId, true, null, null);
    }

    @Transactional
    public Instant reject(
            UUID suggestionId,
            UUID moderatorId,
            ModerationRejectionReason reason,
            String comment
    ) {
        if (reason == null) {
            throw new InvalidPlaceSuggestionException();
        }
        return decide(suggestionId, moderatorId, false, reason, comment);
    }

    @Transactional
    public void overturnRejection(UUID suggestionId, UUID adminId, Instant at) {
        if (adminId == null || at == null) {
            throw new IllegalArgumentException("Admin and decision time are required");
        }
        PlaceSuggestion suggestion = suggestions.findForUpdate(suggestionId)
                .orElseThrow(PlaceSuggestionNotFoundException::new);
        if (suggestion.getStatus() != PlaceSuggestionStatus.REJECTED) {
            throw new PlaceSuggestionConflictException();
        }
        Place place = places.findById(suggestion.getPlaceId())
                .orElseThrow(PlaceSuggestionNotFoundException::new);
        if (place.getVerificationStatus() != PlaceVerificationStatus.REJECTED) {
            throw new PlaceSuggestionConflictException();
        }
        suggestion.approveOnAppeal(adminId, at);
        place.markModeratorVerifiedOnAppeal(at);
    }

    @Transactional(readOnly = true)
    public java.util.Optional<AppealTargetInfo> getAppealTarget(UUID suggestionId) {
        return suggestions.findById(suggestionId)
                .map(suggestion -> new AppealTargetInfo(
                        suggestion.getId(),
                        suggestion.getSuggestedBy(),
                        suggestion.getStatus() == PlaceSuggestionStatus.REJECTED,
                        suggestion.getModeratedAt()
                ));
    }

    @Transactional(readOnly = true)
    public Map<UUID, PlaceSuggestionModerationItem> getModerationItems(Collection<UUID> suggestionIds) {
        if (suggestionIds.isEmpty()) {
            return Map.of();
        }
        List<PlaceSuggestion> found = suggestions.findAllById(suggestionIds);
        if (found.isEmpty()) {
            return Map.of();
        }
        Map<UUID, Place> placeById = places.findAllById(
                        found.stream().map(PlaceSuggestion::getPlaceId).toList())
                .stream()
                .collect(Collectors.toMap(Place::getId, Function.identity()));
        Map<UUID, PlaceCategory> categoryById = categories.findAll().stream()
                .collect(Collectors.toMap(PlaceCategory::getId, Function.identity()));

        Map<UUID, PlaceSuggestionModerationItem> result = new HashMap<>();
        for (PlaceSuggestion suggestion : found) {
            Place place = placeById.get(suggestion.getPlaceId());
            if (place == null) {
                continue;
            }
            PlaceCategory category = categoryById.get(place.getCategoryId());
            if (category == null) {
                continue;
            }
            result.put(suggestion.getId(), new PlaceSuggestionModerationItem(
                    suggestion.getId(),
                    suggestion.getCreatedAt(),
                    place.getId(),
                    PlaceCategoryResponse.from(category),
                    place.getName(),
                    place.getAddress(),
                    place.getLat(),
                    place.getLon(),
                    place.getDescription(),
                    place.getVisitingRules(),
                    place.getPhone(),
                    place.getWebsite(),
                    place.getOpeningHours()
            ));
        }
        return result;
    }

    private Instant decide(
            UUID suggestionId,
            UUID moderatorId,
            boolean approve,
            ModerationRejectionReason reason,
            String comment
    ) {
        PlaceSuggestion suggestion = suggestions.findForUpdate(suggestionId)
                .orElseThrow(PlaceSuggestionNotFoundException::new);
        if (suggestion.getStatus() != PlaceSuggestionStatus.PENDING) {
            throw new PlaceSuggestionConflictException();
        }
        Place place = places.findById(suggestion.getPlaceId())
                .orElseThrow(PlaceSuggestionNotFoundException::new);
        if (place.getVerificationStatus() != PlaceVerificationStatus.NEEDS_REVIEW) {
            throw new PlaceSuggestionConflictException();
        }

        Instant at = Instant.now().truncatedTo(ChronoUnit.MICROS);
        if (approve) {
            suggestion.approve(moderatorId, at);
            place.markModeratorVerified(at);
            notifications.notifyModerationApproved(
                    suggestion.getSuggestedBy(),
                    ModerationTargetType.PLACE_SUGGESTION,
                    suggestion.getId(),
                    "/places/" + place.getId()
            );
        } else {
            suggestion.reject(moderatorId, at, reason, comment);
            place.rejectSubmission(at);
            notifications.notifyModerationRejected(
                    suggestion.getSuggestedBy(),
                    ModerationTargetType.PLACE_SUGGESTION,
                    suggestion.getId(),
                    reason,
                    comment,
                    "/places/suggest"
            );
        }
        return at;
    }

    private static PlaceSuggestionResponse toResponse(
            PlaceSuggestion suggestion,
            Place place,
            PlaceCategory category
    ) {
        return new PlaceSuggestionResponse(
                suggestion.getId(),
                suggestion.getPlaceId(),
                suggestion.getStatus(),
                place.getName(),
                PlaceCategoryResponse.from(category),
                place.getAddress(),
                place.getLat(),
                place.getLon(),
                suggestion.getCreatedAt(),
                suggestion.getUpdatedAt(),
                suggestion.getModeratedAt(),
                suggestion.getRejectionReason(),
                suggestion.getRejectionComment()
        );
    }

    private static String normalizedRequired(String value) {
        String trimmed = value == null ? "" : value.trim();
        if (trimmed.isEmpty()) {
            throw new InvalidPlaceSuggestionException();
        }
        return trimmed;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
