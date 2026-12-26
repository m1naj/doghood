package com.doghood.platform.ratelimit;

import com.doghood.common.security.AuthenticatedUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Limits anonymous or authenticated reads of publicly readable endpoints per
 * client IP or signed-in user. Private routes are protected by authentication
 * and their own per-user limits.
 */
@Component
public class PublicReadRateLimitInterceptor implements HandlerInterceptor {

    private final RateLimitService rateLimits;

    public PublicReadRateLimitInterceptor(RateLimitService rateLimits) {
        this.rateLimits = rateLimits;
    }

    @Override
    public boolean preHandle(
            HttpServletRequest request,
            HttpServletResponse response,
            Object handler
    ) {
        if (!"GET".equalsIgnoreCase(request.getMethod()) || !isPublicReadPath(request)) {
            return true;
        }
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        AuthenticatedUser user = authentication != null
                && authentication.getPrincipal() instanceof AuthenticatedUser principal
                ? principal
                : null;
        String scope = user != null ? "user" : "ip";
        String identifier = user != null ? user.userId().toString() : ClientIpResolver.resolve(request);
        rateLimits.enforce(RateLimitRule.PUBLIC_READ, scope, identifier);

        // P1-5 anti-scraping: opt-in dog cards have stricter dedicated buckets
        // in addition to the baseline public-read limit.
        String path = normalizedPath(request);
        if (path.equals("/api/v1/public/dogs")) {
            rateLimits.enforce(RateLimitRule.PUBLIC_DOG_SEARCH, scope, identifier);
        } else if (path.startsWith("/api/v1/public/dogs/")) {
            String rest = path.substring("/api/v1/public/dogs/".length());
            if (!rest.isEmpty() && !rest.contains("/")) {
                rateLimits.enforce(RateLimitRule.PUBLIC_DOG_CARD, scope, identifier);
            }
        }
        return true;
    }

    private static String normalizedPath(HttpServletRequest request) {
        String path = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (contextPath != null && !contextPath.isEmpty() && path.startsWith(contextPath)) {
            path = path.substring(contextPath.length());
        }
        return path;
    }

    static boolean isPublicReadPath(HttpServletRequest request) {
        String path = normalizedPath(request);
        if (path.equals("/api/v1/cities")
                || path.equals("/api/v1/geo/search")
                || path.equals("/api/v1/places/categories")
                || path.equals("/api/v1/places/nearby")
                || path.equals("/api/v1/public/dogs")
                || path.equals("/api/v1/community/posts")
                || path.equals("/api/v1/lost-pet-reports")) {
            return true;
        }
        if (path.startsWith("/api/v1/places/")) {
            String rest = path.substring("/api/v1/places/".length());
            if (rest.isEmpty() || rest.contains("/")) {
                if (rest.endsWith("/reviews")) {
                    String first = rest.substring(0, rest.length() - "/reviews".length());
                    return !first.isEmpty() && !first.contains("/");
                }
                if (rest.endsWith("/comments")) {
                    String first = rest.substring(0, rest.length() - "/comments".length());
                    return !first.isEmpty() && !first.contains("/");
                }
                if (rest.endsWith("/photos")) {
                    String first = rest.substring(0, rest.length() - "/photos".length());
                    return !first.isEmpty() && !first.contains("/");
                }
                return false;
            }
            if (rest.equals("suggestions")) {
                return false;
            }
            return true;
        }
        if (path.startsWith("/api/v1/public/dogs/")) {
            String rest = path.substring("/api/v1/public/dogs/".length());
            return !rest.isEmpty() && !rest.contains("/");
        }
        if (path.startsWith("/api/v1/profiles/")) {
            String rest = path.substring("/api/v1/profiles/".length());
            for (String suffix : java.util.List.of("/posts", "/followers", "/following")) {
                if (rest.endsWith(suffix)) {
                    String username = rest.substring(0, rest.length() - suffix.length());
                    return !username.isEmpty() && !username.contains("/");
                }
            }
            return !rest.isEmpty() && !rest.contains("/") && !rest.equals("follow");
        }
        if (path.startsWith("/api/v1/community/posts/")) {
            String rest = path.substring("/api/v1/community/posts/".length());
            if (rest.endsWith("/comments")) {
                String postId = rest.substring(0, rest.length() - "/comments".length());
                return !postId.isEmpty() && !postId.contains("/");
            }
            return false;
        }
        if (path.startsWith("/api/v1/lost-pet-reports/")) {
            String rest = path.substring("/api/v1/lost-pet-reports/".length());
            return !rest.isEmpty() && !rest.contains("/") && !rest.equals("mine");
        }
        return false;
    }
}
