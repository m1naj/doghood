package com.doghood.moderation.api.dto;

import java.util.List;

public record ModerationQueueResponse(
        List<ModerationItemResponse> items,
        long total,
        int limit,
        int offset
) {
}
