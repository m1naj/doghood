package com.doghood.reports.api.dto;

import com.doghood.reports.domain.ReportStatus;

import java.time.Instant;
import java.util.UUID;

public record ReportDecisionResponse(
        UUID id,
        ReportStatus status,
        Instant resolvedAt
) {
}
