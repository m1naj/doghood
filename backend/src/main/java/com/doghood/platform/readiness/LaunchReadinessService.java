package com.doghood.platform.readiness;

import com.doghood.identity.domain.City;
import com.doghood.identity.repo.CityRepository;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * P3-3 launch-readiness audit of production configuration.
 *
 * The report checks the effective Spring properties (already resolved from
 * environment variables), never returns or logs secret values, and treats
 * optional integrations (Telegram, Web Push) as warnings when disabled.
 * {@link ProductionReadinessGuard} fails startup in the {@code prod} profile
 * when any check is FAIL.
 */
@Service
public class LaunchReadinessService {

    private static final Set<String> PLACEHOLDER_SECRETS = Set.of(
            "change-me-locally",
            "local-dev-rate-limit-pepper-change-me",
            "local-dev-phone-code-pepper-change-me",
            "local-dev-telegram-webhook-secret-change-me",
            "doghood-local",
            "change-me",
            "changeme",
            "password"
    );
    private static final Set<String> PLACEHOLDER_MAIL_DOMAINS = Set.of(
            "example.com", "example.org", "example.net", "doghood.example"
    );
    private static final Set<String> LOCAL_HOSTS = Set.of(
            "localhost", "127.0.0.1", "::1", "[::1]", "mailpit", "mailhog"
    );
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final int MIN_SECRET_LENGTH = 24;
    private static final int MIN_WEBHOOK_SECRET_LENGTH = 16;

    private final Environment environment;
    private final CityRepository cities;

    public LaunchReadinessService(Environment environment, CityRepository cities) {
        this.environment = environment;
        this.cities = cities;
    }

    public LaunchReadinessResponse report() {
        List<LaunchReadinessCheck> checks = new ArrayList<>();
        checks.add(launchCity());
        checks.add(datasource());
        checks.add(storage());
        checks.add(demoFixtures());
        checks.add(antivirus());
        checks.add(rateLimit());
        checks.add(phone());
        checks.add(smtp());
        checks.add(mailFrom());
        checks.add(publicUrls());
        checks.add(cors());
        checks.add(apiDocs());
        checks.add(geocoding());
        checks.add(telegram());
        checks.add(webPush());

        int passed = (int) checks.stream()
                .filter(check -> check.status() == LaunchReadinessStatus.PASS)
                .count();
        int warnings = (int) checks.stream()
                .filter(check -> check.status() == LaunchReadinessStatus.WARN)
                .count();
        int failed = (int) checks.stream()
                .filter(check -> check.status() == LaunchReadinessStatus.FAIL)
                .count();
        return new LaunchReadinessResponse(
                failed == 0,
                currentProfile(),
                passed,
                warnings,
                failed,
                List.copyOf(checks)
        );
    }

    private LaunchReadinessCheck launchCity() {
        return cities.findByLaunchCityTrue()
                .map(city -> pass(
                        "launch-city",
                        "Пилотный город",
                        "Пилотный город: " + safeName(city) + "."
                ))
                .orElseGet(() -> fail(
                        "launch-city",
                        "Пилотный город",
                        "В таблице cities нет города с is_launch_city = true; проверьте миграции V31."
                ));
    }

    private LaunchReadinessCheck datasource() {
        String password = value("spring.datasource.password");
        if (!secretIsStrong(password)) {
            return fail(
                    "datasource",
                    "Пароль базы данных",
                    "Задайте уникальный пароль не короче " + MIN_SECRET_LENGTH + " символов через SPRING_DATASOURCE_PASSWORD (spring.datasource.password)."
            );
        }
        return pass("datasource", "Пароль базы данных", "Пароль БД задан и не является локальным значением по умолчанию.");
    }

