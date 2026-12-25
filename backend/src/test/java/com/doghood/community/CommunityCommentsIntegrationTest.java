package com.doghood.community;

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
import java.util.ArrayList;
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
        "doghood.geocoding.enabled=false"
})
@AutoConfigureMockMvc
@Testcontainers
class CommunityCommentsIntegrationTest {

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
    void commentsFollowTrustedBypassModerationAndAppealFlow() throws Exception {
        Account author = registerAndOnboard("comment-author");
        Account regular = registerAndOnboard("comment-regular");
        Account trusted = registerAndOnboard("comment-trusted");
        Account unonboarded = register("comment-unonboarded");
        Account moderator = register("comment-moderator");
        Account admin = register("comment-admin");
        jdbcTemplate.update("UPDATE app_users SET role = 'MODERATOR' WHERE id = ?", UUID.fromString(moderator.id()));
        jdbcTemplate.update("UPDATE app_users SET role = 'ADMIN' WHERE id = ?", UUID.fromString(admin.id()));
        enableCommunityEmail(author, admin);
        grantTrust(admin, trusted);

        // A pending post cannot receive comments; only the published post is visible.
        MvcResult postResult = postJson("/api/v1/community/posts",
                Map.of("body", "Публикация для проверки комментариев: гуляем в парке."), author);
        assertThat(postResult.getResponse().getStatus()).isEqualTo(201);
        String postId = readJson(postResult).get("id").asText();
        assertError(postJson("/api/v1/community/posts/" + postId + "/comments",
                Map.of("body", "Комментарий к ещё не одобренной публикации."), regular), 404, "post_not_found");
        assertError(getComments(postId, null), 404, "post_not_found");
        assertThat(approvePost(moderator, postId)).isEqualTo(200);

        // Guest list works for a published post; missing post is 404.
        JsonNode empty = readJson(getComments(postId, null));
        assertThat(empty.get("total").asLong()).isZero();
        assertThat(getJsonResult("/api/v1/community/posts/" + UUID.randomUUID() + "/comments", null)
                .getResponse().getStatus()).isEqualTo(404);

        // Validation and onboarding checks.
        assertError(postJson("/api/v1/community/posts/" + postId + "/comments",
                Map.of("body", "   "), regular), 400, "validation_error");
        assertError(postJson("/api/v1/community/posts/" + postId + "/comments",
                Map.of("body", "а".repeat(1001)), regular), 400, "validation_error");
        assertError(postJson("/api/v1/community/posts/" + postId + "/comments",
                Map.of("body", "Комментарий без города в профиле."), unonboarded), 400, "profile_city_required");
        assertError(getJsonResult("/api/v1/community/comments/mine", null), 401, "unauthenticated");

        // Untrusted comment is hidden until moderation.
        MvcResult regularResult = postJson("/api/v1/community/posts/" + postId + "/comments",
                Map.of("body", "  Обычный комментарий жителя города.  "), regular);
        assertThat(regularResult.getResponse().getStatus()).isEqualTo(201);
        JsonNode regularComment = readJson(regularResult);
        String regularCommentId = regularComment.get("id").asText();
        assertThat(regularComment.get("body").asText()).isEqualTo("Обычный комментарий жителя города.");
        assertThat(regularComment.get("status").asText()).isEqualTo("NEEDS_REVIEW");
        assertThat(regularComment.get("autoPublished").asBoolean()).isFalse();
        assertThat(regularComment.get("publishedAt").isNull()).isTrue();
        assertThat(regularComment.has("authorId")).isFalse();
        assertThat(readJson(getComments(postId, null)).get("total").asLong()).isZero();
        JsonNode mine = readJson(getJsonResult("/api/v1/community/comments/mine", regular));
        assertThat(mine.size()).isEqualTo(1);
        assertThat(mine.get(0).get("id").asText()).isEqualTo(regularCommentId);

        // Trusted comment publishes immediately without a moderator decision.
        MvcResult trustedResult = postJson("/api/v1/community/posts/" + postId + "/comments",
                Map.of("body", "Доверенный автор: комментарий виден сразу."), trusted);
        assertThat(trustedResult.getResponse().getStatus()).isEqualTo(201);
        JsonNode trustedComment = readJson(trustedResult);
        String trustedCommentId = trustedComment.get("id").asText();
        assertThat(trustedComment.get("status").asText()).isEqualTo("PUBLISHED");
        assertThat(trustedComment.get("autoPublished").asBoolean()).isTrue();
        assertThat(trustedComment.get("publishedAt").asText()).isNotBlank();
        assertThat(trustedComment.get("moderatedAt").isNull()).isTrue();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT moderated_by IS NULL AND moderated_at IS NULL AND auto_published = true "
                        + "FROM community_comments WHERE id = ?::uuid", Boolean.class, trustedCommentId)).isTrue();
        JsonNode afterTrusted = readJson(getComments(postId, null));
        assertThat(afterTrusted.get("total").asLong()).isEqualTo(1);
        assertThat(afterTrusted.get("items").get(0).get("id").asText()).isEqualTo(trustedCommentId);
        assertThat(commentMails(author)).isEqualTo(1);

        // Queue shows the pending comment only and includes the post preview.
        JsonNode queue = readJson(queue(moderator, "COMMUNITY_COMMENT"));
        assertThat(queue.get("total").asLong()).isEqualTo(1);
        JsonNode queueItem = queue.get("items").get(0);
        assertThat(queueItem.get("type").asText()).isEqualTo("COMMUNITY_COMMENT");
        assertThat(queueItem.get("id").asText()).isEqualTo(regularCommentId);
        assertThat(queueItem.get("communityComment").get("postId").asText()).isEqualTo(postId);
        assertThat(queueItem.get("communityComment").get("body").asText())
                .isEqualTo("Обычный комментарий жителя города.");
        assertThat(queueItem.get("communityComment").get("postPreview").asText()).contains("Публикация для проверки");
        assertThat(queue.toString()).doesNotContain(trustedCommentId);
        JsonNode unifiedQueue = readJson(getJsonResult("/api/v1/moderation/queue?limit=50", moderator));
        assertThat(unifiedQueue.get("total").asLong()).isEqualTo(1);
        assertThat(unifiedQueue.get("items").get(0).get("type").asText()).isEqualTo("COMMUNITY_COMMENT");

        // Regular users cannot moderate comments.
        assertError(postJson("/api/v1/moderation/community-comments/" + regularCommentId + "/approve",
                null, regular), 403, "forbidden");

        // Approval publishes the pending comment and notifies both the commenter and post author.
        MvcResult approved = postJson("/api/v1/moderation/community-comments/" + regularCommentId + "/approve",
                null, moderator);
        assertThat(approved.getResponse().getStatus()).isEqualTo(200);
        assertThat(readJson(approved).get("status").asText()).isEqualTo("PUBLISHED");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT auto_published = false AND moderated_by = ?::uuid AND moderated_at IS NOT NULL "
                        + "FROM community_comments WHERE id = ?::uuid",
                Boolean.class, moderator.id(), regularCommentId)).isTrue();
        assertThat(readJson(getComments(postId, null)).get("total").asLong()).isEqualTo(2);
        assertThat(commentMails(author)).isEqualTo(2);
        assertThat(mailCount(regular.email(), "Публикация одобрена")).isEqualTo(1);
        assertError(postJson("/api/v1/moderation/community-comments/" + regularCommentId + "/approve",
                null, moderator), 409, "moderation_conflict");
        assertThat(readJson(queue(moderator, "COMMUNITY_COMMENT")).get("total").asLong()).isZero();

        // Rejection, own status, appeal and admin overturn.
        MvcResult rejectedCandidate = postJson("/api/v1/community/posts/" + postId + "/comments",
                Map.of("body", "Комментарий, который будет отклонён модератором."), regular);
        String rejectedId = readJson(rejectedCandidate).get("id").asText();
        MvcResult rejected = postJson("/api/v1/moderation/community-comments/" + rejectedId + "/reject",
                Map.of("reason", "SPAM", "comment", "Реклама в комментарии."), moderator);
        assertThat(rejected.getResponse().getStatus()).isEqualTo(200);
        assertThat(readJson(rejected).get("status").asText()).isEqualTo("REJECTED");
        assertThat(readJson(getComments(postId, null)).get("total").asLong()).isEqualTo(2);
        JsonNode mineAfterReject = readJson(getJsonResult("/api/v1/community/comments/mine", regular));
        JsonNode rejectedView = findById(mineAfterReject, rejectedId);
        assertThat(rejectedView.get("status").asText()).isEqualTo("REJECTED");
        assertThat(rejectedView.get("rejectionReason").asText()).isEqualTo("SPAM");
        assertThat(rejectedView.get("rejectionComment").asText()).isEqualTo("Реклама в комментарии.");
        assertThat(mailCount(regular.email(), "Публикация отклонена")).isEqualTo(1);
        assertError(postJson("/api/v1/moderation/community-comments/" + rejectedId + "/reject",
                Map.of("reason", "SPAM"), moderator), 409, "moderation_conflict");

        MvcResult appealResult = postJson("/api/v1/appeals", Map.of(
                "targetType", "COMMUNITY_COMMENT",
                "targetId", rejectedId,
                "text", "Прошу пересмотреть: комментарий по теме публикации."
        ), regular);
        assertThat(appealResult.getResponse().getStatus()).isEqualTo(201);
        String appealId = readJson(appealResult).get("id").asText();
        assertThat(readJson(appealResult).get("targetType").asText()).isEqualTo("COMMUNITY_COMMENT");

        MvcResult adminAppealsResult = getJsonResult("/api/v1/admin/appeals", admin);
        assertThat(adminAppealsResult.getResponse().getStatus()).isEqualTo(200);
        JsonNode adminAppeal = findById(readJson(adminAppealsResult).get("items"), appealId);
        assertThat(adminAppeal.get("targetType").asText()).isEqualTo("COMMUNITY_COMMENT");
        assertThat(adminAppeal.get("targetTitle").asText()).isEqualTo("Комментарий сообщества");
        assertThat(adminAppeal.get("targetPreview").asText())
                .isEqualTo("Комментарий, который будет отклонён модератором.");

        MvcResult overturn = postJson("/api/v1/admin/appeals/" + appealId + "/overturn",
                Map.of("note", "Пересмотрено администратором."), admin);
        assertThat(overturn.getResponse().getStatus()).isEqualTo(200);
        assertThat(readJson(overturn).get("status").asText()).isEqualTo("OVERTURNED");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT status || '|' || auto_published::text FROM community_comments WHERE id = ?::uuid",
                String.class, rejectedId)).isEqualTo("PUBLISHED|false");
        assertThat(readJson(getComments(postId, null)).get("total").asLong()).isEqualTo(3);
        assertThat(commentMails(author)).isEqualTo(3);
        assertThat(mailCount(regular.email(), "Решение по апелляции")).isEqualTo(1);

        List<String> auditActions = jdbcTemplate.queryForList(
                "SELECT action FROM moderation_actions WHERE target_type = 'COMMUNITY_COMMENT' "
                        + "ORDER BY created_at, id", String.class);
        assertThat(auditActions).contains(
                "COMMUNITY_COMMENT_PUBLISHED",
                "COMMUNITY_COMMENT_REJECTED",
                "COMMUNITY_COMMENT_APPEAL_OVERTURNED");

        // Admin publications list and filter include comments.
        MvcResult publications = getJsonResult("/api/v1/admin/publications?type=COMMUNITY_COMMENT&limit=50", admin);
        assertThat(publications.getResponse().getStatus()).isEqualTo(200);
        JsonNode publicationItems = readJson(publications).get("items");
        assertThat(publicationItems.size()).isGreaterThanOrEqualTo(2);
        JsonNode trustedPublication = findById(publicationItems, trustedCommentId);
        assertThat(trustedPublication.get("type").asText()).isEqualTo("COMMUNITY_COMMENT");
        assertThat(trustedPublication.get("state").asText()).isEqualTo("PUBLISHED");
        assertThat(trustedPublication.get("title").asText()).contains("комментарий к публикации");
        assertThat(trustedPublication.get("authorEmail").asText()).isEqualTo(trusted.email());

        // Deleting is author-only.
        MvcResult foreignDelete = mockMvc.perform(delete("/api/v1/community/comments/" + trustedCommentId)
                        .header(AUTH, regular.bearer()))
                .andReturn();
        assertError(foreignDelete, 404, "comment_not_found");
        MvcResult ownDelete = mockMvc.perform(delete("/api/v1/community/comments/" + trustedCommentId)
                        .header(AUTH, trusted.bearer()))
                .andReturn();
        assertThat(ownDelete.getResponse().getStatus()).isEqualTo(204);
        JsonNode afterDelete = readJson(getComments(postId, null));
        assertThat(afterDelete.get("total").asLong()).isEqualTo(2);
        assertThat(ids(afterDelete.get("items"))).doesNotContain(trustedCommentId);

        // Own comment on own post never notifies the author about themselves.
        long authorMailsBefore = commentMails(author);
        MvcResult ownPostComment = postJson("/api/v1/community/posts/" + postId + "/comments",
                Map.of("body", "Комментарий автора под собственной публикацией."), author);
        assertThat(ownPostComment.getResponse().getStatus()).isEqualTo(201);
        String ownPostCommentId = readJson(ownPostComment).get("id").asText();
        assertThat(postJson("/api/v1/moderation/community-comments/" + ownPostCommentId + "/approve",
                null, moderator).getResponse().getStatus()).isEqualTo(200);
        assertThat(commentMails(author)).isEqualTo(authorMailsBefore);

        // Pagination: oldest first, limit/offset and invalid filter.
        JsonNode page1 = readJson(getJsonResult(
                "/api/v1/community/posts/" + postId + "/comments?limit=1&offset=0", null));
        assertThat(page1.get("items").size()).isEqualTo(1);
        assertThat(page1.get("items").get(0).get("id").asText()).isEqualTo(regularCommentId);
        assertThat(page1.get("total").asLong()).isEqualTo(3);
        JsonNode page2 = readJson(getJsonResult(
                "/api/v1/community/posts/" + postId + "/comments?limit=1&offset=1", null));
        assertThat(page2.get("items").get(0).get("id").asText()).isEqualTo(rejectedId);
        assertError(getJsonResult("/api/v1/community/posts/" + postId + "/comments?limit=0", null),
                400, "invalid_filter");
    }

    @Test
    void commentBlockingReportingExportAndErasure() throws Exception {
        Account author = registerAndOnboard("cc-author");
        Account commenterA = registerAndOnboard("cc-a");
        Account commenterB = registerAndOnboard("cc-b");
        Account viewer = registerAndOnboard("cc-viewer");
        Account moderator = register("cc-moderator");
        Account admin = register("cc-admin");
        jdbcTemplate.update("UPDATE app_users SET role = 'MODERATOR' WHERE id = ?", UUID.fromString(moderator.id()));
        jdbcTemplate.update("UPDATE app_users SET role = 'ADMIN' WHERE id = ?", UUID.fromString(admin.id()));
        grantTrust(admin, commenterA);

        MvcResult postResult = postJson("/api/v1/community/posts",
                Map.of("body", "Публикация для проверки блокировок и жалоб на комментарии."), author);
        String postId = readJson(postResult).get("id").asText();
        assertThat(approvePost(moderator, postId)).isEqualTo(200);

        String commentA = createComment(postId, commenterA, "Комментарий автора A для проверки блокировок.");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM community_comments WHERE id = ?::uuid", String.class, commentA))
                .isEqualTo("PUBLISHED");

        MvcResult viewerCommentResult = postJson("/api/v1/community/posts/" + postId + "/comments",
                Map.of("body", "Комментарий зрителя, который будет одобрен модератором."), viewer);
        String viewerComment = readJson(viewerCommentResult).get("id").asText();
        assertThat(postJson("/api/v1/moderation/community-comments/" + viewerComment + "/approve",
                null, moderator).getResponse().getStatus()).isEqualTo(200);

        String pendingComment = readJson(postJson("/api/v1/community/posts/" + postId + "/comments",
                Map.of("body", "Комментарий на модерации, его нельзя жаловать и блокировать."), commenterB))
                .get("id").asText();

        // Guest and unrelated viewer see two published comments; pending is hidden.
        JsonNode guestList = readJson(getComments(postId, null));
        assertThat(guestList.get("total").asLong()).isEqualTo(2);
        assertThat(ids(guestList.get("items"))).containsExactlyInAnyOrder(commentA, viewerComment);
        assertThat(ids(readJson(getComments(postId, viewer)).get("items")))
                .containsExactlyInAnyOrder(commentA, viewerComment);

        // Blocking by comment target hides authors mutually in comment lists.
        assertError(postJson("/api/v1/blocks",
                Map.of("targetType", "COMMUNITY_COMMENT", "targetId", commentA), commenterA),
                400, "block_own_content");
        assertError(postJson("/api/v1/blocks",
                Map.of("targetType", "COMMUNITY_COMMENT", "targetId", pendingComment), viewer),
                404, "block_target_not_found");
        assertError(postJson("/api/v1/blocks",
                Map.of("targetType", "COMMUNITY_COMMENT", "targetId", viewerComment), viewer),
                400, "block_own_content");
        MvcResult blocked = postJson("/api/v1/blocks",
                Map.of("targetType", "COMMUNITY_COMMENT", "targetId", commentA), viewer);
        assertThat(blocked.getResponse().getStatus()).isEqualTo(201);
        assertThat(readJson(blocked).get("targetType").asText()).isEqualTo("COMMUNITY_COMMENT");
        String blockId = readJson(blocked).get("id").asText();
        assertError(postJson("/api/v1/blocks",
                Map.of("targetType", "COMMUNITY_COMMENT", "targetId", commentA), viewer),
                409, "block_already_exists");

        JsonNode viewerAfterBlock = readJson(getComments(postId, viewer));
        assertThat(viewerAfterBlock.get("total").asLong()).isEqualTo(1);
        assertThat(ids(viewerAfterBlock.get("items"))).containsExactly(viewerComment);
        JsonNode authorAfterBlock = readJson(getComments(postId, commenterA));
        assertThat(authorAfterBlock.get("total").asLong()).isEqualTo(1);
        assertThat(ids(authorAfterBlock.get("items"))).containsExactly(commentA);
        assertThat(readJson(getComments(postId, commenterB)).get("total").asLong()).isEqualTo(2);

        // Reports on comments: own/pending rejected, duplicate guard, admin visibility.
        assertError(postJson("/api/v1/reports",
                Map.of("targetType", "COMMUNITY_COMMENT", "targetId", commentA, "reason", "SPAM"), commenterA),
                400, "report_own_content");
        assertError(postJson("/api/v1/reports",
                Map.of("targetType", "COMMUNITY_COMMENT", "targetId", pendingComment, "reason", "SPAM"), viewer),
                404, "report_target_not_found");
        MvcResult reportResult = postJson("/api/v1/reports",
                Map.of("targetType", "COMMUNITY_COMMENT", "targetId", commentA,
                        "reason", "OFFENSIVE", "comment", "Грубый комментарий"), commenterB);
        assertThat(reportResult.getResponse().getStatus()).isEqualTo(201);
        String reportId = readJson(reportResult).get("id").asText();
        assertThat(readJson(reportResult).get("targetType").asText()).isEqualTo("COMMUNITY_COMMENT");
        assertError(postJson("/api/v1/reports",
                Map.of("targetType", "COMMUNITY_COMMENT", "targetId", commentA, "reason", "SPAM"), commenterB),
                409, "report_already_exists");

        MvcResult adminReports = getJsonResult("/api/v1/admin/reports?status=OPEN&limit=50", admin);
        assertThat(adminReports.getResponse().getStatus()).isEqualTo(200);
        JsonNode adminReport = findById(readJson(adminReports).get("items"), reportId);
        assertThat(adminReport.get("targetType").asText()).isEqualTo("COMMUNITY_COMMENT");
        assertThat(adminReport.get("targetTitle").asText()).isEqualTo("Комментарий сообщества");
        assertThat(adminReport.get("targetPreview").asText())
                .isEqualTo("Комментарий автора A для проверки блокировок.");
        assertThat(adminReport.get("targetAuthorEmail").asText()).isEqualTo(commenterA.email());
        MvcResult resolved = postJson("/api/v1/admin/reports/" + reportId + "/resolve",
                Map.of("note", "Жалоба обработана."), admin);
        assertThat(resolved.getResponse().getStatus()).isEqualTo(200);
        assertThat(readJson(resolved).get("status").asText()).isEqualTo("RESOLVED");

        // Resolve the remaining pending comment so the shared moderation queue is clean.
        assertThat(postJson("/api/v1/moderation/community-comments/" + pendingComment + "/approve",
                null, moderator).getResponse().getStatus()).isEqualTo(200);

        // Export contains own comments; erasure removes them and own blocks.
        MvcResult exportResult = getJsonResult("/api/v1/me/export", commenterA);
        assertThat(exportResult.getResponse().getStatus()).isEqualTo(200);
        JsonNode exportedComments = readJson(exportResult).get("communityComments");
        assertThat(exportedComments.size()).isEqualTo(1);
        assertThat(exportedComments.get(0).get("id").asText()).isEqualTo(commentA);
        assertThat(exportedComments.get(0).get("postId").asText()).isEqualTo(postId);
        assertThat(exportedComments.get(0).get("status").asText()).isEqualTo("PUBLISHED");
        assertThat(exportedComments.get(0).get("autoPublished").asBoolean()).isTrue();

        MvcResult deleted = postJson("/api/v1/me/delete",
                Map.of("password", PASSWORD, "confirmation", "УДАЛИТЬ"), commenterA);
        assertThat(deleted.getResponse().getStatus()).isEqualTo(204);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM community_comments WHERE author_id = ?::uuid",
                Long.class, commenterA.id())).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM user_blocks WHERE blocker_id = ?::uuid OR blocked_id = ?::uuid",
                Long.class, commenterA.id(), commenterA.id())).isZero();
        JsonNode guestAfterErasure = readJson(getComments(postId, null));
        assertThat(ids(guestAfterErasure.get("items"))).doesNotContain(commentA).contains(viewerComment);

        // Blocks listing still works for remaining users.
        assertThat(mockMvc.perform(delete("/api/v1/blocks/" + blockId).header(AUTH, viewer.bearer()))
                .andReturn().getResponse().getStatus()).isEqualTo(404);
    }

    // --- helpers ---

    private Account register(String prefix) throws Exception {
        String email = "p24-" + prefix + "-" + seq.getAndIncrement() + "@example.com";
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

    private void enableCommunityEmail(Account account, Account admin) throws Exception {
        MvcResult result = patchJson("/api/v1/notifications/preferences", Map.of(
                "reminders", Map.of("email", true, "push", false),
                "lostPets", Map.of("email", true, "push", false),
                "moderation", Map.of("email", true, "push", false),
                "community", Map.of("email", true, "push", false)
        ), account);
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
    }

    private String createComment(String postId, Account account, String body) throws Exception {
        MvcResult result = postJson("/api/v1/community/posts/" + postId + "/comments",
                Map.of("body", body), account);
        assertThat(result.getResponse().getStatus()).isEqualTo(201);
        return readJson(result).get("id").asText();
    }

    private int approvePost(Account moderator, String postId) throws Exception {
        return postJson("/api/v1/moderation/community-posts/" + postId + "/approve", null, moderator)
                .getResponse().getStatus();
    }

    private MvcResult getComments(String postId, Account viewer) throws Exception {
        return getJsonResult("/api/v1/community/posts/" + postId + "/comments?limit=50", viewer);
    }

    private MvcResult queue(Account moderator, String type) throws Exception {
        MvcResult result = getJsonResult("/api/v1/moderation/queue?type=" + type + "&limit=50", moderator);
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        return result;
    }

    private long commentMails(Account recipient) {
        return mailCount(recipient.email(), "Новый комментарий к вашей публикации");
    }

    private long mailCount(String email, String subjectPart) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM email_outbox WHERE lower(recipient_email) = lower(?) "
                        + "AND subject LIKE ?",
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
        var request = post(path).header(AUTH, account.bearer());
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
