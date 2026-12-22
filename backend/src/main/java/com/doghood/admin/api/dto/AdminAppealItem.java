package com.doghood.admin.api.dto;

import com.doghood.moderation.domain.AppealStatus;
import com.doghood.moderation.domain.ModerationTargetType;

import java.time.Instant;
import java.util.UUID;

public record AdminAppealItem(
        UUID id,
        ModerationTargetType targetType,
        UUID targetId,
        String targetTitle,
        String targetPreview,
        UUID appellantId,
        String appellantEmail,
        AppealStatus status,
        String text,
        Instant createdAt,
        Instant decidedAt,
        String decidedByEmail,
        String decisionNote
) {
}
