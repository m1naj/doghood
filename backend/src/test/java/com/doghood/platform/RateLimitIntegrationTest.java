package com.doghood.platform;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

@SpringBootTest(properties = {
        "doghood.notifications.scheduling-enabled=false",
        "doghood.files.antivirus.mode=disabled",
        "doghood.geocoding.enabled=false",
        "doghood.rate-limit.enabled=true",
        "doghood.rate-limit.pepper=test-rate-limit-pepper",
        "doghood.phone.test-email-delivery-enabled=true",
        "doghood.telegram.bot-token=test-telegram-token",
        "doghood.telegram.bot-username=doghood_rl_bot",
        "doghood.telegram.webhook-secret=test-telegram-webhook-secret",
        "doghood.rate-limit.register-ip.limit=2",
        "doghood.rate-limit.register-ip.window=PT1H",
        "doghood.rate-limit.register-email.limit=1",
        "doghood.rate-limit.register-email.window=PT1H",
        "doghood.rate-limit.login-ip.limit=2",
        "doghood.rate-limit.login-ip.window=PT5M",
        "doghood.rate-limit.login-email.limit=2",
        "doghood.rate-limit.login-email.window=PT15M",
        "doghood.rate-limit.resend-ip.limit=2",
        "doghood.rate-limit.resend-ip.window=PT1H",
        "doghood.rate-limit.resend-email.limit=1",
        "doghood.rate-limit.resend-email.window=PT1H",
        "doghood.rate-limit.password-reset-ip.limit=2",
        "doghood.rate-limit.password-reset-ip.window=PT1H",
        "doghood.rate-limit.password-reset-email.limit=1",
        "doghood.rate-limit.password-reset-email.window=PT1H",
        "doghood.rate-limit.verify-ip.limit=2",
        "doghood.rate-limit.verify-ip.window=PT15M",
        "doghood.rate-limit.public-read.limit=2",
        "doghood.rate-limit.public-read.window=PT1M",
        "doghood.rate-limit.public-dog-card.limit=1",
        "doghood.rate-limit.public-dog-card.window=PT1M",
        "doghood.rate-limit.public-dog-search.limit=1",
        "doghood.rate-limit.public-dog-search.window=PT1M",
        "doghood.rate-limit.community-post-user.limit=2",
        "doghood.rate-limit.community-post-user.window=PT1H",
        "doghood.rate-limit.community-comment-user.limit=2",
        "doghood.rate-limit.community-comment-user.window=PT1H",
        "doghood.rate-limit.community-reaction-user.limit=2",
        "doghood.rate-limit.community-reaction-user.window=PT1H",
        "doghood.rate-limit.lost-pet-user.limit=1",
        "doghood.rate-limit.lost-pet-user.window=PT1H",
        "doghood.rate-limit.place-suggestion-user.limit=1",
        "doghood.rate-limit.place-suggestion-user.window=PT1H",
        "doghood.rate-limit.review-user.limit=1",
        "doghood.rate-limit.review-user.window=PT1H",
        "doghood.rate-limit.place-comment-user.limit=2",
        "doghood.rate-limit.place-comment-user.window=PT1H",
        "doghood.rate-limit.report-user.limit=1",
        "doghood.rate-limit.report-user.window=PT1H",
        "doghood.rate-limit.block-user.limit=1",
        "doghood.rate-limit.block-user.window=PT1H",
        "doghood.rate-limit.appeal-user.limit=1",
        "doghood.rate-limit.appeal-user.window=PT1H",
        "doghood.rate-limit.upload-user.limit=1",
        "doghood.rate-limit.upload-user.window=PT1H",
        "doghood.rate-limit.household-invite-user.limit=2",
        "doghood.rate-limit.household-invite-user.window=PT1H",
        "doghood.rate-limit.notification-settings-user.limit=2",
        "doghood.rate-limit.notification-settings-user.window=PT1H",
        "doghood.rate-limit.phone-code-user.limit=2",
        "doghood.rate-limit.phone-code-user.window=PT1H",
        "doghood.rate-limit.phone-code-phone.limit=2",
        "doghood.rate-limit.phone-code-phone.window=PT1H",
        "doghood.rate-limit.follow-user.limit=2",
        "doghood.rate-limit.follow-user.window=PT1H",
        "doghood.rate-limit.profile-update-user.limit=2",
        "doghood.rate-limit.profile-update-user.window=PT1H"
})
@AutoConfigureMockMvc
@Testcontainers
class RateLimitIntegrationTest {

    private static final String AUTH = "Authorization";
    private static final String PASSWORD = "Sup3rSecret!";
    private static final Pattern VERIFY_LINK =
            Pattern.compile("/verify-email\\?token=([A-Za-z0-9_-]+)");

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(
            DockerImageName.parse("postgis/postgis:16-3.4").asCompatibleSubstituteFor("postgres"))
            .withDatabaseName("doghood")
            .withUsername("doghood")
            .withPassword("doghood");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final AtomicInteger emailSeq = new AtomicInteger();
    private final AtomicInteger ipSeq = new AtomicInteger(1);

    record VerifiedUser(String id, String email, String token) {
    }

    @BeforeEach
    void resetBuckets() {
        jdbcTemplate.update("DELETE FROM rate_limit_buckets");
    }

    @Test
    void registerIsLimitedByIpAndEmailAndStoresOnlyHashes() throws Exception {
        String emailA = uniqueEmail("reg-a");
        String emailB = uniqueEmail("reg-b");
        String emailC = uniqueEmail("reg-c");
        String emailD = uniqueEmail("reg-d");

        assertThat(registerRaw(emailA, "10.60.1.1").getResponse().getStatus()).isEqualTo(201);
        // Same email from another IP is blocked by the per-email bucket before duplicate handling.
        expectRateLimited(registerRaw(emailA, "10.60.1.2"), 1, 3600);
        assertThat(registerRaw(emailB, "10.60.1.1").getResponse().getStatus()).isEqualTo(201);
        // Third registration attempt from the same IP exceeds register-ip limit 2.
        expectRateLimited(registerRaw(emailC, "10.60.1.1"), 2, 3600);
        assertThat(registerRaw(emailD, "10.60.1.3").getResponse().getStatus()).isEqualTo(201);

        List<String> keys = jdbcTemplate.queryForList(
                "SELECT bucket_key FROM rate_limit_buckets", String.class);
        assertThat(keys).isNotEmpty();
        assertThat(keys).allMatch(key ->
                key.length() <= 128
                        && key.matches("^(register-ip|register-email):(ip|email):[0-9a-f]{64}$"));
        assertThat(keys).noneMatch(key ->
                key.contains("example.com") || key.contains("10.60.") || key.contains(emailA));
    }

