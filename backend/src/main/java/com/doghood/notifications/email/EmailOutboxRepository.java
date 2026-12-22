package com.doghood.notifications.email;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface EmailOutboxRepository extends JpaRepository<EmailOutboxMessage, UUID> {

    @Query("""
            select message from EmailOutboxMessage message
            where message.sentAt is null and message.attempts < :maxAttempts
            order by message.createdAt asc, message.id asc
            """)
    List<EmailOutboxMessage> findPending(@Param("maxAttempts") int maxAttempts, Pageable pageable);
}
