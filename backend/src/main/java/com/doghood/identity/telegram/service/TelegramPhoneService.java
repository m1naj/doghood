package com.doghood.identity.telegram.service;

import com.doghood.identity.domain.AppUser;
import com.doghood.identity.phone.PhoneVerificationService;
import com.doghood.identity.phone.exception.InvalidPhoneException;
import com.doghood.identity.repo.AppUserRepository;
import com.doghood.identity.telegram.api.dto.TelegramPhoneStatusView;
import com.doghood.identity.telegram.api.dto.TelegramStartResponse;
import com.doghood.identity.telegram.api.dto.TelegramStatusResponse;
import com.doghood.identity.telegram.domain.TelegramLinkStatus;
import com.doghood.identity.telegram.domain.TelegramPhoneLink;
import com.doghood.identity.telegram.exception.TelegramUnavailableException;
import com.doghood.identity.telegram.repo.TelegramPhoneLinkRepository;
import com.doghood.platform.ratelimit.RateLimitRule;
import com.doghood.platform.ratelimit.RateLimitService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

/**
 * Free Telegram-bot phone verification: a one-time deep-link token binds the
 * authenticated Doghood user to the Telegram user who then shares their own
 * phone number through the bot's request_contact button. Telegram verifies
 * phone ownership at account registration; we only accept a contact whose
 * user_id equals the sender and store the verified E.164 number on success.
 */
@Service
public class TelegramPhoneService {

    public enum BindOutcome {
        BOUND,
        INVALID,
        OTHER_USER
    }

    public enum ContactOutcome {
        VERIFIED,
        ALREADY_USED,
        INVALID_PHONE,
        INVALID_CONTACT,
        NO_ACTIVE_LINK,
        LINK_EXPIRED,
        ACCOUNT_UNAVAILABLE
    }

    private static final SecureRandom RANDOM = new SecureRandom();

    private final TelegramPhoneLinkRepository links;
    private final AppUserRepository users;
    private final RateLimitService rateLimits;
    private final String botUsername;
    private final String botToken;
    private final String webhookSecret;
    private final Duration linkTtl;

    public TelegramPhoneService(
            TelegramPhoneLinkRepository links,
            AppUserRepository users,
            RateLimitService rateLimits,
            @Value("${doghood.telegram.bot-username:}") String botUsername,
            @Value("${doghood.telegram.bot-token:}") String botToken,
            @Value("${doghood.telegram.webhook-secret:}") String webhookSecret,
            @Value("${doghood.telegram.link-ttl:PT10M}") Duration linkTtl
    ) {
        String username = botUsername == null ? "" : botUsername.trim();
        while (username.startsWith("@")) {
            username = username.substring(1);
        }
        if (!username.isEmpty() && !username.matches("^[A-Za-z0-9_]{4,64}$")) {
            throw new IllegalArgumentException("doghood.telegram.bot-username has an invalid format");
        }
        if (linkTtl == null
                || linkTtl.compareTo(Duration.ofMinutes(1)) < 0
                || linkTtl.compareTo(Duration.ofHours(1)) > 0) {
            throw new IllegalArgumentException("doghood.telegram.link-ttl must be between 1 minute and 1 hour");
        }
        this.links = links;
        this.users = users;
        this.rateLimits = rateLimits;
        this.botUsername = username;
        this.botToken = botToken == null ? "" : botToken.trim();
        this.webhookSecret = webhookSecret == null ? "" : webhookSecret.trim();
        this.linkTtl = linkTtl;
    }

    public boolean isEnabled() {
        return !botUsername.isEmpty() && !botToken.isEmpty() && !webhookSecret.isEmpty();
    }

    public String webhookSecret() {
        return webhookSecret;
    }

    @Transactional
    public TelegramStartResponse start(UUID userId) {
        if (!isEnabled()) {
            throw new TelegramUnavailableException();
        }
        rateLimits.enforce(RateLimitRule.PHONE_CODE_USER, "user", userId.toString());
        users.findById(userId)
                .filter(user -> !user.isDeleted() && user.isEnabled())
                .orElseThrow(TelegramUnavailableException::new);
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        links.cancelPendingForUser(
                userId,
                TelegramLinkStatus.PENDING,
                TelegramLinkStatus.CANCELLED,
                now
        );
        String token = newToken();
        Instant expiresAt = now.plus(linkTtl);
        TelegramPhoneLink link = new TelegramPhoneLink(
                UUID.randomUUID(),
                userId,
                sha256Hex(token),
                now,
                expiresAt
        );
        links.saveAndFlush(link);
        String deepLink = "https://t.me/" + botUsername + "?start=" + token;
        return new TelegramStartResponse("link_ready", botUsername, deepLink, expiresAt);
    }

