package com.doghood.household.api.dto;

import com.doghood.household.domain.HouseholdInvitationStatus;
import com.doghood.household.domain.HouseholdRole;

import java.time.Instant;
import java.util.UUID;

public record HouseholdInvitationResponse(
        UUID id,
        String email,
        HouseholdRole role,
        HouseholdInvitationStatus status,
        Instant createdAt,
        Instant expiresAt,
        Instant respondedAt
) {
}
