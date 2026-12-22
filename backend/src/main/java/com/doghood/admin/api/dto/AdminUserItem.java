package com.doghood.admin.api.dto;

import com.doghood.common.security.UserRole;

import java.time.Instant;
import java.util.UUID;

public record AdminUserItem(
        UUID id,
        String email,
        UserRole role,
        boolean enabled,
        boolean emailVerified,
        Instant createdAt,
        Instant blockedAt,
        String blockedByEmail,
        String blockReason
) {
}
