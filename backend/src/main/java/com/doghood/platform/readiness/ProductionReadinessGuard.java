package com.doghood.platform.readiness;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Fail-fast production guard: with {@code SPRING_PROFILES_ACTIVE=prod} the
 * application refuses to become ready while any launch-readiness check fails.
 * Only check ids are logged; secret values never reach the exception message.
 */
@Component
@Profile("prod")
public class ProductionReadinessGuard implements ApplicationRunner {

    private final LaunchReadinessService readiness;

    public ProductionReadinessGuard(LaunchReadinessService readiness) {
        this.readiness = readiness;
    }

    @Override
    public void run(ApplicationArguments args) {
        LaunchReadinessResponse report = readiness.report();
        if (report.ready()) {
            return;
        }
        List<String> failedIds = report.checks().stream()
                .filter(check -> check.status() == LaunchReadinessStatus.FAIL)
                .map(LaunchReadinessCheck::id)
                .toList();
        throw new IllegalStateException(
                "Doghood production configuration is not ready; failed checks: "
                        + String.join(", ", failedIds)
        );
    }
}
