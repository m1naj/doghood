package com.doghood.common.api;

import org.springframework.http.HttpStatus;

/**
 * Domain error with a stable, public-safe code and message.
 * Never put tokens, personal data or stack traces in the message.
 */
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    protected ApiException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public HttpStatus status() {
        return status;
    }

    public String code() {
        return code;
    }
}
