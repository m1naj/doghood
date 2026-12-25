package com.doghood.placecomments;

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
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest(properties = {
        "doghood.notifications.scheduling-enabled=false",
        "doghood.rate-limit.enabled=false",
        "doghood.files.antivirus.mode=disabled",
        "doghood.geocoding.enabled=false",
        "doghood.places.demo-fixtures-enabled=true"
})
@AutoConfigureMockMvc
@Testcontainers
class PlaceCommentsIntegrationTest {

    private static final String AUTH = "Authorization";
    private static final String MOSCOW_CITY_ID = "11111111-1111-4111-8111-111111111111";
    private static final String PASSWORD = "Sup3rSecret!";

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
    void placeCommentsFollowTrustedBypassModerationAndAppealFlow() throws Exception {
        Account author = registerAndOnboard("pc-author");
        Account regular = registerAndOnboard("pc-regular");
        Account trusted = registerAndOnboard("pc-trusted");
        Account moderator = register("pc-moderator");
        Account admin = register("pc-admin");
        jdbcTemplate.update("UPDATE app_users SET role = 'MODERATOR' WHERE id = ?", UUID.fromString(moderator.id()));
        jdbcTemplate.update("UPDATE app_users SET role = 'ADMIN' WHERE id = ?", UUID.fromString(admin.id()));
        grantTrust(admin, trusted);

        String placeId = createPublishedPlace(author, moderator, "Парк для комментариев");

        // Hidden/pending place and demo place cannot receive comments.
        String pendingPlaceId = readJson(postJson("/api/v1/places/suggestions", suggestionBody("Скрытый парк"), author))
                .get("placeId").asText();
        assertError(postJson("/api/v1/places/" + pendingPlaceId + "/comments",
                Map.of("body", "Комментарий к ещё не одобренному месту."), regular), 404, "place_not_found");
        assertError(getJsonResult("/api/v1/places/" + pendingPlaceId + "/comments", null),
                404, "place_not_found");
        String demoPlaceId = jdbcTemplate.queryForObject(
                "SELECT id::text FROM places WHERE is_demo = true ORDER BY name, id LIMIT 1", String.class);
        assertThat(demoPlaceId).isNotBlank();
        assertError(postJson("/api/v1/places/" + demoPlaceId + "/comments",
                Map.of("body", "Комментарий к демонстрационному месту."), regular), 400, "comment_not_allowed");
        assertThat(readJson(getJsonResult("/api/v1/places/" + demoPlaceId + "/comments", null))
                .get("total").asLong()).isZero();

        // Guest list works; validation/auth/filter guards.
        JsonNode empty = readJson(getJsonResult("/api/v1/places/" + placeId + "/comments", null));
        assertThat(empty.get("total").asLong()).isZero();
        assertThat(empty.get("limit").asInt()).isEqualTo(20);
        assertError(postJson("/api/v1/places/" + placeId + "/comments",
                Map.of("body", "Комментарий без входа."), null), 401, "unauthenticated");
        assertError(mockMvc.perform(get("/api/v1/places/" + placeId + "/comments/mine")).andReturn(),
                401, "unauthenticated");
        assertError(postJson("/api/v1/places/" + placeId + "/comments",
                Map.of("body", "   "), regular), 400, "validation_error");
        assertError(postJson("/api/v1/places/" + placeId + "/comments",
                Map.of("body", "а".repeat(1001)), regular), 400, "validation_error");
        assertError(getJsonResult("/api/v1/places/" + placeId + "/comments?limit=0", null),
                400, "invalid_filter");
        assertError(getJsonResult("/api/v1/places/" + UUID.randomUUID() + "/comments", null),
                404, "place_not_found");

        // Untrusted comment waits for moderation and is visible only in own list.
        MvcResult regularResult = postJson("/api/v1/places/" + placeId + "/comments",
                Map.of("body", "  Обычный комментарий к месту.  "), regular);
        assertThat(regularResult.getResponse().getStatus()).isEqualTo(201);
        JsonNode regularComment = readJson(regularResult);
        String regularCommentId = regularComment.get("id").asText();
        assertThat(regularComment.get("body").asText()).isEqualTo("Обычный комментарий к месту.");
        assertThat(regularComment.get("moderationStatus").asText()).isEqualTo("NEEDS_REVIEW");
        assertThat(regularComment.get("autoPublished").asBoolean()).isFalse();
        assertThat(regularComment.get("publishedAt").isNull()).isTrue();
        assertThat(regularComment.has("authorId")).isFalse();
        assertThat(regularResult.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain(regular.id()).doesNotContain(regular.email());
        assertThat(readJson(getJsonResult("/api/v1/places/" + placeId + "/comments", null))
                .get("total").asLong()).isZero();
        JsonNode mineRegular = readJson(getJsonResult("/api/v1/places/" + placeId + "/comments/mine", regular));
        assertThat(mineRegular.size()).isEqualTo(1);
        assertThat(mineRegular.get(0).get("id").asText()).isEqualTo(regularCommentId);
        assertThat(readJson(getJsonResult("/api/v1/places/" + placeId + "/comments/mine", trusted)).size()).isZero();

        // Trusted author publishes immediately without a moderator decision.
        MvcResult trustedResult = postJson("/api/v1/places/" + placeId + "/comments",
                Map.of("body", "Доверенный автор: комментарий к месту виден сразу."), trusted);
        assertThat(trustedResult.getResponse().getStatus()).isEqualTo(201);
        JsonNode trustedComment = readJson(trustedResult);
        String trustedCommentId = trustedComment.get("id").asText();
        assertThat(trustedComment.get("moderationStatus").asText()).isEqualTo("PUBLISHED");
        assertThat(trustedComment.get("autoPublished").asBoolean()).isTrue();
        assertThat(trustedComment.get("publishedAt").asText()).isNotBlank();
        assertThat(trustedComment.get("moderatedAt").isNull()).isTrue();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT moderated_by IS NULL AND moderated_at IS NULL AND auto_published = true "
                        + "FROM place_comments WHERE id = ?::uuid", Boolean.class, trustedCommentId)).isTrue();
        JsonNode publicAfterTrusted = readJson(getJsonResult("/api/v1/places/" + placeId + "/comments", null));
        assertThat(publicAfterTrusted.get("total").asLong()).isEqualTo(1);
        assertThat(publicAfterTrusted.get("items").get(0).get("id").asText()).isEqualTo(trustedCommentId);