    private LaunchReadinessCheck storage() {
        List<String> problems = new ArrayList<>();
        String endpoint = value("doghood.storage.endpoint");
        if (!isPublicHttpsUrl(endpoint)) {
            problems.add("DOG_STORAGE_ENDPOINT должен быть HTTPS URL не на localhost и не на служебном домене-заглушке");
        }
        String accessKey = value("doghood.storage.access-key");
        if (accessKey == null
                || accessKey.length() < 3
                || PLACEHOLDER_SECRETS.contains(accessKey.toLowerCase(Locale.ROOT))
                || accessKey.toLowerCase(Locale.ROOT).contains("replace")) {
            problems.add("DOG_STORAGE_ACCESS_KEY должен быть уникальным ключом провайдера");
        }
        String secretKey = value("doghood.storage.secret-key");
        if (!secretIsStrong(secretKey)) {
            problems.add("DOG_STORAGE_SECRET_KEY должен быть уникальным секретом не короче " + MIN_SECRET_LENGTH + " символов");
        }
        String bucket = value("doghood.storage.bucket");
        if (bucket == null || bucket.isBlank()) {
            problems.add("DOG_STORAGE_BUCKET не задан");
        }
        if (!problems.isEmpty()) {
            return fail("storage", "Приватное S3-хранилище", String.join("; ", problems) + ".");
        }
        return pass("storage", "Приватное S3-хранилище", "Endpoint, ключи и bucket приватного хранилища заданы для production.");
    }

    private LaunchReadinessCheck demoFixtures() {
        if (bool("doghood.places.demo-fixtures-enabled", false)) {
            return fail(
                    "demo-fixtures",
                    "Демо-места отключены",
                    "DOG_PLACES_DEMO_FIXTURES=true запрещён в production: выдуманные места не публикуются (решение #7)."
            );
        }
        return pass("demo-fixtures", "Демо-места отключены", "Синтетические демо-места выключены.");
    }

    private LaunchReadinessCheck antivirus() {
        String mode = value("doghood.files.antivirus.mode");
        boolean quarantine = bool("doghood.files.antivirus.quarantine-enabled", true);
        if (!"clamav".equalsIgnoreCase(mode) || !quarantine) {
            return fail(
                    "antivirus",
                    "Антивирусная проверка",
                    "В production нужны DOG_FILES_ANTIVIRUS_MODE=clamav и DOG_FILES_ANTIVIRUS_QUARANTINE_ENABLED=true (fail-closed)."
            );
        }
        return pass("antivirus", "Антивирусная проверка", "ClamAV и карантин включены.");
    }

    private LaunchReadinessCheck rateLimit() {
        List<String> problems = new ArrayList<>();
        if (!bool("doghood.rate-limit.enabled", true)) {
            problems.add("DOG_RATE_LIMIT_ENABLED должен быть true");
        }
        if (!secretIsStrong(value("doghood.rate-limit.pepper"))) {
            problems.add("DOG_RATE_LIMIT_PEPPER должен быть уникальным секретом не короче " + MIN_SECRET_LENGTH + " символов");
        }
        if (!problems.isEmpty()) {
            return fail("rate-limit", "Лимиты запросов", String.join("; ", problems) + ".");
        }
        return pass("rate-limit", "Лимиты запросов", "Антиспам-лимиты включены и используют уникальный pepper.");
    }

    private LaunchReadinessCheck phone() {
        List<String> problems = new ArrayList<>();
        if (!secretIsStrong(value("doghood.phone.code-pepper"))) {
            problems.add("DOG_PHONE_CODE_PEPPER должен быть уникальным секретом не короче " + MIN_SECRET_LENGTH + " символов");
        }
        if (bool("doghood.phone.test-email-delivery-enabled", false)) {
            problems.add("DOG_PHONE_TEST_EMAIL_ENABLED должен быть false");
        }
        if (!problems.isEmpty()) {
            return fail("phone", "Проверка телефона", String.join("; ", problems) + ".");
        }
        return pass("phone", "Проверка телефона", "Тестовый email-режим выключен, pepper задан.");
    }

