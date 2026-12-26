package com.doghood.admin.api.dto;

import com.doghood.filesecurity.domain.QuarantineStatus;

import java.time.Instant;
import java.util.UUID;

/**
 * Admin-visible quarantine metadata. Deliberately omits the storage key and any
 * download URL: quarantined objects are never served.
 */
public record AdminQuarantineItem(
        UUID id,
        UUID ownerId,
        String ownerEmail,
        UUID dogId,
        UUID lostPetReportId,
        UUID communityPostId,
        UUID avatarUserId,
        UUID communityCommentId,
        UUID placeId,
        String mimeType,
        long sizeBytes,
        String signature,
        QuarantineStatus status,
        Instant createdAt,
        Instant purgedAt,
        String purgedByEmail
) {
}
