package com.doghood.moderation.api.dto;

import com.doghood.moderation.domain.AppealStatus;
import com.doghood.moderation.domain.ModerationAppeal;
import com.doghood.moderation.domain.ModerationTargetType;

import java.time.Instant;
import java.util.UUID;

/** Author-visible appeal state; does not expose internal admin identifiers. */
public record AppealResponse(
        UUID id,
        ModerationTargetType targetType,
        UUID targetId,
        AppealStatus status,
        String text,
        Instant createdAt,
        Instant decidedAt,
        String decisionNote
) {
    public static AppealResponse from(ModerationAppeal appeal) {
        return new AppealResponse(
                appeal.getId(),
                appeal.getTargetType(),
                appeal.getTargetId(),
                appeal.getStatus(),
                appeal.getText(),
                appeal.getCreatedAt(),
                appeal.getDecidedAt(),
                appeal.getDecisionNote()
        );
    }
}
