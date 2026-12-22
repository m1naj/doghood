package com.doghood.community.service;

import java.time.Instant;
import java.util.UUID;

/**
 * Cross-module view for the moderation queue. Contains no author identity.
 */
public record CommunityPostModerationItem(
        UUID id,
        String body,
        String cityName,
        Instant createdAt
) {
}
