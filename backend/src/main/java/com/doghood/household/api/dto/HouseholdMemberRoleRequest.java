package com.doghood.household.api.dto;

import com.doghood.household.domain.HouseholdRole;

public record HouseholdMemberRoleRequest(
        HouseholdRole role
) {
}
