package com.doghood.identity.api.dto;

/**
 * Generic response for forgot-password requests; never reveals whether the
 * email exists or is eligible.
 */
public record PasswordResetAcceptedResponse(String status) {
}
