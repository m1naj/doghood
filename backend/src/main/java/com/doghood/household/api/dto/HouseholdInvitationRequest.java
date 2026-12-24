package com.doghood.household.api.dto;

import com.doghood.household.domain.HouseholdRole;

public record HouseholdInvitationRequest(
        String email,
        HouseholdRole role
) {
}
