package com.doghood.reminders.api.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ReminderResponse(
        UUID id,
        UUID dogId,
        String dogName,
        String title,
        Instant dueAt,
        String timeZone,
        String recurrence,
        String category,
        String details,
        UUID assigneeUserId,
        String assigneeEmail,
        String status,
        Instant createdAt,
        Instant updatedAt,
        List<ReminderCompletionResponse> history
) {
}
