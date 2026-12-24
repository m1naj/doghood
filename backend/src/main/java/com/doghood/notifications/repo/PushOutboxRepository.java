package com.doghood.notifications.repo;

import com.doghood.notifications.domain.PushOutboxMessage;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface PushOutboxRepository extends JpaRepository<PushOutboxMessage, UUID> {

    @Query("""
            select message from PushOutboxMessage message
            where message.nextAttemptAt <= :now and message.attempts < :maxAttempts
            order by message.nextAttemptAt asc, message.createdAt asc, message.id asc
            """)
    List<PushOutboxMessage> findPending(
            @Param("now") Instant now,
            @Param("maxAttempts") int maxAttempts,
            Pageable pageable
    );

    @Modifying
    @Transactional
    @Query("delete from PushOutboxMessage message where message.subscriptionId = :subscriptionId")
    int deleteBySubscriptionId(@Param("subscriptionId") UUID subscriptionId);

    @Modifying
    @Transactional
    @Query("delete from PushOutboxMessage message where message.userId = :userId")
    int deleteByUserId(@Param("userId") UUID userId);
}
