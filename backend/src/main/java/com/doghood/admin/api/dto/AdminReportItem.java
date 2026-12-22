package com.doghood.admin.api.dto;

import com.doghood.reports.domain.ReportReason;
import com.doghood.reports.domain.ReportStatus;
import com.doghood.reports.domain.ReportTargetType;

import java.time.Instant;
import java.util.UUID;

public record AdminReportItem(
        UUID id,
        ReportTargetType targetType,
        UUID targetId,
        String targetTitle,
        String targetPreview,
        String targetAuthorEmail,
        UUID reporterId,
        String reporterEmail,
        ReportReason reason,
        String comment,
        ReportStatus status,
        Instant createdAt,
        Instant resolvedAt,
        String resolvedByEmail,
        String resolutionNote
) {
}
