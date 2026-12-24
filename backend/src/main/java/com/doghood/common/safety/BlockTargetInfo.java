package com.doghood.common.safety;

import java.util.UUID;

/**
 * Read-only facts a content module exposes so user-level blocking can target
 * only currently visible content and never the blocker's own publication.
 */
public record BlockTargetInfo(
        UUID id,
        UUID authorId,
        boolean blockable
) {
}
