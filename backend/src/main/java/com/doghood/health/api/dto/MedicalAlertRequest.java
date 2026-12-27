package com.doghood.health.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record MedicalAlertRequest(
        @NotBlank
        @Pattern(regexp = "^(ALLERGY|CONTRAINDICATION)$")
        String kind,

        @NotBlank
        @Size(min = 2, max = 160)
        String title,

        @Size(max = 1000)
        String details,

        @Pattern(regexp = "^(MILD|MODERATE|SEVERE|UNKNOWN)$")
        String severity
) {
}
