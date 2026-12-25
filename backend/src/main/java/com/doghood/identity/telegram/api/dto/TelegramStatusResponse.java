package com.doghood.identity.telegram.api.dto;

import java.time.Instant;

public record TelegramStatusResponse(
        TelegramPhoneStatusView status,
        String phone,
        boolean phoneVerified,
        boolean trustedPublisher,
        String trustedSource,
        Instant expiresAt,
        String errorCode
) {
}
