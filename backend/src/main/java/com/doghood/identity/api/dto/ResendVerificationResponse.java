package com.doghood.identity.api.dto;

/**
 * Generic response for resend requests; never reveals whether the email exists.
 */
public record ResendVerificationResponse(String status) {
}
