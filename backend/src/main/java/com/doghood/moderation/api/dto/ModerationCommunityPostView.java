package com.doghood.moderation.api.dto;

import java.util.UUID;

public record ModerationCommunityPostView(
        UUID postId,
        String body,
        String cityName
) {
}
