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
        if (authentication != null && authentication.getPrincipal() instanceof AuthenticatedUser user) {
            rateLimits.enforce(RateLimitRule.PUBLIC_READ, "user", user.userId().toString());
        } else {
            rateLimits.enforce(RateLimitRule.PUBLIC_READ, "ip", ClientIpResolver.resolve(request));
        }
        return true;
    }

    static boolean isPublicReadPath(HttpServletRequest request) {
        String path = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (contextPath != null && !contextPath.isEmpty() && path.startsWith(contextPath)) {
            path = path.substring(contextPath.length());
        }
        if (path.equals("/api/v1/cities")
                || path.equals("/api/v1/geo/search")
                || path.equals("/api/v1/places/categories")
                || path.equals("/api/v1/places/nearby")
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
        if (path.startsWith("/api/v1/lost-pet-reports/")) {
            String rest = path.substring("/api/v1/lost-pet-reports/".length());
            return !rest.isEmpty() && !rest.contains("/") && !rest.equals("mine");
        }
        return false;
    }
}
