package com.doghood.owner.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UpdateAuthorProfileRequest(
        @NotBlank
        @Size(min = 3, max = 30)
        @Pattern(regexp = "^[A-Za-z0-9][A-Za-z0-9._]{1,28}[A-Za-z0-9]$")
        String username,
        @Size(max = 80)
        String displayName,
        @Size(max = 300)
        String bio
) {
}
