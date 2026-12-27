package com.doghood.trust;

import com.doghood.testsupport.AuthTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "doghood.notifications.scheduling-enabled=false",
        "doghood.rate-limit.enabled=false",
        "doghood.files.antivirus.mode=disabled",
        "doghood.geocoding.enabled=false",
        "doghood.phone.code-pepper=test-phone-pepper",
        "doghood.phone.test-email-delivery-enabled=true"
})
@AutoConfigureMockMvc
@Testcontainers
class TrustedPublisherIntegrationTest {

    private static final String AUTH = "Authorization";
    private static final String MOSCOW_CITY_ID = "11111111-1111-4111-8111-111111111111";
    private static final Pattern PHONE_CODE =
            Pattern.compile("Код подтверждения телефона для Doghood: ([0-9]{6})");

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

    private final AtomicInteger seq = new AtomicInteger(1);

    record Account(String id, String email, String bearer) {
    }

    @Test
    void phoneVerificationAutoGrantsTrustAndAdminCanGrantOrRevokeIt() throws Exception {
        Account user = register("trust-phone");
        Account manual = register("trust-manual");
        Account admin = register("trust-admin");
        jdbcTemplate.update("UPDATE app_users SET role = 'ADMIN' WHERE id = ?", UUID.fromString(admin.id()));

        // Phone validation and normalization.
        assertError(postJson("/api/v1/me/phone/request", Map.of("phone", "123"), user), 400, "invalid_phone");
        MvcResult requested = postJson("/api/v1/me/phone/request",
                Map.of("phone", "8 (999) 123-45-67"), user);
        assertThat(requested.getResponse().getStatus()).isEqualTo(202);
        JsonNode sent = readJson(requested);
        assertThat(sent.get("status").asText()).isEqualTo("code_sent");
        assertThat(sent.get("phone").asText()).isEqualTo("+79991234567");
        assertThat(sent.get("expiresAt").asText()).isNotBlank();
        String code = latestPhoneCode(user.email());
        String storedHash = jdbcTemplate.queryForObject(
                "SELECT code_hash FROM phone_verification_codes WHERE user_id = ?::uuid "
                        + "ORDER BY created_at DESC, id DESC LIMIT 1",
                String.class, user.id());
        assertThat(storedHash).hasSize(64).doesNotContain(code);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM phone_verification_codes WHERE user_id = ?::uuid AND code_hash = ?",
                Integer.class, user.id(), code)).isZero();

        // Wrong code is rejected and counted; correct code verifies phone and auto-grants trust.
        String wrong = code.equals("000000") ? "111111" : "000000";
        assertError(postJson("/api/v1/me/phone/verify",
                Map.of("phone", "+79991234567", "code", wrong), user), 400, "phone_code_invalid");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT attempts FROM phone_verification_codes WHERE user_id = ?::uuid",
                Integer.class, user.id())).isEqualTo(1);
        MvcResult verified = postJson("/api/v1/me/phone/verify",
                Map.of("phone", "+79991234567", "code", code), user);
        assertThat(verified.getResponse().getStatus()).isEqualTo(200);
        JsonNode verifiedJson = readJson(verified);
        assertThat(verifiedJson.get("phoneVerified").asBoolean()).isTrue();
        assertThat(verifiedJson.get("trustedPublisher").asBoolean()).isTrue();
        assertThat(verifiedJson.get("trustedSource").asText()).isEqualTo("PHONE_EMAIL");

        JsonNode profile = getJson("/api/v1/me", user);
        assertThat(profile.get("phone").asText()).isEqualTo("+79991234567");
        assertThat(profile.get("phoneVerified").asBoolean()).isTrue();
        assertThat(profile.get("trustedPublisher").asBoolean()).isTrue();
        assertThat(profile.get("trustedSource").asText()).isEqualTo("PHONE_EMAIL");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT trusted_publisher FROM app_users WHERE id = ?::uuid", Boolean.class, user.id())).isTrue();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT trusted_source FROM app_users WHERE id = ?::uuid", String.class, user.id()))
                .isEqualTo("PHONE_EMAIL");

        // Another account cannot verify the same phone.
        Account other = register("trust-other");
        assertError(postJson("/api/v1/me/phone/request",
                Map.of("phone", "+79991234567"), other), 409, "phone_already_used");

        // Regular users cannot change trust; ADMIN can grant manually without a phone.
        assertError(patchJson("/api/v1/admin/users/" + manual.id() + "/trust",
                Map.of("trusted", true), other), 403, "forbidden");
        JsonNode before = adminUser(admin, manual);
        assertThat(before.get("trustedPublisher").asBoolean()).isFalse();
        assertThat(before.get("phoneVerified").asBoolean()).isFalse();
        MvcResult granted = patchJson("/api/v1/admin/users/" + manual.id() + "/trust",
                Map.of("trusted", true), admin);
        assertThat(granted.getResponse().getStatus()).isEqualTo(200);
        JsonNode grantedJson = readJson(granted);
        assertThat(grantedJson.get("trustedPublisher").asBoolean()).isTrue();
        assertThat(grantedJson.get("trustedSource").asText()).isEqualTo("MANUAL");
        assertThat(grantedJson.get("trustedAt").asText()).isNotBlank();
        JsonNode manualProfile = getJson("/api/v1/me", manual);
        assertThat(manualProfile.get("trustedPublisher").asBoolean()).isTrue();
        assertThat(manualProfile.get("trustedSource").asText()).isEqualTo("MANUAL");
        assertThat(manualProfile.get("phoneVerified").asBoolean()).isFalse();
        assertError(patchJson("/api/v1/admin/users/" + manual.id() + "/trust",
                Map.of("trusted", true), admin), 409, "admin_conflict");

        // Admin can revoke trust even for a phone+email verified user; phone stays verified.
        MvcResult revoked = patchJson("/api/v1/admin/users/" + user.id() + "/trust",
                Map.of("trusted", false), admin);
        assertThat(revoked.getResponse().getStatus()).isEqualTo(200);
        JsonNode revokedJson = readJson(revoked);
        assertThat(revokedJson.get("trustedPublisher").asBoolean()).isFalse();
        assertThat(revokedJson.get("trustedSource").isNull()).isTrue();
        assertThat(revokedJson.get("phoneVerified").asBoolean()).isTrue();
        JsonNode revokedProfile = getJson("/api/v1/me", user);
        assertThat(revokedProfile.get("trustedPublisher").asBoolean()).isFalse();
        assertThat(revokedProfile.get("phoneVerified").asBoolean()).isTrue();
        assertThat(revokedProfile.get("phone").asText()).isEqualTo("+79991234567");
        assertError(patchJson("/api/v1/admin/users/" + user.id() + "/trust",
                Map.of("trusted", false), admin), 409, "admin_conflict");

        // Audit journal records manual grant and revoke with safe details only.
        List<Map<String, Object>> audit = jdbcTemplate.queryForList(
                "SELECT action, target_id::text AS target_id, details FROM moderation_actions "
                        + "WHERE moderator_id = ?::uuid ORDER BY created_at, id", admin.id());
        assertThat(audit).extracting(row -> row.get("action"))
                .containsExactlyInAnyOrder("USER_TRUST_GRANTED", "USER_TRUST_REVOKED");
        assertThat(audit).allSatisfy(row -> assertThat(row.get("target_id"))
                .isIn(manual.id(), user.id()));
        java.util.Map<String, String> detailsByAction = new java.util.HashMap<>();
        for (Map<String, Object> row : audit) {
            detailsByAction.put(String.valueOf(row.get("action")), String.valueOf(row.get("details")));
        }
        assertThat(detailsByAction.get("USER_TRUST_GRANTED")).isEqualTo("source=MANUAL");
        assertThat(detailsByAction.get("USER_TRUST_REVOKED")).isEqualTo("previous=PHONE_EMAIL");

        // Export includes own phone/trust state (after revoke false), erasure removes phone data.
        JsonNode export = getJson("/api/v1/me/export", user);
        assertThat(export.get("account").get("phone").asText()).isEqualTo("+79991234567");
        assertThat(export.get("account").get("phoneVerified").asBoolean()).isTrue();
        assertThat(export.get("account").get("trustedPublisher").asBoolean()).isFalse();
        MvcResult deleted = postJson("/api/v1/me/delete",
                Map.of("password", "Sup3rSecret!", "confirmation", "УДАЛИТЬ"), user);
        assertThat(deleted.getResponse().getStatus()).isEqualTo(204);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM phone_verification_codes WHERE user_id = ?::uuid",
                Integer.class, user.id())).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT phone_e164 IS NULL AND trusted_publisher = false FROM app_users WHERE id = ?::uuid",
                Boolean.class, user.id())).isTrue();
    }

    @Test
    void trustedAuthorPublishesImmediatelyAcrossContentTypesWhileUntrustedStaysPending() throws Exception {
        Account trusted = registerAndOnboard("trust-author");
        Account regular = registerAndOnboard("trust-regular");
        Account moderator = register("trust-moderator");
        jdbcTemplate.update("UPDATE app_users SET role = 'MODERATOR' WHERE id = ?", UUID.fromString(moderator.id()));
        grantTrustByPhone(trusted);

        // Community posts: trusted PUBLISHED immediately, untrusted NEEDS_REVIEW.
        MvcResult trustedPost = postJson("/api/v1/community/posts",
                Map.of("body", "Доверенный автор: пост сразу появляется в ленте города."), trusted);
        assertThat(trustedPost.getResponse().getStatus()).isEqualTo(201);
        JsonNode trustedPostJson = readJson(trustedPost);
        String trustedPostId = trustedPostJson.get("id").asText();
        assertThat(trustedPostJson.get("status").asText()).isEqualTo("PUBLISHED");
        assertThat(trustedPostJson.get("publishedAt").asText()).isNotBlank();
        assertThat(trustedPostJson.get("moderatedAt").isNull()).isTrue();
        MvcResult regularPost = postJson("/api/v1/community/posts",
                Map.of("body", "Обычный автор: пост уходит на проверку модератору."), regular);
        assertThat(regularPost.getResponse().getStatus()).isEqualTo(201);
        String regularPostId = readJson(regularPost).get("id").asText();
        assertThat(readJson(regularPost).get("status").asText()).isEqualTo("NEEDS_REVIEW");
        assertThat(queueIds(moderator, "COMMUNITY_POST")).contains(regularPostId).doesNotContain(trustedPostId);
        JsonNode feed = getJson("/api/v1/community/posts?cityId=" + MOSCOW_CITY_ID, null);
        assertThat(ids(feed.get("items"))).contains(trustedPostId).doesNotContain(regularPostId);

        // Lost pets: trusted ACTIVE immediately with expiry; untrusted still pending.
        MvcResult trustedReport = postJson("/api/v1/lost-pet-reports", Map.of(
                "reportType", "LOST",
                "petName", "Бим",
                "description", "Доверенный автор: потерялся Бим около парка, очень ласковый.",
                "approximateArea", "Район парка",
                "eventAt", java.time.Instant.now().minusSeconds(3600).toString(),
                "contact", "+7 913 000-00-01"
        ), trusted);
        assertThat(trustedReport.getResponse().getStatus()).isEqualTo(201);
        JsonNode trustedReportJson = readJson(trustedReport);
        String trustedReportId = trustedReportJson.get("id").asText();
        assertThat(trustedReportJson.get("status").asText()).isEqualTo("ACTIVE");
        assertThat(trustedReportJson.get("publishedAt").asText()).isNotBlank();
        assertThat(trustedReportJson.get("expiresAt").asText()).isNotBlank();
        assertThat(trustedReportJson.get("moderatedAt").isNull()).isTrue();
        assertThat(trustedReportJson.get("autoPublished").asBoolean()).isTrue();
        MvcResult regularReport = postJson("/api/v1/lost-pet-reports", Map.of(
                "reportType", "FOUND",
                "petName", "Найда",
                "description", "Обычный автор: найдена собака около метро, спокойная.",
                "approximateArea", "Район метро",
                "eventAt", java.time.Instant.now().minusSeconds(3600).toString(),
                "contact", "+7 913 000-00-01"
        ), regular);
        assertThat(regularReport.getResponse().getStatus()).isEqualTo(201);
        String regularReportId = readJson(regularReport).get("id").asText();
        assertThat(readJson(regularReport).get("status").asText()).isEqualTo("NEEDS_REVIEW");
        assertThat(queueIds(moderator, "LOST_PET_REPORT"))
                .contains(regularReportId).doesNotContain(trustedReportId);
        JsonNode lostPetFeed = getJson("/api/v1/lost-pet-reports?cityId=" + MOSCOW_CITY_ID, null);
        assertThat(ids(lostPetFeed.get("items"))).contains(trustedReportId).doesNotContain(regularReportId);

        // Place suggestion: trusted place is public as USER_SUBMITTED (never MODERATOR_VERIFIED).
        MvcResult trustedSuggestion = postJson("/api/v1/places/suggestions", Map.of(
                "name", "Парк доверенного автора",
                "categorySlug", "park",
                "address", "ул. Доверенная, 1",
                "lat", 55.751,
                "lon", 37.618,
                "description", "Синтетическое место, опубликованное доверенным автором сразу."
        ), trusted);
        assertThat(trustedSuggestion.getResponse().getStatus()).isEqualTo(201);
        JsonNode suggestionJson = readJson(trustedSuggestion);
        String trustedSuggestionId = suggestionJson.get("id").asText();
        String trustedPlaceId = suggestionJson.get("placeId").asText();
        assertThat(suggestionJson.get("status").asText()).isEqualTo("APPROVED");
        assertThat(suggestionJson.get("moderatedAt").isNull()).isTrue();
        JsonNode place = getJson("/api/v1/places/" + trustedPlaceId, null);
        assertThat(place.get("verificationStatus").asText()).isEqualTo("USER_SUBMITTED");
        assertThat(place.get("lastVerifiedAt").isNull()).isTrue();
        MvcResult regularSuggestion = postJson("/api/v1/places/suggestions", Map.of(
                "name", "Парк обычного автора",
                "categorySlug", "park",
                "address", "ул. Обычная, 1",
                "lat", 55.752,
                "lon", 37.619,
                "description", "Синтетическое место обычного автора, ждёт модерации."
        ), regular);
        assertThat(regularSuggestion.getResponse().getStatus()).isEqualTo(201);
        JsonNode regularSuggestionJson = readJson(regularSuggestion);
        String regularSuggestionId = regularSuggestionJson.get("id").asText();
        assertThat(regularSuggestionJson.get("status").asText()).isEqualTo("PENDING");
        assertError(getJsonResult("/api/v1/places/" + regularSuggestionJson.get("placeId").asText(), null),
                404, "place_not_found");
        assertThat(queueIds(moderator, "PLACE_SUGGESTION"))
                .contains(regularSuggestionId).doesNotContain(trustedSuggestionId);

        // Reviews: trusted PUBLISHED immediately, untrusted pending.
        MvcResult trustedReview = postJson("/api/v1/places/" + trustedPlaceId + "/reviews",
                Map.of("rating", 5, "text", "Доверенный автор: отличное место для прогулок."), trusted);
        assertThat(trustedReview.getResponse().getStatus()).isEqualTo(201);
        JsonNode trustedReviewJson = readJson(trustedReview);
        String trustedReviewId = trustedReviewJson.get("id").asText();
        assertThat(trustedReviewJson.get("moderationStatus").asText()).isEqualTo("PUBLISHED");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT moderated_by IS NULL AND moderated_at IS NULL AND auto_published = true "
                        + "FROM place_reviews WHERE id = ?::uuid",
                Boolean.class, trustedReviewId)).isTrue();
        MvcResult regularReview = postJson("/api/v1/places/" + trustedPlaceId + "/reviews",
                Map.of("rating", 4, "text", "Обычный автор: отзыв должен уйти на модерацию."), regular);
        assertThat(regularReview.getResponse().getStatus()).isEqualTo(201);
        String regularReviewId = readJson(regularReview).get("id").asText();
        assertThat(readJson(regularReview).get("moderationStatus").asText()).isEqualTo("NEEDS_REVIEW");
        assertThat(queueIds(moderator, "PLACE_REVIEW"))
                .contains(regularReviewId).doesNotContain(trustedReviewId);
        JsonNode reviews = getJson("/api/v1/places/" + trustedPlaceId + "/reviews", null);
        assertThat(reviews.get("total").asLong()).isEqualTo(1);
        assertThat(reviews.get("averageRating").asDouble()).isEqualTo(5.0);
        assertThat(ids(reviews.get("items"))).containsExactly(trustedReviewId);

        // Only the untrusted pending publications are in the moderation queue.
        JsonNode queue = getJson("/api/v1/moderation/queue", moderator);
        assertThat(queue.get("total").asLong()).isEqualTo(4);
        assertThat(queue.get("items").size()).isEqualTo(4);
        assertThat(queue.toString())
                .doesNotContain(trustedPostId)
                .doesNotContain(trustedReportId)
                .doesNotContain(trustedSuggestionId)
                .doesNotContain(trustedReviewId);
    }

    @Test
    void moderatorAndAdminRolesCarryTrustedFlagAutomaticallyWithoutPersistingIt() throws Exception {
        Account admin = registerAndOnboard("role-admin");
        jdbcTemplate.update("UPDATE app_users SET role = 'ADMIN' WHERE id = ?", UUID.fromString(admin.id()));
        Account futureModerator = registerAndOnboard("role-future-moderator");

        // ADMIN gets the effective flag/source automatically; raw columns stay untouched.
        JsonNode adminProfile = getJson("/api/v1/me", admin);
        assertThat(adminProfile.get("role").asText()).isEqualTo("ADMIN");
        assertThat(adminProfile.get("trustedPublisher").asBoolean()).isTrue();
        assertThat(adminProfile.get("trustedSource").asText()).isEqualTo("ROLE");
        String adminUsername = adminProfile.get("username").asText();
        mockMvc.perform(get("/api/v1/profiles/" + adminUsername))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trustedPublisher").value(true));
        assertThat(jdbcTemplate.queryForObject(
                "SELECT trusted_publisher FROM app_users WHERE id = ?::uuid", Boolean.class, admin.id())).isFalse();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT trusted_source FROM app_users WHERE id = ?::uuid", String.class, admin.id())).isNull();
        JsonNode adminCard = adminUser(admin, admin);
        assertThat(adminCard.get("trustedPublisher").asBoolean()).isTrue();
        assertThat(adminCard.get("trustedSource").asText()).isEqualTo("ROLE");
        assertThat(adminCard.get("trustedAt").isNull()).isTrue();

        // Promoting a regular user to MODERATOR returns and exposes the automatic flag.
        JsonNode before = getJson("/api/v1/me", futureModerator);
        assertThat(before.get("trustedPublisher").asBoolean()).isFalse();
        assertThat(before.get("trustedSource").isNull()).isTrue();
        MvcResult promoted = patchJson("/api/v1/admin/users/" + futureModerator.id() + "/role",
                Map.of("role", "MODERATOR"), admin);
        assertThat(promoted.getResponse().getStatus()).isEqualTo(200);
        JsonNode promotedJson = readJson(promoted);
        assertThat(promotedJson.get("role").asText()).isEqualTo("MODERATOR");
        assertThat(promotedJson.get("trustedPublisher").asBoolean()).isTrue();
        assertThat(promotedJson.get("trustedSource").asText()).isEqualTo("ROLE");
        assertThat(promotedJson.get("trustedAt").isNull()).isTrue();

        JsonNode moderatorProfile = getJson("/api/v1/me", futureModerator);
        assertThat(moderatorProfile.get("trustedPublisher").asBoolean()).isTrue();
        assertThat(moderatorProfile.get("trustedSource").asText()).isEqualTo("ROLE");
        String moderatorUsername = moderatorProfile.get("username").asText();
        mockMvc.perform(get("/api/v1/profiles/" + moderatorUsername))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trustedPublisher").value(true))
                .andExpect(jsonPath("$.self").value(false));

        // A moderator publishes without moderation even without phone/manual grant.
        MvcResult moderatorPost = postJson("/api/v1/community/posts",
                Map.of("body", "Пост модератора публикуется сразу по роли, без ручного флага."),
                futureModerator);
        assertThat(moderatorPost.getResponse().getStatus()).isEqualTo(201);
        JsonNode moderatorPostJson = readJson(moderatorPost);
        assertThat(moderatorPostJson.get("status").asText()).isEqualTo("PUBLISHED");
        assertThat(moderatorPostJson.get("moderatedAt").isNull()).isTrue();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT auto_published FROM community_posts WHERE id = ?::uuid",
                Boolean.class, moderatorPostJson.get("id").asText())).isTrue();

        // Role-based trust is exported effectively and cannot be manually revoked/granted.
        JsonNode exported = getJson("/api/v1/me/export", futureModerator);
        assertThat(exported.get("account").get("trustedPublisher").asBoolean()).isTrue();
        assertThat(exported.get("account").get("trustedSource").asText()).isEqualTo("ROLE");
        assertThat(exported.get("account").get("trustedAt").isNull()).isTrue();
        assertError(patchJson("/api/v1/admin/users/" + futureModerator.id() + "/trust",
                Map.of("trusted", false), admin), 409, "admin_conflict");
        assertError(patchJson("/api/v1/admin/users/" + futureModerator.id() + "/trust",
                Map.of("trusted", true), admin), 409, "admin_conflict");

        // Demotion removes role-based trust immediately; the next post is pre-moderated.
        MvcResult demoted = patchJson("/api/v1/admin/users/" + futureModerator.id() + "/role",
                Map.of("role", "USER"), admin);
        assertThat(demoted.getResponse().getStatus()).isEqualTo(200);
        JsonNode demotedJson = readJson(demoted);
        assertThat(demotedJson.get("role").asText()).isEqualTo("USER");
        assertThat(demotedJson.get("trustedPublisher").asBoolean()).isFalse();
        assertThat(demotedJson.get("trustedSource").isNull()).isTrue();
        JsonNode demotedProfile = getJson("/api/v1/me", futureModerator);
        assertThat(demotedProfile.get("trustedPublisher").asBoolean()).isFalse();
        MvcResult regularPost = postJson("/api/v1/community/posts",
                Map.of("body", "Бывший модератор: после снятия роли пост ждёт модерации."),
                futureModerator);
        assertThat(regularPost.getResponse().getStatus()).isEqualTo(201);
        assertThat(readJson(regularPost).get("status").asText()).isEqualTo("NEEDS_REVIEW");
    }

    // --- helpers ---

    private Account register(String prefix) throws Exception {
        String email = "p23-" + prefix + "-" + seq.getAndIncrement() + "@example.com";
        String token = AuthTestSupport.registerVerified(mockMvc, objectMapper, jdbcTemplate, email);
        String id = jdbcTemplate.queryForObject(
                "SELECT id::text FROM app_users WHERE email = ?", String.class, email);
        return new Account(id, email, "Bearer " + token);
    }

    private Account registerAndOnboard(String prefix) throws Exception {
        Account account = register(prefix);
        mockMvc.perform(patch("/api/v1/me/onboarding")
                        .header(AUTH, account.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("cityId", MOSCOW_CITY_ID, "locale", "ru"))))
                .andExpect(status().isOk());
        return account;
    }

    private void grantTrustByPhone(Account account) throws Exception {
        String phone = String.format("+7999555%04d", seq.getAndIncrement());
        MvcResult sent = postJson("/api/v1/me/phone/request", Map.of("phone", phone), account);
        assertThat(sent.getResponse().getStatus()).isEqualTo(202);
        String code = latestPhoneCode(account.email());
        MvcResult verified = postJson("/api/v1/me/phone/verify",
                Map.of("phone", phone, "code", code), account);
        assertThat(verified.getResponse().getStatus()).isEqualTo(200);
        assertThat(readJson(verified).get("trustedPublisher").asBoolean()).isTrue();
    }

    private String latestPhoneCode(String email) {
        String body = jdbcTemplate.queryForObject(
                "SELECT body_text FROM email_outbox WHERE recipient_email = ? "
                        + "ORDER BY created_at DESC, id DESC LIMIT 1",
                String.class, email);
        Matcher matcher = PHONE_CODE.matcher(body == null ? "" : body);
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }

    private JsonNode adminUser(Account admin, Account target) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/admin/users")
                        .param("q", target.email())
                        .header(AUTH, admin.bearer()))
                .andReturn();
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        for (JsonNode item : readJson(result).get("items")) {
            if (target.id().equals(item.get("id").asText())) {
                return item;
            }
        }
        throw new AssertionError("Admin user not found");
    }

    private java.util.Set<String> queueIds(Account moderator, String type) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/moderation/queue")
                        .param("type", type)
                        .param("limit", "50")
                        .header(AUTH, moderator.bearer()))
                .andExpect(status().isOk()).andReturn();
        return ids(readJson(result).get("items"));
    }

    private JsonNode getJson(String path, Account account) throws Exception {
        MvcResult result = getJsonResult(path, account);
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        return readJson(result);
    }

    private MvcResult getJsonResult(String path, Account account) throws Exception {
        var request = get(path);
        if (account != null) {
            request.header(AUTH, account.bearer());
        }
        return mockMvc.perform(request).andReturn();
    }

    private MvcResult postJson(String path, Object body, Account account) throws Exception {
        return mockMvc.perform(post(path)
                        .header(AUTH, account.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body)))
                .andReturn();
    }

    private MvcResult patchJson(String path, Object body, Account account) throws Exception {
        return mockMvc.perform(patch(path)
                        .header(AUTH, account.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body)))
                .andReturn();
    }

    private void assertError(MvcResult result, int status, String code) throws Exception {
        assertThat(result.getResponse().getStatus()).isEqualTo(status);
        assertThat(readJson(result).get("code").asText()).isEqualTo(code);
    }

    private static java.util.Set<String> ids(JsonNode items) {
        java.util.Set<String> result = new java.util.HashSet<>();
        for (JsonNode item : items) {
            result.add(item.get("id").asText());
        }
        return result;
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    private JsonNode readJson(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }
}
