package com.doghood.notifications.service;

import com.doghood.identity.domain.AppUser;
import com.doghood.notifications.domain.NotificationPreference;
import com.doghood.notifications.domain.NotificationTopic;
import com.doghood.notifications.domain.PushOutboxMessage;
import com.doghood.notifications.domain.PushSubscription;
import com.doghood.notifications.domain.TopicPreference;
import com.doghood.notifications.email.EmailOutboxService;
import com.doghood.notifications.push.PushPayload;
import com.doghood.notifications.push.WebPushCrypto;
import com.doghood.notifications.repo.NotificationPreferenceRepository;
import com.doghood.notifications.repo.PushOutboxRepository;
import com.doghood.notifications.repo.PushSubscriptionRepository;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

/**
 * Low-level per-recipient enqueueing: checks the user's topic preferences and
 * writes to the transactional email and push outboxes. Callers are expected to
 * be inside their business transaction so notifications commit atomically.
 */
@Service
public class NotificationDeliveryService {

    private final EmailOutboxService emailOutbox;
    private final NotificationPreferenceRepository preferences;
    private final PushSubscriptionRepository pushSubscriptions;
    private final PushOutboxRepository pushOutbox;
    private final ObjectMapper objectMapper;

    public NotificationDeliveryService(
            EmailOutboxService emailOutbox,
            NotificationPreferenceRepository preferences,
            PushSubscriptionRepository pushSubscriptions,
            PushOutboxRepository pushOutbox,
            ObjectMapper objectMapper
    ) {
        this.emailOutbox = emailOutbox;
        this.preferences = preferences;
        this.pushSubscriptions = pushSubscriptions;
        this.pushOutbox = pushOutbox;
        this.objectMapper = objectMapper;
    }

    public void deliverToUser(
            AppUser user,
            NotificationTopic topic,
            String emailSubject,
            String emailBody,
            PushPayload pushPayload
    ) {
        if (user == null || user.isDeleted() || !user.isEnabled() || !user.isEmailVerified()) {
            return;
        }
        TopicPreference preference = preferences.findById(user.getId())
                .map(row -> row.preferenceFor(topic))
                .orElseGet(() -> NotificationPreference.defaultPreferenceFor(topic));
        if (preference.email()) {
            emailOutbox.enqueue(
                    user.getEmail(),
                    truncate(emailSubject, 200),
                    truncate(emailBody, 4000)
            );
        }
        if (preference.push() && pushPayload != null) {
            List<PushSubscription> subscriptions =
                    pushSubscriptions.findAllByUserIdOrderByCreatedAtAsc(user.getId());
            if (!subscriptions.isEmpty()) {
                String serialized = serialize(pushPayload);
                if (serialized != null) {
                    Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
                    for (PushSubscription subscription : subscriptions) {
                        pushOutbox.save(new PushOutboxMessage(
                                UUID.randomUUID(),
                                user.getId(),
                                subscription.getId(),
                                serialized,
                                now
                        ));
                    }
                }
            }
        }
    }

    private String serialize(PushPayload payload) {
        try {
            String json = objectMapper.writeValueAsString(payload);
            if (json == null
                    || json.getBytes(StandardCharsets.UTF_8).length > WebPushCrypto.MAX_PLAINTEXT_BYTES) {
                return null;
            }
            return json;
        } catch (Exception exception) {
            // A local serialization failure must not abort the business action.
            return null;
        }
    }

    private static String truncate(String value, int maxLength) {
        if (value == null) {
            return "";
        }
        if (value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }
}
