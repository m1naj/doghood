package com.doghood.lostpets.service;

import com.doghood.lostpets.domain.LostPetReportStatus;
import com.doghood.lostpets.domain.LostPetReportType;

import java.time.Instant;
import java.util.UUID;

/**
 * Cross-module view for the moderation queue. Contains no author identity.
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
        String cityName,
        Instant createdAt
) {
}
