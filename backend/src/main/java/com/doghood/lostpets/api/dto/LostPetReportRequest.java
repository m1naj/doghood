package com.doghood.lostpets.api.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public record LostPetReportRequest(
        @NotBlank
        @Size(max = 16)
        String reportType,

        UUID dogId,

        @Size(max = 80)
        String petName,

        @NotBlank
        @Size(min = 10, max = 2000)
        String description,

        @NotBlank
        @Size(min = 2, max = 200)
        String approximateArea,

        @DecimalMin("-90.0")
        @DecimalMax("90.0")
        Double approxLat,

        @DecimalMin("-180.0")
        @DecimalMax("180.0")
        Double approxLon,

        @NotNull
        Instant eventAt,

        @NotBlank
        @Size(min = 2, max = 160)
        String contact
) {
}
