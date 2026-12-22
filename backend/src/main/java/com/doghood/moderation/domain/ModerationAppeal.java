package com.doghood.moderation.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Author appeal against a rejected publication. One appeal per publication;
 * decided only by an ADMIN (UPHELD keeps the rejection, OVERTURNED publishes).
 */
@Entity
@Table(name = "moderation_appeals")
public class ModerationAppeal {

    @Id
    private UUID id;

    @Column(name = "target_type", nullable = false, length = 24, updatable = false)
    @Enumerated(EnumType.STRING)
    private ModerationTargetType targetType;

    @Column(name = "target_id", nullable = false, updatable = false)
    private UUID targetId;

    @Column(name = "appellant_id", nullable = false, updatable = false)
    private UUID appellantId;

    @Column(nullable = false, length = 16)
    @Enumerated(EnumType.STRING)
    private AppealStatus status;

    @Column(nullable = false, length = 1000)
    private String text;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "decided_by")
    private UUID decidedBy;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Column(name = "decision_note", length = 500)
    private String decisionNote;

    protected ModerationAppeal() {
    }

    public ModerationAppeal(
            UUID id,
            ModerationTargetType targetType,
            UUID targetId,
            UUID appellantId,
            String text,
            Instant createdAt
    ) {
        this.id = id;
        this.targetType = targetType;
        this.targetId = targetId;
        this.appellantId = appellantId;
        this.status = AppealStatus.SUBMITTED;
        this.text = text;
        this.createdAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public ModerationTargetType getTargetType() {
        return targetType;
    }

    public UUID getTargetId() {
        return targetId;
    }

    public UUID getAppellantId() {
        return appellantId;
    }

    public AppealStatus getStatus() {
        return status;
    }

    public String getText() {
        return text;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public UUID getDecidedBy() {
        return decidedBy;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }

    public String getDecisionNote() {
        return decisionNote;
    }

    public void uphold(UUID adminId, Instant at, String note) {
        decide(AppealStatus.UPHELD, adminId, at, note);
    }

    public void overturn(UUID adminId, Instant at, String note) {
        decide(AppealStatus.OVERTURNED, adminId, at, note);
    }

    private void decide(AppealStatus next, UUID adminId, Instant at, String note) {
        if (status != AppealStatus.SUBMITTED || adminId == null || at == null) {
            throw new IllegalStateException("Only a submitted appeal can be decided");
        }
        this.status = next;
        this.decidedBy = adminId;
        this.decidedAt = at;
        this.decisionNote = note;
    }
}
