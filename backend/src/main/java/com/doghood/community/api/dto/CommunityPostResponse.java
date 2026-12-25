package com.doghood.community.api.dto;

import com.doghood.common.moderation.ModerationRejectionReason;
import com.doghood.community.domain.CommunityFeedSource;
import com.doghood.community.domain.CommunityPostStatus;
import com.doghood.community.photo.api.dto.CommunityPostPhotoResponse;
import com.doghood.community.reaction.api.dto.ReactionSummaryResponse;
import com.doghood.owner.api.dto.AuthorSummaryResponse;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Public-safe post view. Author info is a public summary (username/display
 * name/avatar/trusted badge), never an account id or email. Rejection
 * reason/comment are populated only for rejected own posts.
 */
public record CommunityPostResponse(
        UUID id,
        String body,
        List<CommunityPostPhotoResponse> photos,
        AuthorSummaryResponse author,
        CommunityFeedSource feedSource,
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
