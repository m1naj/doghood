package com.doghood.identity.service;

import com.doghood.identity.api.dto.AuthResponse;
import com.doghood.identity.api.dto.LoginRequest;
import com.doghood.identity.api.dto.RegisterRequest;
import com.doghood.identity.api.exception.DuplicateEmailException;
import com.doghood.identity.api.exception.InvalidCredentialsException;
import com.doghood.identity.domain.AppUser;
import com.doghood.identity.domain.AuthSession;
import com.doghood.identity.repo.AppUserRepository;
import com.doghood.identity.repo.AuthSessionRepository;
import com.doghood.owner.api.dto.OwnerProfileResponse;
import com.doghood.owner.service.OwnerProfileService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

@Service
public class AuthService {

    private final AppUserRepository users;
    private final AuthSessionRepository sessions;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokens;
    private final OwnerProfileService profiles;
    private final Duration sessionTtl;

    public AuthService(
            AppUserRepository users,
            AuthSessionRepository sessions,
            PasswordEncoder passwordEncoder,
            TokenService tokens,
            OwnerProfileService profiles,
            @Value("${doghood.auth.session-ttl:PT12H}") Duration sessionTtl
    ) {
        this.users = users;
        this.sessions = sessions;
        this.passwordEncoder = passwordEncoder;
        this.tokens = tokens;
        this.profiles = profiles;
        this.sessionTtl = sessionTtl;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = normalizeEmail(request.email());
        if (users.existsByEmail(email)) {
            throw new DuplicateEmailException();
        }

        AppUser user = users.save(new AppUser(
                UUID.randomUUID(),
                email,
                passwordEncoder.encode(request.password()),
                Instant.now()
        ));
        return issueSession(user, profiles.createFor(user));
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        AppUser user = users.findByEmail(normalizeEmail(request.email()))
                .filter(AppUser::isEnabled)
                .orElseThrow(InvalidCredentialsException::new);

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new InvalidCredentialsException();
        }

        return issueSession(user, profiles.getForUser(user.getId()));
    }

    @Transactional
    public void logout(String token) {
        sessions.findByTokenHashAndRevokedAtIsNull(tokens.hash(token))
                .ifPresent(session -> session.revoke(Instant.now()));
    }

    private AuthResponse issueSession(AppUser user, OwnerProfileResponse profile) {
        String token = tokens.newToken();
        Instant now = Instant.now();
        Instant expiresAt = now.plus(sessionTtl);

        sessions.save(new AuthSession(
                UUID.randomUUID(),
                user,
                tokens.hash(token),
                now,
                expiresAt
        ));

        return new AuthResponse(token, "Bearer", expiresAt, profile);
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
