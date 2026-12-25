package com.doghood.owner.api.dto;

import java.time.Instant;

/**
 * Short-lived signed view of a profile avatar. The storage key is never exposed.
 */
public record ProfileAvatarResponse(
        String mimeType,
        long sizeBytes,
        Instant createdAt,
        String downloadUrl,
        Instant downloadUrlExpiresAt
) {
}
