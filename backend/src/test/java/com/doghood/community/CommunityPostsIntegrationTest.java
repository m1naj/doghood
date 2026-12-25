package com.doghood.community;

import com.doghood.testsupport.AuthTestSupport;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "doghood.notifications.scheduling-enabled=false",
        "doghood.rate-limit.enabled=false"
})
@AutoConfigureMockMvc
@Testcontainers
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class CommunityPostsIntegrationTest {

    private static final String AUTH = "Authorization";
    private static final String MOSCOW_CITY_ID = "11111111-1111-4111-8111-111111111111";
    private static final String UNKNOWN_ID = "00000000-0000-4000-8000-000000000000";
    private static final String POST1_BODY = "Добрый день! Гуляем с собакой в парке Сокол по утрам.";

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

    @Test
    @Order(1)
    void ownerCreatesPostHiddenUntilModeratorPublishesItInTheCityFeed() throws Exception {
        String owner1 = registerAndOnboard("community-owner1@example.com", null);
        String owner2 = registerAndOnboard("community-owner2@example.com", null);
        String nskOwner = registerAndOnboard("community-nsk@example.com", "Новосиб");
        String fresh = register("community-fresh@example.com");
        String moderator = registerModerator("community-moderator@example.com");
        String moderatorId = jdbcTemplate.queryForObject(
                "SELECT id::text FROM app_users WHERE email = ?", String.class,
                "community-moderator@example.com");

        TestState.owner1 = owner1;
        TestState.owner2 = owner2;
        TestState.nskOwner = nskOwner;
        TestState.fresh = fresh;
        TestState.moderator = moderator;
        TestState.moderatorId = moderatorId;

        // Anonymous access can read the public feed with a cityId, but cannot create or use own lists.
        mockMvc.perform(post("/api/v1/community/posts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("body", POST1_BODY))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("unauthenticated"));
        mockMvc.perform(get("/api/v1/community/posts"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("city_required"));
        mockMvc.perform(get("/api/v1/community/posts/mine")).andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/v1/community/posts/" + UNKNOWN_ID)).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/moderation/queue")).andExpect(status().isUnauthorized());

        // Feed and creation require a completed city profile; own list does not.
        mockMvc.perform(post("/api/v1/community/posts")
                        .header(AUTH, fresh)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("body", POST1_BODY))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("profile_city_required"));
        mockMvc.perform(get("/api/v1/community/posts").header(AUTH, fresh))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("profile_city_required"));
        mockMvc.perform(get("/api/v1/community/posts/mine").header(AUTH, fresh))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        // Validation; rejected values are not echoed.
        List<String> invalidBodies = List.of(
                json(Map.of("body", "short")),
                json(Map.of("body", "          ")),
                json(Map.of("body", "  коротко  ")),
                json(Map.of("body", "а".repeat(2001))),
                "{}"
        );
        for (String invalid : invalidBodies) {
            mockMvc.perform(post("/api/v1/community/posts")
                            .header(AUTH, owner1)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(invalid))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("validation_error"));
        }
        mockMvc.perform(post("/api/v1/community/posts")
                        .header(AUTH, owner1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{not-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"));

        // Valid post starts hidden and pending moderation, with a trimmed body.
        MvcResult created = mockMvc.perform(post("/api/v1/community/posts")
                        .header(AUTH, owner1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("body", "  " + POST1_BODY + "  "))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.body").value(POST1_BODY))
                .andExpect(jsonPath("$.status").value("NEEDS_REVIEW"))
                .andExpect(jsonPath("$.cityId").value(MOSCOW_CITY_ID))
                .andExpect(jsonPath("$.cityName").value("Москва"))
                .andExpect(jsonPath("$.publishedAt").value(nullValue()))
                .andExpect(jsonPath("$.moderatedAt").value(nullValue()))
                .andReturn();
        String createdText = created.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(createdText).doesNotContain("community-owner1@example.com", "authorId");
        assertThat(readJson(created).get("author").get("username").asText())
                .matches("^user_[0-9a-f]{12}$");
        String post1Id = readJson(created).get("id").asText();
        TestState.post1Id = post1Id;

        mockMvc.perform(get("/api/v1/community/posts/mine").header(AUTH, owner1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(post1Id))
                .andExpect(jsonPath("$[0].status").value("NEEDS_REVIEW"));
        mockMvc.perform(get("/api/v1/community/posts/mine").header(AUTH, owner2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get("/api/v1/community/posts").header(AUTH, owner1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.items.length()").value(0));
        mockMvc.perform(get("/api/v1/community/posts").header(AUTH, owner2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));

        // Only moderators/admins can see the queue and decide.
        mockMvc.perform(get("/api/v1/moderation/queue").header(AUTH, owner1))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("forbidden"));
        mockMvc.perform(post("/api/v1/moderation/community-posts/" + post1Id + "/approve")
                        .header(AUTH, owner1))
                .andExpect(status().isForbidden());

        MvcResult queue = mockMvc.perform(get("/api/v1/moderation/queue")
                        .header(AUTH, moderator)
                        .param("type", "COMMUNITY_POST"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].type").value("COMMUNITY_POST"))
                .andExpect(jsonPath("$.items[0].id").value(post1Id))
                .andExpect(jsonPath("$.items[0].place").value(nullValue()))
                .andExpect(jsonPath("$.items[0].review").value(nullValue()))
                .andExpect(jsonPath("$.items[0].lostPet").value(nullValue()))
                .andExpect(jsonPath("$.items[0].communityPost.postId").value(post1Id))
                .andExpect(jsonPath("$.items[0].communityPost.body").value(POST1_BODY))
                .andExpect(jsonPath("$.items[0].communityPost.cityName").value("Москва"))
                .andReturn();
        assertThat(queue.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("community-owner1@example.com", "authorId");
        mockMvc.perform(get("/api/v1/moderation/queue").header(AUTH, moderator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].type").value("COMMUNITY_POST"));
        mockMvc.perform(get("/api/v1/moderation/queue")
                        .header(AUTH, moderator)
                        .param("type", "PLACE_SUGGESTION"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.items.length()").value(0));
        mockMvc.perform(get("/api/v1/moderation/queue")
                        .header(AUTH, moderator)
                        .param("type", "UNKNOWN"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_filter"));
        mockMvc.perform(get("/api/v1/moderation/queue")
                        .header(AUTH, moderator)
                        .param("limit", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_filter"));

        mockMvc.perform(post("/api/v1/moderation/community-posts/" + UNKNOWN_ID + "/approve")
                        .header(AUTH, moderator))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("post_not_found"));
        mockMvc.perform(post("/api/v1/moderation/community-posts/not-a-uuid/approve")
                        .header(AUTH, moderator))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"));

        // Approval publishes the post into the city-local feed.
        MvcResult approved = mockMvc.perform(post("/api/v1/moderation/community-posts/" + post1Id + "/approve")
                        .header(AUTH, moderator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("COMMUNITY_POST"))
                .andExpect(jsonPath("$.id").value(post1Id))
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.decidedAt").isNotEmpty())
                .andReturn();
        String decidedAt = readJson(approved).get("decidedAt").asText();
        mockMvc.perform(post("/api/v1/moderation/community-posts/" + post1Id + "/approve")
                        .header(AUTH, moderator))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("moderation_conflict"));
        mockMvc.perform(post("/api/v1/moderation/community-posts/" + post1Id + "/reject")
                        .header(AUTH, moderator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"SPAM\",\"comment\":\"Нарушение правил\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("moderation_conflict"));

        mockMvc.perform(get("/api/v1/community/posts").header(AUTH, owner2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.limit").value(20))
                .andExpect(jsonPath("$.offset").value(0))
                .andExpect(jsonPath("$.items[0].id").value(post1Id))
                .andExpect(jsonPath("$.items[0].body").value(POST1_BODY))
                .andExpect(jsonPath("$.items[0].status").value("PUBLISHED"))
                .andExpect(jsonPath("$.items[0].publishedAt").value(decidedAt))
                .andExpect(jsonPath("$.items[0].cityName").value("Москва"))
                .andExpect(jsonPath("$.items[0].authorId").doesNotExist());
        mockMvc.perform(get("/api/v1/community/posts").header(AUTH, nskOwner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.items.length()").value(0));
        mockMvc.perform(get("/api/v1/community/posts/mine").header(AUTH, owner1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(post1Id))
                .andExpect(jsonPath("$[0].status").value("PUBLISHED"))
                .andExpect(jsonPath("$[0].publishedAt").value(decidedAt));

        for (String[] invalid : new String[][]{
                {"limit", "0"}, {"limit", "51"}, {"limit", "abc"},
                {"offset", "-1"}, {"offset", "10001"}, {"offset", "abc"}
        }) {
            mockMvc.perform(get("/api/v1/community/posts")
                            .header(AUTH, owner2)
                            .param(invalid[0], invalid[1]))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("invalid_filter"));
        }
    }

    @Test
    @Order(2)
    void authorDeletesOwnPostsRejectedPostsStayHiddenAndFeedPagesStably() throws Exception {
        String owner1 = TestState.owner1;
        String owner2 = TestState.owner2;
        String nskOwner = TestState.nskOwner;
        String moderator = TestState.moderator;
        String post1Id = TestState.post1Id;

        // Pending post: foreign delete is hidden behind 404; author can delete it.
        String post2Id = createPost(owner1, "Второй тестовый пост сообщества, который удалим до модерации.");
        mockMvc.perform(delete("/api/v1/community/posts/" + post2Id).header(AUTH, owner2))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("post_not_found"));
        mockMvc.perform(delete("/api/v1/community/posts/" + post2Id).header(AUTH, owner1))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/api/v1/moderation/community-posts/" + post2Id + "/approve")
                        .header(AUTH, moderator))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("post_not_found"));

        // Rejected posts are visible only in the author's own list and can be deleted.
        String post3Id = createPost(owner1, "Третий пост, который модератор отклонит без публикации.");
        mockMvc.perform(post("/api/v1/moderation/community-posts/" + post3Id + "/reject")
                        .header(AUTH, moderator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"SPAM\",\"comment\":\"Нарушение правил\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));
        mockMvc.perform(post("/api/v1/moderation/community-posts/" + post3Id + "/approve")
                        .header(AUTH, moderator))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/api/v1/moderation/community-posts/" + post3Id + "/reject")
                        .header(AUTH, moderator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"SPAM\",\"comment\":\"Нарушение правил\"}"))
                .andExpect(status().isConflict());
        mockMvc.perform(get("/api/v1/community/posts").header(AUTH, owner2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[*].id", not(hasItem(post3Id))));
        mockMvc.perform(get("/api/v1/community/posts/mine").header(AUTH, owner1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(post3Id))
                .andExpect(jsonPath("$[0].status").value("REJECTED"))
                .andExpect(jsonPath("$[0].publishedAt").value(nullValue()));
        mockMvc.perform(delete("/api/v1/community/posts/" + post3Id).header(AUTH, owner2))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/v1/community/posts/" + post3Id).header(AUTH, owner1))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/v1/community/posts/not-a-uuid").header(AUTH, owner1))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"));
        mockMvc.perform(delete("/api/v1/community/posts/" + UNKNOWN_ID).header(AUTH, owner1))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("post_not_found"));

        // More published posts: newest publication first and stable offset paging.
        String post4Id = createPost(owner1, "Четвёртый пост: утренние прогулки в парке у пруда.");
        String post5Id = createPost(owner1, "Пятый пост: ищем компанию для прогулок по выходным.");
        approve(moderator, post4Id);
        approve(moderator, post5Id);
        mockMvc.perform(get("/api/v1/community/posts").header(AUTH, owner2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items.length()").value(3))
                .andExpect(jsonPath("$.items[0].id").value(post5Id))
                .andExpect(jsonPath("$.items[1].id").value(post4Id))
                .andExpect(jsonPath("$.items[2].id").value(post1Id));
        mockMvc.perform(get("/api/v1/community/posts")
                        .header(AUTH, owner2)
                        .param("limit", "2")
                        .param("offset", "0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.limit").value(2))
                .andExpect(jsonPath("$.offset").value(0))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].id").value(post5Id))
                .andExpect(jsonPath("$.items[1].id").value(post4Id));
        mockMvc.perform(get("/api/v1/community/posts")
                        .header(AUTH, owner2)
                        .param("limit", "1")
                        .param("offset", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(post1Id));
        mockMvc.perform(get("/api/v1/community/posts")
                        .header(AUTH, owner2)
                        .param("offset", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items.length()").value(0));

        // Another author's post and another city's post.
        String post6Id = createPost(owner2, "Пост второго автора: сегодня гуляли у реки, собака довольна.");
        approve(moderator, post6Id);
        mockMvc.perform(get("/api/v1/community/posts").header(AUTH, owner1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(4))
                .andExpect(jsonPath("$.items[0].id").value(post6Id));
        mockMvc.perform(get("/api/v1/community/posts/mine").header(AUTH, owner2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(post6Id))
                .andExpect(jsonPath("$[0].status").value("PUBLISHED"));
        String post7Id = createPost(nskOwner, "Новосибирский пост: первый снег и прогулка в сквере.");
        approve(moderator, post7Id);
        mockMvc.perform(get("/api/v1/community/posts").header(AUTH, nskOwner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(post7Id));
        mockMvc.perform(get("/api/v1/community/posts").header(AUTH, owner1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(4))
                .andExpect(jsonPath("$.items[*].id", not(hasItem(post7Id))));

        // Deleting a published post removes it from the feed and own list.
        mockMvc.perform(delete("/api/v1/community/posts/" + post1Id).header(AUTH, owner2))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("post_not_found"));
        mockMvc.perform(delete("/api/v1/community/posts/" + post1Id).header(AUTH, owner1))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/community/posts").header(AUTH, owner2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items[*].id", not(hasItem(post1Id))));
        mockMvc.perform(get("/api/v1/community/posts/mine").header(AUTH, owner1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", not(hasItem(post1Id))));
        mockMvc.perform(delete("/api/v1/community/posts/" + post1Id).header(AUTH, owner1))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("post_not_found"));

        // Audit: 5 publishes + 1 reject, only ids/codes, failed repeats add nothing.
        List<Map<String, Object>> audit = jdbcTemplate.queryForList(
                "SELECT action, target_type, target_id::text AS target_id FROM moderation_actions "
                        + "WHERE moderator_id = ?::uuid ORDER BY created_at",
                TestState.moderatorId);
        assertThat(audit).hasSize(6);
        assertThat(audit).extracting(row -> row.get("action"))
                .filteredOn(action -> "COMMUNITY_POST_PUBLISHED".equals(action))
                .hasSize(5);
        assertThat(audit).extracting(row -> row.get("action"))
                .contains("COMMUNITY_POST_REJECTED");
        assertThat(audit).allSatisfy(row ->
                assertThat(row.get("target_type")).isEqualTo("COMMUNITY_POST"));
        assertThat(audit).extracting(row -> row.get("target_id"))
                .containsExactlyInAnyOrder(post1Id, post3Id, post4Id, post5Id, post6Id, post7Id);
        assertThat(objectMapper.writeValueAsString(audit)).doesNotContain("@example.com");
    }

    private static final class TestState {
        private static String owner1;
        private static String owner2;
        private static String nskOwner;
        private static String fresh;
        private static String moderator;
        private static String moderatorId;
        private static String post1Id;
    }

    private String createPost(String bearer, String body) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/community/posts")
                        .header(AUTH, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("body", body))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode node = readJson(result);
        assertThat(node.get("status").asText()).isEqualTo("NEEDS_REVIEW");
        return node.get("id").asText();
    }

    private void approve(String moderator, String postId) throws Exception {
        mockMvc.perform(post("/api/v1/moderation/community-posts/" + postId + "/approve")
                        .header(AUTH, moderator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"));
    }

    private String register(String email) throws Exception {
        return "Bearer " + AuthTestSupport.registerVerified(mockMvc, objectMapper, jdbcTemplate, email);
    }

    private String registerAndOnboard(String email, String cityQuery) throws Exception {
        String bearer = register(email);
        String cityId;
        if (cityQuery == null) {
            cityId = MOSCOW_CITY_ID;
        } else {
            MvcResult cities = mockMvc.perform(get("/api/v1/cities")
                            .header(AUTH, bearer)
                            .param("q", cityQuery))
                    .andExpect(status().isOk())
                    .andReturn();
            cityId = readJson(cities).get(0).get("id").asText();
        }
        mockMvc.perform(patch("/api/v1/me/onboarding")
                        .header(AUTH, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("cityId", cityId, "locale", "ru"))))
                .andExpect(status().isOk());
        return bearer;
    }

    private String registerModerator(String email) throws Exception {
        String bearer = register(email);
        jdbcTemplate.update("UPDATE app_users SET role = 'MODERATOR' WHERE email = ?", email);
        return bearer;
    }

    private JsonNode readJson(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }
}
