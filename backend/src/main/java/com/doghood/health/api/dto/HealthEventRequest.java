package com.doghood.health.api.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record HealthEventRequest(
        @NotBlank
        @Pattern(regexp = "^(VACCINATION|TREATMENT|VISIT|PROCEDURE|WEIGHT|NOTE)$")
        String type,

        @NotNull
        @PastOrPresent
        LocalDate eventDate,

        @Size(max = 2000)
        String notes,

        @DecimalMin("0.1")
        @DecimalMax("200.0")
        @Digits(integer = 3, fraction = 2)
        BigDecimal weightKg,

        UUID attachmentId,

        // Structured VISIT fields (rejected for other event types).
        @Size(max = 160)
        String clinicName,

        @Size(max = 160)
        String vetName,

        @Size(max = 300)
        String visitReason,

        @Size(max = 2000)
        String recommendations,

        @DecimalMin("0.0")
        @DecimalMax("99999999.99")
        @Digits(integer = 8, fraction = 2)
        BigDecimal costRub,

        // Structured VACCINATION fields (rejected for other event types).
        @Size(max = 160)
        String vaccineName,

        LocalDate nextDueDate
) {
}
