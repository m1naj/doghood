package com.doghood.owner.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Private profile avatar stored after the shared AV/EXIF pipeline. Only signed
 * URLs are exposed; the storage key never leaves the storage boundary.
 */
@Entity
@Table(name = "profile_avatars")
public class ProfileAvatar {

    @Id
    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "storage_key", nullable = false, unique = true)
    private String storageKey;

    @Column(name = "mime_type", nullable = false, length = 100)
    private String mimeType;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Column(name = "antivirus_checked_at")
    private Instant antivirusCheckedAt;

    @Column(name = "metadata_stripped", nullable = false)
    private boolean metadataStripped;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected ProfileAvatar() {
    }

    public ProfileAvatar(
            UUID userId,
            String storageKey,
            String mimeType,
            long sizeBytes,
            Instant createdAt,
            Instant antivirusCheckedAt,
            boolean metadataStripped
    ) {
        this.userId = userId;
        this.storageKey = storageKey;
        this.mimeType = mimeType;
        this.sizeBytes = sizeBytes;
        this.createdAt = createdAt;
        this.antivirusCheckedAt = antivirusCheckedAt;
        this.metadataStripped = metadataStripped;
    }

    public void replace(
            String storageKey,
            String mimeType,
            long sizeBytes,
            Instant createdAt,
            Instant antivirusCheckedAt,
            boolean metadataStripped
    ) {
        this.storageKey = storageKey;
        this.mimeType = mimeType;
        this.sizeBytes = sizeBytes;
        this.createdAt = createdAt;
        this.antivirusCheckedAt = antivirusCheckedAt;
        this.metadataStripped = metadataStripped;
    }

    public UUID getUserId() {
        return userId;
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

    public Instant getCreatedAt() {
        return createdAt;
    }
}
