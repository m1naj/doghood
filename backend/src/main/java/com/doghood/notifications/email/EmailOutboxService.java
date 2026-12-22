package com.doghood.notifications.email;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Transactional outbox: callers enqueue emails inside their business transaction
 * and the scheduled dispatcher delivers them with a small retry budget.
 */
@Service
public class EmailOutboxService {

    public static final int MAX_ATTEMPTS = 5;
    private static final int BATCH_SIZE = 20;

    private final EmailOutboxRepository outbox;
    private final EmailGateway gateway;

    public EmailOutboxService(EmailOutboxRepository outbox, EmailGateway gateway) {
        this.outbox = outbox;
        this.gateway = gateway;
    }

    @Transactional
    public void enqueue(String recipientEmail, String subject, String bodyText) {
        outbox.save(new EmailOutboxMessage(
                UUID.randomUUID(),
                recipientEmail,
                subject,
                bodyText,
                Instant.now()
        ));
    }

    public DispatchResult dispatchPending(Instant now) {
        List<EmailOutboxMessage> pending = outbox.findPending(
                MAX_ATTEMPTS, PageRequest.of(0, BATCH_SIZE));
        int sent = 0;
        int failed = 0;
        for (EmailOutboxMessage message : pending) {
            try {
                gateway.send(message.getRecipientEmail(), message.getSubject(), message.getBodyText());
                message.markSent(now);
                sent++;
            } catch (RuntimeException exception) {
                // Never log recipient or body; the message stays in the outbox for retry.
                message.markFailed(now);
                failed++;
            }
            outbox.save(message);
        }
        return new DispatchResult(sent, failed);
    }

    public record DispatchResult(int sent, int failed) {
    }
}
