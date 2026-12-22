package com.doghood.notifications.email;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "email_outbox")
public class EmailOutboxMessage {

    @Id
    private UUID id;

    @Column(name = "recipient_email", nullable = false, length = 320, updatable = false)
    private String recipientEmail;

    @Column(nullable = false, length = 200, updatable = false)
    private String subject;

    @Column(name = "body_text", length = 4000)
    private String bodyText;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "last_attempt_at")
    private Instant lastAttemptAt;

    @Column(name = "sent_at")
    private Instant sentAt;

    protected EmailOutboxMessage() {
    }

    public EmailOutboxMessage(
            UUID id,
            String recipientEmail,
            String subject,
            String bodyText,
            Instant createdAt
    ) {
        this.id = id;
        this.recipientEmail = recipientEmail;
        this.subject = subject;
        this.bodyText = bodyText;
        this.attempts = 0;
        this.createdAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public String getRecipientEmail() {
        return recipientEmail;
    }

    public String getSubject() {
        return subject;
    }

    public String getBodyText() {
        return bodyText;
    }

    public int getAttempts() {
        return attempts;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getLastAttemptAt() {
        return lastAttemptAt;
    }

    public Instant getSentAt() {
        return sentAt;
    }

    public void markSent(Instant now) {
        this.attempts += 1;
        this.lastAttemptAt = now;
        this.sentAt = now;
        // The body may contain a live verification link; drop it after delivery.
        this.bodyText = null;
    }

    public void markFailed(Instant now) {
        this.attempts += 1;
        this.lastAttemptAt = now;
    }
}
