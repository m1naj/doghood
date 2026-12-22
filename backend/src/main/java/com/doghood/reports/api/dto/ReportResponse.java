package com.doghood.reports.api.dto;

import com.doghood.reports.domain.ContentReport;
import com.doghood.reports.domain.ReportReason;
import com.doghood.reports.domain.ReportStatus;
import com.doghood.reports.domain.ReportTargetType;

import java.time.Instant;
import java.util.UUID;

/** Minimal acknowledgement returned to the reporter; no reporter identity. */
public record ReportResponse(
        UUID id,
        ReportTargetType targetType,
        UUID targetId,
        ReportReason reason,
        String comment,
        ReportStatus status,
        Instant createdAt
) {
    public static ReportResponse from(ContentReport report) {
        return new ReportResponse(
                report.getId(),
                report.getTargetType(),
                report.getTargetId(),
                report.getReason(),
                report.getComment(),
                report.getStatus(),
                report.getCreatedAt()
        );
    }
}
