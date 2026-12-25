package com.doghood.moderation.api.dto;

import com.doghood.community.photo.api.dto.CommunityPostPhotoResponse;

import java.util.List;
import java.util.UUID;

public record ModerationCommunityPostView(
        UUID postId,
        String body,
        String cityName,
        List<CommunityPostPhotoResponse> photos
) {
}
