package com.doghood.places.domain;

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
@Table(name = "place_suggestions")
public class PlaceSuggestion {

    @Id
    private UUID id;

    @Column(name = "place_id", nullable = false, unique = true, updatable = false)
    private UUID placeId;

    @Column(name = "suggested_by", nullable = false, updatable = false)
    private UUID suggestedBy;

    @Column(nullable = false, length = 16)
    @Enumerated(EnumType.STRING)
    private PlaceSuggestionStatus status;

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

    @Column(name = "source_name", length = 160)
    private String sourceName;

    @Column(name = "source_reference", length = 500)
    private String sourceReference;

    @Column(name = "imported_at")
    private Instant importedAt;

    protected PlaceSuggestion() {
    }

    public PlaceSuggestion(UUID id, UUID placeId, UUID suggestedBy, Instant createdAt) {
        this(id, placeId, suggestedBy, createdAt, null, null, null);
    }

    public PlaceSuggestion(
            UUID id,
            UUID placeId,
            UUID suggestedBy,
            Instant createdAt,
            String sourceName,
            String sourceReference,
            Instant importedAt
    ) {
        if ((sourceName == null) != (sourceReference == null)
                || (importedAt == null) != (sourceReference == null)) {
            throw new IllegalArgumentException("Import metadata must be complete");
        }
        this.id = id;
        this.placeId = placeId;
        this.suggestedBy = suggestedBy;
        this.status = PlaceSuggestionStatus.PENDING;
        this.sourceName = sourceName;
        this.sourceReference = sourceReference;
        this.importedAt = importedAt;
        this.createdAt = createdAt;
        this.updatedAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getPlaceId() {
        return placeId;
    }

    public UUID getSuggestedBy() {
        return suggestedBy;
    }

    public PlaceSuggestionStatus getStatus() {
        return status;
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

    public String getSourceName() {
        return sourceName;
    }

    public String getSourceReference() {
        return sourceReference;
    }

    public Instant getImportedAt() {
        return importedAt;
    }

    public void approve(UUID moderatorId, Instant at) {
        decide(PlaceSuggestionStatus.APPROVED, moderatorId, at, null, null);
    }

    public boolean isAutoPublished() {
        return autoPublished;
    }

    /** Trusted authors publish a suggested place immediately without a moderator decision. */
    public void publishByTrusted(Instant at) {
        if (status != PlaceSuggestionStatus.PENDING || at == null) {
            throw new IllegalStateException("Only pending suggestions can be auto-published");
        }
        this.status = PlaceSuggestionStatus.APPROVED;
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
        decide(PlaceSuggestionStatus.REJECTED, moderatorId, at, reason, comment);
    }

    /** An upheld appeal overturns the rejection and publishes the suggestion. */
    public void approveOnAppeal(UUID adminId, Instant at) {
        if (status != PlaceSuggestionStatus.REJECTED || adminId == null || at == null) {
            throw new IllegalStateException("Only a rejected suggestion can be published on appeal");
        }
        this.status = PlaceSuggestionStatus.APPROVED;
        this.moderatedBy = adminId;
        this.moderatedAt = at;
        this.rejectionReason = null;
        this.rejectionComment = null;
        this.updatedAt = at;
    }

    private void decide(
            PlaceSuggestionStatus next,
            UUID moderatorId,
            Instant at,
            ModerationRejectionReason reason,
            String comment
    ) {
        if (status != PlaceSuggestionStatus.PENDING || moderatorId == null || at == null) {
            throw new IllegalStateException("Only pending suggestions can be moderated");
        }
        this.status = next;
        this.moderatedBy = moderatorId;
        this.moderatedAt = at;
        this.rejectionReason = reason;
        this.rejectionComment = comment;
        this.updatedAt = at;
    }
}
