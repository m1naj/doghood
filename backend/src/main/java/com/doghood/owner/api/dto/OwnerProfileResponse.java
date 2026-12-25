package com.doghood.owner.api.dto;

import com.doghood.common.security.UserRole;
import com.doghood.identity.domain.TrustSource;

import java.util.UUID;

public record OwnerProfileResponse(
        UUID id,
        String email,
        String username,
        String displayName,
        String bio,
        ProfileAvatarResponse avatar,
        CitySummary city,
        String locale,
        boolean onboardingCompleted,
        UserRole role,
        boolean emailVerified,
        String phone,
        boolean phoneVerified,
        boolean trustedPublisher,
        TrustSource trustedSource
) {
}
