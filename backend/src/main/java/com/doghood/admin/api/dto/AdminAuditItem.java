package com.doghood.admin.api.dto;

import com.doghood.common.security.UserRole;
import com.doghood.moderation.domain.ModerationActionType;
import com.doghood.moderation.domain.ModerationTargetType;

import java.time.Instant;
import java.util.UUID;

public record AdminAuditItem(
        UUID id,
        UUID actorId,
        String actorEmail,
        UserRole actorRole,
        ModerationActionType action,
        ModerationTargetType targetType,
        UUID targetId,
        String targetEmail,
        String details,
        Instant createdAt
) {
}
