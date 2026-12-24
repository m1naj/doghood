package com.doghood.geocoding.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.net.URI;
import java.time.Duration;
import java.util.Locale;

/**
 * Nominatim-compatible geocoding provider settings. Public Nominatim requires a
 * valid identifying User-Agent, caching, max 1 request/second and no autocomplete;
 * production should point at a self-hosted or commercial provider if traffic grows.
 */
@ConfigurationProperties(prefix = "doghood.geocoding")
public record GeocodingProperties(
        boolean enabled,
        String baseUrl,
        String userAgent,
        Duration connectTimeout,
        Duration requestTimeout,
        Duration minInterval,
        Duration cacheTtl,
        int maxResults,
        String acceptLanguage,
        String countryCodes
) {

    public GeocodingProperties {
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new IllegalArgumentException("doghood.geocoding.base-url must not be blank");
        }
        String trimmedBase = baseUrl.trim();
        try {
            URI uri = URI.create(trimmedBase);
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            if ((!scheme.equals("http") && !scheme.equals("https")) || uri.getHost() == null) {
                throw new IllegalArgumentException("base-url must be http(s)");
            }
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("doghood.geocoding.base-url must be a valid http(s) URL");
        }
        baseUrl = trimmedBase;
        if (userAgent == null || userAgent.isBlank()) {
            throw new IllegalArgumentException("doghood.geocoding.user-agent must not be blank");
        }
        userAgent = userAgent.trim();
        if (connectTimeout == null || connectTimeout.isZero() || connectTimeout.isNegative()) {
            throw new IllegalArgumentException("doghood.geocoding.connect-timeout must be positive");
        }
        if (requestTimeout == null || requestTimeout.isZero() || requestTimeout.isNegative()) {
            throw new IllegalArgumentException("doghood.geocoding.request-timeout must be positive");
        }
        if (minInterval == null || minInterval.isNegative()
                || minInterval.compareTo(Duration.ofSeconds(10)) > 0) {
            throw new IllegalArgumentException(
                    "doghood.geocoding.min-interval must be between 0 and 10 seconds");
        }
        if (cacheTtl == null || cacheTtl.isZero() || cacheTtl.isNegative()
                || cacheTtl.compareTo(Duration.ofDays(7)) > 0) {
            throw new IllegalArgumentException(
                    "doghood.geocoding.cache-ttl must be positive and at most 7 days");
        }
        if (maxResults < 1 || maxResults > 10) {
            throw new IllegalArgumentException("doghood.geocoding.max-results must be between 1 and 10");
        }
        if (acceptLanguage == null || acceptLanguage.isBlank()) {
            acceptLanguage = "ru";
        } else {
            acceptLanguage = acceptLanguage.trim();
        }
        if (countryCodes == null || countryCodes.isBlank()) {
            countryCodes = "ru";
        } else {
            countryCodes = countryCodes.trim().toLowerCase(Locale.ROOT);
            if (!countryCodes.matches("[a-z]{2}(,[a-z]{2})*")) {
                throw new IllegalArgumentException(
                        "doghood.geocoding.country-codes must be comma-separated ISO codes");
            }
        }
    }
}
