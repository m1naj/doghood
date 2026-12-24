package com.doghood.notifications.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
public class PushOutboxDispatcher {

    private final PushDeliveryService delivery;

    public PushOutboxDispatcher(PushDeliveryService delivery) {
        this.delivery = delivery;
    }

    @Scheduled(
            fixedDelayString = "${doghood.notifications.push.dispatch-interval-ms:5000}",
            initialDelayString = "${doghood.notifications.push.dispatch-initial-delay-ms:5000}"
    )
    public void dispatch() {
        delivery.dispatchPending(Instant.now());
    }
}
