package com.doghood.household.api.dto;

import com.doghood.household.domain.HouseholdRole;

import java.time.Instant;
import java.util.UUID;

public record HouseholdMemberResponse(
        UUID userId,
        String email,
        HouseholdRole role,
        Instant joinedAt
) {
}
