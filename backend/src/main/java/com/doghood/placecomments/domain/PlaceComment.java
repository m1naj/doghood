package com.doghood.placecomments.domain;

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
@Table(name = "place_comments")
public class PlaceComment {

    @Id
    private UUID id;

    @Column(name = "place_id", nullable = false, updatable = false)
    private UUID placeId;

    @Column(name = "author_id", nullable = false, updatable = false)
    private UUID authorId;

    @Column(nullable = false, length = 1000)
    private String body;

    @Column(name = "moderation_status", nullable = false, length = 16)
    @Enumerated(EnumType.STRING)
    private PlaceCommentStatus moderationStatus;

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

    protected PlaceComment() {
    }

    public PlaceComment(UUID id, UUID placeId, UUID authorId, String body, Instant now) {
        this.id = id;
        this.placeId = placeId;
        this.authorId = authorId;
        this.body = body;
        this.moderationStatus = PlaceCommentStatus.NEEDS_REVIEW;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getPlaceId() {
        return placeId;
    }

    public UUID getAuthorId() {
        return authorId;
    }

    public String getBody() {
        return body;
    }

    public PlaceCommentStatus getModerationStatus() {
        return moderationStatus;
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
        if (moderationStatus != PlaceCommentStatus.NEEDS_REVIEW || moderatorId == null || at == null) {
            throw new IllegalStateException("Only comments awaiting moderation can be published");
        }
        applyPublication(moderatorId, at);
    }

    /** Trusted authors publish place comments immediately without a moderator decision. */
    public void publishByTrusted(Instant at) {
        if (moderationStatus != PlaceCommentStatus.NEEDS_REVIEW || at == null) {
            throw new IllegalStateException("Only comments awaiting moderation can be auto-published");
        }
        this.moderationStatus = PlaceCommentStatus.PUBLISHED;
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
        if (moderationStatus != PlaceCommentStatus.NEEDS_REVIEW || moderatorId == null || at == null) {
            throw new IllegalStateException("Only comments awaiting moderation can be rejected");
        }
        if (reason == null) {
            throw new IllegalArgumentException("Rejection reason is required");
        }
        this.moderationStatus = PlaceCommentStatus.REJECTED;
        this.moderatedBy = moderatorId;
        this.moderatedAt = at;
        this.rejectionReason = reason;
        this.rejectionComment = comment;
        this.updatedAt = at;
    }

    /** An upheld appeal overturns the rejection and publishes the comment. */
    public void publishOnAppeal(UUID adminId, Instant at) {
        if (moderationStatus != PlaceCommentStatus.REJECTED || adminId == null || at == null) {
            throw new IllegalStateException("Only a rejected comment can be published on appeal");
        }
        applyPublication(adminId, at);
    }

    private void applyPublication(UUID moderatorId, Instant at) {
        this.moderationStatus = PlaceCommentStatus.PUBLISHED;
        this.moderatedBy = moderatorId;
        this.moderatedAt = at;
        this.publishedAt = at;
        this.rejectionReason = null;
        this.rejectionComment = null;
        this.updatedAt = at;
    }
}