    private LaunchReadinessCheck smtp() {
        List<String> problems = new ArrayList<>();
        String host = value("spring.mail.host");
        if (host == null || host.isBlank() || isLocalHost(host) || isPlaceholderHost(host)) {
            problems.add("SPRING_MAIL_HOST должен указывать на реальный SMTP-провайдера, не localhost/Mailpit");
        }
        if (!bool("spring.mail.properties.mail.smtp.auth", false)) {
            problems.add("SPRING_MAIL_SMTP_AUTH должен быть true");
        }
        if (!bool("spring.mail.properties.mail.smtp.starttls.enable", false)) {
            problems.add("SPRING_MAIL_STARTTLS должен быть true");
        }
        if (isBlank(value("spring.mail.username")) || isBlank(value("spring.mail.password"))) {
            problems.add("SPRING_MAIL_USERNAME и SPRING_MAIL_PASSWORD должны быть заданы");
        }
        if (!problems.isEmpty()) {
            return fail("smtp", "SMTP-провайдер", String.join("; ", problems) + ".");
        }
        return pass("smtp", "SMTP-провайдер", "Настроены реальный SMTP-хост, авторизация и STARTTLS.");
    }

    private LaunchReadinessCheck mailFrom() {
        String from = value("doghood.mail.from");
        if (from == null || !EMAIL.matcher(from).matches()) {
            return fail(
                    "mail-from",
                    "Отправитель писем",
                    "DOG_MAIL_FROM должен быть реальным email на домене отправителя (не doghood.example/example.com)."
            );
        }
        String domain = from.substring(from.indexOf('@') + 1).toLowerCase(Locale.ROOT);
        if (PLACEHOLDER_MAIL_DOMAINS.contains(domain)
                || domain.endsWith(".example")
                || domain.endsWith(".invalid")
                || domain.endsWith(".test")
                || isLocalHost(domain)) {
            return fail(
                    "mail-from",
                    "Отправитель писем",
                    "DOG_MAIL_FROM использует служебный домен-заглушку; укажите реальный домен отправителя."
            );
        }
        return pass("mail-from", "Отправитель писем", "Домен отправителя писем задан.");
    }

    private LaunchReadinessCheck publicUrls() {
        List<String> problems = new ArrayList<>();
        if (!isPublicHttpsUrl(value("doghood.notifications.frontend-base-url"))) {
            problems.add("DOG_NOTIFICATIONS_FRONTEND_BASE_URL должен быть HTTPS URL фронтенда");
        }
        String verify = value("doghood.auth.verification-url-base");
        if (!isPublicHttpsUrl(verify) || !stripTrailingSlash(verify).endsWith("/verify-email")) {
            problems.add("DOG_AUTH_VERIFICATION_URL_BASE должен быть HTTPS URL, заканчивающийся на /verify-email");
        }
        String family = value("doghood.household.invite-url-base");
        if (!isPublicHttpsUrl(family) || !stripTrailingSlash(family).endsWith("/family")) {
            problems.add("DOG_HOUSEHOLD_INVITE_URL_BASE должен быть HTTPS URL, заканчивающийся на /family");
        }
        if (!problems.isEmpty()) {
            return fail("public-urls", "Публичные URL фронтенда", String.join("; ", problems) + ".");
        }
        return pass("public-urls", "Публичные URL фронтенда", "Ссылки писем и приглашений ведут на HTTPS-домен.");
    }

    private LaunchReadinessCheck cors() {
        String raw = value("doghood.cors.allowed-origins");
        if (raw == null || raw.isBlank()) {
            return fail("cors", "CORS", "DOG_CORS_ALLOWED_ORIGINS не задан.");
        }
        List<String> origins = Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .toList();
        if (origins.isEmpty()) {
            return fail("cors", "CORS", "DOG_CORS_ALLOWED_ORIGINS не содержит origins.");
        }
        for (String origin : origins) {
            if ("*".equals(origin) || !isPublicHttpsUrl(origin)) {
                return fail(
                        "cors",
                        "CORS",
                        "DOG_CORS_ALLOWED_ORIGINS должен перечислять только HTTPS-origins production-фронтенда (без * и localhost)."
                );
            }
        }
        return pass("cors", "CORS", "Разрешены только HTTPS-origins production-фронтенда.");
    }

