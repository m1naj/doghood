package com.doghood.pets.api.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Short-lived read view of the dog's profile photo. The storage key is never exposed.
 */
public record DogPhotoResponse(
        UUID id,
        String mimeType,
        long sizeBytes,
        Instant createdAt,
        String downloadUrl,
        Instant downloadUrlExpiresAt
) {
}
