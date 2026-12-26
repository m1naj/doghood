package com.doghood.placephotos.api.dto;

import com.doghood.common.moderation.ModerationRejectionReason;
import com.doghood.placephotos.domain.PlacePhotoStatus;

import java.time.Instant;
import java.util.UUID;

/** Public-safe place photo view: signed URL and metadata only. */
public record PlacePhotoResponse(
        UUID id,
        UUID placeId,
        String mimeType,
        long sizeBytes,
        String downloadUrl,
        Instant downloadUrlExpiresAt,
        PlacePhotoStatus moderationStatus,
        Instant createdAt,
        Instant updatedAt,
        Instant publishedAt,
        Instant moderatedAt,
        ModerationRejectionReason rejectionReason,
        String rejectionComment
) {
}
