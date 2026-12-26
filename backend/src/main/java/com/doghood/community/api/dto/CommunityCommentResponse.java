package com.doghood.community.api.dto;

import com.doghood.common.moderation.ModerationRejectionReason;
import com.doghood.community.domain.CommunityCommentStatus;
import com.doghood.community.photo.api.dto.CommunityCommentPhotoResponse;
import com.doghood.community.reaction.api.dto.ReactionSummaryResponse;
import com.doghood.owner.api.dto.AuthorSummaryResponse;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Public-safe comment view. Author info is a public summary (username/display
 * name/avatar/trusted badge), never an account id or email. Rejection
 * reason/comment are populated only for rejected own comments.
 */
public record CommunityCommentResponse(
        UUID id,
        UUID postId,
        String body,
        List<CommunityCommentPhotoResponse> photos,
        AuthorSummaryResponse author,
        CommunityCommentStatus status,
        Instant createdAt,
        Instant updatedAt,
        Instant publishedAt,
        Instant moderatedAt,
        ModerationRejectionReason rejectionReason,
        String rejectionComment,
        boolean autoPublished,
        ReactionSummaryResponse reactions
) {
}