    @Test
    void loginEmailLimitReturnsRetryHeadersAndResetsAfterWindow() throws Exception {
        VerifiedUser user = registerVerified(uniqueEmail("login-email"));

        MvcResult wrong1 = login(user.email(), "wrong-password", "10.70.0.1");
        assertThat(wrong1.getResponse().getStatus()).isEqualTo(401);
        assertThat(readJson(wrong1).get("code").asText()).isEqualTo("invalid_credentials");

        MvcResult wrong2 = login(user.email(), "wrong-password", "10.70.0.2");
        assertThat(wrong2.getResponse().getStatus()).isEqualTo(401);

        MvcResult blocked = login(user.email(), PASSWORD, "10.70.0.3");
        expectRateLimited(blocked, 2, 900);

        // Expire only the email bucket; the fresh IP bucket still has room.
        jdbcTemplate.update(
                "UPDATE rate_limit_buckets SET window_start = now() - interval '1 hour' "
                        + "WHERE bucket_key LIKE 'login-email:%'");
        assertThat(login(user.email(), PASSWORD, "10.70.0.3").getResponse().getStatus())
                .isEqualTo(200);
    }

    @Test
    void loginIpLimitAppliesAcrossDifferentEmails() throws Exception {
        String ip = "10.71.0.1";
        String emailA = uniqueEmail("login-ip-a");
        String emailB = uniqueEmail("login-ip-b");
        String emailC = uniqueEmail("login-ip-c");

        assertThat(login(emailA, "wrong-password", ip).getResponse().getStatus()).isEqualTo(401);
        assertThat(login(emailB, "wrong-password", ip).getResponse().getStatus()).isEqualTo(401);
        expectRateLimited(login(emailC, "wrong-password", ip), 2, 300);

        // Another IP is still allowed for an email that has not hit its own limit.
        assertThat(login(emailA, "wrong-password", "10.71.0.2").getResponse().getStatus())
                .isEqualTo(401);

        List<String> keys = jdbcTemplate.queryForList(
                "SELECT bucket_key FROM rate_limit_buckets", String.class);
        assertThat(keys).noneMatch(key ->
                key.contains(emailA) || key.contains(emailB) || key.contains(ip));
    }

    @Test
    void resendAndVerificationAttemptsAreRateLimited() throws Exception {
        String registeredEmail = uniqueEmail("resend-target");
        assertThat(registerRaw(registeredEmail, "10.72.0.1").getResponse().getStatus())
                .isEqualTo(201);

        // resend-email limit is 1/hour; resend-ip limit is 2/hour.
        assertThat(postJson("/api/v1/auth/resend-verification",
                Map.of("email", registeredEmail), null, "10.72.0.10")
                .getResponse().getStatus()).isEqualTo(202);
        expectRateLimited(postJson("/api/v1/auth/resend-verification",
                Map.of("email", registeredEmail), null, "10.72.0.11"), 1, 3600);
        assertThat(postJson("/api/v1/auth/resend-verification",
                Map.of("email", uniqueEmail("resend-unknown")), null, "10.72.0.10")
                .getResponse().getStatus()).isEqualTo(202);
        expectRateLimited(postJson("/api/v1/auth/resend-verification",
                Map.of("email", uniqueEmail("resend-unknown")), null, "10.72.0.10"), 2, 3600);

        // verify-ip limit is 2/15 min, even for invalid tokens.
        String ip = "10.72.0.50";
        for (int attempt = 0; attempt < 2; attempt++) {
            MvcResult invalid = postJson("/api/v1/auth/verify-email",
                    Map.of("token", "not-a-valid-token-" + attempt), null, ip);
            assertThat(invalid.getResponse().getStatus()).isEqualTo(400);
            assertThat(readJson(invalid).get("code").asText()).isEqualTo("invalid_verification_token");
        }
        expectRateLimited(postJson("/api/v1/auth/verify-email",
                Map.of("token", "not-a-valid-token-3"), null, ip), 2, 900);
        assertThat(postJson("/api/v1/auth/verify-email",
                Map.of("token", "not-a-valid-token-4"), null, "10.72.0.51")
                .getResponse().getStatus()).isEqualTo(400);
    }

    @Test
    void forgotPasswordIsLimitedByIpAndEmailAndResetUsesTheIpBucket() throws Exception {
        String emailA = uniqueEmail("reset-a");
        String emailB = uniqueEmail("reset-b");
        String emailC = uniqueEmail("reset-c");
        String emailD = uniqueEmail("reset-d");

        assertThat(postJson("/api/v1/auth/forgot-password",
                Map.of("email", emailA), null, "10.70.1.1").getResponse().getStatus())
                .isEqualTo(202);
        // Same email from another IP exceeds the per-email limit (1/hour).
        expectRateLimited(postJson("/api/v1/auth/forgot-password",
                Map.of("email", emailA), null, "10.70.1.2"), 1, 3600);
        // Second distinct email from the first IP is still allowed.
        assertThat(postJson("/api/v1/auth/forgot-password",
                Map.of("email", emailB), null, "10.70.1.1").getResponse().getStatus())
                .isEqualTo(202);
        // Third attempt from the first IP exceeds the IP limit (2/hour).
        expectRateLimited(postJson("/api/v1/auth/forgot-password",
                Map.of("email", emailC), null, "10.70.1.1"), 2, 3600);
        // Another IP with another email is independent.
        assertThat(postJson("/api/v1/auth/forgot-password",
                Map.of("email", emailD), null, "10.70.1.3").getResponse().getStatus())
                .isEqualTo(202);

        // The reset endpoint shares the same per-IP bucket: the first IP is already exhausted.
        expectRateLimited(postJson("/api/v1/auth/reset-password",
                Map.of("token", "any-token", "newPassword", "N3wSecret!Pass"),
                null, "10.70.1.1"), 2, 3600);

        List<String> keys = jdbcTemplate.queryForList(
                "SELECT bucket_key FROM rate_limit_buckets WHERE bucket_key LIKE 'password-reset-%'",
                String.class);
        assertThat(keys).isNotEmpty();
        assertThat(keys).allMatch(key -> key.matches("^password-reset-(ip|email):(ip|email):[0-9a-f]{64}$"));
        assertThat(keys).noneMatch(key -> key.contains("example.com") || key.contains("10.70."));
    }

