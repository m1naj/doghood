package com.doghood.lostpets.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Optional photo attached to a FOUND report or a LOST report without a linked
 * dog profile. Stored privately; accessible only through short-lived signed
 * URLs issued for responses the caller is allowed to read.
 */
@Entity
@Table(name = "lost_pet_report_photos")
public class LostPetReportPhoto {

    @Id
    @Column(name = "report_id", nullable = false, updatable = false)
    private UUID reportId;

    @Column(name = "owner_id", nullable = false, updatable = false)
    private UUID ownerId;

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

    protected LostPetReportPhoto() {
    }

    public LostPetReportPhoto(
            UUID reportId,
            UUID ownerId,
            String storageKey,
            String mimeType,
            long sizeBytes,
            Instant createdAt,
            Instant antivirusCheckedAt,
            boolean metadataStripped
    ) {
        this.reportId = reportId;
        this.ownerId = ownerId;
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

    public UUID getReportId() {
        return reportId;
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
