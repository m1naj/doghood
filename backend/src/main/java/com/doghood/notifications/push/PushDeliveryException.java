package com.doghood.notifications.push;

/**
 * Push transport failure. {@code gone} means the subscription is permanently
 * invalid (404/410 or invalid endpoint/keys) and should be deleted; otherwise
 * the outbox retries with backoff. Messages never contain endpoints or keys.
 */
public class PushDeliveryException extends RuntimeException {

    private final boolean gone;

    public PushDeliveryException(boolean gone, String message) {
        super(message);
        this.gone = gone;
    }

    public boolean isGone() {
        return gone;
    }
}