    @Test
    void publicReadIsLimitedPerIpAndPerAuthenticatedUser() throws Exception {
        String ip1 = "10.73.0.1";
        String ip2 = "10.73.0.2";
        assertThat(read("/api/v1/cities", null, ip1).getResponse().getStatus()).isEqualTo(200);
        assertThat(read("/api/v1/cities", null, ip1).getResponse().getStatus()).isEqualTo(200);
        expectRateLimited(read("/api/v1/cities", null, ip1), 2, 60);
        assertThat(read("/api/v1/places/categories", null, ip1).getResponse().getStatus())
                .isEqualTo(429);
        assertThat(read("/api/v1/places/categories", null, ip2).getResponse().getStatus())
                .isEqualTo(200);

        VerifiedUser user = registerVerified(uniqueEmail("public-read"));
        // Authenticated readers use their own user bucket, not the anonymous IP bucket.
        assertThat(read("/api/v1/cities", user.token(), ip1).getResponse().getStatus())
                .isEqualTo(200);
        assertThat(read("/api/v1/cities", user.token(), ip1).getResponse().getStatus())
                .isEqualTo(200);
        expectRateLimited(read("/api/v1/cities", user.token(), ip1), 2, 60);

        // Private reads are not counted as public reads and never become anonymous.
        assertThat(read("/api/v1/me", user.token(), ip1).getResponse().getStatus())
                .isEqualTo(200);
        assertThat(read("/api/v1/me", null, ip2).getResponse().getStatus()).isEqualTo(401);

        // Address search shares the public-read bucket; geocoding is disabled here,
        // so the limit decision is verified independently of an upstream provider.
        String geoIp = "10.73.0.3";
        assertThat(read("/api/v1/geo/search?q=test", null, geoIp).getResponse().getStatus())
                .isEqualTo(503);
        assertThat(read("/api/v1/geo/search?q=test", null, geoIp).getResponse().getStatus())
                .isEqualTo(503);
        expectRateLimited(read("/api/v1/geo/search?q=test", null, geoIp), 2, 60);
    }

