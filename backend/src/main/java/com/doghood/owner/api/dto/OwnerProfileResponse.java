package com.doghood.owner.api.dto;

import com.doghood.common.security.UserRole;

import java.util.UUID;

public record OwnerProfileResponse(
        UUID id,
        String email,
        CitySummary city,
        String locale,
        boolean onboardingCompleted,
        UserRole role,
        boolean emailVerified
) {
}
