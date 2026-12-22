package com.doghood.attachments.api.dto;

import java.time.Instant;
import java.util.UUID;

public record AttachmentResponse(
        UUID id,
        String mimeType,
        long sizeBytes,
        Instant createdAt,
        String downloadUrl,
        Instant downloadUrlExpiresAt
) {
}
