package com.doghood.notifications.api.dto;

import jakarta.validation.constraints.NotNull;

public record TopicPreferenceRequest(
        @NotNull Boolean email,
        @NotNull Boolean push
) {
}
