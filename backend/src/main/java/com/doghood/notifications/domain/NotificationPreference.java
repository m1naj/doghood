package com.doghood.notifications.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "notification_preferences")
public class NotificationPreference {

    @Id
    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "reminders_email", nullable = false)
    private boolean remindersEmail;

    @Column(name = "reminders_push", nullable = false)
    private boolean remindersPush;

    @Column(name = "lost_pets_email", nullable = false)
    private boolean lostPetsEmail;

    @Column(name = "lost_pets_push", nullable = false)
    private boolean lostPetsPush;

    @Column(name = "moderation_email", nullable = false)
    private boolean moderationEmail;

    @Column(name = "moderation_push", nullable = false)
    private boolean moderationPush;

    @Column(name = "community_email", nullable = false)
    private boolean communityEmail;

    @Column(name = "community_push", nullable = false)
    private boolean communityPush;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected NotificationPreference() {
    }

    public static TopicPreference defaultPreferenceFor(NotificationTopic topic) {
        return switch (topic) {
            case REMINDERS, LOST_PETS, MODERATION -> new TopicPreference(true, true);
            case COMMUNITY -> new TopicPreference(false, false);
        };
    }

    public NotificationPreference(UUID userId, Instant now) {
        this.userId = userId;
        // Defaults: reminders, lost pets and moderation are on; community activity is opt-in.
        this.remindersEmail = true;
        this.remindersPush = true;
        this.lostPetsEmail = true;
        this.lostPetsPush = true;
        this.moderationEmail = true;
        this.moderationPush = true;
        this.communityEmail = false;
        this.communityPush = false;
        this.updatedAt = now;
    }

    public TopicPreference preferenceFor(NotificationTopic topic) {
        return switch (topic) {
            case REMINDERS -> new TopicPreference(remindersEmail, remindersPush);
            case LOST_PETS -> new TopicPreference(lostPetsEmail, lostPetsPush);
            case MODERATION -> new TopicPreference(moderationEmail, moderationPush);
            case COMMUNITY -> new TopicPreference(communityEmail, communityPush);
        };
    }

    public void update(NotificationTopic topic, boolean email, boolean push, Instant now) {
        switch (topic) {
            case REMINDERS -> {
                remindersEmail = email;
                remindersPush = push;
            }
            case LOST_PETS -> {
                lostPetsEmail = email;
                lostPetsPush = push;
            }
            case MODERATION -> {
                moderationEmail = email;
                moderationPush = push;
            }
            case COMMUNITY -> {
                communityEmail = email;
                communityPush = push;
            }
        }
        updatedAt = now;
    }

    public UUID getUserId() {
        return userId;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