    private LaunchReadinessCheck apiDocs() {
        boolean apiDocs = bool("springdoc.api-docs.enabled", true);
        boolean swagger = bool("springdoc.swagger-ui.enabled", true);
        if (apiDocs || swagger) {
            return fail(
                    "api-docs",
                    "Swagger/OpenAPI отключены",
                    "В production профиль prod отключает springdoc.api-docs.enabled и springdoc.swagger-ui.enabled; не переопределяйте их во включённое состояние."
            );
        }
        return pass("api-docs", "Swagger/OpenAPI отключены", "Публичная документация API выключена в production.");
    }

    private LaunchReadinessCheck geocoding() {
        if (!bool("doghood.geocoding.enabled", true)) {
            return warn("geocoding", "Геокодер", "Геокодер выключен: поиск адресов и координат будет недоступен.");
        }
        List<String> problems = new ArrayList<>();
        if (!isPublicHttpsUrl(value("doghood.geocoding.base-url"))) {
            problems.add("DOG_GEOCODING_BASE_URL должен быть HTTPS URL");
        }
        String userAgent = value("doghood.geocoding.user-agent");
        if (isBlank(userAgent) || isPlaceholderText(userAgent)) {
            problems.add("DOG_GEOCODING_USER_AGENT должен содержать реальный контакт/URL Doghood вместо doghood.example");
        }
        if (!problems.isEmpty()) {
            return fail("geocoding", "Геокодер", String.join("; ", problems) + ".");
        }
        return pass("geocoding", "Геокодер", "Геокодер включён, URL и User-Agent заданы.");
    }

    private LaunchReadinessCheck telegram() {
        String username = value("doghood.telegram.bot-username");
        String token = value("doghood.telegram.bot-token");
        String secret = value("doghood.telegram.webhook-secret");
        boolean any = !isBlank(username) || !isBlank(token);
        if (!any) {
            return warn(
                    "telegram",
                    "Telegram-бот",
                    "Telegram-бот выключен: подтверждение телефона недоступно. Для пилота задайте DOG_TELEGRAM_BOT_USERNAME, DOG_TELEGRAM_BOT_TOKEN и DOG_TELEGRAM_WEBHOOK_SECRET."
            );
        }
        if (isBlank(username) || isBlank(token)) {
            return fail(
                    "telegram",
                    "Telegram-бот",
                    "Telegram настроен частично: нужны и DOG_TELEGRAM_BOT_USERNAME, и DOG_TELEGRAM_BOT_TOKEN."
            );
        }
        String normalizedSecret = secret == null ? "" : secret.toLowerCase(Locale.ROOT);
        if (secret == null
                || secret.length() < MIN_WEBHOOK_SECRET_LENGTH
                || PLACEHOLDER_SECRETS.contains(normalizedSecret)) {
            return fail(
                    "telegram",
                    "Telegram-бот",
                    "DOG_TELEGRAM_WEBHOOK_SECRET должен быть уникальным секретом не короче " + MIN_WEBHOOK_SECRET_LENGTH + " символов."
            );
        }
        return pass("telegram", "Telegram-бот", "Telegram-бот и секрет webhook заданы.");
    }

