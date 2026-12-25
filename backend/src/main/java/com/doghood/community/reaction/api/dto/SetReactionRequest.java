package com.doghood.community.reaction.api.dto;

import com.doghood.community.reaction.domain.ReactionType;
import jakarta.validation.constraints.NotNull;

public record SetReactionRequest(
        @NotNull
        ReactionType reaction
) {
}
