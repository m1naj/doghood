package com.doghood.places.api.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record PlaceSuggestionRequest(
        @NotBlank
        @Size(min = 2, max = 160)
        String name,

        @NotBlank
        @Size(max = 32)
        String categorySlug,

        @NotBlank
        @Size(min = 2, max = 240)
        String address,

        @NotNull
        @DecimalMin("-90.0")
        @DecimalMax("90.0")
        Double lat,

        @NotNull
        @DecimalMin("-180.0")
        @DecimalMax("180.0")
        Double lon,

        @Size(max = 2000)
        String description,

        @Size(max = 2000)
        String visitingRules,

        @Size(max = 40)
        String phone,

        @Size(max = 300)
        @Pattern(regexp = "^https?://\\S+$")
        String website,

        @Size(max = 240)
        String openingHours
) {
}
