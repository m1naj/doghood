package com.doghood.platform.api;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Minimal readiness endpoint for the app shell. No domain data is exposed here.
 */
@RestController
@RequestMapping("/api/v1")
public class PlatformHealthController {

    @GetMapping("/health")
    public PlatformHealthResponse health() {
        return new PlatformHealthResponse("ok", "doghood");
    }

    public record PlatformHealthResponse(String status, String service) {
    }
}
