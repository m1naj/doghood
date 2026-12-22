package com.doghood.reports.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * User abuse report on published user-generated content. Admin resolution only
 * closes the report (RESOLVED/DISMISSED); content decisions stay in moderation.
 */
@Entity
@Table(name = "content_reports")
public class ContentReport {

    @Id
    private UUID id;

    @Column(name = "reporter_id", nullable = false, updatable = false)
    private UUID reporterId;

    @Column(name = "target_type", nullable = false, length = 24, updatable = false)
    @Enumerated(EnumType.STRING)
    private ReportTargetType targetType;

    @Column(name = "target_id", nullable = false, updatable = false)
    private UUID targetId;

    @Column(nullable = false, length = 24, updatable = false)
    @Enumerated(EnumType.STRING)
    private ReportReason reason;

    @Column(length = 500)
    private String comment;

    @Column(nullable = false, length = 16)
    @Enumerated(EnumType.STRING)
    private ReportStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "resolved_by")
    private UUID resolvedBy;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Column(name = "resolution_note", length = 500)
    private String resolutionNote;

    protected ContentReport() {
    }

    public ContentReport(
            UUID id,
            UUID reporterId,
            ReportTargetType targetType,
            UUID targetId,
            ReportReason reason,
            String comment,
            Instant createdAt
    ) {
        this.id = id;
        this.reporterId = reporterId;
        this.targetType = targetType;
        this.targetId = targetId;
        this.reason = reason;
        this.comment = comment;
        this.status = ReportStatus.OPEN;
        this.createdAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getReporterId() {
        return reporterId;
    }

    public ReportTargetType getTargetType() {
        return targetType;
    }

    public UUID getTargetId() {
        return targetId;
    }

    public ReportReason getReason() {
        return reason;
    }

    public String getComment() {
        return comment;
    }

    public ReportStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public UUID getResolvedBy() {
        return resolvedBy;
    }

    public Instant getResolvedAt() {
        return resolvedAt;
    }

    public String getResolutionNote() {
        return resolutionNote;
    }

    public void resolve(UUID adminId, Instant at, String note) {
        decide(ReportStatus.RESOLVED, adminId, at, note);
    }

    public void dismiss(UUID adminId, Instant at, String note) {
        decide(ReportStatus.DISMISSED, adminId, at, note);
    }

    private void decide(ReportStatus next, UUID adminId, Instant at, String note) {
        if (status != ReportStatus.OPEN || adminId == null || at == null) {
            throw new IllegalStateException("Only an open report can be closed");
        }
        this.status = next;
        this.resolvedBy = adminId;
        this.resolvedAt = at;
        this.resolutionNote = note;
    }
}
