package com.doghood.notifications.push;

import com.doghood.notifications.domain.PushSubscription;

public interface PushGateway {

    boolean isConfigured();

    /**
     * Sends one encrypted Web Push message. Throws {@link PushDeliveryException}
     * on failure; implementations must never log endpoints or payload text.
     */
    void send(PushSubscription subscription, String payload);
}
