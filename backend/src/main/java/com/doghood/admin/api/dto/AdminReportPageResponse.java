package com.doghood.admin.api.dto;

import java.util.List;

public record AdminReportPageResponse(
        List<AdminReportItem> items,
        long total,
        int limit,
        int offset
) {
}
