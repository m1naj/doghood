package com.doghood.reminders.api.dto;

import java.time.Instant;
import java.util.UUID;

public record ReminderCompletionResponse(
        UUID id,
        Instant dueAt,
        Instant completedAt,
        Instant nextDueAt
) {
}
