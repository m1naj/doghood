package com.doghood.identity.phone;

import com.doghood.identity.domain.AppUser;
import com.doghood.identity.phone.dto.PhoneCodeSentResponse;
import com.doghood.identity.phone.dto.PhoneVerifiedResponse;
import com.doghood.identity.phone.exception.InvalidPhoneException;
import com.doghood.identity.phone.exception.PhoneAlreadyUsedException;
import com.doghood.identity.phone.exception.PhoneCodeInvalidException;
import com.doghood.identity.repo.AppUserRepository;
import com.doghood.notifications.email.EmailOutboxService;
import com.doghood.platform.ratelimit.RateLimitRule;
import com.doghood.platform.ratelimit.RateLimitService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;

/**
 * Test-mode phone verification: a 6-digit code is stored only as a keyed hash
 * and delivered through the transactional email outbox (Mailpit locally)
 * because no SMS provider is connected yet. A real SMS gateway adapter must
 * replace the delivery in production; the code itself is never logged.
 */
@Service
public class PhoneVerificationService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int MAX_ATTEMPTS = 5;

    private final AppUserRepository users;
    private final PhoneVerificationCodeRepository codes;
    private final EmailOutboxService emailOutbox;
    private final RateLimitService rateLimits;
    private final byte[] pepper;
    private final Duration codeTtl;
    private final boolean testEmailEnabled;

    public PhoneVerificationService(
            AppUserRepository users,
            PhoneVerificationCodeRepository codes,
            EmailOutboxService emailOutbox,
            RateLimitService rateLimits,
            @Value("${doghood.phone.code-pepper}") String pepper,
            @Value("${doghood.phone.code-ttl:PT10M}") Duration codeTtl,
            @Value("${doghood.phone.test-email-delivery-enabled:false}") boolean testEmailEnabled
    ) {
        if (pepper == null || pepper.isBlank()) {
            throw new IllegalArgumentException("doghood.phone.code-pepper must not be blank");
        }
        if (codeTtl == null || codeTtl.compareTo(Duration.ofMinutes(1)) < 0
                || codeTtl.compareTo(Duration.ofHours(1)) > 0) {
            throw new IllegalArgumentException("doghood.phone.code-ttl must be between 1 minute and 1 hour");
        }
        this.users = users;
        this.codes = codes;
        this.emailOutbox = emailOutbox;
        this.rateLimits = rateLimits;
        this.pepper = pepper.getBytes(StandardCharsets.UTF_8);
        this.codeTtl = codeTtl;
        this.testEmailEnabled = testEmailEnabled;
    }

    @Transactional
    public PhoneCodeSentResponse requestCode(UUID userId, String rawPhone) {
        if (!testEmailEnabled) {
            throw new PhoneTestModeDisabledException();
        }
        String phone = normalizePhone(rawPhone);
        rateLimits.enforce(RateLimitRule.PHONE_CODE_USER, "user", userId.toString());
        rateLimits.enforce(RateLimitRule.PHONE_CODE_PHONE, "phone", phone);
        AppUser user = users.findById(userId)
                .filter(candidate -> !candidate.isDeleted() && candidate.isEnabled())
                .orElseThrow(PhoneCodeInvalidException::new);
        if (users.existsByPhoneE164AndPhoneVerifiedAtIsNotNullAndIdNot(phone, userId)) {
            throw new PhoneAlreadyUsedException();
        }

        codes.deleteUnusedByUserId(userId);
        String code = String.format(Locale.ROOT, "%06d", RANDOM.nextInt(1_000_000));
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        Instant expiresAt = now.plus(codeTtl);
        codes.save(new PhoneVerificationCode(
                UUID.randomUUID(),
                userId,
                phone,
                hashCode(userId, phone, code),
                now,
                expiresAt
        ));

        long ttlMinutes = Math.max(1, codeTtl.toMinutes());
        String body = "Здравствуйте!\n\n"
                + "Код подтверждения телефона для Doghood: " + code + "\n"
                + "Номер: " + phone + "\n"
                + "Код действует " + ttlMinutes + " мин. Никому его не сообщайте.\n\n"
                + "Это тестовый режим: SMS-шлюз ещё не подключён, поэтому код доставлен на вашу почту.";
        emailOutbox.enqueue(user.getEmail(), "Код подтверждения телефона — Doghood", body);
        return new PhoneCodeSentResponse("code_sent", phone, expiresAt);
    }

    @Transactional(noRollbackFor = PhoneCodeInvalidException.class)
    public PhoneVerifiedResponse verifyCode(UUID userId, String rawPhone, String rawCode) {
        if (!testEmailEnabled) {
            throw new PhoneTestModeDisabledException();
        }
        String phone = normalizePhone(rawPhone);
        String entered = rawCode == null ? "" : rawCode.trim();
        AppUser user = users.findById(userId)
                .filter(candidate -> !candidate.isDeleted() && candidate.isEnabled())
                .orElseThrow(PhoneCodeInvalidException::new);
        PhoneVerificationCode pending = codes
                .findFirstByUserIdAndPhoneE164AndUsedAtIsNullOrderByCreatedAtDescIdDesc(userId, phone)
                .orElseThrow(PhoneCodeInvalidException::new);
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        if (!pending.isUsableAt(now)) {
            throw new PhoneCodeInvalidException();
        }
        if (!entered.matches("^[0-9]{6}$")
                || !MessageDigest.isEqual(
                        pending.getCodeHash().getBytes(StandardCharsets.US_ASCII),
                        hashCode(userId, phone, entered).getBytes(StandardCharsets.US_ASCII))) {
            pending.recordFailure(now);
            codes.saveAndFlush(pending);
            throw new PhoneCodeInvalidException();
        }
        if (users.existsByPhoneE164AndPhoneVerifiedAtIsNotNullAndIdNot(phone, userId)) {
            throw new PhoneAlreadyUsedException();
        }
        pending.markUsed(now);
        codes.saveAndFlush(pending);
        codes.deleteUnusedByUserId(userId);
        user.verifyPhone(phone, now);
        try {
            users.saveAndFlush(user);
        } catch (DataIntegrityViolationException exception) {
            throw new PhoneAlreadyUsedException();
        }
        return new PhoneVerifiedResponse(
                phone,
                true,
                user.isTrustedPublisher(),
                user.getTrustedSource() == null ? null : user.getTrustedSource().name()
        );
    }

    public static String normalizePhone(String raw) {
        if (raw == null) {
            throw new InvalidPhoneException();
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty() || trimmed.length() > 32) {
            throw new InvalidPhoneException();
        }
        boolean plus = trimmed.startsWith("+");
        String digits = trimmed.replaceAll("[\\s\\-().]", "");
        if (plus) {
            digits = digits.substring(1);
        }
        if (!digits.matches("^[0-9]{10,15}$")) {
            throw new InvalidPhoneException();
        }
        String normalized;
        if (plus) {
            normalized = "+" + digits;
        } else if (digits.length() == 11 && digits.startsWith("8")) {
            normalized = "+7" + digits.substring(1);
        } else if (digits.length() == 11 && digits.startsWith("7")) {
            normalized = "+" + digits;
        } else if (digits.length() == 10) {
            normalized = "+7" + digits;
        } else {
            throw new InvalidPhoneException();
        }
        if (!normalized.matches("^\\+[1-9][0-9]{9,14}$")) {
            throw new InvalidPhoneException();
        }
        return normalized;
    }

    private String hashCode(UUID userId, String phone, String code) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(pepper, "HmacSHA256"));
            byte[] digest = mac.doFinal((userId + ":" + phone + ":" + code).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("HMAC-SHA256 is unavailable", exception);
        }
    }
}
