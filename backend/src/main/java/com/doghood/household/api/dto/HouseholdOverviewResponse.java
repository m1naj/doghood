package com.doghood.household.api.dto;

import java.util.List;

public record HouseholdOverviewResponse(
        List<HouseholdMemberResponse> members,
        List<HouseholdInvitationResponse> invitations,
        List<SharedHouseholdResponse> sharedWithMe
) {
}
