package com.doghood.owner.api.dto;

import java.util.UUID;

public record OwnerProfileResponse(
        UUID id,
        String email,
        CitySummary city,
        String locale,
        boolean onboardingCompleted
) {
}
