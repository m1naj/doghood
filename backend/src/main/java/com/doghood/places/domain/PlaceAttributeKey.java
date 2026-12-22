package com.doghood.places.domain;

import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Controlled vocabulary for dog-friendly place attributes. A missing attribute
 * means the fact is unknown; callers must not invent a default value.
 */
public enum PlaceAttributeKey {
    DOGS_ALLOWED(Set.of("YES", "NO")),
    OFF_LEASH(Set.of("ALLOWED", "NOT_ALLOWED", "DESIGNATED_AREA")),
    WATER_BOWL(Set.of("YES", "NO")),
    TERRACE_ALLOWED(Set.of("YES", "NO")),
    ENTRY_FEE(Set.of("FREE", "PAID")),
    APPOINTMENT_REQUIRED(Set.of("YES", "NO")),
    MUZZLE_REQUIRED(Set.of("YES", "NO"));

    private final Set<String> allowedValues;

    PlaceAttributeKey(Set<String> allowedValues) {
        this.allowedValues = allowedValues;
    }

    public boolean allows(String value) {
        return value != null && allowedValues.contains(value);
    }

    public static Optional<PlaceAttributeKey> from(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(valueOf(raw.trim().toUpperCase(Locale.ROOT)));
        } catch (IllegalArgumentException exception) {
            return Optional.empty();
        }
    }
}
