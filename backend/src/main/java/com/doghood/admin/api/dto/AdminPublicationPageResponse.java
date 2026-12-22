package com.doghood.admin.api.dto;

import java.util.List;

public record AdminPublicationPageResponse(
        List<AdminPublicationItem> items,
        long total,
        int limit,
        int offset
) {
}
