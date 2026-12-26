package com.doghood.identity.repo;

import com.doghood.identity.domain.AuthSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface AuthSessionRepository extends JpaRepository<AuthSession, UUID> {

    Optional<AuthSession> findByTokenHashAndRevokedAtIsNull(String tokenHash);

    @Modifying(flushAutomatically = true)
    @Query("update AuthSession session set session.revokedAt = :now "
            + "where session.user.id = :userId and session.revokedAt is null")
    int revokeAllForUser(@Param("userId") UUID userId, @Param("now") Instant now);

    @Modifying(flushAutomatically = true)
    @Query("update AuthSession session set session.revokedAt = :now "
            + "where session.user.id = :userId and session.revokedAt is null "
            + "and session.tokenHash <> :keepTokenHash")
    int revokeAllForUserExceptTokenHash(
            @Param("userId") UUID userId,
            @Param("keepTokenHash") String keepTokenHash,
            @Param("now") Instant now
    );
}
