package com.doghood.lostpets.domain;

import com.doghood.common.moderation.ModerationRejectionReason;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "lost_pet_reports")
public class LostPetReport {

    @Id
    private UUID id;

    @Column(name = "author_id", nullable = false, updatable = false)
    private UUID authorId;

    @Column(name = "city_id", nullable = false, updatable = false)
    private UUID cityId;

    @Column(name = "dog_id")
    private UUID dogId;

    @Column(name = "report_type", nullable = false, length = 16, updatable = false)
    @Enumerated(EnumType.STRING)
    private LostPetReportType reportType;

    @Column(name = "pet_name", length = 80)
    private String petName;

    @Column(nullable = false, length = 2000)
    private String description;

    @Column(name = "approximate_area", nullable = false, length = 200)
    private String approximateArea;

    @Column(name = "approx_lat")
    private Double approxLat;

    @Column(name = "approx_lon")
    private Double approxLon;

    @Column(name = "event_at")
    private Instant eventAt;

    @Column(length = 160)
    private String contact;

    @Column(nullable = false, length = 16)
    @Enumerated(EnumType.STRING)
    private LostPetReportStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Column(name = "extended_at")
    private Instant extendedAt;

    @Column(name = "moderated_by")
    private UUID moderatedBy;

    @Column(name = "moderated_at")
    private Instant moderatedAt;

    @Column(name = "rejection_reason", length = 24)
    @Enumerated(EnumType.STRING)
    private ModerationRejectionReason rejectionReason;

    @Column(name = "rejection_comment", length = 500)
    private String rejectionComment;

    @Column(name = "auto_published", nullable = false)
    private boolean autoPublished;

    protected LostPetReport() {
    }

    public LostPetReport(
            UUID id,
            UUID authorId,
            UUID cityId,
            UUID dogId,
            LostPetReportType reportType,
            String petName,
            String description,
            String approximateArea,
            Double approxLat,
            Double approxLon,
            Instant eventAt,
            String contact,
            Instant now
    ) {
        this.id = id;
        this.authorId = authorId;
        this.cityId = cityId;
        this.dogId = dogId;
        this.reportType = reportType;
        this.petName = petName;
        this.description = description;
        this.approximateArea = approximateArea;
        this.approxLat = approxLat;
        this.approxLon = approxLon;
        this.eventAt = eventAt;
        this.contact = contact;
        this.status = LostPetReportStatus.NEEDS_REVIEW;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getAuthorId() {
        return authorId;
    }

    public UUID getCityId() {
        return cityId;
    }

    public UUID getDogId() {
        return dogId;
    }

    public LostPetReportType getReportType() {
        return reportType;
    }

    public String getPetName() {
        return petName;
    }

    public String getDescription() {
        return description;
    }

    public String getApproximateArea() {
        return approximateArea;
    }

    public Double getApproxLat() {
        return approxLat;
    }

    public Double getApproxLon() {
        return approxLon;
    }

    public Instant getEventAt() {
        return eventAt;
    }

    public String getContact() {
        return contact;
    }

    public LostPetReportStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getClosedAt() {
        return closedAt;
    }

    public Instant getExtendedAt() {
        return extendedAt;
    }

    public void photoChanged(Instant at) {
        this.updatedAt = at;
    }

    public void extend(Instant at, int extensionDays) {
        if (status != LostPetReportStatus.ACTIVE || !isActiveAt(at)) {
            throw new IllegalStateException("Only an active non-expired report can be extended");
        }
        if (extendedAt != null) {
            throw new IllegalStateException("A lost-pet report can be extended only once");
        }
        if (extensionDays < 1 || extensionDays > 365) {
            throw new IllegalArgumentException("Extension days must be between 1 and 365");
        }
        this.expiresAt = this.expiresAt.plus(extensionDays, java.time.temporal.ChronoUnit.DAYS);
        this.extendedAt = at;
        this.updatedAt = at;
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

    public boolean isAutoPublished() {
        return autoPublished;
    }

    public void publish(UUID moderatorId, Instant at, Instant expiry) {
        if (status != LostPetReportStatus.NEEDS_REVIEW || moderatorId == null || at == null) {
            throw new IllegalStateException("Only reports awaiting moderation can be published");
        }
        if (expiry == null || !expiry.isAfter(at)) {
            throw new IllegalArgumentException("Report expiry must be after publication");
        }
        applyPublication(moderatorId, at, expiry);
    }

    /** Trusted authors publish a lost-pet report immediately without a moderator decision. */
    public void publishByTrusted(Instant at, Instant expiry) {
        if (status != LostPetReportStatus.NEEDS_REVIEW || at == null) {
            throw new IllegalStateException("Only reports awaiting moderation can be auto-published");
        }
        if (expiry == null || !expiry.isAfter(at)) {
            throw new IllegalArgumentException("Report expiry must be after publication");
        }
        this.status = LostPetReportStatus.ACTIVE;
        this.publishedAt = at;
        this.expiresAt = expiry;
        this.updatedAt = at;
        this.moderatedBy = null;
        this.moderatedAt = null;
        this.autoPublished = true;
        this.rejectionReason = null;
        this.rejectionComment = null;
    }

    public void reject(
            UUID moderatorId,
            Instant at,
            ModerationRejectionReason reason,
            String comment
    ) {
        if (status != LostPetReportStatus.NEEDS_REVIEW || moderatorId == null || at == null) {
            throw new IllegalStateException("Only reports awaiting moderation can be rejected");
        }
        if (reason == null) {
            throw new IllegalArgumentException("Rejection reason is required");
        }
        this.status = LostPetReportStatus.REJECTED;
        this.moderatedBy = moderatorId;
        this.moderatedAt = at;
        this.rejectionReason = reason;
        this.rejectionComment = comment;
        this.updatedAt = at;
    }

    /** An upheld appeal overturns the rejection and publishes the report. */
    public void publishOnAppeal(UUID adminId, Instant at, Instant expiry) {
        if (status != LostPetReportStatus.REJECTED || adminId == null || at == null) {
            throw new IllegalStateException("Only a rejected report can be published on appeal");
        }
        if (expiry == null || !expiry.isAfter(at)) {
            throw new IllegalArgumentException("Report expiry must be after publication");
        }
        applyPublication(adminId, at, expiry);
    }

    private void applyPublication(UUID moderatorId, Instant at, Instant expiry) {
        this.status = LostPetReportStatus.ACTIVE;
        this.moderatedBy = moderatorId;
        this.moderatedAt = at;
        this.publishedAt = at;
        this.expiresAt = expiry;
        this.rejectionReason = null;
        this.rejectionComment = null;
        this.updatedAt = at;
    }

    public void close(Instant at) {
        if (status != LostPetReportStatus.ACTIVE || closedAt != null || at == null) {
            throw new IllegalStateException("Only active reports can be closed");
        }
        this.status = LostPetReportStatus.CLOSED;
        this.closedAt = at;
        this.updatedAt = at;
    }

    public boolean isActiveAt(Instant now) {
        return status == LostPetReportStatus.ACTIVE
                && expiresAt != null
                && expiresAt.isAfter(now);
    }

    public boolean isPubliclyReadable() {
        return status == LostPetReportStatus.ACTIVE || status == LostPetReportStatus.CLOSED;
    }

    public LostPetReportStatus effectiveStatus(Instant now) {
        if (status == LostPetReportStatus.ACTIVE && expiresAt != null && !expiresAt.isAfter(now)) {
            return LostPetReportStatus.EXPIRED;
        }
        return status;
    }
}
