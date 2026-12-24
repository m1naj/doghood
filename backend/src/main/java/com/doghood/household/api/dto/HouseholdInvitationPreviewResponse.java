package com.doghood.household.api.dto;

import com.doghood.household.domain.HouseholdInvitationStatus;
import com.doghood.household.domain.HouseholdRole;

import java.time.Instant;

public record HouseholdInvitationPreviewResponse(
        String ownerEmail,
        HouseholdRole role,
        HouseholdInvitationStatus status,
        Instant expiresAt
) {
}
