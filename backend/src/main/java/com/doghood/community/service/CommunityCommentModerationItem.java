package com.doghood.community.service;

import java.time.Instant;
import java.util.UUID;

public record CommunityCommentModerationItem(
        UUID id,
        UUID postId,
        String postPreview,
        String body,
        Instant createdAt
) {
}
