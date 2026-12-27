package com.doghood.reminders.service;

import com.doghood.common.security.AuthenticatedUser;
import com.doghood.household.repo.HouseholdMemberRepository;
import com.doghood.identity.domain.AppUser;
import com.doghood.identity.repo.AppUserRepository;
import com.doghood.owner.domain.OwnerProfile;
import com.doghood.owner.repo.OwnerProfileRepository;
import com.doghood.pets.api.exception.DogNotFoundException;
import com.doghood.pets.service.DogAccessService;
import com.doghood.pets.service.DogAccessService.DogAccess;
import com.doghood.reminders.api.dto.ReminderCompletionResponse;
import com.doghood.reminders.api.dto.ReminderRequest;
import com.doghood.reminders.api.dto.ReminderResponse;
import com.doghood.reminders.api.exception.ReminderInPastException;
import com.doghood.reminders.api.exception.ReminderNotActiveException;
import com.doghood.reminders.api.exception.ReminderNotFoundException;
import com.doghood.reminders.api.exception.ReminderValidationException;
import com.doghood.reminders.api.exception.TimezoneUnavailableException;
import com.doghood.reminders.domain.Reminder;
import com.doghood.reminders.domain.ReminderCategory;
import com.doghood.reminders.domain.ReminderCompletion;
import com.doghood.reminders.domain.ReminderRecurrence;
import com.doghood.reminders.domain.ReminderStatus;
import com.doghood.reminders.repo.ReminderCompletionRepository;
import com.doghood.reminders.repo.ReminderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class ReminderService {

    private final ReminderRepository reminders;
    private final ReminderCompletionRepository completions;
    private final DogAccessService dogs;
    private final OwnerProfileRepository profiles;
    private final HouseholdMemberRepository householdMembers;
    private final AppUserRepository users;

    public ReminderService(
            ReminderRepository reminders,
            ReminderCompletionRepository completions,
            DogAccessService dogs,
            OwnerProfileRepository profiles,
            HouseholdMemberRepository householdMembers,
            AppUserRepository users
    ) {
        this.reminders = reminders;
        this.completions = completions;
        this.dogs = dogs;
        this.profiles = profiles;
        this.householdMembers = householdMembers;
        this.users = users;
    }

    @Transactional
    public ReminderResponse create(AuthenticatedUser owner, ReminderRequest request) {
        DogAccess dog = dogs.requireWriteAccess(owner, request.dogId());
        String timeZone = ownerTimeZone(owner);
        ZoneId zone = ZoneId.of(timeZone);

        Instant dueAt = request.dueLocal().atZone(zone).toInstant();
        Instant now = Instant.now();
        if (!dueAt.isAfter(now)) {
            throw new ReminderInPastException();
        }

        UUID assigneeUserId = validateAssignee(dog, request.assigneeUserId());
        String details = normalizeDetails(request.details());
        Reminder reminder = new Reminder(
                UUID.randomUUID(),
                dog.id(),
                request.title().trim(),
                dueAt,
                timeZone,
                recurrenceFrom(request.recurrence()),
                categoryFrom(request.category()),
                details,
                assigneeUserId,
                now
        );
        reminders.saveAndFlush(reminder);
        return toResponse(reminder, dog.name(), List.of(), emailOf(assigneeUserId));
    }

    @Transactional(readOnly = true)
    public List<ReminderResponse> list(AuthenticatedUser owner, UUID dogId) {
        Map<UUID, String> dogNames = new HashMap<>();
        List<Reminder> owned;

        if (dogId != null) {
            DogAccess dog = dogs.requireReadAccess(owner, dogId);
            dogNames.put(dog.id(), dog.name());
            owned = reminders.findForDog(dogId);
        } else {
            List<DogAccess> ownedDogs = dogs.listAccessibleDogs(owner);
            if (ownedDogs.isEmpty()) {
                return List.of();
            }
            for (DogAccess dog : ownedDogs) {
                dogNames.put(dog.id(), dog.name());
            }
            owned = reminders.findForDogs(dogNames.keySet());
        }

        if (owned.isEmpty()) {
            return List.of();
        }

        List<UUID> ids = owned.stream().map(Reminder::getId).toList();
        Map<UUID, List<ReminderCompletion>> historyByReminder = new HashMap<>();
        for (ReminderCompletion completion
                : completions.findAllByReminderIdInOrderByCompletedAtDesc(ids)) {
            historyByReminder
                    .computeIfAbsent(completion.getReminderId(), ignored -> new ArrayList<>())
                    .add(completion);
        }

        Map<UUID, String> assigneeEmails = new HashMap<>();
        Set<UUID> assigneeIds = new java.util.HashSet<>();
        for (Reminder reminder : owned) {
            if (reminder.getAssigneeUserId() != null) {
                assigneeIds.add(reminder.getAssigneeUserId());
            }
        }
        for (AppUser user : users.findAllById(assigneeIds)) {
            assigneeEmails.put(user.getId(), user.getEmail());
        }

        return owned.stream()
                .map(reminder -> toResponse(
                        reminder,
                        dogNames.getOrDefault(reminder.getDogId(), ""),
                        historyByReminder.getOrDefault(reminder.getId(), List.of()),
                        assigneeEmails.get(reminder.getAssigneeUserId())
                ))
                .toList();
    }

    @Transactional
    public ReminderResponse complete(AuthenticatedUser owner, UUID reminderId) {
        Reminder reminder = reminders.findById(reminderId)
                .orElseThrow(ReminderNotFoundException::new);
        try {
            // Any household role (including MEMBER) may mark a family reminder done.
            dogs.requireReadAccess(owner, reminder.getDogId());
        } catch (DogNotFoundException exception) {
            throw new ReminderNotFoundException();
        }
        if (reminder.getStatus() != ReminderStatus.ACTIVE) {
            throw new ReminderNotActiveException();
        }

        Instant now = Instant.now();
        Instant nextDueAt = reminder.getRecurrence().nextAfter(
                reminder.getDueAt(),
                ZoneId.of(reminder.getTimeZone()),
                now
        );

        ReminderCompletion completion = new ReminderCompletion(
                UUID.randomUUID(),
                reminder.getId(),
                reminder.getDueAt(),
                now,
                owner.userId(),
                nextDueAt
        );
        completions.saveAndFlush(completion);

        if (nextDueAt == null) {
            reminder.complete(now);
        } else {
            reminder.reschedule(nextDueAt, now);
        }
        reminders.saveAndFlush(reminder);

        DogAccess dog = dogs.requireReadAccess(owner, reminder.getDogId());
        List<ReminderCompletion> history =
                completions.findAllByReminderIdOrderByCompletedAtDesc(reminder.getId());
        return toResponse(reminder, dog.name(), history, emailOf(reminder.getAssigneeUserId()));
    }

    @Transactional
    public void delete(AuthenticatedUser owner, UUID reminderId) {
        Reminder reminder = reminders.findById(reminderId)
                .orElseThrow(ReminderNotFoundException::new);
        try {
            dogs.requireWriteAccess(owner, reminder.getDogId());
        } catch (DogNotFoundException exception) {
            throw new ReminderNotFoundException();
        }
        reminders.delete(reminder);
    }

    private String ownerTimeZone(AuthenticatedUser owner) {
        OwnerProfile profile = profiles.findByUserId(owner.userId())
                .orElseThrow(TimezoneUnavailableException::new);
        if (profile.getCity() == null) {
            throw new TimezoneUnavailableException();
        }
        try {
            return ZoneId.of(profile.getCity().getTimeZone()).getId();
        } catch (DateTimeException exception) {
            throw new TimezoneUnavailableException();
        }
    }

    private ReminderRecurrence recurrenceFrom(String value) {
        if (value == null || value.isBlank()) {
            return ReminderRecurrence.NONE;
        }
        try {
            return ReminderRecurrence.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new ReminderValidationException();
        }
    }

    private ReminderCategory categoryFrom(String value) {
        if (value == null || value.isBlank()) {
            return ReminderCategory.OTHER;
        }
        try {
            return ReminderCategory.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new ReminderValidationException();
        }
    }

    private String normalizeDetails(String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.trim();
        if (value.isEmpty()) {
            return null;
        }
        if (value.length() > 500) {
            throw new ReminderValidationException();
        }
        return value;
    }

    /**
     * An assignee must be the dog owner or a current household member of the
     * owner; arbitrary user ids are rejected without revealing whether they exist.
     */
    private UUID validateAssignee(DogAccess dog, UUID assigneeUserId) {
        if (assigneeUserId == null) {
            return null;
        }
        boolean owner = assigneeUserId.equals(dog.ownerId());
        boolean member = !owner
                && householdMembers.existsByOwnerIdAndMemberUserId(dog.ownerId(), assigneeUserId);
        if (!owner && !member) {
            throw new ReminderValidationException();
        }
        boolean active = users.findById(assigneeUserId)
                .filter(user -> !user.isDeleted() && user.isEnabled())
                .isPresent();
        if (!active) {
            throw new ReminderValidationException();
        }
        return assigneeUserId;
    }

    private String emailOf(UUID userId) {
        if (userId == null) {
            return null;
        }
        return users.findById(userId).map(AppUser::getEmail).orElse(null);
    }

    private ReminderResponse toResponse(
            Reminder reminder,
            String dogName,
            List<ReminderCompletion> history,
            String assigneeEmail
    ) {
        List<ReminderCompletionResponse> historyResponses = history.stream()
                .map(completion -> new ReminderCompletionResponse(
                        completion.getId(),
                        completion.getDueAt(),
                        completion.getCompletedAt(),
                        completion.getNextDueAt()
                ))
                .toList();

        return new ReminderResponse(
                reminder.getId(),
                reminder.getDogId(),
                dogName,
                reminder.getTitle(),
                reminder.getDueAt(),
                reminder.getTimeZone(),
                reminder.getRecurrence().name(),
                reminder.getCategory().name(),
                reminder.getDetails(),
                reminder.getAssigneeUserId(),
                assigneeEmail,
                reminder.getStatus().name(),
                reminder.getCreatedAt(),
                reminder.getUpdatedAt(),
                historyResponses
        );
    }
}
