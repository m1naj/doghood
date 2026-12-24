package com.doghood.notifications.push;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Web Push settings (P1-3). VAPID keys are optional: without both keys push
 * subscriptions and delivery are unavailable while email keeps working. Push
 * endpoints are restricted to an allowlist of known browser push services to
 * prevent the dispatcher from being used for SSRF.
 */
@ConfigurationProperties(prefix = "doghood.notifications.push")
public record PushProperties(
        String vapidPublicKey,
        String vapidPrivateKey,
        String vapidSubject,
        String allowedHosts,
        Duration connectTimeout,
        Duration requestTimeout,
        Duration retryBaseDelay,
        int ttlSeconds
) {

    public PushProperties {
        vapidPublicKey = normalizeOptional(vapidPublicKey);
        vapidPrivateKey = normalizeOptional(vapidPrivateKey);
        if ((vapidPublicKey == null) != (vapidPrivateKey == null)) {
            throw new IllegalArgumentException(
                    "doghood.notifications.push.vapid-public-key and vapid-private-key must be set together");
        }
        if (vapidSubject == null || vapidSubject.isBlank()) {
            vapidSubject = "mailto:notifications@doghood.example";
        } else {
            vapidSubject = vapidSubject.trim();
        }
        if (!(vapidSubject.startsWith("mailto:") && vapidSubject.length() > "mailto:".length())
                && !isHttpsUrl(vapidSubject)) {
            throw new IllegalArgumentException(
                    "doghood.notifications.push.vapid-subject must be a mailto: address or https URL");
        }
        if (allowedHosts == null || allowedHosts.isBlank()) {
            throw new IllegalArgumentException("doghood.notifications.push.allowed-hosts must not be blank");
        }
        List<String> parsedHosts = parseAllowedHosts(allowedHosts);
        if (parsedHosts.isEmpty()) {
            throw new IllegalArgumentException("doghood.notifications.push.allowed-hosts must not be blank");
        }
        allowedHosts = String.join(",", parsedHosts);
        if (connectTimeout == null || connectTimeout.isZero() || connectTimeout.isNegative()
                || connectTimeout.compareTo(Duration.ofSeconds(60)) > 0) {
            throw new IllegalArgumentException(
                    "doghood.notifications.push.connect-timeout must be positive and at most 60 seconds");
        }
        if (requestTimeout == null || requestTimeout.isZero() || requestTimeout.isNegative()
                || requestTimeout.compareTo(Duration.ofSeconds(60)) > 0) {
            throw new IllegalArgumentException(
                    "doghood.notifications.push.request-timeout must be positive and at most 60 seconds");
        }
        if (retryBaseDelay == null || retryBaseDelay.compareTo(Duration.ofMillis(100)) < 0
                || retryBaseDelay.compareTo(Duration.ofHours(1)) > 0) {
            throw new IllegalArgumentException(
                    "doghood.notifications.push.retry-base-delay must be between 100ms and 1h");
        }
        if (ttlSeconds < 0 || ttlSeconds > 2_419_200) {
            throw new IllegalArgumentException(
                    "doghood.notifications.push.ttl-seconds must be between 0 and 2419200");
        }
    }

    public boolean keysConfigured() {
        return vapidPublicKey != null && vapidPrivateKey != null;
    }

    /** Exact hosts and leading-dot suffixes (for example {@code .notify.windows.com}). */
    public boolean allowsHost(String rawHost) {
        if (rawHost == null || rawHost.isBlank()) {
            return false;
        }
        String host = rawHost.trim().toLowerCase(Locale.ROOT);
        if (host.endsWith(".")) {
            host = host.substring(0, host.length() - 1);
        }
        if (host.isEmpty()) {
            return false;
        }
        for (String pattern : parseAllowedHosts(allowedHosts)) {
            if (pattern.startsWith(".")) {
                if (host.endsWith(pattern) && host.length() > pattern.length()) {
                    return true;
                }
            } else if (host.equals(pattern)) {
                return true;
            }
        }
        return false;
    }

    private static String normalizeOptional(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return raw.trim();
    }

    private static boolean isHttpsUrl(String value) {
        try {
            URI uri = URI.create(value);
            return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null;
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    private static List<String> parseAllowedHosts(String raw) {
        List<String> result = new ArrayList<>();
        for (String part : raw.split(",")) {
            String value = part.trim().toLowerCase(Locale.ROOT);
            if (value.isEmpty()) {
                continue;
            }
            String host = value.startsWith(".") ? value.substring(1) : value;
            if (host.isEmpty() || host.contains("/") || host.contains(":") || host.contains("@")
                    || host.startsWith(".") || host.endsWith(".")) {
                throw new IllegalArgumentException(
                        "doghood.notifications.push.allowed-hosts contains an invalid host");
            }
            result.add(value);
        }
        return List.copyOf(result);
    }
}
