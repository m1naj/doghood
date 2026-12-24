package com.doghood.notifications.service;

import com.doghood.household.domain.HouseholdMember;
import com.doghood.household.repo.HouseholdMemberRepository;
import com.doghood.pets.domain.Dog;
import com.doghood.pets.repo.DogRepository;
import com.doghood.reminders.domain.Reminder;
import com.doghood.reminders.repo.ReminderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Processes one due reminder occurrence in its own transaction. The row lock
 * and last_notified_due_at marker prevent duplicate sends when several
 * scheduler instances scan concurrently and re-arm recurring reminders on the
 * next dueAt.
 */
@Service
public class ReminderNotificationProcessor {

    private final ReminderRepository reminders;
    private final DogRepository dogs;
    private final HouseholdMemberRepository members;
    private final NotificationService notifications;

    public ReminderNotificationProcessor(
            ReminderRepository reminders,
            DogRepository dogs,
            HouseholdMemberRepository members,
            NotificationService notifications
    ) {
        this.reminders = reminders;
        this.dogs = dogs;
        this.members = members;
        this.notifications = notifications;
    }

    @Transactional
    public boolean notifyDue(UUID reminderId, Instant now) {
        Reminder reminder = reminders.findForUpdate(reminderId).orElse(null);
        if (reminder == null || !reminder.needsDueNotification(now)) {
            return false;
        }
        Dog dog = dogs.findById(reminder.getDogId()).orElse(null);
        if (dog == null) {
            return false;
        }
        Set<UUID> recipients = new LinkedHashSet<>();
        recipients.add(dog.getOwnerId());
        for (HouseholdMember member : members.findAllByOwnerIdOrderByCreatedAtAsc(dog.getOwnerId())) {
            recipients.add(member.getMemberUserId());
        }
        notifications.notifyReminderDue(reminder, dog, recipients);
        reminder.markDueNotified(now);
        reminders.save(reminder);
        return true;
    }
}
