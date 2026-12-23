package com.doghood.filesecurity.api.dto;

import com.doghood.filesecurity.domain.QuarantineStatus;

import java.time.Instant;
import java.util.UUID;

public record QuarantinePurgeResponse(
        UUID id,
        QuarantineStatus status,
        Instant purgedAt
) {
}
