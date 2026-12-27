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

    @Column(name = "coat_color", length = 80)
    private String coatColor;

    @Column(name = "distinctive_features", length = 500)
    private String distinctiveFeatures;

    @Column(length = 64)
    private String microchip;

    @Column(name = "public_contact", length = 160)
    private String publicContact;

    @Column(name = "public_show_breed", nullable = false)
    private boolean publicShowBreed = true;

    @Column(name = "public_show_sex", nullable = false)
    private boolean publicShowSex = true;

    @Column(name = "public_show_age", nullable = false)
    private boolean publicShowAge = true;

    @Column(name = "public_show_photo", nullable = false)
    private boolean publicShowPhoto = true;

    @Column(name = "public_show_color", nullable = false)
    private boolean publicShowColor = false;

    @Column(name = "public_show_features", nullable = false)
    private boolean publicShowFeatures = false;

    @Column(name = "public_show_contact", nullable = false)
    private boolean publicShowContact = false;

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

    /** Owner-only passport extension and per-field public card toggles. */
    public void updatePassport(
            String coatColor,
            String distinctiveFeatures,
            String microchip,
            String publicContact,
            boolean publicShowBreed,
            boolean publicShowSex,
            boolean publicShowAge,
            boolean publicShowPhoto,
            boolean publicShowColor,
            boolean publicShowFeatures,
            boolean publicShowContact,
            Instant now
    ) {
        this.coatColor = coatColor;
        this.distinctiveFeatures = distinctiveFeatures;
        this.microchip = microchip;
        this.publicContact = publicContact;
        this.publicShowBreed = publicShowBreed;
        this.publicShowSex = publicShowSex;
        this.publicShowAge = publicShowAge;
        this.publicShowPhoto = publicShowPhoto;
        this.publicShowColor = publicShowColor;
        this.publicShowFeatures = publicShowFeatures;
        this.publicShowContact = publicShowContact;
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

    public String getCoatColor() {
        return coatColor;
    }

    public String getDistinctiveFeatures() {
        return distinctiveFeatures;
    }

    public String getMicrochip() {
        return microchip;
    }

    public String getPublicContact() {
        return publicContact;
    }

    public boolean isPublicShowBreed() {
        return publicShowBreed;
    }

    public boolean isPublicShowSex() {
        return publicShowSex;
    }

    public boolean isPublicShowAge() {
        return publicShowAge;
    }

    public boolean isPublicShowPhoto() {
        return publicShowPhoto;
    }

    public boolean isPublicShowColor() {
        return publicShowColor;
    }

    public boolean isPublicShowFeatures() {
        return publicShowFeatures;
    }

    public boolean isPublicShowContact() {
        return publicShowContact;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
