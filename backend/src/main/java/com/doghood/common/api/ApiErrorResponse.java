package com.doghood.common.api;

/**
 * Unified error envelope. Never include stack traces, tokens or personal data.
 */
public record ApiErrorResponse(String code, String message) {
}
