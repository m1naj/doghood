package com.doghood.identity.telegram.api.dto;

import java.time.Instant;

public record TelegramStartResponse(
        String status,
        String botUsername,
        String deepLink,
        Instant expiresAt
) {
}
