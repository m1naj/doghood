package com.doghood.reminders.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "reminders")
public class Reminder {

    @Id
    private UUID id;

    @Column(name = "dog_id", nullable = false, updatable = false)
    private UUID dogId;

    @Column(nullable = false, length = 120)
    private String title;

    @Column(name = "due_at", nullable = false)
    private Instant dueAt;

    @Column(name = "time_zone", nullable = false, length = 64, updatable = false)
    private String timeZone;

    @Column(nullable = false, length = 16, updatable = false)
    @Enumerated(EnumType.STRING)
    private ReminderRecurrence recurrence;

    @Column(nullable = false, length = 24)
    @Enumerated(EnumType.STRING)
    private ReminderCategory category;

    @Column(length = 500)
    private String details;

    @Column(name = "assignee_user_id")
    private UUID assigneeUserId;

    @Column(nullable = false, length = 16)
    @Enumerated(EnumType.STRING)
    private ReminderStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "last_notified_due_at")
    private Instant lastNotifiedDueAt;

    protected Reminder() {
    }

    public Reminder(
            UUID id,
            UUID dogId,
            String title,
            Instant dueAt,
            String timeZone,
            ReminderRecurrence recurrence,
            ReminderCategory category,
            String details,
            UUID assigneeUserId,
            Instant now
    ) {
        this.id = id;
        this.dogId = dogId;
        this.title = title;
        this.dueAt = dueAt;
        this.timeZone = timeZone;
        this.recurrence = recurrence;
        this.category = category == null ? ReminderCategory.OTHER : category;
        this.details = details;
        this.assigneeUserId = assigneeUserId;
        this.status = ReminderStatus.ACTIVE;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void reschedule(Instant nextDueAt, Instant now) {
        this.dueAt = nextDueAt;
        this.updatedAt = now;
    }

    public void complete(Instant now) {
        this.status = ReminderStatus.COMPLETED;
        this.updatedAt = now;
    }

    /** True for an active reminder whose current due instant has not been notified yet. */
    public boolean needsDueNotification(Instant now) {
        return status == ReminderStatus.ACTIVE
                && dueAt != null
                && !dueAt.isAfter(now)
                && (lastNotifiedDueAt == null || lastNotifiedDueAt.isBefore(dueAt));
    }

    /** Marks the current due occurrence as notified; rescheduling a later dueAt re-arms it. */
    public void markDueNotified(Instant at) {
        this.lastNotifiedDueAt = at;
    }

    public Instant getLastNotifiedDueAt() {
        return lastNotifiedDueAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getDogId() {
        return dogId;
    }

    public String getTitle() {
        return title;
    }

    public Instant getDueAt() {
        return dueAt;
    }

    public String getTimeZone() {
        return timeZone;
    }

    public ReminderRecurrence getRecurrence() {
        return recurrence;
    }

    public ReminderCategory getCategory() {
        return category;
    }

    public String getDetails() {
        return details;
    }

    public UUID getAssigneeUserId() {
        return assigneeUserId;
    }

    public ReminderStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
