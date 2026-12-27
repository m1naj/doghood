package com.doghood.lostpets.api.dto;

import com.doghood.common.moderation.ModerationRejectionReason;
import com.doghood.lostpets.domain.LostPetReportStatus;
import com.doghood.lostpets.domain.LostPetReportType;
import com.doghood.owner.api.dto.AuthorSummaryResponse;
import com.doghood.pets.api.dto.DogPhotoResponse;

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
        Instant eventAt,
        String contact,
        UUID cityId,
        String cityName,
        LostPetDogPreview dog,
        DogPhotoResponse photo,
        AuthorSummaryResponse author,
        Instant createdAt,
        Instant updatedAt,
        Instant publishedAt,
        Instant expiresAt,
        Instant closedAt,
        Instant extendedAt,
        Instant moderatedAt,
        ModerationRejectionReason rejectionReason,
        String rejectionComment,
        boolean autoPublished
) {
}
