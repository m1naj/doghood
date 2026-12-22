package com.doghood.admin.api.dto;

import java.util.List;

public record AdminAppealPageResponse(
        List<AdminAppealItem> items,
        long total,
        int limit,
        int offset
) {
}
