package com.doghood.owner.api.dto;

import java.util.List;

/** Paginated public followers/following list (visible accounts only). */
public record AuthorListPageResponse(
        List<AuthorListEntryResponse> items,
        long total,
        int limit,
        int offset
) {
}
