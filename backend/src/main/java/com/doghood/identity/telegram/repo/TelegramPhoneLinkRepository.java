package com.doghood.identity.telegram.repo;

import com.doghood.identity.telegram.domain.TelegramLinkStatus;
import com.doghood.identity.telegram.domain.TelegramPhoneLink;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TelegramPhoneLinkRepository extends JpaRepository<TelegramPhoneLink, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select link from TelegramPhoneLink link where link.tokenHash = :tokenHash")
    Optional<TelegramPhoneLink> findForUpdateByTokenHash(@Param("tokenHash") String tokenHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select link from TelegramPhoneLink link
            where link.telegramUserId = :telegramUserId
              and link.status = :status
            order by link.createdAt desc, link.id desc
            """)
    List<TelegramPhoneLink> findForUpdateByTelegramUserIdAndStatus(
            @Param("telegramUserId") Long telegramUserId,
            @Param("status") TelegramLinkStatus status,
            Pageable pageable
    );

    Optional<TelegramPhoneLink> findFirstByUserIdOrderByCreatedAtDescIdDesc(UUID userId);

    @Modifying
    @Query("""
            update TelegramPhoneLink link
            set link.status = :cancelled,
                link.consumedAt = :now
            where link.userId = :userId
              and link.status = :pending
            """)
    int cancelPendingForUser(
            @Param("userId") UUID userId,
            @Param("pending") TelegramLinkStatus pending,
            @Param("cancelled") TelegramLinkStatus cancelled,
            @Param("now") Instant now
    );

    @Modifying
    @Query("delete from TelegramPhoneLink link where link.userId = :userId")
    int deleteAllByUserId(@Param("userId") UUID userId);
}