    @Test
    void publicDogDirectoryAndCardHaveDedicatedAntiScrapingBuckets() throws Exception {
        String cityId = jdbcTemplate.queryForObject(
                "SELECT id::text FROM cities ORDER BY featured_order ASC NULLS LAST, name ASC, id ASC LIMIT 1",
                String.class);
        String searchIp = "10.74.0.1";
        assertThat(read("/api/v1/public/dogs?cityId=" + cityId, null, searchIp).getResponse().getStatus())
                .isEqualTo(200);
        expectRateLimited(read("/api/v1/public/dogs?cityId=" + cityId, null, searchIp), 1, 60);
        // A different client identity has its own dedicated search bucket.
        assertThat(read("/api/v1/public/dogs?cityId=" + cityId, null, "10.74.0.2").getResponse().getStatus())
                .isEqualTo(200);

        String cardIp = "10.74.0.3";
        String cardPath = "/api/v1/public/dogs/" + UUID.randomUUID();
        assertThat(read(cardPath, null, cardIp).getResponse().getStatus()).isEqualTo(404);
        expectRateLimited(read(cardPath, null, cardIp), 1, 60);
        assertThat(read(cardPath, null, "10.74.0.4").getResponse().getStatus()).isEqualTo(404);

        // The baseline public-read bucket still applies first; use a fresh IP with a
        // non-dog public route to show it is unaffected by the dedicated buckets.
        assertThat(read("/api/v1/cities", null, "10.74.0.5").getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    void contentCreationLimitsAreEnforcedPerUserAndAction() throws Exception {
        String cityId = jdbcTemplate.queryForObject(
                "SELECT id::text FROM cities ORDER BY featured_order ASC NULLS LAST, name ASC, id ASC LIMIT 1",
                String.class);
        VerifiedUser owner = registerVerified(uniqueEmail("content-owner"));
        VerifiedUser author2 = registerVerified(uniqueEmail("content-author2"));
        VerifiedUser moderator = registerVerified(uniqueEmail("content-moderator"));
        jdbcTemplate.update("UPDATE app_users SET role = 'MODERATOR' WHERE id = ?",
                UUID.fromString(moderator.id()));
        onboard(owner.token(), cityId);
        onboard(author2.token(), cityId);

        // community-post-user: 2/hour per user.
        MvcResult post1 = postJson("/api/v1/community/posts",
                Map.of("body", "Первый пост для проверки лимита публикаций."),
                owner.token(), null);
        assertThat(post1.getResponse().getStatus()).isEqualTo(201);
        String post1Id = readJson(post1).get("id").asText();
        MvcResult post2 = postJson("/api/v1/community/posts",
                Map.of("body", "Второй пост для проверки лимита публикаций."),
                owner.token(), null);
        assertThat(post2.getResponse().getStatus()).isEqualTo(201);
        expectRateLimited(postJson("/api/v1/community/posts",
                Map.of("body", "Третий пост должен быть отклонён лимитом."),
                owner.token(), null), 2, 3600);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM community_posts WHERE author_id = ?",
                Long.class, UUID.fromString(owner.id()))).isEqualTo(2L);

        // A second user has their own bucket.
        MvcResult author2Post = postJson("/api/v1/community/posts",
                Map.of("body", "Публикация второго автора для проверки лимитов."),
                author2.token(), null);
        assertThat(author2Post.getResponse().getStatus()).isEqualTo(201);
        String author2PostId = readJson(author2Post).get("id").asText();

        // lost-pet-user: 1/hour.
        Map<String, Object> lostBody = Map.of(
                "reportType", "LOST",
                "petName", "Рекс",
                "description", "Потерялся пёс около парка, очень ласковый и контактный.",
                "approximateArea", "Район парка",
                "eventAt", java.time.Instant.now().minusSeconds(3600).toString(),
                "contact", "+7 913 000-00-01"
        );
        assertThat(postJson("/api/v1/lost-pet-reports", lostBody, owner.token(), null)
                .getResponse().getStatus()).isEqualTo(201);
        expectRateLimited(postJson("/api/v1/lost-pet-reports", lostBody, owner.token(), null),
                1, 3600);

        // place-suggestion-user: 1/hour.
        Map<String, Object> suggestionBody = Map.of(
                "name", "Площадка для лимитов",
                "categorySlug", "park",
                "address", "ул. Лимитная, 1",
                "lat", 55.03,
                "lon", 82.92,
                "description", "Синтетическое место для проверки лимитов."
        );
        MvcResult suggestion = postJson("/api/v1/places/suggestions", suggestionBody, owner.token(), null);
        assertThat(suggestion.getResponse().getStatus()).isEqualTo(201);
        String suggestionId = readJson(suggestion).get("id").asText();
        String placeId = readJson(suggestion).get("placeId").asText();
        expectRateLimited(postJson("/api/v1/places/suggestions", suggestionBody, owner.token(), null),
                1, 3600);
        assertThat(postJson("/api/v1/moderation/place-suggestions/" + suggestionId + "/approve",
                null, moderator.token(), null).getResponse().getStatus()).isEqualTo(200);

        // Approve owner's first post so it can be reported.
        assertThat(postJson("/api/v1/moderation/community-posts/" + post1Id + "/approve",
                null, moderator.token(), null).getResponse().getStatus()).isEqualTo(200);

        // review-user: 1/hour.
        assertThat(postJson("/api/v1/places/" + placeId + "/reviews",
                Map.of("rating", 5, "text", "Отличное место для прогулки с собакой."),
                author2.token(), null).getResponse().getStatus()).isEqualTo(201);
        expectRateLimited(postJson("/api/v1/places/" + placeId + "/reviews",
                Map.of("rating", 4, "text", "Повторный отзыв должен быть остановлен лимитом."),
                author2.token(), null), 1, 3600);

        // report-user: 1/hour (checked before duplicate/target validation).
        assertThat(postJson("/api/v1/reports",
                Map.of("targetType", "COMMUNITY_POST", "targetId", post1Id,
                        "reason", "SPAM", "comment", "Спам в ленте"),
                author2.token(), null).getResponse().getStatus()).isEqualTo(201);
        expectRateLimited(postJson("/api/v1/reports",
                Map.of("targetType", "COMMUNITY_POST", "targetId", post1Id,
                        "reason", "SPAM", "comment", "Повторная жалоба"),
                author2.token(), null), 1, 3600);

        // appeal-user: 1/hour.
        assertThat(postJson("/api/v1/moderation/community-posts/" + author2PostId + "/reject",
                Map.of("reason", "SPAM", "comment", "Тестовое отклонение"),
                moderator.token(), null).getResponse().getStatus()).isEqualTo(200);
        Map<String, Object> appealBody = Map.of(
                "targetType", "COMMUNITY_POST",
                "targetId", author2PostId,
                "text", "Прошу пересмотреть публикацию, она по теме города."
        );
        assertThat(postJson("/api/v1/appeals", appealBody, author2.token(), null)
                .getResponse().getStatus()).isEqualTo(201);
        expectRateLimited(postJson("/api/v1/appeals", appealBody, author2.token(), null),
                1, 3600);
    }

