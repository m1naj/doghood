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
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

@SpringBootTest(properties = {
        "doghood.notifications.scheduling-enabled=false",
        "doghood.rate-limit.enabled=false",
        "doghood.files.antivirus.mode=disabled",
        "doghood.geocoding.enabled=false"
})
@AutoConfigureMockMvc
@Testcontainers
class CommunityReactionsIntegrationTest {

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
    void reactionsAreIdempotentSwitchableAndCountedForPostsAndComments() throws Exception {
        Account author = registerAndOnboard("react-author");
        Account reactor1 = registerAndOnboard("react-one");
        Account reactor2 = registerAndOnboard("react-two");
        Account viewer = registerAndOnboard("react-viewer");
        Account moderator = register("react-moderator");
        jdbcTemplate.update("UPDATE app_users SET role = 'MODERATOR' WHERE id = ?", UUID.fromString(moderator.id()));

        MvcResult postResult = postJson("/api/v1/community/posts",
                Map.of("body", "Публикация для проверки реакций: гуляем в парке."), author);
        assertThat(postResult.getResponse().getStatus()).isEqualTo(201);
        JsonNode createdPost = readJson(postResult);
        String postId = createdPost.get("id").asText();
        assertThat(createdPost.get("reactions").get("total").asLong()).isZero();
        assertThat(createdPost.get("reactions").get("myReaction").isNull()).isTrue();
        assertThat(approvePost(moderator, postId)).isEqualTo(200);

        // Guest feed shows zero counts and no personal reaction.
        JsonNode guestPost = findById(feed(null), postId);
        assertReactions(guestPost.get("reactions"), "COMMUNITY_POST", postId, 0, 0, null);

        // Unauthenticated and malformed requests are rejected.
        assertError(mockMvc.perform(put("/api/v1/community/posts/" + postId + "/reaction")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("reaction", "SUPPORT"))))
                .andReturn(), 401, "unauthenticated");
        assertError(putJson("/api/v1/community/posts/" + postId + "/reaction", Map.of(), reactor1),
                400, "validation_error");
        assertError(putJson("/api/v1/community/posts/" + postId + "/reaction",
                Map.of("reaction", "LOVE"), reactor1), 400, "invalid_request");
        assertError(putJson("/api/v1/community/posts/" + UUID.randomUUID() + "/reaction",
                Map.of("reaction", "SUPPORT"), reactor1), 404, "post_not_found");

        // Pending post cannot be reacted to.
        MvcResult pendingPost = postJson("/api/v1/community/posts",
                Map.of("body", "Вторая публикация, которая пока на модерации."), author);
        String pendingPostId = readJson(pendingPost).get("id").asText();
        assertError(putJson("/api/v1/community/posts/" + pendingPostId + "/reaction",
                Map.of("reaction", "SUPPORT"), reactor1), 404, "post_not_found");

        // Set, repeat idempotently, add another user and switch own reaction.
        JsonNode first = readJson(putJson("/api/v1/community/posts/" + postId + "/reaction",
                Map.of("reaction", "SUPPORT"), reactor1));
        assertReactions(first, "COMMUNITY_POST", postId, 1, 0, "SUPPORT");
        JsonNode repeat = readJson(putJson("/api/v1/community/posts/" + postId + "/reaction",
                Map.of("reaction", "SUPPORT"), reactor1));
        assertReactions(repeat, "COMMUNITY_POST", postId, 1, 0, "SUPPORT");
        assertThat(reactionRows("COMMUNITY_POST", postId)).isEqualTo(1);

        JsonNode second = readJson(putJson("/api/v1/community/posts/" + postId + "/reaction",
                Map.of("reaction", "PAW"), reactor2));
        assertReactions(second, "COMMUNITY_POST", postId, 1, 1, "PAW");
        JsonNode switched = readJson(putJson("/api/v1/community/posts/" + postId + "/reaction",
                Map.of("reaction", "PAW"), reactor1));
        assertReactions(switched, "COMMUNITY_POST", postId, 0, 2, "PAW");
        assertThat(reactionRows("COMMUNITY_POST", postId)).isEqualTo(2);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT reaction FROM community_reactions WHERE user_id = ?::uuid AND target_id = ?::uuid",
                String.class, reactor1.id(), postId)).isEqualTo("PAW");

        // Feed summaries are viewer-specific: personal state only for the viewer.
        assertReactions(findById(feed(reactor1), postId).get("reactions"),
                "COMMUNITY_POST", postId, 0, 2, "PAW");
        assertReactions(findById(feed(reactor2), postId).get("reactions"),
                "COMMUNITY_POST", postId, 0, 2, "PAW");
        assertReactions(findById(feed(viewer), postId).get("reactions"),
                "COMMUNITY_POST", postId, 0, 2, null);
        assertReactions(findById(feed(null), postId).get("reactions"),
                "COMMUNITY_POST", postId, 0, 2, null);
        JsonNode minePosts = readJson(getJsonResult("/api/v1/community/posts/mine", author));
        assertReactions(findById(minePosts, postId).get("reactions"),
                "COMMUNITY_POST", postId, 0, 2, null);

        // Export includes own reactions.
        JsonNode export = readJson(getJsonResult("/api/v1/me/export", reactor2));
        JsonNode exportedReactions = export.get("communityReactions");
        assertThat(exportedReactions.size()).isEqualTo(1);
        assertThat(exportedReactions.get(0).get("targetType").asText()).isEqualTo("COMMUNITY_POST");
        assertThat(exportedReactions.get(0).get("targetId").asText()).isEqualTo(postId);
        assertThat(exportedReactions.get(0).get("reaction").asText()).isEqualTo("PAW");

        // Removing is idempotent and returns updated counts.
        MvcResult removed = deleteJson("/api/v1/community/posts/" + postId + "/reaction", reactor1);
        assertThat(removed.getResponse().getStatus()).isEqualTo(200);
        assertReactions(readJson(removed), "COMMUNITY_POST", postId, 0, 1, null);
        MvcResult removedAgain = deleteJson("/api/v1/community/posts/" + postId + "/reaction", reactor1);
        assertThat(removedAgain.getResponse().getStatus()).isEqualTo(200);
        assertReactions(readJson(removedAgain), "COMMUNITY_POST", postId, 0, 1, null);
        assertThat(reactionRows("COMMUNITY_POST", postId)).isEqualTo(1);

        // Comment reactions: only published comments of published posts.
        MvcResult commentResult = postJson("/api/v1/community/posts/" + postId + "/comments",
                Map.of("body", "Комментарий для проверки реакций."), reactor2);
        assertThat(commentResult.getResponse().getStatus()).isEqualTo(201);
        String commentId = readJson(commentResult).get("id").asText();
        assertThat(readJson(commentResult).get("reactions").get("total").asLong()).isZero();
        assertError(putJson("/api/v1/community/comments/" + commentId + "/reaction",
                Map.of("reaction", "SUPPORT"), reactor1), 404, "comment_not_found");
        assertError(putJson("/api/v1/community/comments/" + UUID.randomUUID() + "/reaction",
                Map.of("reaction", "SUPPORT"), reactor1), 404, "comment_not_found");
        assertThat(postJson("/api/v1/moderation/community-comments/" + commentId + "/approve",
                null, moderator).getResponse().getStatus()).isEqualTo(200);

        JsonNode commentFirst = readJson(putJson("/api/v1/community/comments/" + commentId + "/reaction",
                Map.of("reaction", "SUPPORT"), reactor1));
        assertReactions(commentFirst, "COMMUNITY_COMMENT", commentId, 1, 0, "SUPPORT");
        JsonNode commentSecond = readJson(putJson("/api/v1/community/comments/" + commentId + "/reaction",
                Map.of("reaction", "SUPPORT"), reactor2));
        assertReactions(commentSecond, "COMMUNITY_COMMENT", commentId, 2, 0, "SUPPORT");
        JsonNode commentSwitched = readJson(putJson("/api/v1/community/comments/" + commentId + "/reaction",
                Map.of("reaction", "PAW"), reactor2));
        assertReactions(commentSwitched, "COMMUNITY_COMMENT", commentId, 1, 1, "PAW");

        JsonNode guestComments = readJson(getJsonResult(
                "/api/v1/community/posts/" + postId + "/comments", null));
        assertReactions(guestComments.get("items").get(0).get("reactions"),
                "COMMUNITY_COMMENT", commentId, 1, 1, null);
        JsonNode reactorComments = readJson(getJsonResult(
                "/api/v1/community/posts/" + postId + "/comments", reactor1));
        assertReactions(reactorComments.get("items").get(0).get("reactions"),
                "COMMUNITY_COMMENT", commentId, 1, 1, "SUPPORT");
        JsonNode mineComments = readJson(getJsonResult("/api/v1/community/comments/mine", reactor2));
        assertReactions(mineComments.get(0).get("reactions"),
                "COMMUNITY_COMMENT", commentId, 1, 1, "PAW");

        // Deleting a comment removes its reactions.
        assertThat(deleteJson("/api/v1/community/comments/" + commentId, reactor2)
                .getResponse().getStatus()).isEqualTo(204);
        assertThat(reactionRows("COMMUNITY_COMMENT", commentId)).isZero();

        // Deleting a post removes reactions on the post and on its comments.
        MvcResult secondComment = postJson("/api/v1/community/posts/" + postId + "/comments",
                Map.of("body", "Ещё один комментарий, который удалится вместе с постом."), reactor1);
        String secondCommentId = readJson(secondComment).get("id").asText();
        assertThat(postJson("/api/v1/moderation/community-comments/" + secondCommentId + "/approve",
                null, moderator).getResponse().getStatus()).isEqualTo(200);
        assertThat(putJson("/api/v1/community/comments/" + secondCommentId + "/reaction",
                Map.of("reaction", "PAW"), reactor2).getResponse().getStatus()).isEqualTo(200);
        assertThat(deleteJson("/api/v1/community/posts/" + postId, author)
                .getResponse().getStatus()).isEqualTo(204);
        assertThat(reactionRows("COMMUNITY_POST", postId)).isZero();
        assertThat(reactionRows("COMMUNITY_COMMENT", secondCommentId)).isZero();
    }

    @Test
    void blockedAuthorsReactionsAreHiddenAndCannotReact() throws Exception {
        Account author = registerAndOnboard("react-block-author");
        Account commenterA = registerAndOnboard("react-block-a");
        Account commenterB = registerAndOnboard("react-block-b");
        Account viewer = registerAndOnboard("react-block-viewer");
        Account moderator = register("react-block-moderator");
        jdbcTemplate.update("UPDATE app_users SET role = 'MODERATOR' WHERE id = ?", UUID.fromString(moderator.id()));

        String postId = readJson(postJson("/api/v1/community/posts",
                Map.of("body", "Публикация для проверки реакций и блокировок."), author)).get("id").asText();
        assertThat(approvePost(moderator, postId)).isEqualTo(200);
        String commentA = createComment(postId, commenterA, "Комментарий автора A для блокировки.");
        String commentB = createComment(postId, commenterB, "Комментарий автора B для реакций.");
        assertThat(postJson("/api/v1/moderation/community-comments/" + commentA + "/approve",
                null, moderator).getResponse().getStatus()).isEqualTo(200);
        assertThat(postJson("/api/v1/moderation/community-comments/" + commentB + "/approve",
                null, moderator).getResponse().getStatus()).isEqualTo(200);

        // A supports the post and B's comment; B gives a paw to the post and A's comment.
        assertThat(putJson("/api/v1/community/posts/" + postId + "/reaction",
                Map.of("reaction", "SUPPORT"), commenterA).getResponse().getStatus()).isEqualTo(200);
        assertThat(putJson("/api/v1/community/comments/" + commentB + "/reaction",
                Map.of("reaction", "SUPPORT"), commenterA).getResponse().getStatus()).isEqualTo(200);
        assertThat(putJson("/api/v1/community/posts/" + postId + "/reaction",
                Map.of("reaction", "PAW"), commenterB).getResponse().getStatus()).isEqualTo(200);
        assertThat(putJson("/api/v1/community/comments/" + commentA + "/reaction",
                Map.of("reaction", "PAW"), commenterB).getResponse().getStatus()).isEqualTo(200);

        assertReactions(findById(feed(null), postId).get("reactions"),
                "COMMUNITY_POST", postId, 1, 1, null);
        JsonNode guestComments = readJson(getJsonResult(
                "/api/v1/community/posts/" + postId + "/comments", null));
        assertReactions(findById(guestComments.get("items"), commentB).get("reactions"),
                "COMMUNITY_COMMENT", commentB, 1, 0, null);

        // Viewer blocks A by targeting A's comment.
        MvcResult blocked = postJson("/api/v1/blocks",
                Map.of("targetType", "COMMUNITY_COMMENT", "targetId", commentA), viewer);
        assertThat(blocked.getResponse().getStatus()).isEqualTo(201);

        // A's reaction on the post and on B's comment disappears from viewer's counts.
        assertReactions(findById(feed(viewer), postId).get("reactions"),
                "COMMUNITY_POST", postId, 0, 1, null);
        JsonNode viewerComments = readJson(getJsonResult(
                "/api/v1/community/posts/" + postId + "/comments", viewer));
        assertThat(viewerComments.get("total").asLong()).isEqualTo(1);
        JsonNode viewerCommentB = findById(viewerComments.get("items"), commentB);
        assertReactions(viewerCommentB.get("reactions"),
                "COMMUNITY_COMMENT", commentB, 0, 0, null);
        // A still sees B's comment/reactions and own reaction, but not viewer's future content.
        JsonNode commentsAsA = readJson(getJsonResult(
                "/api/v1/community/posts/" + postId + "/comments", commenterA));
        assertThat(commentsAsA.get("total").asLong()).isEqualTo(2);
        assertReactions(findById(commentsAsA.get("items"), commentB).get("reactions"),
                "COMMUNITY_COMMENT", commentB, 1, 0, "SUPPORT");
        assertReactions(findById(feed(commenterA), postId).get("reactions"),
                "COMMUNITY_POST", postId, 1, 1, "SUPPORT");

        // Viewer's own content is hidden from A, so A cannot react to it.
        String viewerPostId = readJson(postJson("/api/v1/community/posts",
                Map.of("body", "Публикация зрителя, скрытая от заблокированного автора."), viewer))
                .get("id").asText();
        assertThat(approvePost(moderator, viewerPostId)).isEqualTo(200);
        String viewerCommentId = createComment(postId, viewer, "Комментарий зрителя под публикацией автора.");
        assertThat(postJson("/api/v1/moderation/community-comments/" + viewerCommentId + "/approve",
                null, moderator).getResponse().getStatus()).isEqualTo(200);
        assertError(putJson("/api/v1/community/posts/" + viewerPostId + "/reaction",
                Map.of("reaction", "SUPPORT"), commenterA), 404, "post_not_found");
        assertError(putJson("/api/v1/community/comments/" + viewerCommentId + "/reaction",
                Map.of("reaction", "SUPPORT"), commenterA), 404, "comment_not_found");

        // Viewer cannot react to A's content either; viewer can react to B's comment.
        assertError(putJson("/api/v1/community/comments/" + commentA + "/reaction",
                Map.of("reaction", "SUPPORT"), viewer), 404, "comment_not_found");
        assertThat(putJson("/api/v1/community/comments/" + commentB + "/reaction",
                Map.of("reaction", "SUPPORT"), viewer).getResponse().getStatus()).isEqualTo(200);
        // A's view hides viewer's reaction, guest sees both.
        JsonNode bAsA = findById(readJson(getJsonResult(
                "/api/v1/community/posts/" + postId + "/comments", commenterA)).get("items"), commentB);
        assertReactions(bAsA.get("reactions"), "COMMUNITY_COMMENT", commentB, 1, 0, "SUPPORT");
        JsonNode bAsViewer = findById(viewerCommentsAfterBlock(viewer, postId), commentB);
        assertReactions(bAsViewer.get("reactions"), "COMMUNITY_COMMENT", commentB, 1, 0, "SUPPORT");
        JsonNode bAsGuest = findById(readJson(getJsonResult(
                "/api/v1/community/posts/" + postId + "/comments", null)).get("items"), commentB);
        assertReactions(bAsGuest.get("reactions"), "COMMUNITY_COMMENT", commentB, 2, 0, null);

        // Removing own reaction still works after being blocked and hides blocked authors in counts.
        MvcResult removed = deleteJson("/api/v1/community/posts/" + postId + "/reaction", commenterA);
        assertThat(removed.getResponse().getStatus()).isEqualTo(200);
        assertReactions(readJson(removed), "COMMUNITY_POST", postId, 0, 1, null);

        // Erasing A removes A's reactions and all reactions targeting A's comment.
        assertThat(postJson("/api/v1/me/delete",
                Map.of("password", PASSWORD, "confirmation", "УДАЛИТЬ"), commenterA)
                .getResponse().getStatus()).isEqualTo(204);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM community_reactions WHERE user_id = ?::uuid",
                Long.class, commenterA.id())).isZero();
        assertThat(reactionRows("COMMUNITY_COMMENT", commentA)).isZero();
        assertReactions(findById(feed(null), postId).get("reactions"),
                "COMMUNITY_POST", postId, 0, 1, null);

        // Erasing the author removes reactions on the author's post and its comments.
        assertThat(postJson("/api/v1/me/delete",
                Map.of("password", PASSWORD, "confirmation", "УДАЛИТЬ"), author)
                .getResponse().getStatus()).isEqualTo(204);
        assertThat(reactionRows("COMMUNITY_POST", postId)).isZero();
        assertThat(reactionRows("COMMUNITY_COMMENT", commentB)).isZero();
        assertThat(reactionRows("COMMUNITY_COMMENT", viewerCommentId)).isZero();
    }

    // --- helpers ---

    private Account register(String prefix) throws Exception {
        String email = "p25-" + prefix + "-" + seq.getAndIncrement() + "@example.com";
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

    private JsonNode feed(Account viewer) throws Exception {
        MvcResult result = getJsonResult(
                "/api/v1/community/posts?cityId=" + MOSCOW_CITY_ID + "&limit=50", viewer);
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        return readJson(result).get("items");
    }

    private JsonNode viewerCommentsAfterBlock(Account viewer, String postId) throws Exception {
        return readJson(getJsonResult("/api/v1/community/posts/" + postId + "/comments?limit=50", viewer))
                .get("items");
    }

    private int reactionRows(String targetType, String targetId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM community_reactions WHERE target_type = ? AND target_id = ?::uuid",
                Integer.class, targetType, targetId);
        return count == null ? 0 : count;
    }

    private static void assertReactions(
            JsonNode reactions,
            String targetType,
            String targetId,
            long support,
            long paw,
            String myReaction
    ) {
        assertThat(reactions).isNotNull();
        assertThat(reactions.get("targetType").asText()).isEqualTo(targetType);
        assertThat(reactions.get("targetId").asText()).isEqualTo(targetId);
        assertThat(reactions.get("counts").get("SUPPORT").asLong()).isEqualTo(support);
        assertThat(reactions.get("counts").get("PAW").asLong()).isEqualTo(paw);
        assertThat(reactions.get("total").asLong()).isEqualTo(support + paw);
        if (myReaction == null) {
            assertThat(reactions.get("myReaction").isNull()).isTrue();
        } else {
            assertThat(reactions.get("myReaction").asText()).isEqualTo(myReaction);
        }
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

    private MvcResult putJson(String path, Object body, Account account) throws Exception {
        return mockMvc.perform(put(path)
                        .header(AUTH, account.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body)))
                .andReturn();
    }

    private MvcResult deleteJson(String path, Account account) throws Exception {
        return mockMvc.perform(delete(path).header(AUTH, account.bearer())).andReturn();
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

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    private JsonNode readJson(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }
}
