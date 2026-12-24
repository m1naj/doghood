package com.doghood.identity.phone.dto;

import java.time.Instant;

public record PhoneCodeSentResponse(
        String status,
        String phone,
        Instant expiresAt
) {
}
