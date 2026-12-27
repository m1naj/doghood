package com.doghood.health.api.dto;

import java.time.Instant;
import java.util.UUID;

public record MedicalAlertResponse(
        UUID id,
        UUID dogId,
        String kind,
        String title,
        String details,
        String severity,
        Instant createdAt
) {
}
