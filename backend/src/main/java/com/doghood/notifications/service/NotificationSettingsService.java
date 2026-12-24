package com.doghood.notifications.service;

import com.doghood.notifications.api.dto.NotificationSettingsResponse;
import com.doghood.notifications.api.dto.NotificationSettingsResponse.PushSettings;
import com.doghood.notifications.api.dto.PushSubscriptionRequest;
import com.doghood.notifications.api.dto.PushSubscriptionResponse;
import com.doghood.notifications.api.dto.TopicPreferenceRequest;
import com.doghood.notifications.api.dto.UpdateNotificationPreferencesRequest;
import com.doghood.notifications.api.exception.InvalidPushSubscriptionException;
import com.doghood.notifications.api.exception.PushSubscriptionLimitException;
import com.doghood.notifications.api.exception.PushUnavailableException;
import com.doghood.notifications.domain.NotificationPreference;
import com.doghood.notifications.domain.NotificationTopic;
import com.doghood.notifications.domain.PushSubscription;
import com.doghood.notifications.domain.TopicPreference;
import com.doghood.notifications.push.PushKeyMaterial;
import com.doghood.notifications.push.PushProperties;
import com.doghood.notifications.push.WebPushCrypto;
import com.doghood.notifications.repo.NotificationPreferenceRepository;
import com.doghood.notifications.repo.PushOutboxRepository;
import com.doghood.notifications.repo.PushSubscriptionRepository;
import com.doghood.platform.ratelimit.RateLimitRule;
import com.doghood.platform.ratelimit.RateLimitService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.UUID;

/**
 * Per-user notification preferences and Web Push subscription lifecycle.
 * Endpoints and subscription keys are capability secrets: they are validated
 * and stored, but never returned in responses or logs.
 */
@Service
public class NotificationSettingsService {

    public static final int MAX_PUSH_SUBSCRIPTIONS = 10;

    private final NotificationPreferenceRepository preferences;
    private final PushSubscriptionRepository subscriptions;
    private final PushOutboxRepository pushOutbox;
    private final PushKeyMaterial keyMaterial;
    private final PushProperties pushProperties;
    private final RateLimitService rateLimits;

    public NotificationSettingsService(
            NotificationPreferenceRepository preferences,
            PushSubscriptionRepository subscriptions,
            PushOutboxRepository pushOutbox,
            PushKeyMaterial keyMaterial,
            PushProperties pushProperties,
            RateLimitService rateLimits
    ) {
        this.preferences = preferences;
        this.subscriptions = subscriptions;
        this.pushOutbox = pushOutbox;
        this.keyMaterial = keyMaterial;
        this.pushProperties = pushProperties;
        this.rateLimits = rateLimits;
    }

    @Transactional
    public NotificationSettingsResponse getSettings(UUID userId) {
        NotificationPreference preference = preferences.findById(userId)
                .orElseGet(() -> preferences.save(new NotificationPreference(
                        userId, Instant.now().truncatedTo(ChronoUnit.MICROS))));
        return toResponse(preference, (int) subscriptions.countByUserId(userId));
    }

    @Transactional
    public NotificationSettingsResponse updatePreferences(
            UUID userId,
            UpdateNotificationPreferencesRequest request
    ) {
        rateLimits.enforce(RateLimitRule.NOTIFICATION_SETTINGS_USER, "user", userId.toString());
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        NotificationPreference preference = preferences.findById(userId)
                .orElseGet(() -> new NotificationPreference(userId, now));
        apply(preference, NotificationTopic.REMINDERS, request.reminders(), now);
        apply(preference, NotificationTopic.LOST_PETS, request.lostPets(), now);
        apply(preference, NotificationTopic.MODERATION, request.moderation(), now);
        apply(preference, NotificationTopic.COMMUNITY, request.community(), now);
        preferences.saveAndFlush(preference);
        return toResponse(preference, (int) subscriptions.countByUserId(userId));
    }

    @Transactional
    public PushSubscriptionResult subscribe(UUID userId, PushSubscriptionRequest request) {
        rateLimits.enforce(RateLimitRule.NOTIFICATION_SETTINGS_USER, "user", userId.toString());
        if (!keyMaterial.isConfigured()) {
            throw new PushUnavailableException();
        }
        String endpoint = validateEndpoint(request == null ? null : request.endpoint());
        SubscriptionKeys keys = validateKeys(
                request == null ? null : request.p256dh(),
                request == null ? null : request.auth()
        );
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);

