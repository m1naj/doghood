package com.doghood.places.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "places")
public class Place {

    @Id
    private UUID id;

    @Column(name = "city_id", nullable = false, updatable = false)
    private UUID cityId;

    @Column(name = "category_id", nullable = false, updatable = false)
    private UUID categoryId;

    @Column(nullable = false, length = 160)
    private String name;

    @Column(nullable = false, length = 240)
    private String address;

    @Column(nullable = false, updatable = false)
    private double lat;

    @Column(nullable = false, updatable = false)
    private double lon;

    @Column(length = 2000)
    private String description;

    @Column(name = "visiting_rules", length = 2000)
    private String visitingRules;

    @Column(length = 40)
    private String phone;

    @Column(length = 300)
    private String website;

    @Column(name = "opening_hours", length = 240)
    private String openingHours;

    @Column(nullable = false, length = 24, updatable = false)
    @Enumerated(EnumType.STRING)
    private PlaceSource source;

    @Column(name = "source_name", length = 160)
    private String sourceName;

    @Column(name = "source_reference", length = 500)
    private String sourceReference;

    @Column(name = "verification_status", nullable = false, length = 24)
    @Enumerated(EnumType.STRING)
    private PlaceVerificationStatus verificationStatus;

    @Column(name = "is_demo", nullable = false, updatable = false)
    private boolean demo;

    @Column(name = "last_verified_at")
    private Instant lastVerifiedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Place() {
    }

    public Place(
            UUID id,
            UUID cityId,
            UUID categoryId,
            String name,
            String address,
            double lat,
            double lon,
            String description,
            String visitingRules,
            String phone,
            String website,
            String openingHours,
            PlaceSource source,
            PlaceVerificationStatus verificationStatus,
            String sourceName,
            String sourceReference,
            boolean demo,
            Instant lastVerifiedAt,
            Instant createdAt,
            Instant updatedAt
    ) {
        if (demo && (source != PlaceSource.DEMO_FIXTURE
                || verificationStatus == PlaceVerificationStatus.MODERATOR_VERIFIED)) {
            throw new IllegalArgumentException("Demo places cannot claim verification");
        }
        if ((verificationStatus == PlaceVerificationStatus.MODERATOR_VERIFIED) != (lastVerifiedAt != null)) {
            throw new IllegalArgumentException("Verification date must match verification status");
        }
        if ((sourceName == null) != (sourceReference == null)) {
            throw new IllegalArgumentException("Import source attribution must be complete");
        }
        this.id = id;
        this.cityId = cityId;
        this.categoryId = categoryId;
        this.name = name;
        this.address = address;
        this.lat = lat;
        this.lon = lon;
        this.description = description;
        this.visitingRules = visitingRules;
        this.phone = phone;
        this.website = website;
        this.openingHours = openingHours;
        this.source = source;
        this.sourceName = sourceName;
        this.sourceReference = sourceReference;
        this.verificationStatus = verificationStatus;
        this.demo = demo;
        this.lastVerifiedAt = lastVerifiedAt;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getCityId() {
        return cityId;
    }

    public UUID getCategoryId() {
        return categoryId;
    }

    public String getName() {
        return name;
    }

    public String getAddress() {
        return address;
    }

    public double getLat() {
        return lat;
    }

    public double getLon() {
        return lon;
    }

    public String getDescription() {
        return description;
    }

    public String getVisitingRules() {
        return visitingRules;
    }

    public String getPhone() {
        return phone;
    }

    public String getWebsite() {
        return website;
    }

    public String getOpeningHours() {
        return openingHours;
    }

    public PlaceSource getSource() {
        return source;
    }

    public String getSourceName() {
        return sourceName;
    }

    public String getSourceReference() {
        return sourceReference;
    }

    public PlaceVerificationStatus getVerificationStatus() {
        return verificationStatus;
    }

    public boolean isDemo() {
        return demo;
    }

    public Instant getLastVerifiedAt() {
        return lastVerifiedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    /**
     * Carries the import attribution recorded on a suggestion onto its place
     * row when a moderator publishes or overturns it. Plain user suggestions
     * have no attribution, so this is a no-op for them.
     */
    public void applySourceAttribution(String sourceName, String sourceReference) {
        if ((sourceName == null) != (sourceReference == null)) {
            throw new IllegalArgumentException("Import source attribution must be complete");
        }
        this.sourceName = sourceName;
        this.sourceReference = sourceReference;
    }

    /** Moderator confirmed the card and recorded the actual verification date. */
    public void markModeratorVerified(Instant at) {
        requireAwaitingReview(at);
        this.verificationStatus = PlaceVerificationStatus.MODERATOR_VERIFIED;
        this.lastVerifiedAt = at;
        this.updatedAt = at;
    }

    /** Moderator rejected a pending suggestion; the card stays hidden. */
    public void rejectSubmission(Instant at) {
        requireAwaitingReview(at);
        this.verificationStatus = PlaceVerificationStatus.REJECTED;
        this.lastVerifiedAt = null;
        this.updatedAt = at;
    }

    /** An upheld appeal overturns the moderator rejection and publishes the card. */
    public void markModeratorVerifiedOnAppeal(Instant at) {
        if (demo) {
            throw new IllegalStateException("Demo places cannot be verified");
        }
        if (verificationStatus != PlaceVerificationStatus.REJECTED || at == null) {
            throw new IllegalStateException("Only a rejected card can be published on appeal");
        }
        this.verificationStatus = PlaceVerificationStatus.MODERATOR_VERIFIED;
        this.lastVerifiedAt = at;
        this.updatedAt = at;
    }

    private void requireAwaitingReview(Instant at) {
        if (demo) {
            throw new IllegalStateException("Demo places cannot be moderated for verification");
        }
        if (verificationStatus != PlaceVerificationStatus.NEEDS_REVIEW || at == null) {
            throw new IllegalStateException("Only cards awaiting review can be moderated");
        }
    }
}
