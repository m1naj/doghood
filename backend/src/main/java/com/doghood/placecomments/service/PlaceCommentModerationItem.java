package com.doghood.placecomments.service;

import java.time.Instant;
import java.util.UUID;

public record PlaceCommentModerationItem(
        UUID id,
        UUID placeId,
        String body,
        Instant createdAt
) {
}