    @Test
    void communityCommentsAreRateLimitedPerUser() throws Exception {
        String cityId = jdbcTemplate.queryForObject(
                "SELECT id::text FROM cities ORDER BY featured_order ASC NULLS LAST, name ASC, id ASC LIMIT 1",
                String.class);
        VerifiedUser author = registerVerified(uniqueEmail("comment-rate-author"));
        VerifiedUser commenter = registerVerified(uniqueEmail("comment-rate-commenter"));
        VerifiedUser moderator = registerVerified(uniqueEmail("comment-rate-moderator"));
        jdbcTemplate.update("UPDATE app_users SET role = 'MODERATOR' WHERE id = ?",
                UUID.fromString(moderator.id()));
        onboard(author.token(), cityId);
        onboard(commenter.token(), cityId);
        MvcResult postResult = postJson("/api/v1/community/posts",
                Map.of("body", "Публикация для проверки лимита комментариев."),
                author.token(), null);
        assertThat(postResult.getResponse().getStatus()).isEqualTo(201);
        String postId = readJson(postResult).get("id").asText();
        assertThat(postJson("/api/v1/moderation/community-posts/" + postId + "/approve",
                null, moderator.token(), null).getResponse().getStatus()).isEqualTo(200);

        // community-comment-user: 2/hour per user.
        assertThat(postJson("/api/v1/community/posts/" + postId + "/comments",
                Map.of("body", "Первый комментарий для проверки лимита."),
                commenter.token(), null).getResponse().getStatus()).isEqualTo(201);
        assertThat(postJson("/api/v1/community/posts/" + postId + "/comments",
                Map.of("body", "Второй комментарий для проверки лимита."),
                commenter.token(), null).getResponse().getStatus()).isEqualTo(201);
        expectRateLimited(postJson("/api/v1/community/posts/" + postId + "/comments",
                Map.of("body", "Третий комментарий должен быть отклонён лимитом."),
                commenter.token(), null), 2, 3600);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM community_comments WHERE author_id = ?",
                Long.class, UUID.fromString(commenter.id()))).isEqualTo(2L);
        // Another user has their own bucket.
        assertThat(postJson("/api/v1/community/posts/" + postId + "/comments",
                Map.of("body", "Комментарий автора в своём лимите."),
                author.token(), null).getResponse().getStatus()).isEqualTo(201);
    }

    @Test
    void communityReactionsAreRateLimitedPerUser() throws Exception {
        String cityId = jdbcTemplate.queryForObject(
                "SELECT id::text FROM cities ORDER BY featured_order ASC NULLS LAST, name ASC, id ASC LIMIT 1",
                String.class);
        VerifiedUser author = registerVerified(uniqueEmail("reaction-rate-author"));
        VerifiedUser reactor = registerVerified(uniqueEmail("reaction-rate-reactor"));
        VerifiedUser moderator = registerVerified(uniqueEmail("reaction-rate-moderator"));
        jdbcTemplate.update("UPDATE app_users SET role = 'MODERATOR' WHERE id = ?",
                UUID.fromString(moderator.id()));
        onboard(author.token(), cityId);
        onboard(reactor.token(), cityId);
        MvcResult postResult = postJson("/api/v1/community/posts",
                Map.of("body", "Публикация для проверки лимита реакций."),
                author.token(), null);
        assertThat(postResult.getResponse().getStatus()).isEqualTo(201);
        String postId = readJson(postResult).get("id").asText();
        assertThat(postJson("/api/v1/moderation/community-posts/" + postId + "/approve",
                null, moderator.token(), null).getResponse().getStatus()).isEqualTo(200);

        // community-reaction-user: 2/hour per user (set, switch and remove all count).
        assertThat(putJson("/api/v1/community/posts/" + postId + "/reaction",
                Map.of("reaction", "SUPPORT"), reactor.token()).getResponse().getStatus()).isEqualTo(200);
        assertThat(putJson("/api/v1/community/posts/" + postId + "/reaction",
                Map.of("reaction", "PAW"), reactor.token()).getResponse().getStatus()).isEqualTo(200);
        expectRateLimited(putJson("/api/v1/community/posts/" + postId + "/reaction",
                Map.of("reaction", "SUPPORT"), reactor.token()), 2, 3600);
        expectRateLimited(mockMvc.perform(delete("/api/v1/community/posts/" + postId + "/reaction")
                        .header(AUTH, "Bearer " + reactor.token()))
                .andReturn(), 2, 3600);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM community_reactions WHERE target_id = ?::uuid",
                Long.class, UUID.fromString(postId))).isEqualTo(1L);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT reaction FROM community_reactions WHERE target_id = ?::uuid",
                String.class, UUID.fromString(postId))).isEqualTo("PAW");
        // Another user has their own bucket.
        assertThat(putJson("/api/v1/community/posts/" + postId + "/reaction",
                Map.of("reaction", "SUPPORT"), author.token()).getResponse().getStatus()).isEqualTo(200);
        List<String> buckets = jdbcTemplate.queryForList(
                "SELECT bucket_key FROM rate_limit_buckets WHERE bucket_key LIKE 'community-reaction-user:%'",
                String.class);
        assertThat(buckets).isNotEmpty();
        assertThat(buckets).allSatisfy(key -> assertThat(key)
                .doesNotContain(reactor.id()).doesNotContain(reactor.email()));
    }

    @Test
    void placeCommentsAreRateLimitedPerUser() throws Exception {
        String cityId = jdbcTemplate.queryForObject(
                "SELECT id::text FROM cities ORDER BY featured_order ASC NULLS LAST, name ASC, id ASC LIMIT 1",
                String.class);
        VerifiedUser author = registerVerified(uniqueEmail("place-comment-rate-author"));
        VerifiedUser commenter = registerVerified(uniqueEmail("place-comment-rate-commenter"));
        VerifiedUser moderator = registerVerified(uniqueEmail("place-comment-rate-moderator"));
        jdbcTemplate.update("UPDATE app_users SET role = 'MODERATOR' WHERE id = ?",
                UUID.fromString(moderator.id()));
        onboard(author.token(), cityId);
        onboard(commenter.token(), cityId);
        MvcResult suggestion = postJson("/api/v1/places/suggestions", Map.of(
                "name", "Парк для лимита комментариев",
                "categorySlug", "park",
                "address", "ул. Лимитная, 2",
                "lat", 55.03,
                "lon", 82.92,
                "description", "Синтетическое место для проверки лимита комментариев."
        ), author.token(), null);
        assertThat(suggestion.getResponse().getStatus()).isEqualTo(201);
        JsonNode suggestionJson = readJson(suggestion);
        String suggestionId = suggestionJson.get("id").asText();
        String placeId = suggestionJson.get("placeId").asText();
        assertThat(postJson("/api/v1/moderation/place-suggestions/" + suggestionId + "/approve",
                null, moderator.token(), null).getResponse().getStatus()).isEqualTo(200);

        // place-comment-user: 2/hour per user.
        assertThat(postJson("/api/v1/places/" + placeId + "/comments",
                Map.of("body", "Первый комментарий к месту для проверки лимита."),
                commenter.token(), null).getResponse().getStatus()).isEqualTo(201);
        assertThat(postJson("/api/v1/places/" + placeId + "/comments",
                Map.of("body", "Второй комментарий к месту для проверки лимита."),
                commenter.token(), null).getResponse().getStatus()).isEqualTo(201);
        expectRateLimited(postJson("/api/v1/places/" + placeId + "/comments",
                Map.of("body", "Третий комментарий должен быть отклонён лимитом."),
                commenter.token(), null), 2, 3600);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM place_comments WHERE author_id = ?",
                Long.class, UUID.fromString(commenter.id()))).isEqualTo(2L);
        // Another user has their own bucket.
        assertThat(postJson("/api/v1/places/" + placeId + "/comments",
                Map.of("body", "Комментарий автора места в своём лимите."),
                author.token(), null).getResponse().getStatus()).isEqualTo(201);
        List<String> buckets = jdbcTemplate.queryForList(
                "SELECT bucket_key FROM rate_limit_buckets WHERE bucket_key LIKE 'place-comment-user:%'",
                String.class);
        assertThat(buckets).isNotEmpty();
        assertThat(buckets).allSatisfy(key -> assertThat(key)
                .doesNotContain(commenter.id()).doesNotContain(commenter.email()));
    }

    @Test
    void telegramPhoneStartsAreRateLimitedPerUser() throws Exception {
        VerifiedUser first = registerVerified(uniqueEmail("tg-rate-one"));
        VerifiedUser second = registerVerified(uniqueEmail("tg-rate-two"));
        // phone-code-user: 2/hour per user; each start cancels the previous link.
        assertThat(postJson("/api/v1/me/phone/telegram/start", null, first.token(), null)
                .getResponse().getStatus()).isEqualTo(200);
        assertThat(postJson("/api/v1/me/phone/telegram/start", null, first.token(), null)
                .getResponse().getStatus()).isEqualTo(200);
        expectRateLimited(postJson("/api/v1/me/phone/telegram/start", null, first.token(), null),
                2, 3600);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM telegram_phone_links WHERE user_id = ?::uuid AND status = 'PENDING'",
                Long.class, UUID.fromString(first.id()))).isEqualTo(1L);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM telegram_phone_links WHERE user_id = ?::uuid",
                Long.class, UUID.fromString(first.id()))).isEqualTo(2L);
        // Another user has their own bucket.
        assertThat(postJson("/api/v1/me/phone/telegram/start", null, second.token(), null)
                .getResponse().getStatus()).isEqualTo(200);
        List<String> buckets = jdbcTemplate.queryForList(
                "SELECT bucket_key FROM rate_limit_buckets WHERE bucket_key LIKE 'phone-code-user:%'",
                String.class);
        assertThat(buckets).isNotEmpty();
        assertThat(buckets).allSatisfy(key -> assertThat(key)
                .doesNotContain(first.id()).doesNotContain(first.email()));
    }

    @Test
    void uploadLimitIsEnforcedBeforeFileValidation() throws Exception {
        VerifiedUser owner = registerVerified(uniqueEmail("upload-owner"));
        MvcResult dog = postJson("/api/v1/dogs",
                Map.of("name", "Пёс для лимита", "sex", "UNKNOWN"),
                owner.token(), null);
        assertThat(dog.getResponse().getStatus()).isEqualTo(201);
        String dogId = readJson(dog).get("id").asText();

        MockMultipartFile badFile = new MockMultipartFile(
                "file", "not-an-image.png", "image/png", new byte[]{1, 2, 3});
        MvcResult first = mockMvc.perform(multipart("/api/v1/dogs/" + dogId + "/attachments")
                        .file(badFile)
                        .header(AUTH, "Bearer " + owner.token()))
                .andReturn();
        assertThat(first.getResponse().getStatus()).isEqualTo(400);

        MvcResult second = mockMvc.perform(multipart("/api/v1/dogs/" + dogId + "/attachments")
                        .file(badFile)
                        .header(AUTH, "Bearer " + owner.token()))
                .andReturn();
        expectRateLimited(second, 1, 3600);
    }

    @Test
    void communityPostPhotosReuseUploadLimitBeforeFileValidation() throws Exception {
        String cityId = jdbcTemplate.queryForObject(
                "SELECT id::text FROM cities ORDER BY featured_order ASC NULLS LAST, name ASC, id ASC LIMIT 1",
                String.class);
        VerifiedUser owner = registerVerified(uniqueEmail("post-photo-upload"));
        onboard(owner.token(), cityId);
        MvcResult post = postJson("/api/v1/community/posts",
                Map.of("body", "Публикация для проверки лимита загрузки фотографий."),
                owner.token(), null);
        assertThat(post.getResponse().getStatus()).isEqualTo(201);
        String postId = readJson(post).get("id").asText();

        MockMultipartFile badFile = new MockMultipartFile(
                "file", "not-an-image.png", "image/png", new byte[]{1, 2, 3});
        MvcResult first = mockMvc.perform(multipart("/api/v1/community/posts/" + postId + "/photos")
                        .file(badFile)
                        .header(AUTH, "Bearer " + owner.token()))
                .andReturn();
        assertThat(first.getResponse().getStatus()).isEqualTo(400);
        assertThat(readJson(first).get("code").asText()).isEqualTo("unsupported_file_type");

        MvcResult second = mockMvc.perform(multipart("/api/v1/community/posts/" + postId + "/photos")
                        .file(badFile)
                        .header(AUTH, "Bearer " + owner.token()))
                .andReturn();
        expectRateLimited(second, 1, 3600);
    }

    @Test
    void communityCommentPhotosReuseUploadLimitBeforeFileValidation() throws Exception {
        String cityId = jdbcTemplate.queryForObject(
                "SELECT id::text FROM cities ORDER BY featured_order ASC NULLS LAST, name ASC, id ASC LIMIT 1",
                String.class);
        VerifiedUser owner = registerVerified(uniqueEmail("comment-photo-upload"));
        onboard(owner.token(), cityId);
        MvcResult post = postJson("/api/v1/community/posts",
                Map.of("body", "Публикация для проверки лимита загрузки фото в комментариях."),
                owner.token(), null);
        assertThat(post.getResponse().getStatus()).isEqualTo(201);
        String postId = readJson(post).get("id").asText();
        jdbcTemplate.update("""
                UPDATE community_posts
                SET status = 'PUBLISHED', published_at = now(), auto_published = true,
                    moderated_at = NULL, moderated_by = NULL
                WHERE id = ?::uuid
                """, postId);
        MvcResult comment = postJson("/api/v1/community/posts/" + postId + "/comments",
                Map.of("body", "Комментарий для проверки лимита загрузки фотографий."),
                owner.token(), null);
        assertThat(comment.getResponse().getStatus()).isEqualTo(201);
        String commentId = readJson(comment).get("id").asText();

        MockMultipartFile badFile = new MockMultipartFile(
                "file", "not-an-image.png", "image/png", new byte[]{1, 2, 3});
        MvcResult first = mockMvc.perform(multipart("/api/v1/community/comments/" + commentId + "/photos")
                        .file(badFile)
                        .header(AUTH, "Bearer " + owner.token()))
                .andReturn();
        assertThat(first.getResponse().getStatus()).isEqualTo(400);
        assertThat(readJson(first).get("code").asText()).isEqualTo("unsupported_file_type");

        MvcResult second = mockMvc.perform(multipart("/api/v1/community/comments/" + commentId + "/photos")
                        .file(badFile)
                        .header(AUTH, "Bearer " + owner.token()))
                .andReturn();
        expectRateLimited(second, 1, 3600);
    }

    @Test
    void profileUpdatesAndFollowsAreRateLimitedPerUser() throws Exception {
        String cityId = jdbcTemplate.queryForObject(
                "SELECT id::text FROM cities ORDER BY featured_order ASC NULLS LAST, name ASC, id ASC LIMIT 1",
                String.class);
        VerifiedUser author = registerVerified(uniqueEmail("profile-owner"));
        VerifiedUser viewer = registerVerified(uniqueEmail("profile-viewer"));
        onboard(author.token(), cityId);
        onboard(viewer.token(), cityId);
        String authorUsername = jdbcTemplate.queryForObject(
                "SELECT username FROM owner_profiles WHERE user_id = ?", String.class, UUID.fromString(author.id()));

        for (int attempt = 1; attempt <= 2; attempt++) {
            MvcResult updated = mockMvc.perform(patch("/api/v1/me/profile")
                            .header(AUTH, "Bearer " + author.token())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "username", authorUsername,
                                    "displayName", "Лимит " + attempt
                            ))))
                    .andReturn();
            assertThat(updated.getResponse().getStatus()).isEqualTo(200);
        }
        expectRateLimited(mockMvc.perform(patch("/api/v1/me/profile")
                        .header(AUTH, "Bearer " + author.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", authorUsername,
                                "displayName", "Лимит 3"
                        ))))
                .andReturn(), 2, 3600);

        for (int attempt = 1; attempt <= 2; attempt++) {
            MvcResult followed = mockMvc.perform(post("/api/v1/profiles/" + authorUsername + "/follow")
                            .header(AUTH, "Bearer " + viewer.token()))
                    .andReturn();
            assertThat(followed.getResponse().getStatus()).isEqualTo(200);
        }
        expectRateLimited(mockMvc.perform(post("/api/v1/profiles/" + authorUsername + "/follow")
                        .header(AUTH, "Bearer " + viewer.token()))
                .andReturn(), 2, 3600);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM author_follows WHERE follower_id = ? AND followee_id = ?",
                Long.class, UUID.fromString(viewer.id()), UUID.fromString(author.id()))).isEqualTo(1L);
    }

    @Test
    void householdInvitesAreRateLimitedPerOwner() throws Exception {
        VerifiedUser owner = registerVerified(uniqueEmail("invite-owner"));
        for (int attempt = 1; attempt <= 2; attempt++) {
            MvcResult result = postJson("/api/v1/household/invitations",
                    Map.of("email", uniqueEmail("invitee-" + attempt), "role", "MEMBER"),
                    owner.token(), null);
            assertThat(result.getResponse().getStatus()).isEqualTo(201);
        }
        expectRateLimited(postJson("/api/v1/household/invitations",
                Map.of("email", uniqueEmail("invitee-3"), "role", "MEMBER"),
                owner.token(), null), 2, 3600);
    }

    @Test
    void userBlocksAreRateLimitedPerBlocker() throws Exception {
        String cityId = jdbcTemplate.queryForObject(
                "SELECT id::text FROM cities ORDER BY featured_order ASC NULLS LAST, name ASC, id ASC LIMIT 1",
                String.class);
        VerifiedUser blocker = registerVerified(uniqueEmail("blocker"));
        VerifiedUser author1 = registerVerified(uniqueEmail("blocked-author1"));
        VerifiedUser author2 = registerVerified(uniqueEmail("blocked-author2"));
        VerifiedUser moderator = registerVerified(uniqueEmail("block-moderator"));
        jdbcTemplate.update("UPDATE app_users SET role = 'MODERATOR' WHERE id = ?",
                UUID.fromString(moderator.id()));
        onboard(blocker.token(), cityId);
        onboard(author1.token(), cityId);
        onboard(author2.token(), cityId);
        String post1 = readJson(postJson("/api/v1/community/posts",
                Map.of("body", "Пост первого автора для проверки блокировок."),
                author1.token(), null)).get("id").asText();
        String post2 = readJson(postJson("/api/v1/community/posts",
                Map.of("body", "Пост второго автора для проверки блокировок."),
                author2.token(), null)).get("id").asText();
        assertThat(postJson("/api/v1/moderation/community-posts/" + post1 + "/approve",
                null, moderator.token(), null).getResponse().getStatus()).isEqualTo(200);
        assertThat(postJson("/api/v1/moderation/community-posts/" + post2 + "/approve",
                null, moderator.token(), null).getResponse().getStatus()).isEqualTo(200);

        MvcResult first = postJson("/api/v1/blocks",
                Map.of("targetType", "COMMUNITY_POST", "targetId", post1),
                blocker.token(), null);
        assertThat(first.getResponse().getStatus()).isEqualTo(201);
        expectRateLimited(postJson("/api/v1/blocks",
                Map.of("targetType", "COMMUNITY_POST", "targetId", post2),
                blocker.token(), null), 1, 3600);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM user_blocks WHERE blocker_id = ?",
                Long.class, UUID.fromString(blocker.id()))).isEqualTo(1L);
    }

    @Test
    void phoneCodeRequestsAreRateLimitedPerUserAndPhone() throws Exception {
        VerifiedUser first = registerVerified(uniqueEmail("phone-code-1"));
        VerifiedUser second = registerVerified(uniqueEmail("phone-code-2"));
        String phone = "+79991230123";
        for (int attempt = 1; attempt <= 2; attempt++) {
            MvcResult result = postJson("/api/v1/me/phone/request",
                    Map.of("phone", phone), first.token(), null);
            assertThat(result.getResponse().getStatus()).isEqualTo(202);
        }
        expectRateLimited(postJson("/api/v1/me/phone/request",
                Map.of("phone", phone), first.token(), null), 2, 3600);
        // A different user hits the shared phone-number bucket.
        expectRateLimited(postJson("/api/v1/me/phone/request",
                Map.of("phone", phone), second.token(), null), 2, 3600);
        // A different phone number for the second user is allowed.
        assertThat(postJson("/api/v1/me/phone/request",
                Map.of("phone", "+79991230124"), second.token(), null)
                .getResponse().getStatus()).isEqualTo(202);
    }

    @Test
    void notificationSettingsMutationsAreRateLimitedPerUser() throws Exception {
        VerifiedUser user = registerVerified(uniqueEmail("notify-settings"));
        Map<String, Object> preferences = Map.of(
                "reminders", Map.of("email", true, "push", true),
                "lostPets", Map.of("email", true, "push", true),
                "moderation", Map.of("email", true, "push", true),
                "community", Map.of("email", false, "push", false)
        );
        for (int attempt = 1; attempt <= 2; attempt++) {
            MvcResult result = mockMvc.perform(patch("/api/v1/notifications/preferences")
                            .header(AUTH, "Bearer " + user.token())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(preferences)))
                    .andReturn();
            assertThat(result.getResponse().getStatus()).isEqualTo(200);
        }
        expectRateLimited(mockMvc.perform(patch("/api/v1/notifications/preferences")
                        .header(AUTH, "Bearer " + user.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(preferences)))
                .andReturn(), 2, 3600);
    }

    // --- helpers ---

    private MvcResult registerRaw(String email, String ip) throws Exception {
        return postJson("/api/v1/auth/register",
                Map.of("email", email, "password", PASSWORD), null, ip);
    }

    private VerifiedUser registerVerified(String email) throws Exception {
        String ip = nextIp();
        MvcResult registered = registerRaw(email, ip);
        assertThat(registered.getResponse().getStatus()).isEqualTo(201);
        String outboxBody = jdbcTemplate.queryForObject(
                "SELECT body_text FROM email_outbox WHERE recipient_email = ? "
                        + "ORDER BY created_at DESC, id DESC LIMIT 1",
                String.class, email);
        Matcher matcher = VERIFY_LINK.matcher(outboxBody == null ? "" : outboxBody);
        assertThat(matcher.find()).isTrue();
        MvcResult verified = postJson("/api/v1/auth/verify-email",
                Map.of("token", matcher.group(1)), null, ip);
        assertThat(verified.getResponse().getStatus()).isEqualTo(200);
        String token = readJson(verified).get("token").asText();
        String id = jdbcTemplate.queryForObject(
                "SELECT id::text FROM app_users WHERE email = ?", String.class, email);
        return new VerifiedUser(id, email, token);
    }

    private MvcResult login(String email, String password, String ip) throws Exception {
        return postJson("/api/v1/auth/login",
                Map.of("email", email, "password", password), null, ip);
    }

    private MvcResult read(String path, String token, String ip) throws Exception {
        var builder = get(path).with(remote(ip));
        if (token != null) {
            builder.header(AUTH, "Bearer " + token);
        }
        return mockMvc.perform(builder).andReturn();
    }

    private MvcResult postJson(String path, Object body, String token, String ip) throws Exception {
        var builder = post(path);
        if (body != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body));
        }
        if (token != null) {
            builder.header(AUTH, "Bearer " + token);
        }
        if (ip != null) {
            builder.with(remote(ip));
        }
        return mockMvc.perform(builder).andReturn();
    }

    private MvcResult putJson(String path, Object body, String token) throws Exception {
        var builder = put(path)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body));
        if (token != null) {
            builder.header(AUTH, "Bearer " + token);
        }
        return mockMvc.perform(builder).andReturn();
    }

    private void onboard(String token, String cityId) throws Exception {
        MvcResult result = mockMvc.perform(patch("/api/v1/me/onboarding")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("cityId", cityId, "locale", "ru"))))
                .andReturn();
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
    }

    private void expectRateLimited(MvcResult result, int limit, long maxRetrySeconds)
            throws Exception {
        assertThat(result.getResponse().getStatus()).isEqualTo(429);
        JsonNode body = readJson(result);
        assertThat(body.get("code").asText()).isEqualTo("rate_limited");
        assertThat(body.get("message").asText()).isNotBlank();
        String retryAfter = result.getResponse().getHeader("Retry-After");
        assertThat(retryAfter).isNotBlank();
        long retrySeconds = Long.parseLong(retryAfter);
        assertThat(retrySeconds).isBetween(1L, maxRetrySeconds);
        assertThat(result.getResponse().getHeader("X-RateLimit-Limit"))
                .isEqualTo(String.valueOf(limit));
        assertThat(result.getResponse().getHeader("X-RateLimit-Remaining")).isEqualTo("0");
        long reset = Long.parseLong(result.getResponse().getHeader("X-RateLimit-Reset"));
        assertThat(reset).isGreaterThanOrEqualTo(Instant.now().getEpochSecond() - 5);
    }

    private String uniqueEmail(String prefix) {
        return "p05-rl-" + prefix + "-" + emailSeq.incrementAndGet() + "@example.com";
    }

    private String nextIp() {
        return "10.60.0." + ipSeq.getAndIncrement();
    }

    private RequestPostProcessor remote(String ip) {
        return request -> {
            request.setRemoteAddr(ip);
            return request;
        };
    }

    private JsonNode readJson(MvcResult result) throws Exception {
        return objectMapper.readTree(
                result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }
}
