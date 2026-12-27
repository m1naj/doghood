package com.doghood.lostpets.service;

import com.doghood.lostpets.domain.LostPetReportStatus;
import com.doghood.lostpets.domain.LostPetReportType;
import com.doghood.pets.api.dto.DogPhotoResponse;

import java.time.Instant;
import java.util.UUID;

/**
 * Cross-module view for the moderation queue. Contains no author identity;
 * the optional photo is a short-lived signed URL only for moderators.
 */
public record LostPetModerationItem(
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
        String cityName,
        Instant createdAt,
        DogPhotoResponse photo
) {
}
