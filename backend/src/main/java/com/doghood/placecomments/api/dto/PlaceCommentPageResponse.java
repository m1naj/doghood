package com.doghood.placecomments.api.dto;

import java.util.List;

public record PlaceCommentPageResponse(
        List<PlaceCommentResponse> items,
        long total,
        int limit,
        int offset
) {
}
