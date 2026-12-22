package com.doghood.lostpets.api.dto;

import com.doghood.common.moderation.ModerationRejectionReason;
import com.doghood.lostpets.domain.LostPetReportStatus;
import com.doghood.lostpets.domain.LostPetReportType;

import java.time.Instant;
import java.util.UUID;

/**
 * Public-safe report view. Never includes the author id, email or exact
 * coordinates. Coordinates are coarse (two decimal places, roughly 1 km).
 * Rejection reason/comment are populated only for rejected own reports.
 */
public record LostPetReportResponse(
        UUID id,
        LostPetReportType reportType,
        LostPetReportStatus status,
        String petName,
        String description,
        String approximateArea,
        Double approxLat,
        Double approxLon,
        UUID cityId,
        String cityName,
        LostPetDogPreview dog,
        Instant createdAt,
        Instant updatedAt,
        Instant publishedAt,
        Instant expiresAt,
        Instant closedAt,
        Instant moderatedAt,
        ModerationRejectionReason rejectionReason,
        String rejectionComment
) {
}
