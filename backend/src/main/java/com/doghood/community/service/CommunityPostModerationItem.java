package com.doghood.community.service;

import com.doghood.community.photo.api.dto.CommunityPostPhotoResponse;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Cross-module view for the moderation queue. Contains no author identity;
 * photos are exposed only as short-lived signed preview URLs.
 */
public record CommunityPostModerationItem(
        UUID id,
        String body,
        String cityName,
        Instant createdAt,
        List<CommunityPostPhotoResponse> photos
) {
}
