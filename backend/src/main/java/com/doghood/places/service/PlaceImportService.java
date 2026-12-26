package com.doghood.places.service;

import com.doghood.identity.domain.City;
import com.doghood.identity.repo.CityRepository;
import com.doghood.places.api.dto.PlaceImportRequest;
import com.doghood.places.api.dto.PlaceImportResponse;
import com.doghood.places.api.dto.PlaceSuggestionRequest;
import com.doghood.places.api.exception.InvalidPlaceImportException;
import com.doghood.places.api.exception.PlaceImportUnavailableException;
import com.doghood.places.domain.Place;
import com.doghood.places.domain.PlaceSuggestion;
import com.doghood.places.domain.PlaceSource;
import com.doghood.places.domain.PlaceVerificationStatus;
import com.doghood.places.repo.PlaceRepository;
import com.doghood.places.repo.PlaceSuggestionRepository;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * ADMIN-only import of real place candidates for the pilot launch city.
 *
 * Imports never publish anything directly: every new row becomes a PENDING
 * suggestion plus a hidden NEEDS_REVIEW place owned by the existing moderation
 * flow, attributed to the importing ADMIN. Exact duplicates (same city,
 * category, name and address, case-insensitive) are skipped. No data is
 * generated: names, addresses, coordinates and contacts come only from the
 * request body, and a malformed row rejects the whole batch atomically.
 * Approval/rejection is audited by the existing PLACE_APPROVED/PLACE_REJECTED
 * moderation actions.
 */
@Service
public class PlaceImportService {

    static final int MAX_PLACES = 100;
    static final int MAX_SOURCE_NAME = 160;
    static final int MAX_SOURCE_REFERENCE = 500;

    /**
     * Transaction-scoped advisory lock key that serializes concurrent imports so
     * the exact-duplicate check and insert cannot interleave. ASCII "PLACEIMP".
     */
    private static final long IMPORT_LOCK_KEY = 0x504C414345494D50L;

    private final PlaceRepository places;
    private final PlaceSuggestionRepository suggestions;
    private final CityRepository cities;
    private final PlaceInputValidator validator;
    private final EntityManager entityManager;

    public PlaceImportService(
            PlaceRepository places,
            PlaceSuggestionRepository suggestions,
            CityRepository cities,
            PlaceInputValidator validator,
            EntityManager entityManager
    ) {
        this.places = places;
        this.suggestions = suggestions;
        this.cities = cities;
        this.validator = validator;
        this.entityManager = entityManager;
    }

    @Transactional
    public PlaceImportResponse importPlaces(UUID adminId, PlaceImportRequest request) {
        if (adminId == null) {
            throw new IllegalArgumentException("Importing ADMIN id is required");
        }
        if (request == null) {
            throw new InvalidPlaceImportException("request body is required");
        }
        String sourceName = normalizeSourceField(
                request.sourceName(), "sourceName", MAX_SOURCE_NAME);
        String sourceReference = normalizeSourceField(
                request.sourceReference(), "sourceReference", MAX_SOURCE_REFERENCE);

        List<PlaceSuggestionRequest> rows = request.places();
        if (rows == null || rows.isEmpty() || rows.size() > MAX_PLACES) {
            throw new InvalidPlaceImportException("places must contain between 1 and 100 items");
        }
        List<NormalizedPlaceInput> validated = new ArrayList<>(rows.size());
        for (int index = 0; index < rows.size(); index++) {
            int rowNumber = index + 1;
            validated.add(validator.validate(
                    rows.get(index),
                    () -> new InvalidPlaceImportException(
                            "places row " + rowNumber + " contains invalid fields")
            ));
        }

        City city = cities.findByLaunchCityTrue()
                .orElseThrow(PlaceImportUnavailableException::new);

        // Serialize imports for the duration of the transaction (duplicate-safe).
        entityManager.createNativeQuery("SELECT pg_advisory_xact_lock(:key)")
                .setParameter("key", IMPORT_LOCK_KEY)
                .getResultList();

        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        Set<String> seenInBatch = new HashSet<>();
        List<UUID> createdSuggestionIds = new ArrayList<>();
        int skipped = 0;

        for (NormalizedPlaceInput input : validated) {
            String duplicateKey = duplicateKey(
                    input.category().getId(), input.name(), input.address());
            if (!seenInBatch.add(duplicateKey)
                    || places.existsDuplicateInCity(
                            city.getId(),
                            input.category().getId(),
                            input.name(),
                            input.address())) {
                skipped++;
                continue;
            }

            UUID placeId = UUID.randomUUID();
            Place place = new Place(
                    placeId,
                    city.getId(),
                    input.category().getId(),
                    input.name(),
                    input.address(),
                    input.lat(),
                    input.lon(),
                    input.description(),
                    input.visitingRules(),
                    input.phone(),
                    input.website(),
                    input.openingHours(),
                    PlaceSource.MODERATOR_IMPORT,
                    PlaceVerificationStatus.NEEDS_REVIEW,
                    sourceName,
                    sourceReference,
                    false,
                    null,
                    now,
                    now
            );
            places.save(place);

            PlaceSuggestion suggestion = new PlaceSuggestion(
                    UUID.randomUUID(),
                    placeId,
                    adminId,
                    now,
                    sourceName,
                    sourceReference,
                    now
            );
            suggestions.save(suggestion);
            createdSuggestionIds.add(suggestion.getId());
        }

        return new PlaceImportResponse(
                createdSuggestionIds.size(),
                skipped,
                List.copyOf(createdSuggestionIds)
        );
    }

    /**
     * Validates source attribution text without echoing it in errors.
     * Control characters (including newlines/tabs) are rejected.
     */
    static String normalizeSourceField(String raw, String fieldName, int maxLength) {
        String trimmed = raw == null ? "" : raw.trim();
        if (trimmed.isEmpty()) {
            throw new InvalidPlaceImportException(fieldName + " is required");
        }
        if (trimmed.length() > maxLength) {
            throw new InvalidPlaceImportException(
                    fieldName + " must be at most " + maxLength + " characters");
        }
        for (int index = 0; index < trimmed.length(); index++) {
            if (Character.isISOControl(trimmed.charAt(index))) {
                throw new InvalidPlaceImportException(
                        fieldName + " must not contain control characters");
            }
        }
        return trimmed;
    }

    private static String duplicateKey(UUID categoryId, String name, String address) {
        return categoryId + "|" + name.toLowerCase(Locale.ROOT) + "|" + address.toLowerCase(Locale.ROOT);
    }
}
