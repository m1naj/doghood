package com.doghood.filesecurity.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "doghood.files.antivirus")
public record FileSecurityProperties(
        String mode,
        String clamavHost,
        int clamavPort,
        Duration connectTimeout,
        Duration readTimeout,
        boolean quarantineEnabled
) {
    public FileSecurityProperties {
        if (mode == null || mode.isBlank()) {
            throw new IllegalArgumentException("doghood.files.antivirus.mode must not be blank");
        }
        String normalized = mode.trim().toLowerCase();
        if (!normalized.equals("clamav") && !normalized.equals("disabled")) {
            throw new IllegalArgumentException("Unsupported antivirus mode");
        }
        if (clamavHost == null || clamavHost.isBlank()) {
            throw new IllegalArgumentException("clamav host must not be blank");
        }
        if (clamavPort < 1 || clamavPort > 65535) {
            throw new IllegalArgumentException("clamav port must be between 1 and 65535");
        }
        if (connectTimeout == null || connectTimeout.isZero() || connectTimeout.isNegative()) {
            throw new IllegalArgumentException("connect timeout must be positive");
        }
        if (readTimeout == null || readTimeout.isZero() || readTimeout.isNegative()) {
            throw new IllegalArgumentException("read timeout must be positive");
        }
    }
}
