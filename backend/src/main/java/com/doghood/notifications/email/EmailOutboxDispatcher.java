package com.doghood.notifications.email;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
public class EmailOutboxDispatcher {

    private final EmailOutboxService outbox;

    public EmailOutboxDispatcher(EmailOutboxService outbox) {
        this.outbox = outbox;
    }

    @Scheduled(
            fixedDelayString = "${doghood.notifications.email-dispatch-interval-ms:5000}",
            initialDelayString = "${doghood.notifications.email-dispatch-initial-delay-ms:3000}"
    )
    public void dispatch() {
        outbox.dispatchPending(Instant.now());
    }
}
