package com.doghood.moderation.api.dto;

import java.util.UUID;

public record ModerationPlaceCommentView(
        UUID commentId,
        UUID placeId,
        String placeName,
        String body
) {
}
