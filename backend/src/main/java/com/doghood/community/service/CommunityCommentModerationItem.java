package com.doghood.community.service;

import com.doghood.community.photo.api.dto.CommunityCommentPhotoResponse;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record CommunityCommentModerationItem(
        UUID id,
        UUID postId,
        String postPreview,
        String body,
        Instant createdAt,
        List<CommunityCommentPhotoResponse> photos
) {
}
