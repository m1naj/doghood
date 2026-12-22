package com.doghood.moderation.api.dto;

import com.doghood.common.moderation.ModerationRejectionReason;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Rejection always requires a controlled reason code; the comment is optional
 * (3..500 trimmed characters when present).
 */
public record ModerationRejectRequest(
        @NotNull
        ModerationRejectionReason reason,
        @Size(max = 500)
        String comment
) {
}