        // Queue: pending comment only, with place name and body preview.
        JsonNode queue = readJson(queue(moderator, "PLACE_COMMENT"));
        assertThat(queue.get("total").asLong()).isEqualTo(1);
        JsonNode queueItem = queue.get("items").get(0);
        assertThat(queueItem.get("type").asText()).isEqualTo("PLACE_COMMENT");
        assertThat(queueItem.get("id").asText()).isEqualTo(regularCommentId);
        assertThat(queueItem.get("placeComment").get("placeId").asText()).isEqualTo(placeId);
        assertThat(queueItem.get("placeComment").get("placeName").asText()).isEqualTo("Парк для комментариев");
        assertThat(queueItem.get("placeComment").get("body").asText()).isEqualTo("Обычный комментарий к месту.");
        assertThat(queue.toString()).doesNotContain(trustedCommentId);
        JsonNode unified = readJson(getJsonResult("/api/v1/moderation/queue?limit=50", moderator));
        assertThat(findById(unified.get("items"), regularCommentId).get("type").asText())
                .isEqualTo("PLACE_COMMENT");
        assertError(postJson("/api/v1/moderation/place-comments/" + regularCommentId + "/approve",
                null, regular), 403, "forbidden");

        // Approval publishes the comment and notifies its author; repeat is a conflict.
        MvcResult approved = postJson("/api/v1/moderation/place-comments/" + regularCommentId + "/approve",
                null, moderator);
        assertThat(approved.getResponse().getStatus()).isEqualTo(200);
        assertThat(readJson(approved).get("status").asText()).isEqualTo("PUBLISHED");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT auto_published = false AND moderated_by = ?::uuid AND moderated_at IS NOT NULL "
                        + "FROM place_comments WHERE id = ?::uuid",
                Boolean.class, moderator.id(), regularCommentId)).isTrue();
        assertThat(readJson(getJsonResult("/api/v1/places/" + placeId + "/comments", null))
                .get("total").asLong()).isEqualTo(2);
        assertThat(mailCount(regular.email(), "Публикация одобрена")).isEqualTo(1);
        assertError(postJson("/api/v1/moderation/place-comments/" + regularCommentId + "/approve",
                null, moderator), 409, "moderation_conflict");
        assertThat(readJson(queue(moderator, "PLACE_COMMENT")).get("total").asLong()).isZero();

        // Rejection, appeal and admin overturn.
        String rejectedId = readJson(postJson("/api/v1/places/" + placeId + "/comments",
                Map.of("body", "Комментарий, который будет отклонён модератором."), regular)).get("id").asText();
        MvcResult rejected = postJson("/api/v1/moderation/place-comments/" + rejectedId + "/reject",
                Map.of("reason", "SPAM", "comment", "Реклама в комментарии."), moderator);
        assertThat(rejected.getResponse().getStatus()).isEqualTo(200);
        assertThat(readJson(rejected).get("status").asText()).isEqualTo("REJECTED");
        assertThat(readJson(getJsonResult("/api/v1/places/" + placeId + "/comments", null))
                .get("total").asLong()).isEqualTo(2);
        JsonNode mineAfterReject = readJson(getJsonResult("/api/v1/places/" + placeId + "/comments/mine", regular));
        JsonNode rejectedView = findById(mineAfterReject, rejectedId);
        assertThat(rejectedView.get("moderationStatus").asText()).isEqualTo("REJECTED");
        assertThat(rejectedView.get("rejectionReason").asText()).isEqualTo("SPAM");
        assertThat(rejectedView.get("rejectionComment").asText()).isEqualTo("Реклама в комментарии.");
        assertThat(mailCount(regular.email(), "Публикация отклонена")).isEqualTo(1);
        assertError(postJson("/api/v1/moderation/place-comments/" + rejectedId + "/reject",
                Map.of("reason", "SPAM"), moderator), 409, "moderation_conflict");

        MvcResult appealResult = postJson("/api/v1/appeals", Map.of(
                "targetType", "PLACE_COMMENT",
                "targetId", rejectedId,
                "text", "Прошу пересмотреть: комментарий по теме места."
        ), regular);
        assertThat(appealResult.getResponse().getStatus()).isEqualTo(201);
        String appealId = readJson(appealResult).get("id").asText();
        JsonNode adminAppeals = readJson(getJsonResult("/api/v1/admin/appeals", admin));
        JsonNode adminAppeal = findById(adminAppeals.get("items"), appealId);
        assertThat(adminAppeal.get("targetType").asText()).isEqualTo("PLACE_COMMENT");
        assertThat(adminAppeal.get("targetTitle").asText()).isEqualTo("Комментарий к месту");
        assertThat(adminAppeal.get("targetPreview").asText())
                .isEqualTo("Комментарий, который будет отклонён модератором.");
        MvcResult overturn = postJson("/api/v1/admin/appeals/" + appealId + "/overturn",
                Map.of("note", "Пересмотрено администратором."), admin);
        assertThat(overturn.getResponse().getStatus()).isEqualTo(200);
        assertThat(readJson(overturn).get("status").asText()).isEqualTo("OVERTURNED");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT moderation_status || '|' || auto_published::text FROM place_comments WHERE id = ?::uuid",
                String.class, rejectedId)).isEqualTo("PUBLISHED|false");
        assertThat(readJson(getJsonResult("/api/v1/places/" + placeId + "/comments", null))
                .get("total").asLong()).isEqualTo(3);
        assertThat(mailCount(regular.email(), "Решение по апелляции")).isEqualTo(1);

        List<String> auditActions = jdbcTemplate.queryForList(
                "SELECT action FROM moderation_actions WHERE target_type = 'PLACE_COMMENT' ORDER BY created_at, id",
                String.class);
        assertThat(auditActions).contains(
                "PLACE_COMMENT_PUBLISHED",
                "PLACE_COMMENT_REJECTED",
                "PLACE_COMMENT_APPEAL_OVERTURNED");

        // Newest-first public order and admin publications filter.
        JsonNode publicList = readJson(getJsonResult("/api/v1/places/" + placeId + "/comments?limit=50", null));
        assertThat(publicList.get("items").get(0).get("id").asText()).isEqualTo(rejectedId);
        assertThat(publicList.get("items").get(1).get("id").asText()).isEqualTo(trustedCommentId);
        assertThat(publicList.get("items").get(2).get("id").asText()).isEqualTo(regularCommentId);
        JsonNode publications = readJson(getJsonResult(
                "/api/v1/admin/publications?type=PLACE_COMMENT&limit=50", admin));
        JsonNode publication = findById(publications.get("items"), trustedCommentId);
        assertThat(publication.get("state").asText()).isEqualTo("PUBLISHED");
        assertThat(publication.get("title").asText()).contains("комментарий к месту");
        assertThat(publication.get("authorEmail").asText()).isEqualTo(trusted.email());

        // Deleting is author-only; export and erasure cover place comments.
        assertError(mockMvc.perform(delete("/api/v1/places/comments/" + trustedCommentId)
                .header(AUTH, regular.bearer())).andReturn(), 404, "comment_not_found");
        assertThat(mockMvc.perform(delete("/api/v1/places/comments/" + trustedCommentId)
                .header(AUTH, trusted.bearer())).andReturn().getResponse().getStatus()).isEqualTo(204);
        assertThat(readJson(getJsonResult("/api/v1/places/" + placeId + "/comments", null))
                .get("total").asLong()).isEqualTo(2);

        JsonNode export = readJson(getJsonResult("/api/v1/me/export", regular));
        JsonNode exportedComments = export.get("placeComments");
        assertThat(exportedComments.size()).isEqualTo(2);
        assertThat(exportedComments.get(0).get("placeId").asText()).isEqualTo(placeId);
        assertThat(exportedComments.get(0).get("placeName").asText()).isEqualTo("Парк для комментариев");
        assertThat(exportedComments.get(0).get("body").asText()).isEqualTo("Обычный комментарий к месту.");
        assertThat(exportedComments.get(0).get("autoPublished").asBoolean()).isFalse();

        MvcResult deleted = postJson("/api/v1/me/delete",
                Map.of("password", PASSWORD, "confirmation", "УДАЛИТЬ"), regular);
        assertThat(deleted.getResponse().getStatus()).isEqualTo(204);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM place_comments WHERE author_id = ?::uuid",
                Long.class, regular.id())).isZero();
        assertThat(readJson(getJsonResult("/api/v1/places/" + placeId + "/comments", null))
                .get("total").asLong()).isZero();
    }

    @Test
    void placeCommentBlockingReportingAndErasure() throws Exception {
        Account author = registerAndOnboard("pc-block-author");
        Account commenterA = registerAndOnboard("pc-block-a");
        Account commenterB = registerAndOnboard("pc-block-b");
        Account viewer = registerAndOnboard("pc-block-viewer");
        Account moderator = register("pc-block-moderator");
        Account admin = register("pc-block-admin");
        jdbcTemplate.update("UPDATE app_users SET role = 'MODERATOR' WHERE id = ?", UUID.fromString(moderator.id()));
        jdbcTemplate.update("UPDATE app_users SET role = 'ADMIN' WHERE id = ?", UUID.fromString(admin.id()));

        String placeId = createPublishedPlace(author, moderator, "Парк для блокировок комментариев");
        String commentA = createApprovedComment(placeId, commenterA, "Комментарий автора A к месту.", moderator);
        String commentB = createApprovedComment(placeId, commenterB, "Комментарий автора B к месту.", moderator);
        String pendingComment = readJson(postJson("/api/v1/places/" + placeId + "/comments",
                Map.of("body", "Комментарий на модерации, его нельзя жаловать и блокировать."), commenterB))
                .get("id").asText();

        // Guest and unrelated viewer see both published comments; pending is hidden.
        JsonNode guestList = readJson(getJsonResult("/api/v1/places/" + placeId + "/comments", null));
        assertThat(guestList.get("total").asLong()).isEqualTo(2);
        assertThat(ids(guestList.get("items"))).containsExactlyInAnyOrder(commentA, commentB);
        assertThat(ids(readJson(getJsonResult("/api/v1/places/" + placeId + "/comments", viewer)).get("items")))
                .containsExactlyInAnyOrder(commentA, commentB);

        // Blocking by place-comment target hides authors mutually.
        assertError(postJson("/api/v1/blocks",
                Map.of("targetType", "PLACE_COMMENT", "targetId", commentA), commenterA),
                400, "block_own_content");
        assertError(postJson("/api/v1/blocks",
                Map.of("targetType", "PLACE_COMMENT", "targetId", pendingComment), viewer),
                404, "block_target_not_found");
        MvcResult blocked = postJson("/api/v1/blocks",
                Map.of("targetType", "PLACE_COMMENT", "targetId", commentA), viewer);
        assertThat(blocked.getResponse().getStatus()).isEqualTo(201);
        assertThat(readJson(blocked).get("targetType").asText()).isEqualTo("PLACE_COMMENT");
        String blockId = readJson(blocked).get("id").asText();
        assertError(postJson("/api/v1/blocks",
                Map.of("targetType", "PLACE_COMMENT", "targetId", commentA), viewer),
                409, "block_already_exists");

        JsonNode viewerAfterBlock = readJson(getJsonResult("/api/v1/places/" + placeId + "/comments", viewer));
        assertThat(viewerAfterBlock.get("total").asLong()).isEqualTo(1);
        assertThat(ids(viewerAfterBlock.get("items"))).containsExactly(commentB);
        JsonNode commentsAsA = readJson(getJsonResult("/api/v1/places/" + placeId + "/comments", commenterA));
        assertThat(commentsAsA.get("total").asLong()).isEqualTo(2);
        assertThat(ids(commentsAsA.get("items"))).containsExactlyInAnyOrder(commentA, commentB);
        assertThat(readJson(getJsonResult("/api/v1/places/" + placeId + "/comments", commenterB))
                .get("total").asLong()).isEqualTo(2);
        assertThat(readJson(getJsonResult("/api/v1/blocks", viewer)).size()).isEqualTo(1);

        // Reports on place comments: own/pending rejected, duplicate guard, admin visibility.
        assertError(postJson("/api/v1/reports",
                Map.of("targetType", "PLACE_COMMENT", "targetId", commentA, "reason", "SPAM"), commenterA),
                400, "report_own_content");
        assertError(postJson("/api/v1/reports",
                Map.of("targetType", "PLACE_COMMENT", "targetId", pendingComment, "reason", "SPAM"), viewer),
                404, "report_target_not_found");
        MvcResult reportResult = postJson("/api/v1/reports",
                Map.of("targetType", "PLACE_COMMENT", "targetId", commentA,
                        "reason", "OFFENSIVE", "comment", "Грубый комментарий"), commenterB);
        assertThat(reportResult.getResponse().getStatus()).isEqualTo(201);
        String reportId = readJson(reportResult).get("id").asText();
        assertThat(readJson(reportResult).get("targetType").asText()).isEqualTo("PLACE_COMMENT");
        assertError(postJson("/api/v1/reports",
                Map.of("targetType", "PLACE_COMMENT", "targetId", commentA, "reason", "SPAM"), commenterB),
                409, "report_already_exists");
        JsonNode adminReport = findById(
                readJson(getJsonResult("/api/v1/admin/reports?status=OPEN&limit=50", admin)).get("items"),
                reportId);
        assertThat(adminReport.get("targetType").asText()).isEqualTo("PLACE_COMMENT");
        assertThat(adminReport.get("targetTitle").asText()).isEqualTo("Комментарий к месту");
        assertThat(adminReport.get("targetPreview").asText()).isEqualTo("Комментарий автора A к месту.");
        assertThat(adminReport.get("targetAuthorEmail").asText()).isEqualTo(commenterA.email());
        assertThat(postJson("/api/v1/admin/reports/" + reportId + "/resolve",
                Map.of("note", "Жалоба обработана."), admin).getResponse().getStatus()).isEqualTo(200);

        // Resolve the pending comment so the shared moderation queue is clean.
        assertThat(postJson("/api/v1/moderation/place-comments/" + pendingComment + "/approve",
                null, moderator).getResponse().getStatus()).isEqualTo(200);

        // Erasing A removes A's comments and blocks on both sides.
        assertThat(postJson("/api/v1/me/delete",
                Map.of("password", PASSWORD, "confirmation", "УДАЛИТЬ"), commenterA)
                .getResponse().getStatus()).isEqualTo(204);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM place_comments WHERE author_id = ?::uuid",
                Long.class, commenterA.id())).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM user_blocks WHERE blocker_id = ?::uuid OR blocked_id = ?::uuid",
                Long.class, commenterA.id(), commenterA.id())).isZero();
        JsonNode guestAfterErasure = readJson(getJsonResult("/api/v1/places/" + placeId + "/comments", null));
        assertThat(ids(guestAfterErasure.get("items"))).doesNotContain(commentA).contains(commentB);
        assertThat(mockMvc.perform(delete("/api/v1/blocks/" + blockId).header(AUTH, viewer.bearer()))
                .andReturn().getResponse().getStatus()).isEqualTo(404);

        // Erasing the place author deletes the place (no reviews) and cascades its comments.
        assertThat(postJson("/api/v1/me/delete",
                Map.of("password", PASSWORD, "confirmation", "УДАЛИТЬ"), author)
                .getResponse().getStatus()).isEqualTo(204);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM places WHERE id = ?::uuid", Long.class, placeId)).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM place_comments WHERE place_id = ?::uuid", Long.class, placeId)).isZero();
    }

    // --- helpers ---

    private static Map<String, Object> suggestionBody(String name) {
        return Map.of(
                "name", name,
                "categorySlug", "park",
                "address", "ул. Комментарная, 1",
                "lat", 55.751,
                "lon", 37.618,
                "description", "Синтетическое место для проверки комментариев к местам."
        );
    }

    private String createPublishedPlace(Account author, Account moderator, String name) throws Exception {
        MvcResult suggestion = postJson("/api/v1/places/suggestions", suggestionBody(name), author);
        assertThat(suggestion.getResponse().getStatus()).isEqualTo(201);
        JsonNode body = readJson(suggestion);
        String suggestionId = body.get("id").asText();
        String placeId = body.get("placeId").asText();
        MvcResult approved = postJson(
                "/api/v1/moderation/place-suggestions/" + suggestionId + "/approve", null, moderator);
        assertThat(approved.getResponse().getStatus()).isEqualTo(200);
        return placeId;
    }

    private String createApprovedComment(String placeId, Account account, String body, Account moderator)
            throws Exception {
        MvcResult result = postJson("/api/v1/places/" + placeId + "/comments", Map.of("body", body), account);
        assertThat(result.getResponse().getStatus()).isEqualTo(201);
        String id = readJson(result).get("id").asText();
        assertThat(postJson("/api/v1/moderation/place-comments/" + id + "/approve", null, moderator)
                .getResponse().getStatus()).isEqualTo(200);
        return id;
    }

    private Account register(String prefix) throws Exception {
        String email = "p26-" + prefix + "-" + seq.getAndIncrement() + "@example.com";
        String token = AuthTestSupport.registerVerified(mockMvc, objectMapper, jdbcTemplate, email);
        String id = jdbcTemplate.queryForObject(
                "SELECT id::text FROM app_users WHERE email = ?", String.class, email);
        return new Account(id, email, "Bearer " + token);
    }

    private Account registerAndOnboard(String prefix) throws Exception {
        Account account = register(prefix);
        MvcResult result = mockMvc.perform(patch("/api/v1/me/onboarding")
                        .header(AUTH, account.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("cityId", MOSCOW_CITY_ID, "locale", "ru"))))
                .andReturn();
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        return account;
    }

    private void grantTrust(Account admin, Account target) throws Exception {
        MvcResult result = patchJson("/api/v1/admin/users/" + target.id() + "/trust",
                Map.of("trusted", true), admin);
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
    }

    private MvcResult queue(Account moderator, String type) throws Exception {
        MvcResult result = getJsonResult("/api/v1/moderation/queue?type=" + type + "&limit=50", moderator);
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        return result;
    }

    private long mailCount(String email, String subjectPart) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM email_outbox WHERE lower(recipient_email) = lower(?) AND subject LIKE ?",
                Long.class, email, "%" + subjectPart + "%");
        return count == null ? 0L : count;
    }

    private MvcResult getJsonResult(String path, Account account) throws Exception {
        var request = get(path);
        if (account != null) {
            request.header(AUTH, account.bearer());
        }
        return mockMvc.perform(request).andReturn();
    }

    private MvcResult postJson(String path, Object body, Account account) throws Exception {
        var request = post(path);
        if (account != null) {
            request.header(AUTH, account.bearer());
        }
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(json(body));
        }
        return mockMvc.perform(request).andReturn();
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

    private static JsonNode findById(JsonNode items, String id) {
        for (JsonNode item : items) {
            if (id.equals(item.get("id").asText())) {
                return item;
            }
        }
        throw new AssertionError("Item not found: " + id);
    }

    private static Set<String> ids(JsonNode items) {
        Set<String> result = new HashSet<>();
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
