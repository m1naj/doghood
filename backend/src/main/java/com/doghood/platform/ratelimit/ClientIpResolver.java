package com.doghood.platform.ratelimit;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Uses the socket peer address by default. Behind a reverse proxy configure
 * trusted forwarded headers at the server/container level (Spring Boot
 * {@code server.forward-headers-strategy}) instead of trusting client-supplied
 * X-Forwarded-For values here.
 */
public final class ClientIpResolver {

    private ClientIpResolver() {
    }

    public static String resolve(HttpServletRequest request) {
        String remote = request.getRemoteAddr();
        if (remote == null || remote.isBlank()) {
            return "unknown";
        }
        return remote.trim();
    }
}
