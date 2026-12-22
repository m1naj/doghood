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
 * Append-only audit record of a moderator/admin decision. Stores only ids,
 * action code, structured details (reason codes / ids) and timestamps; no
 * personal data or free-text notes.
 */
@Entity
@Table(name = "moderation_actions")
public class ModerationAction {

    @Id
    private UUID id;

    @Column(name = "moderator_id", nullable = false, updatable = false)
    private UUID moderatorId;

    @Column(nullable = false, length = 40, updatable = false)
    @Enumerated(EnumType.STRING)
    private ModerationActionType action;

    @Column(name = "target_type", nullable = false, length = 24, updatable = false)
    @Enumerated(EnumType.STRING)
    private ModerationTargetType targetType;

    @Column(name = "target_id", nullable = false, updatable = false)
    private UUID targetId;

    @Column(length = 500, updatable = false)
    private String details;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ModerationAction() {
    }

    public ModerationAction(
            UUID id,
            UUID moderatorId,
            ModerationActionType action,
            ModerationTargetType targetType,
            UUID targetId,
            Instant createdAt
    ) {
        this(id, moderatorId, action, targetType, targetId, null, createdAt);
    }

    public ModerationAction(
            UUID id,
            UUID moderatorId,
            ModerationActionType action,
            ModerationTargetType targetType,
            UUID targetId,
            String details,
            Instant createdAt
    ) {
        this.id = id;
        this.moderatorId = moderatorId;
        this.action = action;
        this.targetType = targetType;
        this.targetId = targetId;
        this.details = details;
        this.createdAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getModeratorId() {
        return moderatorId;
    }

    public ModerationActionType getAction() {
        return action;
    }

    public ModerationTargetType getTargetType() {
        return targetType;
    }

    public UUID getTargetId() {
        return targetId;
    }

    public String getDetails() {
        return details;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
