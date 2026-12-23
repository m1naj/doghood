package com.doghood.attachments.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "attachments")
public class Attachment {

    @Id
    private UUID id;

    @Column(name = "dog_id", nullable = false, updatable = false)
    private UUID dogId;

    @Column(name = "owner_id", nullable = false, updatable = false)
    private UUID ownerId;

    @Column(name = "storage_key", nullable = false, unique = true, updatable = false)
    private String storageKey;

    @Column(name = "mime_type", nullable = false, length = 100, updatable = false)
    private String mimeType;

    @Column(name = "size_bytes", nullable = false, updatable = false)
    private long sizeBytes;

    @Column(nullable = false, length = 24, updatable = false)
    @Enumerated(EnumType.STRING)
    private AttachmentPurpose purpose;

    @Column(nullable = false, length = 16, updatable = false)
    @Enumerated(EnumType.STRING)
    private AttachmentVisibility visibility;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "antivirus_checked_at")
    private Instant antivirusCheckedAt;

    @Column(name = "metadata_stripped", nullable = false)
    private boolean metadataStripped;

    protected Attachment() {
    }

    public Attachment(
            UUID id,
            UUID dogId,
            UUID ownerId,
            String storageKey,
            String mimeType,
            long sizeBytes,
            AttachmentPurpose purpose,
            Instant createdAt
    ) {
        this(id, dogId, ownerId, storageKey, mimeType, sizeBytes, purpose, createdAt, null, false);
    }

    public Attachment(
            UUID id,
            UUID dogId,
            UUID ownerId,
            String storageKey,
            String mimeType,
            long sizeBytes,
            AttachmentPurpose purpose,
            Instant createdAt,
            Instant antivirusCheckedAt,
            boolean metadataStripped
    ) {
        this.id = id;
        this.dogId = dogId;
        this.ownerId = ownerId;
        this.storageKey = storageKey;
        this.mimeType = mimeType;
        this.sizeBytes = sizeBytes;
        this.purpose = purpose;
        this.visibility = AttachmentVisibility.PRIVATE;
        this.createdAt = createdAt;
        this.antivirusCheckedAt = antivirusCheckedAt;
        this.metadataStripped = metadataStripped;
    }

    public UUID getId() {
        return id;
    }

    public UUID getDogId() {
        return dogId;
    }

    public UUID getOwnerId() {
        return ownerId;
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

    public AttachmentPurpose getPurpose() {
        return purpose;
    }

    public AttachmentVisibility getVisibility() {
        return visibility;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getAntivirusCheckedAt() {
        return antivirusCheckedAt;
    }

    public boolean isMetadataStripped() {
        return metadataStripped;
    }
}
