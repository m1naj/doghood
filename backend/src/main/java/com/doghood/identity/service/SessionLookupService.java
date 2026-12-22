package com.doghood.identity.service;

import com.doghood.common.security.AuthenticatedUser;
import com.doghood.identity.domain.AppUser;
import com.doghood.identity.domain.AuthSession;
import com.doghood.identity.repo.AuthSessionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

@Service
public class SessionLookupService {

    private final AuthSessionRepository sessions;
    private final TokenService tokens;

    public SessionLookupService(AuthSessionRepository sessions, TokenService tokens) {
        this.sessions = sessions;
        this.tokens = tokens;
    }

    @Transactional(readOnly = true)
    public Optional<AuthenticatedUser> authenticate(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }

        return sessions.findByTokenHashAndRevokedAtIsNull(tokens.hash(token))
                .filter(session -> session.isActive(Instant.now()))
                .map(AuthSession::getUser)
                .filter(AppUser::isEnabled)
                .filter(AppUser::isEmailVerified)
                .map(user -> new AuthenticatedUser(user.getId(), user.getEmail(), user.getRole()));
    }
}
