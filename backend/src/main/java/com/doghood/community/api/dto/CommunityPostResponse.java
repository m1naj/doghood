package com.doghood.community.api.dto;

import com.doghood.common.moderation.ModerationRejectionReason;
import com.doghood.community.domain.CommunityPostStatus;
import com.doghood.community.photo.api.dto.CommunityPostPhotoResponse;
import com.doghood.community.reaction.api.dto.ReactionSummaryResponse;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Public-safe post view. Never includes the author id, email or a display name
 * (no display name exists in the owner profile yet). Rejection reason/comment
 * are populated only for rejected own posts.
 */
public record CommunityPostResponse(
        UUID id,
        String body,
        List<CommunityPostPhotoResponse> photos,
        UUID cityId,
        String cityName,
        CommunityPostStatus status,
        Instant createdAt,
        Instant updatedAt,
        Instant publishedAt,
        Instant moderatedAt,
        ModerationRejectionReason rejectionReason,
        String rejectionComment,
        ReactionSummaryResponse reactions
) {
}
