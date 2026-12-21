package com.doghood.identity.api.dto;

import com.doghood.owner.api.dto.OwnerProfileResponse;

import java.time.Instant;

public record AuthResponse(
        String token,
        String tokenType,
        Instant expiresAt,
        OwnerProfileResponse profile
) {
}