        PushSubscription existing = subscriptions.findByEndpoint(endpoint).orElse(null);
        if (existing != null) {
            if (!existing.getUserId().equals(userId)) {
                if (subscriptions.countByUserId(userId) >= MAX_PUSH_SUBSCRIPTIONS) {
                    throw new PushSubscriptionLimitException();
                }
                // Moving a browser subscription to another account must not deliver the
                // previous account's queued notifications to the new one.
                pushOutbox.deleteBySubscriptionId(existing.getId());
            }
            existing.reassign(userId, keys.p256dh(), keys.auth(), now);
            subscriptions.saveAndFlush(existing);
            return new PushSubscriptionResult(toResponse(existing), false);
        }

        if (subscriptions.countByUserId(userId) >= MAX_PUSH_SUBSCRIPTIONS) {
            throw new PushSubscriptionLimitException();
        }
        PushSubscription created = new PushSubscription(
                UUID.randomUUID(),
                userId,
                endpoint,
                keys.p256dh(),
                keys.auth(),
                now
        );
        subscriptions.saveAndFlush(created);
        return new PushSubscriptionResult(toResponse(created), true);
    }

    @Transactional
    public void unsubscribe(UUID userId, String rawEndpoint) {
        rateLimits.enforce(RateLimitRule.NOTIFICATION_SETTINGS_USER, "user", userId.toString());
        if (rawEndpoint == null || rawEndpoint.isBlank()) {
            pushOutbox.deleteByUserId(userId);
            subscriptions.deleteByUserId(userId);
            return;
        }
        String endpoint = rawEndpoint.trim();
        if (endpoint.length() > 2048) {
            return;
        }
        subscriptions.findByEndpoint(endpoint)
                .filter(subscription -> subscription.getUserId().equals(userId))
                .ifPresent(subscription -> {
                    pushOutbox.deleteBySubscriptionId(subscription.getId());
                    subscriptions.delete(subscription);
                });
    }

    public record PushSubscriptionResult(PushSubscriptionResponse subscription, boolean created) {
    }

    private static void apply(
            NotificationPreference preference,
            NotificationTopic topic,
            TopicPreferenceRequest requested,
            Instant now
    ) {
        preference.update(topic, requested.email(), requested.push(), now);
    }

    private NotificationSettingsResponse toResponse(NotificationPreference preference, int subscriptionCount) {
        return new NotificationSettingsResponse(
                preference.preferenceFor(NotificationTopic.REMINDERS),
                preference.preferenceFor(NotificationTopic.LOST_PETS),
                preference.preferenceFor(NotificationTopic.MODERATION),
                preference.preferenceFor(NotificationTopic.COMMUNITY),
                new PushSettings(
                        keyMaterial.isConfigured(),
                        keyMaterial.isConfigured() ? keyMaterial.publicKeyBase64Url() : null,
                        subscriptionCount
                )
        );
    }

    private static PushSubscriptionResponse toResponse(PushSubscription subscription) {
        return new PushSubscriptionResponse(
                subscription.getId(),
                subscription.getCreatedAt(),
                subscription.getUpdatedAt()
        );
    }

    private String validateEndpoint(String rawEndpoint) {
        if (rawEndpoint == null || rawEndpoint.isBlank() || rawEndpoint.length() > 2048) {
            throw new InvalidPushSubscriptionException();
        }
        if (containsWhitespaceOrControl(rawEndpoint)) {
            throw new InvalidPushSubscriptionException();
        }
        String endpoint = rawEndpoint.trim();
        URI uri;
        try {
            uri = URI.create(endpoint);
        } catch (IllegalArgumentException exception) {
            throw new InvalidPushSubscriptionException();
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        if (!scheme.equals("https")
                || host.isEmpty()
                || uri.getUserInfo() != null
                || uri.getFragment() != null
                || (uri.getPort() != -1 && uri.getPort() != 443)
                || uri.getRawPath() == null
                || uri.getRawPath().isEmpty()
                || !pushProperties.allowsHost(host)) {
            throw new InvalidPushSubscriptionException();
        }
        return endpoint;
    }

    private static SubscriptionKeys validateKeys(String rawP256dh, String rawAuth) {
        if (rawP256dh == null || rawAuth == null) {
            throw new InvalidPushSubscriptionException();
        }
        try {
            byte[] p256dh = WebPushCrypto.decodeBase64Url(rawP256dh);
            WebPushCrypto.decodePublicKey(p256dh);
            byte[] auth = WebPushCrypto.decodeBase64Url(rawAuth);
            if (auth.length != 16) {
                throw new InvalidPushSubscriptionException();
            }
            return new SubscriptionKeys(
                    WebPushCrypto.base64Url(p256dh),
                    WebPushCrypto.base64Url(auth)
            );
        } catch (IllegalArgumentException exception) {
            throw new InvalidPushSubscriptionException();
        }
    }

    private static boolean containsWhitespaceOrControl(String value) {
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (Character.isWhitespace(ch) || Character.isISOControl(ch)) {
                return true;
            }
        }
        return false;
    }

    private record SubscriptionKeys(String p256dh, String auth) {
    }
}
