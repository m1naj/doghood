package com.doghood.places.api.dto;

import com.doghood.places.domain.PlaceSource;
import com.doghood.places.domain.PlaceVerificationStatus;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record PlaceDetailResponse(
        UUID id,
        PlaceCategoryResponse category,
        String name,
        String address,
        double lat,
        double lon,
        String description,
        String visitingRules,
        String phone,
        String website,
        String openingHours,
        PlaceSource source,
        String sourceReference,
        String sourceName,
        PlaceVerificationStatus verificationStatus,
        boolean demo,
        Instant lastVerifiedAt,
        List<PlaceAttributeResponse> attributes,
        Instant createdAt,
        Instant updatedAt
) {
}
