package com.doghood.community.domain;

import com.doghood.common.moderation.ModerationRejectionReason;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "community_comments")
public class CommunityComment {

    @Id
    private UUID id;

    @Column(name = "post_id", nullable = false, updatable = false)
    private UUID postId;

    @Column(name = "author_id", nullable = false, updatable = false)
    private UUID authorId;

    @Column(nullable = false, length = 1000)
    private String body;

    @Column(nullable = false, length = 16)
    @Enumerated(EnumType.STRING)
    private CommunityCommentStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "moderated_by")
    private UUID moderatedBy;

    @Column(name = "moderated_at")
    private Instant moderatedAt;

    @Column(name = "rejection_reason", length = 24)
    @Enumerated(EnumType.STRING)
    private ModerationRejectionReason rejectionReason;

    @Column(name = "rejection_comment", length = 500)
    private String rejectionComment;

    @Column(name = "auto_published", nullable = false)
    private boolean autoPublished;

    protected CommunityComment() {
    }

    public CommunityComment(UUID id, UUID postId, UUID authorId, String body, Instant now) {
        this.id = id;
        this.postId = postId;
        this.authorId = authorId;
        this.body = body;
        this.status = CommunityCommentStatus.NEEDS_REVIEW;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getPostId() {
        return postId;
    }

    public UUID getAuthorId() {
        return authorId;
    }

    public String getBody() {
        return body;
    }

    public CommunityCommentStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }

    public UUID getModeratedBy() {
        return moderatedBy;
    }

    public Instant getModeratedAt() {
        return moderatedAt;
    }

    public ModerationRejectionReason getRejectionReason() {
        return rejectionReason;
    }

    public String getRejectionComment() {
        return rejectionComment;
    }

    public boolean isAutoPublished() {
        return autoPublished;
    }

    public void publish(UUID moderatorId, Instant at) {
        if (status != CommunityCommentStatus.NEEDS_REVIEW || moderatorId == null || at == null) {
            throw new IllegalStateException("Only comments awaiting moderation can be published");
        }
        applyPublication(moderatorId, at);
    }

    /** Trusted authors publish comments immediately without a moderator decision. */
    public void publishByTrusted(Instant at) {
        if (status != CommunityCommentStatus.NEEDS_REVIEW || at == null) {
            throw new IllegalStateException("Only comments awaiting moderation can be auto-published");
        }
        this.status = CommunityCommentStatus.PUBLISHED;
        this.publishedAt = at;
        this.updatedAt = at;
        this.moderatedBy = null;
        this.moderatedAt = null;
        this.autoPublished = true;
        this.rejectionReason = null;
        this.rejectionComment = null;
    }

    public void reject(
            UUID moderatorId,
            Instant at,
            ModerationRejectionReason reason,
            String comment
    ) {
        if (status != CommunityCommentStatus.NEEDS_REVIEW || moderatorId == null || at == null) {
            throw new IllegalStateException("Only comments awaiting moderation can be rejected");
        }
        if (reason == null) {
            throw new IllegalArgumentException("Rejection reason is required");
        }
        this.status = CommunityCommentStatus.REJECTED;
        this.moderatedBy = moderatorId;
        this.moderatedAt = at;
        this.rejectionReason = reason;
        this.rejectionComment = comment;
        this.updatedAt = at;
    }

    /** An upheld appeal overturns the rejection and publishes the comment. */
    public void publishOnAppeal(UUID adminId, Instant at) {
        if (status != CommunityCommentStatus.REJECTED || adminId == null || at == null) {
            throw new IllegalStateException("Only a rejected comment can be published on appeal");
        }
        applyPublication(adminId, at);
    }

    private void applyPublication(UUID moderatorId, Instant at) {
        this.status = CommunityCommentStatus.PUBLISHED;
        this.moderatedBy = moderatorId;
        this.moderatedAt = at;
        this.publishedAt = at;
        this.rejectionReason = null;
        this.rejectionComment = null;
        this.updatedAt = at;
    }
}
