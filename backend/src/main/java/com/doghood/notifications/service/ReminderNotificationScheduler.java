package com.doghood.notifications.service;

import com.doghood.reminders.domain.ReminderStatus;
import com.doghood.reminders.repo.ReminderRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Scans for due reminders and delegates each one to a transactional processor.
 */
@Component
public class ReminderNotificationScheduler {

    public static final int BATCH_SIZE = 100;

    private final ReminderRepository reminders;
    private final ReminderNotificationProcessor processor;

    public ReminderNotificationScheduler(
            ReminderRepository reminders,
            ReminderNotificationProcessor processor
    ) {
        this.reminders = reminders;
        this.processor = processor;
    }

    @Scheduled(
            fixedDelayString = "${doghood.notifications.reminder-scan-interval-ms:60000}",
            initialDelayString = "${doghood.notifications.reminder-scan-initial-delay-ms:15000}"
    )
    public void scan() {
        scan(Instant.now());
    }

    public int scan(Instant now) {
        List<UUID> due = reminders.findDueForNotification(
                ReminderStatus.ACTIVE,
                now,
                PageRequest.of(0, BATCH_SIZE)
        );
        int processed = 0;
        for (UUID reminderId : due) {
            if (processor.notifyDue(reminderId, now)) {
                processed++;
            }
        }
        return processed;
    }
}
