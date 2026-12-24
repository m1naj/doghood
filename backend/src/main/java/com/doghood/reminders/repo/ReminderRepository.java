package com.doghood.reminders.repo;

import com.doghood.reminders.domain.Reminder;
import com.doghood.reminders.domain.ReminderStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ReminderRepository extends JpaRepository<Reminder, UUID> {

    @Query("""
            select r.id from Reminder r
            where r.status = :status and r.dueAt <= :now
              and (r.lastNotifiedDueAt is null or r.lastNotifiedDueAt < r.dueAt)
            order by r.dueAt asc, r.id asc
            """)
    List<UUID> findDueForNotification(
            @Param("status") ReminderStatus status,
            @Param("now") Instant now,
            Pageable pageable
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Reminder r where r.id = :id")
    Optional<Reminder> findForUpdate(@Param("id") UUID id);

    @Query("""
            select r from Reminder r
            where r.dogId in (select d.id from Dog d where d.ownerId = :ownerId)
            order by r.dueAt asc, r.createdAt asc
            """)
    List<Reminder> findForOwner(@Param("ownerId") UUID ownerId);

    @Query("""
            select r from Reminder r
            where r.id = :id
              and r.dogId in (select d.id from Dog d where d.ownerId = :ownerId)
            """)
    Optional<Reminder> findOwnedById(@Param("id") UUID id, @Param("ownerId") UUID ownerId);

    @Query("""
            select r from Reminder r
            where r.dogId = :dogId
            order by r.dueAt asc, r.createdAt asc
            """)
    List<Reminder> findForDog(@Param("dogId") UUID dogId);

    @Query("""
            select r from Reminder r
            where r.dogId in :dogIds
            order by r.dueAt asc, r.createdAt asc
            """)
    List<Reminder> findForDogs(@Param("dogIds") Collection<UUID> dogIds);
}
