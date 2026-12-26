package com.doghood.places.service;

import com.doghood.common.api.ApiException;
import com.doghood.places.api.dto.PlaceSuggestionRequest;
import com.doghood.places.domain.PlaceCategory;
import com.doghood.places.repo.PlaceCategoryRepository;
import org.springframework.stereotype.Service;

import java.util.Locale;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * Single validation path for place card input. User suggestions and the ADMIN
 * import both go through these rules so imported rows cannot bypass them.
 */
@Service
public class PlaceInputValidator {

    private static final Pattern WEBSITE = Pattern.compile("^https?://\\S+$");

    private final PlaceCategoryRepository categories;

    public PlaceInputValidator(PlaceCategoryRepository categories) {
        this.categories = categories;
    }

    public NormalizedPlaceInput validate(
            PlaceSuggestionRequest request,
            Supplier<? extends ApiException> onInvalid
    ) {
        if (request == null) {
            throw onInvalid.get();
        }
        String categorySlug = request.categorySlug() == null
                ? ""
                : request.categorySlug().trim().toLowerCase(Locale.ROOT);
        if (categorySlug.isEmpty() || categorySlug.length() > 32) {
            throw onInvalid.get();
        }
        PlaceCategory category = categories.findBySlug(categorySlug)
                .orElseThrow(onInvalid);

        String name = required(request.name(), 2, 160, onInvalid);
        String address = required(request.address(), 2, 240, onInvalid);
        Double latValue = request.lat();
        Double lonValue = request.lon();
        if (latValue == null || lonValue == null
                || !Double.isFinite(latValue) || !Double.isFinite(lonValue)
                || latValue < -90.0 || latValue > 90.0
                || lonValue < -180.0 || lonValue > 180.0) {
            throw onInvalid.get();
        }
        String description = optional(request.description(), 2000, onInvalid);
        String visitingRules = optional(request.visitingRules(), 2000, onInvalid);
        String phone = optional(request.phone(), 40, onInvalid);
        String website = optional(request.website(), 300, onInvalid);
        if (website != null && !WEBSITE.matcher(website).matches()) {
            throw onInvalid.get();
        }
        String openingHours = optional(request.openingHours(), 240, onInvalid);

        return new NormalizedPlaceInput(
                category,
                name,
                address,
                latValue,
                lonValue,
                description,
                visitingRules,
                phone,
                website,
                openingHours
        );
    }

    private static String required(
            String raw,
            int min,
            int max,
            Supplier<? extends ApiException> onInvalid
    ) {
        String trimmed = raw == null ? "" : raw.trim();
        if (trimmed.length() < min || trimmed.length() > max) {
            throw onInvalid.get();
        }
        return trimmed;
    }

    private static String optional(
            String raw,
            int max,
            Supplier<? extends ApiException> onInvalid
    ) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > max) {
            throw onInvalid.get();
        }
        return trimmed;
    }
}
