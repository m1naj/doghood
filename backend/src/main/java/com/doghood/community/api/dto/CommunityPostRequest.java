package com.doghood.community.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CommunityPostRequest(
        @NotBlank
        @Size(min = 10, max = 2000)
        String body
) {
}
