package com.doghood.identity.service;

import com.doghood.identity.api.dto.AuthResponse;
import com.doghood.identity.api.dto.ChangePasswordRequest;
import com.doghood.identity.api.dto.LoginRequest;
import com.doghood.identity.api.dto.RegisterRequest;
import com.doghood.identity.api.dto.RegisterResponse;
import com.doghood.identity.api.dto.ResetPasswordRequest;
import com.doghood.identity.api.exception.AccountBlockedException;
import com.doghood.identity.api.exception.DuplicateEmailException;
import com.doghood.identity.api.exception.EmailNotVerifiedException;
import com.doghood.identity.api.exception.InvalidCredentialsException;
import com.doghood.identity.api.exception.InvalidCurrentPasswordException;
import com.doghood.identity.api.exception.InvalidPasswordResetTokenException;
import com.doghood.identity.api.exception.InvalidVerificationTokenException;
import com.doghood.identity.api.exception.PasswordUnchangedException;
import com.doghood.identity.domain.AppUser;
import com.doghood.identity.domain.AuthSession;
import com.doghood.identity.domain.EmailVerificationToken;
import com.doghood.identity.domain.PasswordResetToken;
import com.doghood.identity.repo.AppUserRepository;
import com.doghood.identity.repo.AuthSessionRepository;
import com.doghood.identity.repo.EmailVerificationTokenRepository;
import com.doghood.identity.repo.PasswordResetTokenRepository;
import com.doghood.notifications.email.EmailOutboxService;
import com.doghood.owner.api.dto.OwnerProfileResponse;
import com.doghood.owner.service.OwnerProfileService;
import com.doghood.platform.ratelimit.RateLimitRule;
import com.doghood.platform.ratelimit.RateLimitService;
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
    private final EmailVerificationTokenRepository verificationTokens;
    private final PasswordResetTokenRepository passwordResetTokens;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokens;
    private final OwnerProfileService profiles;
    private final EmailOutboxService emailOutbox;
    private final RateLimitService rateLimits;
    private final Duration sessionTtl;
    private final Duration verificationTtl;
    private final Duration resendCooldown;
    private final String verificationUrlBase;
    private final Duration passwordResetTtl;
    private final String passwordResetUrlBase;

    public AuthService(
            AppUserRepository users,
            AuthSessionRepository sessions,
            EmailVerificationTokenRepository verificationTokens,
            PasswordResetTokenRepository passwordResetTokens,
            PasswordEncoder passwordEncoder,
            TokenService tokens,
            OwnerProfileService profiles,
            EmailOutboxService emailOutbox,
            RateLimitService rateLimits,
            @Value("${doghood.auth.session-ttl:PT12H}") Duration sessionTtl,
            @Value("${doghood.auth.verification-ttl:PT24H}") Duration verificationTtl,
            @Value("${doghood.auth.resend-cooldown:PT60S}") Duration resendCooldown,
            @Value("${doghood.auth.verification-url-base:http://localhost:3000/verify-email}")
            String verificationUrlBase,
            @Value("${doghood.auth.password-reset-ttl:PT30M}") Duration passwordResetTtl,
            @Value("${doghood.auth.password-reset-url-base:http://localhost:3000/reset-password}")
            String passwordResetUrlBase
    ) {
        if (verificationTtl.isZero() || verificationTtl.isNegative()) {
            throw new IllegalArgumentException("Verification TTL must be positive");
        }
        if (resendCooldown.isNegative()) {
            throw new IllegalArgumentException("Resend cooldown must not be negative");
        }
        if (passwordResetTtl.isZero() || passwordResetTtl.isNegative()
                || passwordResetTtl.compareTo(Duration.ofHours(24)) > 0) {
            throw new IllegalArgumentException("Password reset TTL must be positive and at most 24 hours");
        }
        String base = trimTrailingSlashes(verificationUrlBase);
        if (base.isEmpty()) {
            throw new IllegalArgumentException("Verification URL base must not be blank");
        }
        String resetBase = trimTrailingSlashes(passwordResetUrlBase);
        if (resetBase.isEmpty()) {
            throw new IllegalArgumentException("Password reset URL base must not be blank");
        }
        this.users = users;
        this.sessions = sessions;
        this.verificationTokens = verificationTokens;
        this.passwordResetTokens = passwordResetTokens;
        this.passwordEncoder = passwordEncoder;
        this.tokens = tokens;
        this.profiles = profiles;
        this.emailOutbox = emailOutbox;
        this.rateLimits = rateLimits;
        this.sessionTtl = sessionTtl;
        this.verificationTtl = verificationTtl;
        this.resendCooldown = resendCooldown;
        this.verificationUrlBase = base;
        this.passwordResetTtl = passwordResetTtl;
        this.passwordResetUrlBase = resetBase;
    }

    @Transactional
    public RegisterResponse register(RegisterRequest request) {
        String email = normalizeEmail(request.email());
        if (users.existsByEmail(email)) {
            throw new DuplicateEmailException();
        }

        Instant now = Instant.now();
        AppUser user = users.save(new AppUser(
                UUID.randomUUID(),
                email,
                passwordEncoder.encode(request.password()),
                now
        ));
        profiles.createFor(user);
        issueVerificationEmail(user, now);
        return new RegisterResponse(email, true);
    }

    @Transactional
    public AuthResponse verifyEmail(String rawToken) {
        if (rawToken == null || rawToken.isBlank() || rawToken.length() > 512) {
            throw new InvalidVerificationTokenException();
        }
        Instant now = Instant.now();
        EmailVerificationToken token = verificationTokens
                .findByTokenHashForUpdate(tokens.hash(rawToken.trim()))
                .filter(candidate -> candidate.isUsable(now))
                .orElseThrow(InvalidVerificationTokenException::new);
        AppUser user = users.findById(token.getUserId())
                .filter(AppUser::isEnabled)
                .orElseThrow(InvalidVerificationTokenException::new);

        token.markUsed(now);
        verificationTokens.save(token);
        user.verifyEmail(now);
        users.save(user);
        return issueSession(user, profiles.getForUser(user.getId()));
    }

    /**
     * Always succeeds from the caller's perspective; sends a new link only for an
     * existing enabled unverified account and only after the resend cooldown.
     */
    @Transactional
    public void resendVerification(String rawEmail) {
        String email = normalizeEmail(rawEmail);
        AppUser user = users.findByEmail(email)
                .filter(AppUser::isEnabled)
                .filter(candidate -> !candidate.isEmailVerified())
                .orElse(null);
        if (user == null) {
            return;
        }
        Instant now = Instant.now();
        EmailVerificationToken latest = verificationTokens
                .findFirstByUserIdOrderByCreatedAtDesc(user.getId())
                .orElse(null);
        if (latest != null && latest.getCreatedAt().plus(resendCooldown).isAfter(now)) {
            return;
        }
        issueVerificationEmail(user, now);
    }

    /**
     * Always succeeds from the caller's perspective; sends a reset link only to
     * an existing enabled, non-deleted account with a confirmed email. Older
     * unused reset links are invalidated when a new one is issued.
     */
    @Transactional
    public void requestPasswordReset(String rawEmail) {
        String email = normalizeEmail(rawEmail);
        AppUser user = users.findByEmail(email)
                .filter(AppUser::isEnabled)
                .filter(candidate -> !candidate.isDeleted())
                .filter(AppUser::isEmailVerified)
                .orElse(null);
        if (user == null) {
            return;
        }
        Instant now = Instant.now();
        passwordResetTokens.invalidateUnused(user.getId(), now);
        String rawToken = tokens.newToken();
        passwordResetTokens.save(new PasswordResetToken(
                UUID.randomUUID(),
                user.getId(),
                tokens.hash(rawToken),
                now,
                now.plus(passwordResetTtl)
        ));
        String link = passwordResetUrlBase + "?token=" + rawToken;
        long minutes = Math.max(1, passwordResetTtl.toMinutes());
        String body = "Здравствуйте!\n\n"
                + "Мы получили запрос на восстановление пароля в Doghood. "
                + "Чтобы задать новый пароль, откройте ссылку:\n"
                + link + "\n\n"
                + "Ссылка действует " + minutes + " мин. и может быть использована один раз. "
                + "Если вы не запрашивали восстановление, просто проигнорируйте это письмо.\n";
        emailOutbox.enqueue(user.getEmail(), "Восстановление пароля в Doghood", body);
    }

    /**
     * Consumes a single-use reset token, changes the password and revokes every
     * active session of the account.
     */
    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        String rawToken = request.token() == null ? "" : request.token().trim();
        if (rawToken.isEmpty() || rawToken.length() > 512) {
            throw new InvalidPasswordResetTokenException();
        }
        Instant now = Instant.now();
        PasswordResetToken token = passwordResetTokens
                .findByTokenHashForUpdate(tokens.hash(rawToken))
                .filter(candidate -> candidate.isUsable(now))
                .orElseThrow(InvalidPasswordResetTokenException::new);
        AppUser user = users.findById(token.getUserId())
                .filter(candidate -> !candidate.isDeleted() && candidate.isEnabled())
                .orElseThrow(InvalidPasswordResetTokenException::new);
        if (passwordEncoder.matches(request.newPassword(), user.getPasswordHash())) {
            throw new PasswordUnchangedException();
        }
        token.markUsed(now);
        passwordResetTokens.saveAndFlush(token);
        passwordResetTokens.invalidateUnused(user.getId(), now);
        user.changePassword(passwordEncoder.encode(request.newPassword()));
        users.save(user);
        sessions.revokeAllForUser(user.getId(), now);
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        // Password is verified first so account state is only revealed to the owner.
        AppUser user = users.findByEmail(normalizeEmail(request.email()))
                .orElseThrow(InvalidCredentialsException::new);

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new InvalidCredentialsException();
        }
        if (!user.isEnabled()) {
            throw new AccountBlockedException();
        }
        if (!user.isEmailVerified()) {
            throw new EmailNotVerifiedException();
        }

        return issueSession(user, profiles.getForUser(user.getId()));
    }

    @Transactional
    public void logout(String token) {
        sessions.findByTokenHashAndRevokedAtIsNull(tokens.hash(token))
                .ifPresent(session -> session.revoke(Instant.now()));
    }

    /**
     * Changes the password after verifying the current one. All other active
     * sessions are revoked; the session that performed the change stays valid.
     * Attempts are rate-limited per user and raw passwords are never logged.
     */
    @Transactional
    public void changePassword(UUID userId, String currentToken, ChangePasswordRequest request) {
        rateLimits.enforce(RateLimitRule.CHANGE_PASSWORD_USER, "user", userId.toString());
        AppUser user = users.findById(userId)
                .filter(candidate -> !candidate.isDeleted() && candidate.isEnabled())
                .orElseThrow(InvalidCredentialsException::new);
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new InvalidCurrentPasswordException();
        }
        if (passwordEncoder.matches(request.newPassword(), user.getPasswordHash())) {
            throw new PasswordUnchangedException();
        }
        user.changePassword(passwordEncoder.encode(request.newPassword()));
        users.save(user);
        sessions.revokeAllForUserExceptTokenHash(
                user.getId(),
                tokens.hash(currentToken),
                Instant.now()
        );
    }

    private void issueVerificationEmail(AppUser user, Instant now) {
        verificationTokens.invalidateUnused(user.getId(), now);
        String rawToken = tokens.newToken();
        verificationTokens.save(new EmailVerificationToken(
                UUID.randomUUID(),
                user.getId(),
                tokens.hash(rawToken),
                now,
                now.plus(verificationTtl)
        ));
        String link = verificationUrlBase + "?token=" + rawToken;
        long hours = Math.max(1, verificationTtl.toHours());
        String body = "Здравствуйте!\n\n"
                + "Вы зарегистрировались в Doghood. Чтобы подтвердить email, откройте ссылку:\n"
                + link + "\n\n"
                + "Срок действия ссылки: " + hours + " ч. "
                + "Если вы не регистрировались, просто проигнорируйте это письмо.\n";
        emailOutbox.enqueue(user.getEmail(), "Подтвердите email в Doghood", body);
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

    private static String trimTrailingSlashes(String raw) {
        String value = raw == null ? "" : raw.trim();
        while (value.endsWith("/")) {
            value = value.substring(0, value.length() - 1);
        }
        return value;
    }
}
