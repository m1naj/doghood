package com.doghood.blocks.api.dto;

import com.doghood.blocks.domain.BlockTargetType;
import com.doghood.blocks.domain.UserBlock;

import java.time.Instant;
import java.util.UUID;

/**
 * Own block record. Never exposes the blocked user's id/email or the source
 * publication id so the anonymous community author model stays intact.
 */
public record BlockResponse(
        UUID id,
        BlockTargetType targetType,
        Instant createdAt
) {

    public static BlockResponse from(UserBlock block) {
        return new BlockResponse(block.getId(), block.getTargetType(), block.getCreatedAt());
    }
}
