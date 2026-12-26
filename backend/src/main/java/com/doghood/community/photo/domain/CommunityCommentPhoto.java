package com.doghood.community.photo.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Photo attached to a community comment. Files are stored privately after
 * antivirus scanning and metadata stripping; only short-lived signed URLs are
 * returned to authorized readers.
 */
@Entity
@Table(name = "community_comment_photos")
public class CommunityCommentPhoto {

    @Id
    private UUID id;

    @Column(name = "comment_id", nullable = false, updatable = false)
    private UUID commentId;

    @Column(name = "owner_id", nullable = false, updatable = false)
    private UUID ownerId;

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

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected CommunityCommentPhoto() {
    }

    public CommunityCommentPhoto(
            UUID id,
            UUID commentId,
            UUID ownerId,
            String storageKey,
            String mimeType,
            long sizeBytes,
            Instant createdAt,
            Instant antivirusCheckedAt,
            boolean metadataStripped
    ) {
        this.id = id;
        this.commentId = commentId;
        this.ownerId = ownerId;
        this.storageKey = storageKey;
        this.mimeType = mimeType;
        this.sizeBytes = sizeBytes;
        this.createdAt = createdAt;
        this.antivirusCheckedAt = antivirusCheckedAt;
        this.metadataStripped = metadataStripped;
    }

    public UUID getId() {
        return id;
    }

    public UUID getCommentId() {
        return commentId;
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
