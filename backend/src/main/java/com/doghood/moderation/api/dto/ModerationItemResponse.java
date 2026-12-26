package com.doghood.moderation.api.dto;

import com.doghood.moderation.domain.ModerationTargetType;

import java.time.Instant;
import java.util.UUID;

public record ModerationItemResponse(
        ModerationTargetType type,
        UUID id,
        Instant createdAt,
        ModerationPlaceView place,
        ModerationReviewView review,
        ModerationLostPetView lostPet,
        ModerationCommunityPostView communityPost,
        ModerationCommentView communityComment,
        ModerationPlaceCommentView placeComment,
        ModerationPlacePhotoView placePhoto,
        Instant slaDueAt,
        boolean overdue
) {
}
