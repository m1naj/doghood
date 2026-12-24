package com.doghood.notifications.api.dto;

import com.doghood.notifications.domain.TopicPreference;

public record NotificationSettingsResponse(
        TopicPreference reminders,
        TopicPreference lostPets,
        TopicPreference moderation,
        TopicPreference community,
        PushSettings push
) {

    /**
     * {@code vapidPublicKey} is browser-visible by design; subscription keys
     * and endpoints are never returned.
     */
    public record PushSettings(
            boolean configured,
            String vapidPublicKey,
            int subscriptions
    ) {
    }
}
