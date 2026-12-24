package com.doghood.identity.phone.dto;

public record PhoneVerifiedResponse(
        String phone,
        boolean phoneVerified,
        boolean trustedPublisher,
        String trustedSource
) {
}
