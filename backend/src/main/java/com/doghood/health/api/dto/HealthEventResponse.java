package com.doghood.health.api.dto;

import com.doghood.attachments.api.dto.AttachmentResponse;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record HealthEventResponse(
        UUID id,
        UUID dogId,
        String type,
        LocalDate eventDate,
        String notes,
        BigDecimal weightKg,
        AttachmentResponse attachment,
        Instant createdAt
) {
}
