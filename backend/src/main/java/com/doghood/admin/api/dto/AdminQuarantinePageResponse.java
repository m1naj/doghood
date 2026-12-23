package com.doghood.admin.api.dto;

import java.util.List;

public record AdminQuarantinePageResponse(
        List<AdminQuarantineItem> items,
        long total,
        int limit,
        int offset
) {
}
