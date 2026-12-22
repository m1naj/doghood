package com.doghood.community.api.dto;

import java.util.List;

public record CommunityPostPageResponse(
        List<CommunityPostResponse> items,
        long total,
        int limit,
        int offset
) {
}
