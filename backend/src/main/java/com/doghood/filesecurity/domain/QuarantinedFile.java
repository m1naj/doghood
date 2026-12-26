package com.doghood.filesecurity.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Metadata of a rejected upload (infected file) isolated in a private prefix.
 * Never exposed with a download URL; the object can only be purged by an ADMIN.
 * Original filenames and client MIME types are not stored.
 */
@Entity
@Table(name = "quarantined_files")
public class QuarantinedFile {

    @Id
    private UUID id;

    @Column(name = "owner_id", nullable = false, updatable = false)
    private UUID ownerId;

    @Column(name = "dog_id", updatable = false)
    private UUID dogId;

    @Column(name = "lost_pet_report_id", updatable = false)
    private UUID lostPetReportId;

    @Column(name = "community_post_id", updatable = false)
    private UUID communityPostId;

    @Column(name = "avatar_user_id", updatable = false)
    private UUID avatarUserId;

    @Column(name = "community_comment_id", updatable = false)
    private UUID communityCommentId;

    @Column(name = "place_id", updatable = false)
    private UUID placeId;

    @Column(name = "storage_key", nullable = false, unique = true, updatable = false)
    private String storageKey;

    @Column(name = "mime_type", nullable = false, length = 100, updatable = false)
    private String mimeType;

    @Column(name = "size_bytes", nullable = false, updatable = false)
    private long sizeBytes;

    @Column(length = 200, updatable = false)
    private String signature;

    @Column(nullable = false, length = 16)
    @Enumerated(EnumType.STRING)
    private QuarantineStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "purged_by")
    private UUID purgedBy;

    @Column(name = "purged_at")
    private Instant purgedAt;

    protected QuarantinedFile() {
    }

    public QuarantinedFile(
            UUID id,
            UUID ownerId,
            UUID dogId,
            String storageKey,
            String mimeType,
            long sizeBytes,
            String signature,
            Instant createdAt
    ) {
        this(id, ownerId, dogId, null, storageKey, mimeType, sizeBytes, signature, createdAt);
    }

    public QuarantinedFile(
            UUID id,
            UUID ownerId,
            UUID dogId,
            UUID lostPetReportId,
            String storageKey,
            String mimeType,
            long sizeBytes,
            String signature,
            Instant createdAt
    ) {
        this(id, ownerId, dogId, lostPetReportId, null, null, storageKey, mimeType, sizeBytes, signature, createdAt);
    }

    public QuarantinedFile(
            UUID id,
            UUID ownerId,
            UUID dogId,
            UUID lostPetReportId,
            UUID communityPostId,
            String storageKey,
            String mimeType,
            long sizeBytes,
            String signature,
            Instant createdAt
    ) {
        this(id, ownerId, dogId, lostPetReportId, communityPostId, null, storageKey, mimeType, sizeBytes, signature, createdAt);
    }

    public QuarantinedFile(
            UUID id,
            UUID ownerId,
            UUID dogId,
            UUID lostPetReportId,
            UUID communityPostId,
            UUID avatarUserId,
            String storageKey,
            String mimeType,
            long sizeBytes,
            String signature,
            Instant createdAt
    ) {
        this(id, ownerId, dogId, lostPetReportId, communityPostId, avatarUserId, null,
                storageKey, mimeType, sizeBytes, signature, createdAt);
    }

    public QuarantinedFile(
            UUID id,
            UUID ownerId,
            UUID dogId,
            UUID lostPetReportId,
            UUID communityPostId,
            UUID avatarUserId,
            UUID communityCommentId,
            String storageKey,
            String mimeType,
            long sizeBytes,
            String signature,
            Instant createdAt
    ) {
        this(id, ownerId, dogId, lostPetReportId, communityPostId, avatarUserId,
                communityCommentId, null, storageKey, mimeType, sizeBytes, signature, createdAt);
    }

    public QuarantinedFile(
            UUID id,
            UUID ownerId,
            UUID dogId,
            UUID lostPetReportId,
            UUID communityPostId,
            UUID avatarUserId,
            UUID communityCommentId,
            UUID placeId,
            String storageKey,
            String mimeType,
            long sizeBytes,
            String signature,
            Instant createdAt
    ) {
        this.id = id;
        this.ownerId = ownerId;
        this.dogId = dogId;
        this.lostPetReportId = lostPetReportId;
        this.communityPostId = communityPostId;
        this.avatarUserId = avatarUserId;
        this.communityCommentId = communityCommentId;
        this.placeId = placeId;
        this.storageKey = storageKey;
        this.mimeType = mimeType;
        this.sizeBytes = sizeBytes;
        this.signature = signature;
        this.status = QuarantineStatus.QUARANTINED;
        this.createdAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public UUID getDogId() {
        return dogId;
    }

    public UUID getLostPetReportId() {
        return lostPetReportId;
    }

    public UUID getCommunityPostId() {
        return communityPostId;
    }

    public UUID getAvatarUserId() {
        return avatarUserId;
    }

    public UUID getCommunityCommentId() {
        return communityCommentId;
    }

    public UUID getPlaceId() {
        return placeId;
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

    public String getSignature() {
        return signature;
    }

    public QuarantineStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public UUID getPurgedBy() {
        return purgedBy;
    }

    public Instant getPurgedAt() {
        return purgedAt;
    }

    public void markPurged(UUID adminId, Instant at) {
        if (status != QuarantineStatus.QUARANTINED || adminId == null || at == null) {
            throw new IllegalStateException("Only a quarantined file can be purged");
        }
        this.status = QuarantineStatus.PURGED;
        this.purgedBy = adminId;
        this.purgedAt = at;
    }
}
