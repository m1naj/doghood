package com.doghood.placecomments.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PlaceCommentRequest(
        @NotBlank
        @Size(max = 1000)
        String body
) {
}