    @Transactional(readOnly = true)
    public TelegramStatusResponse status(UUID userId) {
        AppUser user = users.findById(userId).orElse(null);
        if (user == null || user.isDeleted()) {
            return new TelegramStatusResponse(
                    TelegramPhoneStatusView.NONE, null, false, false, null, null, null);
        }
        if (user.isPhoneVerified()) {
            return new TelegramStatusResponse(
                    TelegramPhoneStatusView.VERIFIED,
                    user.getPhoneE164(),
                    true,
                    user.isTrustedPublisher(),
                    user.getTrustedSource() == null ? null : user.getTrustedSource().name(),
                    null,
                    null
            );
        }
        TelegramPhoneLink latest = links.findFirstByUserIdOrderByCreatedAtDescIdDesc(userId).orElse(null);
        if (latest == null) {
            return new TelegramStatusResponse(
                    TelegramPhoneStatusView.NONE, null, false,
                    user.isTrustedPublisher(),
                    user.getTrustedSource() == null ? null : user.getTrustedSource().name(),
                    null, null);
        }
        TelegramPhoneStatusView view = switch (latest.getStatus()) {
            case PENDING -> Instant.now().isBefore(latest.getExpiresAt())
                    ? TelegramPhoneStatusView.PENDING
                    : TelegramPhoneStatusView.EXPIRED;
            case FAILED -> TelegramPhoneStatusView.FAILED;
            case CONSUMED, CANCELLED -> TelegramPhoneStatusView.NONE;
        };
        return new TelegramStatusResponse(
                view,
                null,
                false,
                user.isTrustedPublisher(),
                user.getTrustedSource() == null ? null : user.getTrustedSource().name(),
                view == TelegramPhoneStatusView.PENDING || view == TelegramPhoneStatusView.EXPIRED
                        ? latest.getExpiresAt()
                        : null,
                view == TelegramPhoneStatusView.FAILED ? latest.getFailureCode() : null
        );
    }

    @Transactional
    public BindOutcome bindStart(String token, long telegramUserId, long chatId, Instant now) {
        if (token == null || token.isBlank() || now == null) {
            return BindOutcome.INVALID;
        }
        TelegramPhoneLink link = links.findForUpdateByTokenHash(sha256Hex(token.trim()))
                .orElse(null);
        if (link == null || link.getStatus() != TelegramLinkStatus.PENDING
                || !now.isBefore(link.getExpiresAt())) {
            return BindOutcome.INVALID;
        }
        if (link.getTelegramUserId() != null && link.getTelegramUserId() != telegramUserId) {
            return BindOutcome.OTHER_USER;
        }
        link.bindTelegram(telegramUserId, chatId);
        links.save(link);
        return BindOutcome.BOUND;
    }

    @Transactional
    public ContactOutcome verifyContact(
            long telegramUserId,
            Long contactUserId,
            String rawPhone,
            Instant now
    ) {
        if (now == null) {
            return ContactOutcome.NO_ACTIVE_LINK;
        }
        List<TelegramPhoneLink> active = links.findForUpdateByTelegramUserIdAndStatus(
                telegramUserId,
                TelegramLinkStatus.PENDING,
                PageRequest.of(0, 1)
        );
        if (active.isEmpty()) {
            return ContactOutcome.NO_ACTIVE_LINK;
        }
        TelegramPhoneLink link = active.get(0);
        if (!now.isBefore(link.getExpiresAt())) {
            return ContactOutcome.LINK_EXPIRED;
        }
        if (contactUserId == null || contactUserId != telegramUserId) {
            return ContactOutcome.INVALID_CONTACT;
        }
        String phone;
        try {
            phone = PhoneVerificationService.normalizePhone(rawPhone);
        } catch (InvalidPhoneException exception) {
            link.markFailed("invalid_phone", now);
            links.save(link);
            return ContactOutcome.INVALID_PHONE;
        }
        // Per-phone throttle shared with the code flow; a breached limit throws
        // RateLimitedException handled by the webhook service (link stays pending).
        rateLimits.enforce(RateLimitRule.PHONE_CODE_PHONE, "phone", phone);
        AppUser user = users.findById(link.getUserId())
                .filter(candidate -> !candidate.isDeleted() && candidate.isEnabled())
                .orElse(null);
        if (user == null) {
            link.markFailed("invalid_contact", now);
            links.save(link);
            return ContactOutcome.ACCOUNT_UNAVAILABLE;
        }
        if (users.existsByPhoneE164AndPhoneVerifiedAtIsNotNullAndIdNot(phone, user.getId())) {
            link.markFailed("phone_already_used", now);
            links.save(link);
            return ContactOutcome.ALREADY_USED;
        }
        user.verifyPhone(phone, now);
        users.saveAndFlush(user);
        link.markConsumed(now);
        links.save(link);
        return ContactOutcome.VERIFIED;
    }

    private static String newToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }
}
