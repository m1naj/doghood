package com.doghood.community.photo.api.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Public-safe comment photo view. Only a short-lived signed URL is exposed;
 * the storage key never leaves the storage boundary.
 */
public record CommunityCommentPhotoResponse(
        UUID id,
        String mimeType,
        long sizeBytes,
        Instant createdAt,
        String downloadUrl,
        Instant downloadUrlExpiresAt
) {
}
