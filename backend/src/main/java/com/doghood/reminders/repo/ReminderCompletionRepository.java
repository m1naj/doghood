package com.doghood.reminders.repo;

import com.doghood.reminders.domain.ReminderCompletion;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface ReminderCompletionRepository extends JpaRepository<ReminderCompletion, UUID> {

    List<ReminderCompletion> findAllByReminderIdOrderByCompletedAtDesc(UUID reminderId);

    List<ReminderCompletion> findAllByReminderIdInOrderByCompletedAtDesc(Collection<UUID> reminderIds);
}
