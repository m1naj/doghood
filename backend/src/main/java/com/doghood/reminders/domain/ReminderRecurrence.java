package com.doghood.reminders.domain;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;

public enum ReminderRecurrence {
    NONE,
    DAILY,
    WEEKLY,
    MONTHLY,
    YEARLY;

    /**
     * Returns the first occurrence strictly after {@code notBefore}, preserving the
     * local wall-clock time in {@code zone}. Calendar clamping applies at month ends
     * (for example 31 January + 1 month = 28 February in a non-leap year).
     */
    public Instant nextAfter(Instant currentDueAt, ZoneId zone, Instant notBefore) {
        if (this == NONE) {
            return null;
        }
        ZonedDateTime candidate = currentDueAt.atZone(zone);
        do {
            candidate = advance(candidate);
        } while (!candidate.toInstant().isAfter(notBefore));
        return candidate.toInstant();
    }

    private ZonedDateTime advance(ZonedDateTime value) {
        return switch (this) {
            case DAILY -> value.plusDays(1);
            case WEEKLY -> value.plusWeeks(1);
            case MONTHLY -> value.plusMonths(1);
            case YEARLY -> value.plusYears(1);
            case NONE -> throw new IllegalStateException("NONE has no next occurrence");
        };
    }
}
