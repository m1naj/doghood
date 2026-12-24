package com.doghood.blocks.api.dto;

import com.doghood.blocks.domain.BlockTargetType;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record CreateBlockRequest(
        @NotNull BlockTargetType targetType,
        @NotNull UUID targetId
) {
}
