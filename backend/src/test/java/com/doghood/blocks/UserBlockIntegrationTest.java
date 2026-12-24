package com.doghood.blocks;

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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "doghood.notifications.scheduling-enabled=false",
        "doghood.rate-limit.enabled=false"
})
@AutoConfigureMockMvc
@Testcontainers
class UserBlockIntegrationTest {

    private static final String AUTH = "Authorization";
    private static final String PASSWORD = "Sup3rSecret!";
    private static final String MOSCOW_CITY_ID = "11111111-1111-4111-8111-111111111111";
    private static final String UNKNOWN_ID = "00000000-0000-4000-8000-000000000000";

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
    void blockingCommunityAuthorHidesFeedMutuallyWithValidationListUnblockExportAndErasure() throws Exception {
        Account authorA = registerAndOnboard("block-a");
        Account authorB = registerAndOnboard("block-b");
        Account authorC = registerAndOnboard("block-c");
        Account moderator = register("block-moderator");
        jdbcTemplate.update("UPDATE app_users SET role = 'MODERATOR' WHERE id = ?", UUID.fromString(moderator.id()));

        String postA = createPost(authorA, "Пост автора A: утренняя прогулка в парке с собакой.");
        String postB1 = createPost(authorB, "Пост автора B: ищем компанию для прогулки в выходные.");
        String postB2 = createPost(authorB, "Второй пост автора B, пока ещё на модерации.");
        String postC = createPost(authorC, "Пост автора C: новая площадка для выгула собак.");
        approve(moderator, postA);
        approve(moderator, postB1);
        approve(moderator, postC);

        // Anonymous and unauthenticated calls stay protected.
        mockMvc.perform(get("/api/v1/blocks")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/blocks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("targetType", "COMMUNITY_POST", "targetId", postB1))))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/v1/blocks/" + UNKNOWN_ID)).andExpect(status().isUnauthorized());

        // Baseline feed: all published posts are visible.
        assertThat(feedIds(authorA)).containsExactlyInAnyOrder(postA, postB1, postC);
        assertThat(feedIds(authorB)).containsExactlyInAnyOrder(postA, postB1, postC);
        assertThat(feedIds(null)).containsExactlyInAnyOrder(postA, postB1, postC);

        // Validation: pending/unknown/own posts; invalid body; rejected input is not echoed.
        assertError(postBlock(authorA, "COMMUNITY_POST", postB2), 404, "block_target_not_found");
        assertError(postBlock(authorA, "COMMUNITY_POST", UNKNOWN_ID), 404, "block_target_not_found");
        assertError(postBlock(authorA, "COMMUNITY_POST", postA), 400, "block_own_content");
        MvcResult invalidType = postJson("/api/v1/blocks", Map.of(
                "targetType", "LOST_PET_REPORT", "targetId", postB1
        ), authorA);
        assertThat(invalidType.getResponse().getStatus()).isEqualTo(400);
        assertThat(readJson(invalidType).get("code").asText()).isEqualTo("invalid_request");
        MvcResult missing = postJson("/api/v1/blocks", Map.of("targetType", "COMMUNITY_POST"), authorA);
        assertThat(missing.getResponse().getStatus()).isEqualTo(400);
        assertThat(readJson(missing).get("code").asText()).isEqualTo("validation_error");

        // Block B via B's published post: response exposes no author/post identity.
        MvcResult blocked = postBlock(authorA, "COMMUNITY_POST", postB1);
        assertThat(blocked.getResponse().getStatus()).isEqualTo(201);
        JsonNode blockJson = readJson(blocked);
        String blockId = blockJson.get("id").asText();
        assertThat(blockJson.get("targetType").asText()).isEqualTo("COMMUNITY_POST");
        assertThat(blockJson.get("createdAt").asText()).isNotBlank();
        String blockText = blocked.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(blockText)
                .doesNotContain(authorB.id())
                .doesNotContain(authorB.email())
                .doesNotContain(postB1)
                .doesNotContain("blockedUserId")
                .doesNotContain("blocked_id")
                .doesNotContain("targetId");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM user_blocks WHERE blocker_id = ?::uuid AND blocked_id = ?::uuid "
                        + "AND target_type = 'COMMUNITY_POST' AND target_id = ?::uuid",
                Integer.class, authorA.id(), authorB.id(), postB1)).isEqualTo(1);

        // Mutual hiding in the city feed: A hides B, B hides A; C and guests unaffected.
        assertThat(feedIds(authorA)).containsExactlyInAnyOrder(postA, postC);
        assertThat(feedTotal(authorA)).isEqualTo(2);
        assertThat(feedIds(authorB)).containsExactlyInAnyOrder(postB1, postC);
        assertThat(feedTotal(authorB)).isEqualTo(2);
        assertThat(feedIds(authorC)).containsExactlyInAnyOrder(postA, postB1, postC);
        assertThat(feedIds(null)).containsExactlyInAnyOrder(postA, postB1, postC);
        Set<String> aFirstPage = new HashSet<>();
        aFirstPage.addAll(feedIds(authorA, "limit", "1", "offset", "0"));
        assertThat(aFirstPage).hasSize(1).isSubsetOf(postA, postC);
        Set<String> aSecondPage = feedIds(authorA, "limit", "1", "offset", "1");
        assertThat(aSecondPage).hasSize(1).isSubsetOf(postA, postC);
        assertThat(aFirstPage).doesNotContainAnyElementsOf(aSecondPage);

        // A newly approved post of a blocked author stays hidden too.
        approve(moderator, postB2);
        assertThat(feedIds(authorA)).containsExactlyInAnyOrder(postA, postC);
        assertThat(feedIds(authorB)).containsExactlyInAnyOrder(postB1, postB2, postC);
        assertThat(feedTotal(authorB)).isEqualTo(3);

        // Own posts stay visible in own list.
        mockMvc.perform(get("/api/v1/community/posts/mine").header(AUTH, authorA.bearer()))
                .andExpect(status().isOk());
        assertThat(readList(readJson(mockMvc.perform(get("/api/v1/community/posts/mine")
                        .header(AUTH, authorA.bearer()))
                .andExpect(status().isOk())
                .andReturn())))
                .contains(postA);

        // Duplicate block and attempts to use another author's block.
        assertError(postBlock(authorA, "COMMUNITY_POST", postB1), 409, "block_already_exists");
        assertError(postBlock(authorA, "COMMUNITY_POST", postB2), 409, "block_already_exists");
        assertError(mockMvc.perform(delete("/api/v1/blocks/" + blockId).header(AUTH, authorB.bearer())),
                404, "block_not_found");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM user_blocks WHERE id = ?::uuid", Integer.class, blockId)).isEqualTo(1);

        // Listing is owner-only and identity-free.
        MvcResult listA = mockMvc.perform(get("/api/v1/blocks").header(AUTH, authorA.bearer()))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode blocksA = readJson(listA);
        assertThat(blocksA.size()).isEqualTo(1);
        assertThat(blocksA.get(0).get("id").asText()).isEqualTo(blockId);
        assertThat(blocksA.get(0).get("targetType").asText()).isEqualTo("COMMUNITY_POST");
        assertThat(listA.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain(authorB.id())
                .doesNotContain(authorB.email())
                .doesNotContain(postB1);
        JsonNode blocksB = readJson(mockMvc.perform(get("/api/v1/blocks").header(AUTH, authorB.bearer()))
                .andExpect(status().isOk())
                .andReturn());
        assertThat(blocksB.size()).isZero();

        // Export contains own block safely; the blocked user's export does not.
        JsonNode exportA = readJson(mockMvc.perform(get("/api/v1/me/export").header(AUTH, authorA.bearer()))
                .andExpect(status().isOk())
                .andReturn());
        assertThat(exportA.get("blockedAuthors").size()).isEqualTo(1);
        assertThat(exportA.get("blockedAuthors").get(0).get("targetType").asText()).isEqualTo("COMMUNITY_POST");
        assertThat(exportA.get("blockedAuthors").toString())
                .doesNotContain(authorB.id())
                .doesNotContain(authorB.email())
                .doesNotContain(postB1);
        JsonNode exportB = readJson(mockMvc.perform(get("/api/v1/me/export").header(AUTH, authorB.bearer()))
                .andExpect(status().isOk())
                .andReturn());
        assertThat(exportB.get("blockedAuthors").size()).isZero();

        // Unblock restores the feed immediately; deleting again returns 404.
        mockMvc.perform(delete("/api/v1/blocks/" + blockId).header(AUTH, authorA.bearer()))
                .andExpect(status().isNoContent());
        assertThat(feedIds(authorA)).containsExactlyInAnyOrder(postA, postB1, postB2, postC);
        assertThat(feedIds(authorB)).containsExactlyInAnyOrder(postA, postB1, postB2, postC);
        assertThat(readJson(mockMvc.perform(get("/api/v1/blocks").header(AUTH, authorA.bearer()))
                .andExpect(status().isOk())
                .andReturn()).size()).isZero();
        assertError(mockMvc.perform(delete("/api/v1/blocks/" + blockId).header(AUTH, authorA.bearer())),
                404, "block_not_found");

        // Account erasure removes blocks in both directions.
        String secondBlockId = readJson(postBlock(authorA, "COMMUNITY_POST", postB1)).get("id").asText();
        mockMvc.perform(post("/api/v1/me/delete")
                        .header(AUTH, authorA.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("password", PASSWORD, "confirmation", "УДАЛИТЬ"))))
                .andExpect(status().isNoContent());
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM user_blocks WHERE id = ?::uuid", Integer.class, secondBlockId)).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM user_blocks WHERE blocker_id = ?::uuid OR blocked_id = ?::uuid",
                Integer.class, authorA.id(), authorA.id())).isZero();
        // B's feed is back to its own posts and C's post (A's post was erased with the account).
        assertThat(feedIds(authorB)).containsExactlyInAnyOrder(postB1, postB2, postC);
    }

    // --- helpers ---

    private MvcResult postBlock(Account blocker, String targetType, String targetId) throws Exception {
        return postJson("/api/v1/blocks", Map.of("targetType", targetType, "targetId", targetId), blocker);
    }

    private MvcResult postJson(String path, Object body, Account account) throws Exception {
        return mockMvc.perform(post(path)
                        .header(AUTH, account.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body)))
                .andReturn();
    }

    private Set<String> feedIds(Account viewer, String... extraParams) throws Exception {
        MockHttpServletRequestBuilder request = get("/api/v1/community/posts");
        if (viewer != null) {
            request.header(AUTH, viewer.bearer());
        } else {
            request.param("cityId", MOSCOW_CITY_ID);
        }
        for (int i = 0; i + 1 < extraParams.length; i += 2) {
            request.param(extraParams[i], extraParams[i + 1]);
        }
        MvcResult result = mockMvc.perform(request).andExpect(status().isOk()).andReturn();
        return ids(readJson(result).get("items"));
    }

    private long feedTotal(Account viewer) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/community/posts").header(AUTH, viewer.bearer()))
                .andExpect(status().isOk())
                .andReturn();
        return readJson(result).get("total").asLong();
    }

    private Set<String> ids(JsonNode items) {
        Set<String> result = new HashSet<>();
        for (JsonNode item : items) {
            result.add(item.get("id").asText());
        }
        return result;
    }

    private Set<String> readList(JsonNode items) {
        return ids(items);
    }

    private void assertError(MvcResult result, int status, String code) throws Exception {
        assertThat(result.getResponse().getStatus()).isEqualTo(status);
        assertThat(readJson(result).get("code").asText()).isEqualTo(code);
    }

    private void assertError(org.springframework.test.web.servlet.ResultActions actions, int status, String code)
            throws Exception {
        assertError(actions.andReturn(), status, code);
    }

    private Account register(String prefix) throws Exception {
        String email = "p21-" + prefix + "-" + seq.getAndIncrement() + "@example.com";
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

    private String createPost(Account author, String body) throws Exception {
        MvcResult created = postJson("/api/v1/community/posts", Map.of("body", body), author);
        assertThat(created.getResponse().getStatus()).isEqualTo(201);
        return readJson(created).get("id").asText();
    }

    private void approve(Account moderator, String postId) throws Exception {
        mockMvc.perform(post("/api/v1/moderation/community-posts/" + postId + "/approve")
                        .header(AUTH, moderator.bearer()))
                .andExpect(status().isOk());
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    private JsonNode readJson(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }
}