    private LaunchReadinessCheck webPush() {
        String publicKey = value("doghood.notifications.push.vapid-public-key");
        String privateKey = value("doghood.notifications.push.vapid-private-key");
        boolean any = !isBlank(publicKey) || !isBlank(privateKey);
        if (!any) {
            return warn(
                    "web-push",
                    "Web Push (VAPID)",
                    "Web Push выключен: push-уведомления недоступны, email продолжает работать. Для пилота задайте пару VAPID-ключей."
            );
        }
        List<String> problems = new ArrayList<>();
        if (isBlank(publicKey) || isBlank(privateKey)) {
            problems.add("DOG_PUSH_VAPID_PUBLIC_KEY и DOG_PUSH_VAPID_PRIVATE_KEY задаются только парой");
        }
        String subject = value("doghood.notifications.push.vapid-subject");
        if (isBlank(subject) || isPlaceholderText(subject)) {
            problems.add("DOG_PUSH_VAPID_SUBJECT должен содержать реальный контакт вместо doghood.example");
        }
        if (isBlank(value("doghood.notifications.push.allowed-hosts"))) {
            problems.add("DOG_PUSH_ALLOWED_HOSTS не должен быть пустым");
        }
        if (!problems.isEmpty()) {
            return fail("web-push", "Web Push (VAPID)", String.join("; ", problems) + ".");
        }
        return pass("web-push", "Web Push (VAPID)", "Пара VAPID-ключей и контакт для push заданы.");
    }

    private String currentProfile() {
        String[] active = environment.getActiveProfiles();
        return active.length == 0 ? "default" : String.join(",", active);
    }

    private String safeName(City city) {
        String name = city.getName();
        return name == null || name.isBlank() ? "Новосибирск" : name;
    }

    private String value(String key) {
        String raw = environment.getProperty(key);
        return raw == null ? null : raw.trim();
    }

    private boolean bool(String key, boolean defaultValue) {
        String raw = value(key);
        if (raw == null || raw.isEmpty()) {
            return defaultValue;
        }
        return Boolean.parseBoolean(raw);
    }

    private static boolean secretIsStrong(String raw) {
        if (raw == null) {
            return false;
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        return normalized.length() >= MIN_SECRET_LENGTH
                && !PLACEHOLDER_SECRETS.contains(normalized)
                && !normalized.contains("change-me")
                && !normalized.contains("replace")
                && !normalized.startsWith("<");
    }

    private static boolean isBlank(String raw) {
        return raw == null || raw.isBlank();
    }

    private static boolean isLocalHost(String host) {
        String normalized = host.trim().toLowerCase(Locale.ROOT);
        while (normalized.endsWith(".")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        return LOCAL_HOSTS.contains(normalized) || normalized.endsWith(".localhost");
    }

    private static boolean isPlaceholderHost(String host) {
        String normalized = host.trim().toLowerCase(Locale.ROOT);
        return normalized.endsWith(".example")
                || normalized.equals("example.com")
                || normalized.equals("example.org")
                || normalized.equals("example.net")
                || normalized.endsWith(".invalid")
                || normalized.endsWith(".test");
    }

    private static boolean isPlaceholderText(String raw) {
        String normalized = raw.toLowerCase(Locale.ROOT);
        return normalized.contains("doghood.example")
                || normalized.contains("example.com")
                || normalized.contains("example.org")
                || normalized.contains("example.net")
                || normalized.contains("@example.")
                || normalized.contains(".invalid");
    }

    private static boolean isPublicHttpsUrl(String raw) {
        if (raw == null || raw.isBlank()) {
            return false;
        }
        try {
            URI uri = URI.create(raw.trim());
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null) {
                return false;
            }
            return !isLocalHost(uri.getHost()) && !isPlaceholderHost(uri.getHost());
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    private static String stripTrailingSlash(String raw) {
        if (raw == null) {
            return "";
        }
        String trimmed = raw.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }

    private static LaunchReadinessCheck pass(String id, String title, String detail) {
        return new LaunchReadinessCheck(id, LaunchReadinessStatus.PASS, title, detail);
    }

    private static LaunchReadinessCheck warn(String id, String title, String detail) {
        return new LaunchReadinessCheck(id, LaunchReadinessStatus.WARN, title, detail);
    }

    private static LaunchReadinessCheck fail(String id, String title, String detail) {
        return new LaunchReadinessCheck(id, LaunchReadinessStatus.FAIL, title, detail);
    }
}
