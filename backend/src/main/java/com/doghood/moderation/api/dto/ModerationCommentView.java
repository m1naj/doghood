package com.doghood.moderation.api.dto;

import com.doghood.community.photo.api.dto.CommunityCommentPhotoResponse;

import java.util.List;
import java.util.UUID;

public record ModerationCommentView(
        UUID commentId,
        UUID postId,
        String postPreview,
        String body,
        List<CommunityCommentPhotoResponse> photos
) {
}
