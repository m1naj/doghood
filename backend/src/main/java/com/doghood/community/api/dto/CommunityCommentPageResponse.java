package com.doghood.community.api.dto;

import java.util.List;

public record CommunityCommentPageResponse(
        List<CommunityCommentResponse> items,
        long total,
        int limit,
        int offset
) {
}
