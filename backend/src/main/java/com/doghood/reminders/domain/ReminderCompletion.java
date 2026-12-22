package com.doghood.reminders.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "reminder_completions")
public class ReminderCompletion {

    @Id
    private UUID id;

    @Column(name = "reminder_id", nullable = false, updatable = false)
    private UUID reminderId;

    @Column(name = "due_at", nullable = false, updatable = false)
    private Instant dueAt;

    @Column(name = "completed_at", nullable = false, updatable = false)
    private Instant completedAt;

    @Column(name = "completed_by", nullable = false, updatable = false)
    private UUID completedBy;

    @Column(name = "next_due_at", updatable = false)
    private Instant nextDueAt;

    protected ReminderCompletion() {
    }

    public ReminderCompletion(
            UUID id,
            UUID reminderId,
            Instant dueAt,
            Instant completedAt,
            UUID completedBy,
            Instant nextDueAt
    ) {
        this.id = id;
        this.reminderId = reminderId;
        this.dueAt = dueAt;
        this.completedAt = completedAt;
        this.completedBy = completedBy;
        this.nextDueAt = nextDueAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getReminderId() {
        return reminderId;
    }

    public Instant getDueAt() {
        return dueAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public UUID getCompletedBy() {
        return completedBy;
    }

    public Instant getNextDueAt() {
        return nextDueAt;
    }
}
