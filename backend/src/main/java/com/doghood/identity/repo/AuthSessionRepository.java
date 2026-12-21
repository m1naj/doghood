package com.doghood.identity.repo;

import com.doghood.identity.domain.AuthSession;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface AuthSessionRepository extends JpaRepository<AuthSession, UUID> {

    Optional<AuthSession> findByTokenHashAndRevokedAtIsNull(String tokenHash);
}
