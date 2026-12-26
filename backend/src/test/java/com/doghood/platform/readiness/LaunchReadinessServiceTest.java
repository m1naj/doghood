package com.doghood.platform.readiness;

import com.doghood.identity.domain.City;
import com.doghood.identity.repo.CityRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LaunchReadinessServiceTest {

    private static final String DB_SECRET = "test-db-password-value-never-return-123";
    private static final String STORAGE_SECRET = "test-storage-secret-never-return-456";
    private static final String RATE_PEPPER = "test-rate-pepper-value-never-return-789";
    private static final String PHONE_PEPPER = "test-phone-pepper-value-never-return-012";
    private static final String SMTP_SECRET = "test-smtp-password-never-return-345";
    private static final String TELEGRAM_SECRET = "test-telegram-secret-never-return-678";

    private CityRepository cities;
    private City city;

    @BeforeEach
    void setUp() {
        cities = mock(CityRepository.class);
        city = mock(City.class);
        when(cities.findByLaunchCityTrue()).thenReturn(Optional.of(city));
        when(city.getName()).thenReturn("Новосибирск");
    }

    @Test
    void completeProductionConfigurationPassesAndNeverLeaksSecrets() {
        MockEnvironment environment = validEnvironment();

        LaunchReadinessResponse report = service(environment).report();

        assertThat(report.ready()).isTrue();
        assertThat(report.passed()).isEqualTo(report.checks().size());
        assertThat(report.warnings()).isZero();
        assertThat(report.failed()).isZero();
        assertThat(status(report, "launch-city")).isEqualTo(LaunchReadinessStatus.PASS);
        assertThat(check(report, "launch-city").detail()).contains("Новосибирск");
        String rendered = report.toString();
        for (String secret : List.of(DB_SECRET, STORAGE_SECRET, RATE_PEPPER, PHONE_PEPPER, SMTP_SECRET, TELEGRAM_SECRET)) {
            assertThat(rendered).doesNotContain(secret);
        }
    }

    @Test
    void localDefaultsAndUnsafeFlagsFailProductionReadiness() {
        MockEnvironment environment = validEnvironment()
                .withProperty("spring.datasource.password", "change-me-locally")
                .withProperty("doghood.storage.endpoint", "http://localhost:9000")
                .withProperty("doghood.storage.access-key", "doghood-local")
                .withProperty("doghood.storage.secret-key", "change-me-locally")
                .withProperty("doghood.places.demo-fixtures-enabled", "true")
                .withProperty("doghood.files.antivirus.mode", "disabled")
                .withProperty("doghood.files.antivirus.quarantine-enabled", "false")
                .withProperty("doghood.rate-limit.pepper", "local-dev-rate-limit-pepper-change-me")
                .withProperty("doghood.phone.code-pepper", "local-dev-phone-code-pepper-change-me")
                .withProperty("doghood.phone.test-email-delivery-enabled", "true")
                .withProperty("spring.mail.host", "localhost")
                .withProperty("spring.mail.password", "smtp-secret-value-that-must-not-leak")
                .withProperty("doghood.mail.from", "no-reply@doghood.example")
                .withProperty("doghood.notifications.frontend-base-url", "http://localhost:3000")
                .withProperty("doghood.cors.allowed-origins", "*")
                .withProperty("springdoc.api-docs.enabled", "true")
                .withProperty("doghood.geocoding.user-agent", "Doghood/0.1 (+https://doghood.example; contact: maps@doghood.example)")
                .withProperty("doghood.telegram.webhook-secret", "local-dev-telegram-webhook-secret-change-me")
                .withProperty("doghood.notifications.push.vapid-subject", "mailto:notifications@doghood.example");

        LaunchReadinessResponse report = service(environment).report();

        assertThat(report.ready()).isFalse();
        assertThat(report.failed()).isGreaterThan(0);
        assertThat(failedIds(report)).contains(
                "datasource",
                "storage",
                "demo-fixtures",
                "antivirus",
                "rate-limit",
                "phone",
                "smtp",
                "mail-from",
                "public-urls",
                "cors",
                "api-docs",
                "geocoding",
                "telegram",
                "web-push"
        );
        assertThat(status(report, "launch-city")).isEqualTo(LaunchReadinessStatus.PASS);
        assertThat(report.toString()).doesNotContain("smtp-secret-value-that-must-not-leak");
        assertThat(report.toString()).doesNotContain("change-me-locally");
    }

    @Test
    void disabledOptionalIntegrationsAreWarningsNotFailures() {
        MockEnvironment environment = validEnvironment()
                .withProperty("doghood.telegram.bot-username", "")
                .withProperty("doghood.telegram.bot-token", "")
                .withProperty("doghood.notifications.push.vapid-public-key", "")
                .withProperty("doghood.notifications.push.vapid-private-key", "");

        LaunchReadinessResponse report = service(environment).report();

        assertThat(report.ready()).isTrue();
        assertThat(report.failed()).isZero();
        assertThat(report.warnings()).isEqualTo(2);
        assertThat(report.passed()).isEqualTo(report.checks().size() - 2);
        assertThat(status(report, "telegram")).isEqualTo(LaunchReadinessStatus.WARN);
        assertThat(status(report, "web-push")).isEqualTo(LaunchReadinessStatus.WARN);
    }

    @Test
    void partialOptionalConfigurationAndDisabledGeocodingAreReported() {
        MockEnvironment environment = validEnvironment()
                .withProperty("doghood.telegram.bot-username", "")
                .withProperty("doghood.notifications.push.vapid-private-key", "")
                .withProperty("doghood.geocoding.enabled", "false");

        LaunchReadinessResponse report = service(environment).report();

        assertThat(report.ready()).isFalse();
        assertThat(status(report, "telegram")).isEqualTo(LaunchReadinessStatus.FAIL);
        assertThat(status(report, "web-push")).isEqualTo(LaunchReadinessStatus.FAIL);
        assertThat(status(report, "geocoding")).isEqualTo(LaunchReadinessStatus.WARN);
    }

    @Test
    void missingLaunchCityFailsReadiness() {
        when(cities.findByLaunchCityTrue()).thenReturn(Optional.empty());

        LaunchReadinessResponse report = service(validEnvironment()).report();

        assertThat(report.ready()).isFalse();
        assertThat(status(report, "launch-city")).isEqualTo(LaunchReadinessStatus.FAIL);
        assertThat(failedIds(report)).contains("launch-city");
    }

    @Test
    void productionGuardBlocksStartupOnFailuresAndDoesNotExposeDetails() {
        LaunchReadinessService ready = mock(LaunchReadinessService.class);
        when(ready.report()).thenReturn(new LaunchReadinessResponse(
                true, "prod", 15, 0, 0, List.of()));
        assertThatCode(() -> new ProductionReadinessGuard(ready).run(null))
                .doesNotThrowAnyException();

        LaunchReadinessService blocked = mock(LaunchReadinessService.class);
        when(blocked.report()).thenReturn(new LaunchReadinessResponse(
                false, "prod", 1, 0, 2, List.of(
                        new LaunchReadinessCheck("datasource", LaunchReadinessStatus.FAIL,
                                "Пароль базы данных", "detail must not be copied"),
                        new LaunchReadinessCheck("smtp", LaunchReadinessStatus.FAIL,
                                "SMTP-провайдер", "another detail"))));
        assertThatThrownBy(() -> new ProductionReadinessGuard(blocked).run(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("datasource")
                .hasMessageContaining("smtp")
                .hasMessageNotContaining("detail must not be copied")
                .hasMessageNotContaining("another detail");
    }

    private LaunchReadinessService service(MockEnvironment environment) {
        return new LaunchReadinessService(environment, cities);
    }

    private static MockEnvironment validEnvironment() {
        return new MockEnvironment()
                .withProperty("doghood.storage.endpoint", "https://s3.internal.doghood.ru")
                .withProperty("doghood.storage.region", "ru-central1")
                .withProperty("doghood.storage.access-key", "prod-access-key-test")
                .withProperty("doghood.storage.secret-key", STORAGE_SECRET)
                .withProperty("doghood.storage.bucket", "doghood-private-prod")
                .withProperty("spring.datasource.password", DB_SECRET)
                .withProperty("doghood.places.demo-fixtures-enabled", "false")
                .withProperty("doghood.files.antivirus.mode", "clamav")
                .withProperty("doghood.files.antivirus.quarantine-enabled", "true")
                .withProperty("doghood.rate-limit.enabled", "true")
                .withProperty("doghood.rate-limit.pepper", RATE_PEPPER)
                .withProperty("doghood.phone.code-pepper", PHONE_PEPPER)
                .withProperty("doghood.phone.test-email-delivery-enabled", "false")
                .withProperty("spring.mail.host", "smtp.mailprovider.ru")
                .withProperty("spring.mail.username", "mailer@doghood.ru")
                .withProperty("spring.mail.password", SMTP_SECRET)
                .withProperty("spring.mail.properties.mail.smtp.auth", "true")
                .withProperty("spring.mail.properties.mail.smtp.starttls.enable", "true")
                .withProperty("doghood.mail.from", "no-reply@doghood.ru")
                .withProperty("doghood.notifications.frontend-base-url", "https://doghood.ru")
                .withProperty("doghood.auth.verification-url-base", "https://doghood.ru/verify-email")
                .withProperty("doghood.household.invite-url-base", "https://doghood.ru/family")
                .withProperty("doghood.cors.allowed-origins", "https://doghood.ru")
                .withProperty("springdoc.api-docs.enabled", "false")
                .withProperty("springdoc.swagger-ui.enabled", "false")
                .withProperty("doghood.geocoding.enabled", "true")
                .withProperty("doghood.geocoding.base-url", "https://nominatim.openstreetmap.org")
                .withProperty("doghood.geocoding.user-agent", "Doghood/0.1 (+https://doghood.ru; contact: maps@doghood.ru)")
                .withProperty("doghood.telegram.bot-username", "doghood_pilot_bot")
                .withProperty("doghood.telegram.bot-token", "123456:telegram-token-test")
                .withProperty("doghood.telegram.webhook-secret", TELEGRAM_SECRET)
                .withProperty("doghood.notifications.push.vapid-public-key", "test-public-key")
                .withProperty("doghood.notifications.push.vapid-private-key", "test-private-key")
                .withProperty("doghood.notifications.push.vapid-subject", "mailto:notifications@doghood.ru")
                .withProperty("doghood.notifications.push.allowed-hosts", "fcm.googleapis.com");
    }

    private static LaunchReadinessStatus status(LaunchReadinessResponse report, String id) {
        return check(report, id).status();
    }

    private static LaunchReadinessCheck check(LaunchReadinessResponse report, String id) {
        return report.checks().stream()
                .filter(item -> item.id().equals(id))
                .findFirst()
                .orElseThrow();
    }

    private static List<String> failedIds(LaunchReadinessResponse report) {
        return report.checks().stream()
                .filter(item -> item.status() == LaunchReadinessStatus.FAIL)
                .map(LaunchReadinessCheck::id)
                .toList();
    }
}
