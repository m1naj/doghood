package com.doghood.community.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CommunityCommentRequest(
        @NotBlank
        @Size(max = 1000)
        String body
) {
}
