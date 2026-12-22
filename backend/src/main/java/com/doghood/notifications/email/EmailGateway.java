package com.doghood.notifications.email;

/**
 * Transactional email transport port. Verification codes and message bodies must
 * never be written to logs; delivery failures are reported as runtime errors to
 * the outbox dispatcher.
 */
public interface EmailGateway {

    void send(String to, String subject, String body);
}
