package com.doghood.owner.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.util.UUID;

public record OnboardingRequest(
        @NotNull UUID cityId,
        @NotBlank @Pattern(regexp = "^[a-z]{2}(-[A-Z]{2})?$") String locale
) {
}
