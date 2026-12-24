package com.doghood.platform.ratelimit;

import com.doghood.common.api.RateLimitedException;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Database-backed fixed-window rate limiter. Atomic upserts make the limits
 * shared across application instances; identifiers are stored only as
 * peppered HMAC-SHA256 hashes. Any database failure fails closed (request
 * errors) rather than silently disabling abuse protection.
 */
@Service
public class RateLimitService {

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final int CLEANUP_EVERY = 256;

    private final JdbcTemplate jdbc;
    private final RateLimitProperties properties;
    private final AtomicLong calls = new AtomicLong();

    public RateLimitService(JdbcTemplate jdbc, RateLimitProperties properties) {
        this.jdbc = jdbc;
        this.properties = properties;
    }

    /**
     * Counts the attempt in its own short transaction so that business
     * validation errors and rollbacks in the caller never erase the attempt.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void enforce(RateLimitRule ruleName, String scope, String identifier) {
        if (!properties.enabled()) {
            return;
        }
        if (scope == null || scope.isBlank() || identifier == null || identifier.isBlank()) {
            throw new IllegalArgumentException("Rate limit scope and identifier are required");
        }
        RateLimitProperties.Rule rule = properties.ruleFor(ruleName);
        String bucketKey = ruleName.key() + ":" + scope.trim().toLowerCase(Locale.ROOT)
                + ":" + hashIdentifier(identifier);
        Instant now = Instant.now();
        Instant cutoff = now.minus(rule.window());
        Timestamp nowTs = Timestamp.from(now);
        Timestamp cutoffTs = Timestamp.from(cutoff);

        Bucket bucket = jdbc.queryForObject("""
                INSERT INTO rate_limit_buckets (bucket_key, window_start, counter, updated_at)
                VALUES (?, ?, 1, ?)
                ON CONFLICT (bucket_key) DO UPDATE
                SET counter = CASE
                        WHEN rate_limit_buckets.window_start <= ? THEN 1
                        ELSE rate_limit_buckets.counter + 1
                    END,
                    window_start = CASE
                        WHEN rate_limit_buckets.window_start <= ? THEN ?
                        ELSE rate_limit_buckets.window_start
                    END,
                    updated_at = ?
                RETURNING window_start, counter
                """,
                (rs, rowNum) -> new Bucket(
                        rs.getTimestamp("window_start").toInstant(),
                        rs.getInt("counter")
                ),
                bucketKey, nowTs, nowTs, cutoffTs, cutoffTs, nowTs, nowTs
        );

        if (bucket != null && bucket.counter() > rule.limit()) {
            Instant resetAt = bucket.windowStart().plus(rule.window());
            long retryAfterMillis = Math.max(0L, Duration.between(now, resetAt).toMillis());
            long retryAfterSeconds = Math.max(1L, (retryAfterMillis + 999L) / 1000L);
            throw new RateLimitedException(
                    retryAfterSeconds,
                    rule.limit(),
                    resetAt.getEpochSecond()
            );
        }
        cleanupOccasionally(now);
    }

    private void cleanupOccasionally(Instant now) {
        if ((calls.incrementAndGet() % CLEANUP_EVERY) != 0) {
            return;
        }
        try {
            jdbc.update(
                    "DELETE FROM rate_limit_buckets WHERE window_start < ?",
                    Timestamp.from(now.minus(Duration.ofDays(8)))
            );
        } catch (DataAccessException ignored) {
            // Cleanup is housekeeping only; the current request was already checked.
        }
    }

    private String hashIdentifier(String identifier) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(
                    properties.pepper().getBytes(StandardCharsets.UTF_8),
                    HMAC_ALGORITHM
            ));
            byte[] digest = mac.doFinal(
                    identifier.trim().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Rate limit identifier hashing is unavailable");
        }
    }

    private record Bucket(Instant windowStart, int counter) {
    }
}
