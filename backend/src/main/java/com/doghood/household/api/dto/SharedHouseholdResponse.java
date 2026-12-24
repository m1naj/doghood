package com.doghood.household.api.dto;

import com.doghood.household.domain.HouseholdRole;

import java.time.Instant;
import java.util.UUID;

public record SharedHouseholdResponse(
        UUID ownerId,
        String ownerEmail,
        HouseholdRole role,
        Instant joinedAt
) {
}
