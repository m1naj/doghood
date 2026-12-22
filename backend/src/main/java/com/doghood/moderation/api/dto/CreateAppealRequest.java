package com.doghood.moderation.api.dto;

import com.doghood.moderation.domain.ModerationTargetType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record CreateAppealRequest(
        @NotNull
        ModerationTargetType targetType,
        @NotNull
        UUID targetId,
        @NotBlank
        @Size(max = 1000)
        String text
) {
}
