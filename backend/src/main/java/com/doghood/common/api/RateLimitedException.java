package com.doghood.common.api;

import org.springframework.http.HttpStatus;

/**
 * Unified 429 error. Retry metadata is exposed via standard rate limit headers.
 */
public class RateLimitedException extends ApiException {

    private final long retryAfterSeconds;
    private final int limit;
    private final long resetEpochSeconds;

    public RateLimitedException(long retryAfterSeconds, int limit, long resetEpochSeconds) {
        super(HttpStatus.TOO_MANY_REQUESTS, "rate_limited", "Too many requests; please retry later");
        this.retryAfterSeconds = Math.max(1L, retryAfterSeconds);
        this.limit = limit;
        this.resetEpochSeconds = resetEpochSeconds;
    }

    public long retryAfterSeconds() {
        return retryAfterSeconds;
    }

    public int limit() {
        return limit;
    }

    public long resetEpochSeconds() {
        return resetEpochSeconds;
    }
}
