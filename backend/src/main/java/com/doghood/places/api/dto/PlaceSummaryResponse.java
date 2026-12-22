package com.doghood.places.api.dto;

import com.doghood.places.domain.PlaceVerificationStatus;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record PlaceSummaryResponse(
        UUID id,
        PlaceCategoryResponse category,
        String name,
        String address,
        double lat,
        double lon,
        int distanceMeters,
        PlaceVerificationStatus verificationStatus,
        boolean demo,
        Instant lastVerifiedAt,
        List<PlaceAttributeResponse> attributes
) {
}
