package com.doghood.common.moderation;

import java.time.Instant;
import java.util.UUID;

/**
 * Read-only facts an owning content module exposes to the moderation module so
 * appeals can be validated without reaching into its repositories.
 */
public record AppealTargetInfo(
        UUID id,
        UUID authorId,
        boolean rejected,
        Instant rejectedAt
) {
}
