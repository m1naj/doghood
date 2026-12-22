package com.doghood.moderation.api.dto;

import com.doghood.moderation.domain.ModerationTargetType;

import java.time.Instant;
import java.util.UUID;

public record ModerationDecisionResponse(
        ModerationTargetType type,
        UUID id,
        String status,
        Instant decidedAt
) {
}
