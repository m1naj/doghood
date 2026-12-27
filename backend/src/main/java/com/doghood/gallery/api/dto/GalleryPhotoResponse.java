package com.doghood.gallery.api.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record GalleryPhotoResponse(
        UUID id,
        UUID dogId,
        UUID attachmentId,
        String caption,
        LocalDate capturedOn,
        Instant createdAt,
        String mimeType,
        long sizeBytes,
        String downloadUrl,
        Instant downloadUrlExpiresAt
) {
}
