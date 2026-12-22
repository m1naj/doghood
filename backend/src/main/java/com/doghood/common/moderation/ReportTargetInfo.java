package com.doghood.common.moderation;

import java.util.UUID;

/**
 * Read-only facts an owning content module exposes so reports can only target
 * currently visible content and never the reporter's own publication.
 */
public record ReportTargetInfo(
        UUID id,
        UUID authorId,
        boolean reportable
) {
}
