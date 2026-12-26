package com.doghood.platform.readiness;

import java.util.List;

public record LaunchReadinessResponse(
        boolean ready,
        String profile,
        int passed,
        int warnings,
        int failed,
        List<LaunchReadinessCheck> checks
) {
}
