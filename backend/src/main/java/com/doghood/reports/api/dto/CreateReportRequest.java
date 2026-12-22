package com.doghood.reports.api.dto;

import com.doghood.reports.domain.ReportReason;
import com.doghood.reports.domain.ReportTargetType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record CreateReportRequest(
        @NotNull
        ReportTargetType targetType,
        @NotNull
        UUID targetId,
        @NotNull
        ReportReason reason,
        @Size(max = 500)
        String comment
) {
}
