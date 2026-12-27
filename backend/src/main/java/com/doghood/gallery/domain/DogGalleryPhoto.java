package com.doghood.gallery.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Private gallery photo of a dog. The binary object lives in the attachments
 * module (purpose GALLERY); this row adds the owner-supplied archive metadata.
 */
@Entity
@Table(name = "dog_gallery_photos")
public class DogGalleryPhoto {

    @Id
    private UUID id;

    @Column(name = "dog_id", nullable = false, updatable = false)
    private UUID dogId;

    @Column(name = "attachment_id", nullable = false, unique = true, updatable = false)
    private UUID attachmentId;

    @Column(length = 300)
    private String caption;

    @Column(name = "captured_on", nullable = false, updatable = false)
    private LocalDate capturedOn;

    @Column(name = "created_by")
    private UUID createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected DogGalleryPhoto() {
    }

    public DogGalleryPhoto(
            UUID id,
            UUID dogId,
            UUID attachmentId,
            String caption,
            LocalDate capturedOn,
            UUID createdBy,
            Instant createdAt
    ) {
        this.id = id;
        this.dogId = dogId;
        this.attachmentId = attachmentId;
        this.caption = caption;
        this.capturedOn = capturedOn;
        this.createdBy = createdBy;
        this.createdAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getDogId() {
        return dogId;
    }

    public UUID getAttachmentId() {
        return attachmentId;
    }

    public String getCaption() {
        return caption;
    }

    public LocalDate getCapturedOn() {
        return capturedOn;
    }

    public UUID getCreatedBy() {
        return createdBy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
