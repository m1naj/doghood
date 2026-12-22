package com.doghood.reminders.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;

class ReminderRecurrenceTest {

    @Test
    void dailyRecurrenceKeepsLocalWallClockTimeAcrossDst() {
        ZoneId berlin = ZoneId.of("Europe/Berlin");
        // 2026-03-28 09:00 CET (UTC+1); DST starts on 2026-03-29.
        Instant due = Instant.parse("2026-03-28T08:00:00Z");

        Instant next = ReminderRecurrence.DAILY.nextAfter(due, berlin, due);

        assertThat(next).isEqualTo(Instant.parse("2026-03-29T07:00:00Z"));
    }

    @Test
    void monthlyRecurrenceClampsToEndOfShorterMonth() {
        ZoneId moscow = ZoneId.of("Europe/Moscow");
        Instant due = Instant.parse("2026-01-31T06:00:00Z");

        Instant next = ReminderRecurrence.MONTHLY.nextAfter(due, moscow, due);
        Instant afterNext = ReminderRecurrence.MONTHLY.nextAfter(next, moscow, due);

        assertThat(next).isEqualTo(Instant.parse("2026-02-28T06:00:00Z"));
        assertThat(afterNext).isEqualTo(Instant.parse("2026-03-28T06:00:00Z"));
    }

    @Test
    void recurringReminderSkipsOccurrencesThatAreAlreadyInThePast() {
        ZoneId moscow = ZoneId.of("Europe/Moscow");
        Instant due = Instant.parse("2026-01-01T06:00:00Z");
        Instant now = Instant.parse("2026-01-20T12:00:00Z");

        Instant next = ReminderRecurrence.WEEKLY.nextAfter(due, moscow, now);

        assertThat(next).isEqualTo(Instant.parse("2026-01-22T06:00:00Z"));
    }

    @Test
    void noneRecurrenceHasNoNextOccurrence() {
        Instant due = Instant.parse("2026-01-01T06:00:00Z");

        assertThat(ReminderRecurrence.NONE.nextAfter(due, ZoneId.of("Europe/Moscow"), due)).isNull();
    }
}
