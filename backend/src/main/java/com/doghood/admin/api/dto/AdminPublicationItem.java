package com.doghood.admin.api.dto;

import com.doghood.common.moderation.ModerationRejectionReason;
import com.doghood.moderation.domain.ModerationTargetType;

import java.time.Instant;
import java.util.UUID;

public record AdminPublicationItem(
        UUID id,
        ModerationTargetType type,
        String state,
        String status,
        String title,
        String preview,
        String authorEmail,
        Instant createdAt,
        Instant moderatedAt,
        Instant publishedAt,
        ModerationRejectionReason rejectionReason,
        String rejectionComment,
        Instant slaDueAt,
        boolean overdue
) {
}
