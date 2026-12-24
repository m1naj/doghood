package com.doghood.notifications.service;

import com.doghood.notifications.domain.PushOutboxMessage;
import com.doghood.notifications.domain.PushSubscription;
import com.doghood.notifications.push.PushDeliveryException;
import com.doghood.notifications.push.PushGateway;
import com.doghood.notifications.push.PushProperties;
import com.doghood.notifications.repo.PushOutboxRepository;
import com.doghood.notifications.repo.PushSubscriptionRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Delivers pending encrypted Web Push messages with a five-attempt retry
 * budget. Permanent failures (404/410/invalid subscription) delete the
 * subscription; transient failures back off exponentially. No endpoint, key
 * or payload content is logged.
 */
@Service
public class PushDeliveryService {

    public static final int MAX_ATTEMPTS = 5;
    private static final int BATCH_SIZE = 20;
    private static final Duration MAX_BACKOFF = Duration.ofHours(1);

    private final PushOutboxRepository outbox;
    private final PushSubscriptionRepository subscriptions;
    private final PushGateway gateway;
    private final PushProperties properties;

    public PushDeliveryService(
            PushOutboxRepository outbox,
            PushSubscriptionRepository subscriptions,
            PushGateway gateway,
            PushProperties properties
    ) {
        this.outbox = outbox;
        this.subscriptions = subscriptions;
        this.gateway = gateway;
        this.properties = properties;
    }

    public boolean isConfigured() {
        return gateway.isConfigured();
    }

    public DispatchResult dispatchPending(Instant now) {
        if (!gateway.isConfigured()) {
            return new DispatchResult(0, 0, 0);
        }
        List<PushOutboxMessage> pending = outbox.findPending(
                now,
                MAX_ATTEMPTS,
                PageRequest.of(0, BATCH_SIZE)
        );
        int sent = 0;
        int failed = 0;
        int dropped = 0;
        for (PushOutboxMessage message : pending) {
            PushSubscription subscription = subscriptions
                    .findById(message.getSubscriptionId())
                    .orElse(null);
            if (subscription == null) {
                outbox.delete(message);
                dropped++;
                continue;
            }
            try {
                gateway.send(subscription, message.getPayload());
                outbox.delete(message);
                sent++;
            } catch (PushDeliveryException exception) {
                if (exception.isGone()) {
                    outbox.delete(message);
                    subscriptions.delete(subscription);
                    dropped++;
                } else {
                    failed++;
                    retryOrDrop(message, now);
                }
            } catch (RuntimeException exception) {
                failed++;
                retryOrDrop(message, now);
            }
        }
        return new DispatchResult(sent, failed, dropped);
    }

    private void retryOrDrop(PushOutboxMessage message, Instant now) {
        int nextAttemptNumber = message.getAttempts() + 1;
        message.scheduleRetry(now.plus(backoff(nextAttemptNumber)));
        if (message.getAttempts() >= MAX_ATTEMPTS) {
            outbox.delete(message);
        } else {
            outbox.save(message);
        }
    }

    private Duration backoff(int attemptNumber) {
        int exponent = Math.min(Math.max(attemptNumber - 1, 0), 10);
        Duration delay = properties.retryBaseDelay().multipliedBy(1L << exponent);
        return delay.compareTo(MAX_BACKOFF) > 0 ? MAX_BACKOFF : delay;
    }

    public record DispatchResult(int sent, int failed, int dropped) {
    }
}
