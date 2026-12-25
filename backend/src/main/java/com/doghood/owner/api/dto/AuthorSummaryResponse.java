package com.doghood.owner.api.dto;

import java.time.Instant;

/**
 * Public author identity embedded in community posts/comments. Never includes
 * account UUIDs, email, phone or trust source.
 */
public record AuthorSummaryResponse(
        String username,
        String displayName,
        String avatarUrl,
        Instant avatarUrlExpiresAt,
        boolean trustedPublisher
) {
}
