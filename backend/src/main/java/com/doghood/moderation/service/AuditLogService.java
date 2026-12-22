package com.doghood.moderation.service;

import com.doghood.moderation.api.exception.ModerationValidationException;
import com.doghood.moderation.domain.ModerationAction;
import com.doghood.moderation.domain.ModerationActionType;
import com.doghood.moderation.domain.ModerationTargetType;
import com.doghood.moderation.repo.ModerationActionRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;

/**
 * Single write path for the append-only audit journal. Details may hold only
 * structured codes/ids (e.g. "reason=SPAM", "USER->MODERATOR", "appealId=...");
 * free-text notes and personal data must never be written here.
 */
@Service
public class AuditLogService {

    private final ModerationActionRepository actions;

    public AuditLogService(ModerationActionRepository actions) {
        this.actions = actions;
    }

    public void record(
            UUID actorId,
            ModerationActionType action,
            ModerationTargetType targetType,
            UUID targetId,
            String details,
            Instant at
    ) {
        String normalizedDetails = normalizeDetails(details);
        actions.save(new ModerationAction(
                UUID.randomUUID(),
                actorId,
                action,
                targetType,
                targetId,
                normalizedDetails,
                at
        ));
    }

    private static String normalizeDetails(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > 500) {
            throw new ModerationValidationException();
        }
        return trimmed;
    }
}
