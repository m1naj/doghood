package com.doghood.admin.api.dto;

import java.util.List;

public record AdminUserPageResponse(
        List<AdminUserItem> items,
        long total,
        int limit,
        int offset
) {
}
