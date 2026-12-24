package com.doghood.notifications.api.dto;

import java.time.Instant;
import java.util.UUID;

public record PushSubscriptionResponse(
        UUID id,
        Instant createdAt,
        Instant updatedAt
) {
}
