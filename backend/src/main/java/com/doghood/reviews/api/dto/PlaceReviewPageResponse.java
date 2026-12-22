package com.doghood.reviews.api.dto;

import java.util.List;

public record PlaceReviewPageResponse(
        List<PlaceReviewResponse> items,
        long total,
        Double averageRating,
        int limit,
        int offset
) {
}
