package com.doghood.places.service;

import com.doghood.places.api.exception.InvalidPlaceFilterException;
import com.doghood.places.domain.PlaceAttributeKey;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Validated nearby-search input. Raw query parameters are parsed here so every
 * malformed filter results in the same unified {@code invalid_filter} error and
 * rejected values are never echoed back to the client.
 */
public record PlaceSearchCriteria(
        double lat,
        double lon,
        double radiusMeters,
        String categorySlug,
        String query,
        List<AttributeFilter> attributes,
        boolean onlyVerified,
        int limit,
        int offset
) {

    public static final double DEFAULT_RADIUS_METERS = 5_000;
    public static final double MIN_RADIUS_METERS = 100;
    public static final double MAX_RADIUS_METERS = 50_000;
    public static final int DEFAULT_LIMIT = 20;
    public static final int MAX_LIMIT = 50;
    public static final int MAX_OFFSET = 10_000;
    public static final int MIN_QUERY_LENGTH = 2;
    public static final int MAX_QUERY_LENGTH = 100;

    private static final Pattern CATEGORY_SLUG = Pattern.compile("[a-z_]{1,32}");

    public record AttributeFilter(PlaceAttributeKey key, String value) {
        public String asQueryValue() {
            return key.name() + ":" + value;
        }
    }

    public static PlaceSearchCriteria from(
            String latRaw,
            String lonRaw,
            String radiusRaw,
            String categoryRaw,
            String queryRaw,
            List<String> attributeRaw,
            String onlyVerifiedRaw,
            String limitRaw,
            String offsetRaw
    ) {
        double lat = requiredDouble(latRaw, -90, 90);
        double lon = requiredDouble(lonRaw, -180, 180);
        double radius = optionalDouble(radiusRaw, DEFAULT_RADIUS_METERS, MIN_RADIUS_METERS, MAX_RADIUS_METERS);
        int limit = (int) optionalWholeNumber(limitRaw, DEFAULT_LIMIT, 1, MAX_LIMIT);
        int offset = (int) optionalWholeNumber(offsetRaw, 0, 0, MAX_OFFSET);
        boolean onlyVerified = optionalBoolean(onlyVerifiedRaw);
        String category = normalizeCategory(categoryRaw);
        String query = normalizeQuery(queryRaw);
        List<AttributeFilter> attributes = parseAttributes(attributeRaw);

        return new PlaceSearchCriteria(
                lat,
                lon,
                radius,
                category,
                query,
                attributes,
                onlyVerified,
                limit,
                offset
        );
    }

    private static double requiredDouble(String raw, double min, double max) {
        if (raw == null || raw.isBlank()) {
            throw new InvalidPlaceFilterException();
        }
        return parseDouble(raw, min, max);
    }

    private static double optionalDouble(String raw, double defaultValue, double min, double max) {
        if (raw == null || raw.isBlank()) {
            return defaultValue;
        }
        return parseDouble(raw, min, max);
    }

    private static double parseDouble(String raw, double min, double max) {
        double value;
        try {
            value = Double.parseDouble(raw.trim());
        } catch (NumberFormatException exception) {
            throw new InvalidPlaceFilterException();
        }
        if (!Double.isFinite(value) || value < min || value > max) {
            throw new InvalidPlaceFilterException();
        }
        return value;
    }

    private static long optionalWholeNumber(String raw, long defaultValue, long min, long max) {
        if (raw == null || raw.isBlank()) {
            return defaultValue;
        }
        long value;
        try {
            value = Long.parseLong(raw.trim());
        } catch (NumberFormatException exception) {
            throw new InvalidPlaceFilterException();
        }
        if (value < min || value > max) {
            throw new InvalidPlaceFilterException();
        }
        return value;
    }

    private static boolean optionalBoolean(String raw) {
        if (raw == null || raw.isBlank()) {
            return false;
        }
        if ("true".equalsIgnoreCase(raw.trim())) {
            return true;
        }
        if ("false".equalsIgnoreCase(raw.trim())) {
            return false;
        }
        throw new InvalidPlaceFilterException();
    }

    private static String normalizeCategory(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String slug = raw.trim().toLowerCase(Locale.ROOT);
        if (!CATEGORY_SLUG.matcher(slug).matches()) {
            throw new InvalidPlaceFilterException();
        }
        return slug;
    }

    private static String normalizeQuery(String raw) {
        if (raw == null) {
            return null;
        }
        String query = raw.trim();
        if (query.isEmpty()) {
            return null;
        }
        if (query.length() < MIN_QUERY_LENGTH || query.length() > MAX_QUERY_LENGTH) {
            throw new InvalidPlaceFilterException();
        }
        return query;
    }

    private static List<AttributeFilter> parseAttributes(List<String> rawList) {
        if (rawList == null || rawList.isEmpty()) {
            return List.of();
        }
        List<AttributeFilter> filters = new ArrayList<>();
        Set<PlaceAttributeKey> seen = EnumSet.noneOf(PlaceAttributeKey.class);
        for (String raw : rawList) {
            if (raw == null) {
                throw new InvalidPlaceFilterException();
            }
            String item = raw.trim();
            int separator = item.indexOf(':');
            if (separator <= 0 || separator == item.length() - 1
                    || item.indexOf(':', separator + 1) != -1) {
                throw new InvalidPlaceFilterException();
            }
            PlaceAttributeKey key = PlaceAttributeKey.from(item.substring(0, separator))
                    .orElseThrow(InvalidPlaceFilterException::new);
            String value = item.substring(separator + 1).trim().toUpperCase(Locale.ROOT);
            if (!key.allows(value) || !seen.add(key)) {
                throw new InvalidPlaceFilterException();
            }
            filters.add(new AttributeFilter(key, value));
        }
        return List.copyOf(filters);
    }
}
