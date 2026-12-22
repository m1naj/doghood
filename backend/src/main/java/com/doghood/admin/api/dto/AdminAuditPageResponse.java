package com.doghood.admin.api.dto;

import java.util.List;

public record AdminAuditPageResponse(
        List<AdminAuditItem> items,
        long total,
        int limit,
        int offset
) {
}
