package com.doghood.pets.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "dogs")
public class Dog {

    @Id
    private UUID id;

    @Column(name = "owner_id", nullable = false, updatable = false)
    private UUID ownerId;

    @Column(nullable = false, length = 80)
    private String name;

    @Column(length = 120)
    private String breed;

    @Column(name = "birth_date")
    private LocalDate birthDate;

    @Column(nullable = false, length = 16)
    @Enumerated(EnumType.STRING)
    private DogSex sex;

    @Column(name = "photo_attachment_id")
    private UUID photoAttachmentId;

    @Column(length = 1000)
    private String notes;

    @Column(name = "public_profile", nullable = false)
    private boolean publicProfile;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Dog() {
    }

    public Dog(
            UUID id,
            UUID ownerId,
            String name,
            String breed,
            LocalDate birthDate,
            DogSex sex,
            String notes,
            Instant now
    ) {
        this.id = id;
        this.ownerId = ownerId;
        this.name = name;
        this.breed = breed;
        this.birthDate = birthDate;
        this.sex = sex;
        this.notes = notes;
        this.photoAttachmentId = null;
        this.publicProfile = false;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void update(
            String name,
            String breed,
            LocalDate birthDate,
            DogSex sex,
            String notes,
            Instant now
    ) {
        this.name = name;
        this.breed = breed;
        this.birthDate = birthDate;
        this.sex = sex;
        this.notes = notes;
        this.updatedAt = now;
    }

    public void changePhoto(UUID photoAttachmentId, Instant now) {
        this.photoAttachmentId = photoAttachmentId;
        this.updatedAt = now;
    }

    public void setPublicProfile(boolean publicProfile, Instant now) {
        this.publicProfile = publicProfile;
        this.updatedAt = now;
    }

    @PreUpdate
    void touch() {
        if (updatedAt == null) {
            updatedAt = Instant.now();
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public String getName() {
        return name;
    }

    public String getBreed() {
        return breed;
    }

    public LocalDate getBirthDate() {
        return birthDate;
    }

    public DogSex getSex() {
        return sex;
    }

    public String getNotes() {
        return notes;
    }

    public UUID getPhotoAttachmentId() {
        return photoAttachmentId;
    }

    public boolean isPublicProfile() {
        return publicProfile;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
