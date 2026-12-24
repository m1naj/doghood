package com.doghood.reviews.domain;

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
@Table(name = "place_reviews")
public class PlaceReview {

    @Id
    private UUID id;

    @Column(name = "place_id", nullable = false, updatable = false)
    private UUID placeId;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(nullable = false)
    private int rating;

    @Column(nullable = false, length = 2000)
    private String text;

    @Column(name = "moderation_status", nullable = false, length = 16)
    @Enumerated(EnumType.STRING)
    private ReviewModerationStatus moderationStatus;

    @Column(name = "moderated_by")
    private UUID moderatedBy;

    @Column(name = "moderated_at")
    private Instant moderatedAt;

    @Column(name = "rejection_reason", length = 24)
    @Enumerated(EnumType.STRING)
    private ModerationRejectionReason rejectionReason;

    @Column(name = "rejection_comment", length = 500)
    private String rejectionComment;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "auto_published", nullable = false)
    private boolean autoPublished;

    protected PlaceReview() {
    }

    public PlaceReview(UUID id, UUID placeId, UUID userId, int rating, String text, Instant createdAt) {
        if (rating < 1 || rating > 5) {
            throw new IllegalArgumentException("Rating must be between 1 and 5");
        }
        this.id = id;
        this.placeId = placeId;
        this.userId = userId;
        this.rating = rating;
        this.text = text;
        this.moderationStatus = ReviewModerationStatus.NEEDS_REVIEW;
        this.createdAt = createdAt;
        this.updatedAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getPlaceId() {
        return placeId;
    }

    public UUID getUserId() {
        return userId;
    }

    public int getRating() {
        return rating;
    }

    public String getText() {
        return text;
    }

    public ReviewModerationStatus getModerationStatus() {
        return moderationStatus;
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

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void publish(UUID moderatorId, Instant at) {
        decide(ReviewModerationStatus.PUBLISHED, moderatorId, at, null, null);
    }

    public boolean isAutoPublished() {
        return autoPublished;
    }

    /** Trusted authors publish a review immediately without a moderator decision. */
    public void publishByTrusted(Instant at) {
        if (moderationStatus != ReviewModerationStatus.NEEDS_REVIEW || at == null) {
            throw new IllegalStateException("Only reviews awaiting moderation can be auto-published");
        }
        this.moderationStatus = ReviewModerationStatus.PUBLISHED;
        this.moderatedBy = null;
        this.moderatedAt = null;
        this.autoPublished = true;
        this.rejectionReason = null;
        this.rejectionComment = null;
        this.updatedAt = at;
    }

    public void reject(
            UUID moderatorId,
            Instant at,
            ModerationRejectionReason reason,
            String comment
    ) {
        if (reason == null) {
            throw new IllegalArgumentException("Rejection reason is required");
        }
        decide(ReviewModerationStatus.REJECTED, moderatorId, at, reason, comment);
    }

    /** An upheld appeal overturns the rejection and publishes the review. */
    public void publishOnAppeal(UUID adminId, Instant at) {
        if (moderationStatus != ReviewModerationStatus.REJECTED || adminId == null || at == null) {
            throw new IllegalStateException("Only a rejected review can be published on appeal");
        }
        this.moderationStatus = ReviewModerationStatus.PUBLISHED;
        this.moderatedBy = adminId;
        this.moderatedAt = at;
        this.rejectionReason = null;
        this.rejectionComment = null;
        this.updatedAt = at;
    }

    private void decide(
            ReviewModerationStatus next,
            UUID moderatorId,
            Instant at,
            ModerationRejectionReason reason,
            String comment
    ) {
        if (moderationStatus != ReviewModerationStatus.NEEDS_REVIEW || moderatorId == null || at == null) {
            throw new IllegalStateException("Only reviews awaiting moderation can be decided");
        }
        this.moderationStatus = next;
        this.moderatedBy = moderatorId;
        this.moderatedAt = at;
        this.rejectionReason = reason;
        this.rejectionComment = comment;
        this.updatedAt = at;
    }
}
