package com.doghood.reminders.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.UUID;

public record ReminderRequest(
        @NotNull
        UUID dogId,

        @NotBlank
        @Size(max = 120)
        String title,

        @NotNull
        LocalDateTime dueLocal,

        @Pattern(regexp = "^(NONE|DAILY|WEEKLY|MONTHLY|YEARLY)$")
        String recurrence,

        @Pattern(regexp = "^(CARE|VACCINATION|TREATMENT|MEDICATION|GROOMING|WALK|FEEDING|OTHER)$")
        String category,

        @Size(max = 500)
        String details,

        UUID assigneeUserId
) {
}
