package com.doghood.platform.readiness;

/**
 * One configuration check. Details never contain secret values.
 */
public record LaunchReadinessCheck(
        String id,
        LaunchReadinessStatus status,
        String title,
        String detail
) {
}
