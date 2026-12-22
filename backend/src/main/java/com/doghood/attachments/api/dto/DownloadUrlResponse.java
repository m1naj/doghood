package com.doghood.attachments.api.dto;

import java.time.Instant;

public record DownloadUrlResponse(String url, Instant expiresAt) {
}
