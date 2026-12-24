package com.doghood.notifications.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

public record UpdateNotificationPreferencesRequest(
        @NotNull @Valid TopicPreferenceRequest reminders,
        @NotNull @Valid TopicPreferenceRequest lostPets,
        @NotNull @Valid TopicPreferenceRequest moderation,
        @NotNull @Valid TopicPreferenceRequest community
) {
}
