package com.doghood.moderation.api.dto;

import java.util.UUID;

public record ModerationCommentView(
        UUID commentId,
        UUID postId,
        String postPreview,
        String body
) {
}
