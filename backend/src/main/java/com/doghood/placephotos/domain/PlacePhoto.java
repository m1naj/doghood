package com.doghood.placephotos.domain;

import com.doghood.common.moderation.ModerationRejectionReason;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/** Photo attached to a place card; every uploaded photo is pre-moderated. */
@Entity
@Table(name = "place_photos")
public class PlacePhoto {

    @Id
    private UUID id;

    @Column(name = "place_id", nullable = false, updatable = false)
    private UUID placeId;

    @Column(name = "author_id", nullable = false, updatable = false)
    private UUID authorId;

    @Column(name = "storage_key", nullable = false, unique = true, updatable = false)
    private String storageKey;

    @Column(name = "mime_type", nullable = false, length = 100, updatable = false)
    private String mimeType;

    @Column(name = "size_bytes", nullable = false, updatable = false)
    private long sizeBytes;

    @Column(name = "antivirus_checked_at")
    private Instant antivirusCheckedAt;

    @Column(name = "metadata_stripped", nullable = false)
    private boolean metadataStripped;

    @Column(name = "moderation_status", nullable = false, length = 16)
    @Enumerated(EnumType.STRING)
    private PlacePhotoStatus moderationStatus;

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

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected PlacePhoto() {
    }

    public PlacePhoto(
            UUID id,
            UUID placeId,
            UUID authorId,
            String storageKey,
            String mimeType,
            long sizeBytes,
            Instant createdAt,
            Instant antivirusCheckedAt,
            boolean metadataStripped
    ) {
        this.id = id;
        this.placeId = placeId;
        this.authorId = authorId;
        this.storageKey = storageKey;
        this.mimeType = mimeType;
        this.sizeBytes = sizeBytes;
        this.antivirusCheckedAt = antivirusCheckedAt;
        this.metadataStripped = metadataStripped;
        this.moderationStatus = PlacePhotoStatus.NEEDS_REVIEW;
        this.createdAt = createdAt;
        this.updatedAt = createdAt;
    }

    public void publish(UUID moderatorId, Instant at) {
        if (moderationStatus != PlacePhotoStatus.NEEDS_REVIEW || moderatorId == null || at == null) {
            throw new IllegalStateException("Only photos awaiting moderation can be published");
        }
        applyPublication(moderatorId, at);
    }

    public void reject(
            UUID moderatorId,
            Instant at,
            ModerationRejectionReason reason,
            String comment
    ) {
        if (moderationStatus != PlacePhotoStatus.NEEDS_REVIEW || moderatorId == null || at == null) {
            throw new IllegalStateException("Only photos awaiting moderation can be rejected");
        }
        if (reason == null) {
            throw new IllegalArgumentException("Rejection reason is required");
        }
        this.moderationStatus = PlacePhotoStatus.REJECTED;
        this.moderatedBy = moderatorId;
        this.moderatedAt = at;
        this.publishedAt = null;
        this.rejectionReason = reason;
        this.rejectionComment = comment;
        this.updatedAt = at;
    }

    public void publishOnAppeal(UUID adminId, Instant at) {
        if (moderationStatus != PlacePhotoStatus.REJECTED || adminId == null || at == null) {
            throw new IllegalStateException("Only a rejected photo can be published on appeal");
        }
        applyPublication(adminId, at);
    }

    private void applyPublication(UUID moderatorId, Instant at) {
        this.moderationStatus = PlacePhotoStatus.PUBLISHED;
        this.moderatedBy = moderatorId;
        this.moderatedAt = at;
        this.publishedAt = at;
        this.rejectionReason = null;
        this.rejectionComment = null;
        this.updatedAt = at;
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

    public String getStorageKey() {
        return storageKey;
    }

    public String getMimeType() {
        return mimeType;
    }

    public long getSizeBytes() {
        return sizeBytes;
    }

    public Instant getAntivirusCheckedAt() {
        return antivirusCheckedAt;
    }

    public boolean isMetadataStripped() {
        return metadataStripped;
    }

    public PlacePhotoStatus getModerationStatus() {
        return moderationStatus;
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

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
