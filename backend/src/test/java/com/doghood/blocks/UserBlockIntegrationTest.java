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
                "targetType", "UNKNOWN_TARGET", "targetId", postB1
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

    @Test
    void crossSectionBlockingHidesLostPetsReviewsPublicCardsAndCommunityMutually() throws Exception {
        String cityId = jdbcTemplate.queryForObject(
                "SELECT id::text FROM cities ORDER BY featured_order ASC NULLS LAST, name ASC, id ASC "
                        + "OFFSET 1 LIMIT 1",
                String.class);
        Account authorA = registerAndOnboardCity("cross-a", cityId);
        Account authorB = registerAndOnboardCity("cross-b", cityId);
        Account authorC = registerAndOnboardCity("cross-c", cityId);
        Account moderator = register("cross-moderator");
        jdbcTemplate.update("UPDATE app_users SET role = 'MODERATOR' WHERE id = ?", UUID.fromString(moderator.id()));

        // Published content of A and B in every blockable surface.
        String postA = createPost(authorA, "Кросс-пост A: гуляем в парке каждый вечер.");
        String postB = createPost(authorB, "Кросс-пост B: ищем компанию для прогулки.");
        approve(moderator, postA);
        approve(moderator, postB);

        String reportA = createLostPet(authorA, "LOST", "Бим", "Потерялся Бим около парка, очень ласковый и контактный.");
        String reportB = createLostPet(authorB, "FOUND", "Найда", "Найдена собака около метро, спокойная и контактная.");
        String reportBPending = createLostPet(authorB, "LOST", "Рекс", "Черновик объявления, которое ещё не опубликовано.");
        approveLostPet(moderator, reportA);
        approveLostPet(moderator, reportB);

        String placeId = createApprovedPlace(authorB, moderator);
        String reviewA = createApprovedReview(authorA, moderator, placeId, 4, "Хороший парк для прогулок с собакой.");
        String reviewB = createApprovedReview(authorB, moderator, placeId, 5, "Отличный парк, всегда чисто и много места.");

        String dogA = createDog(authorA, "Альфа", true);
        String dogB = createDog(authorB, "Бета", true);
        String dogBPrivate = createDog(authorB, "Скрытая", false);

        // Validation guards for each new target type.
        assertError(postBlock(authorA, "PLACE_REVIEW", reviewA), 400, "block_own_content");
        assertError(postBlock(authorA, "PLACE_REVIEW", UNKNOWN_ID), 404, "block_target_not_found");
        assertError(postBlock(authorA, "LOST_PET_REPORT", reportA), 400, "block_own_content");
        assertError(postBlock(authorA, "LOST_PET_REPORT", reportBPending), 404, "block_target_not_found");
        assertError(postBlock(authorA, "LOST_PET_REPORT", UNKNOWN_ID), 404, "block_target_not_found");
        assertError(postBlock(authorA, "PUBLIC_DOG_CARD", dogA), 400, "block_own_content");
        assertError(postBlock(authorA, "PUBLIC_DOG_CARD", dogBPrivate), 404, "block_target_not_found");
        assertError(postBlock(authorA, "PUBLIC_DOG_CARD", UNKNOWN_ID), 404, "block_target_not_found");

        // Baseline: all content visible to A, B and guests.
        assertThat(lostPetFeedIds(authorA, cityId)).containsExactlyInAnyOrder(reportA, reportB);
        assertThat(lostPetFeedIds(authorB, cityId)).containsExactlyInAnyOrder(reportA, reportB);
        assertThat(lostPetFeedIds(null, cityId)).containsExactlyInAnyOrder(reportA, reportB);
        assertThat(reviewIds(authorA, placeId)).containsExactlyInAnyOrder(reviewA, reviewB);
        assertThat(reviewIds(authorB, placeId)).containsExactlyInAnyOrder(reviewA, reviewB);
        assertThat(reviewIds(null, placeId)).containsExactlyInAnyOrder(reviewA, reviewB);
        assertThat(publicDogIds(authorA, cityId)).containsExactlyInAnyOrder(dogA, dogB);
        assertThat(publicDogIds(authorB, cityId)).containsExactlyInAnyOrder(dogA, dogB);
        assertThat(publicDogIds(null, cityId)).containsExactlyInAnyOrder(dogA, dogB);

        // 1. Block via a public dog card: mutual hiding across all surfaces.
        MvcResult blockedByCard = postBlock(authorA, "PUBLIC_DOG_CARD", dogB);
        assertThat(blockedByCard.getResponse().getStatus()).isEqualTo(201);
        JsonNode blockJson = readJson(blockedByCard);
        String blockId = blockJson.get("id").asText();
        assertThat(blockJson.get("targetType").asText()).isEqualTo("PUBLIC_DOG_CARD");
        String blockText = blockedByCard.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(blockText)
                .doesNotContain(authorB.id())
                .doesNotContain(authorB.email())
                .doesNotContain(dogB)
                .doesNotContain("targetId");
        assertThat(listBlockTypes(authorA)).containsExactly("PUBLIC_DOG_CARD");

        // Community feed (already P2-1) also respects the cross-section block.
        assertThat(feedIds(authorA)).containsExactly(postA);
        assertThat(feedIds(authorB)).containsExactly(postB);
        assertThat(feedIdsInCity(null, cityId)).containsExactlyInAnyOrder(postA, postB);

        // Lost pets: mutual feed hiding and detail 404 for the hidden pair only.
        assertThat(lostPetFeedIds(authorA, cityId)).containsExactly(reportA);
        assertThat(lostPetFeedTotal(authorA, cityId)).isEqualTo(1);
        assertThat(lostPetFeedIds(authorB, cityId)).containsExactly(reportB);
        assertThat(lostPetFeedTotal(authorB, cityId)).isEqualTo(1);
        assertThat(lostPetFeedIds(authorC, cityId)).containsExactlyInAnyOrder(reportA, reportB);
        assertThat(lostPetFeedIds(null, cityId)).containsExactlyInAnyOrder(reportA, reportB);
        assertError(getWithToken("/api/v1/lost-pet-reports/" + reportB, authorA), 404, "lost_pet_report_not_found");
        assertError(getWithToken("/api/v1/lost-pet-reports/" + reportA, authorB), 404, "lost_pet_report_not_found");
        assertThat(getWithToken("/api/v1/lost-pet-reports/" + reportA, authorA).getResponse().getStatus())
                .isEqualTo(200);
        assertThat(getWithToken("/api/v1/lost-pet-reports/" + reportB, authorC).getResponse().getStatus())
                .isEqualTo(200);
        assertThat(getWithToken("/api/v1/lost-pet-reports/" + reportB, null).getResponse().getStatus())
                .isEqualTo(200);

        // Reviews: hidden in list + total/average recomputed over visible reviews.
        assertThat(reviewIds(authorA, placeId)).containsExactly(reviewA);
        assertThat(reviewPage(authorA, placeId).get("total").asLong()).isEqualTo(1);
        assertThat(reviewPage(authorA, placeId).get("averageRating").asDouble()).isEqualTo(4.0);
        assertThat(reviewIds(authorB, placeId)).containsExactly(reviewB);
        assertThat(reviewPage(authorB, placeId).get("total").asLong()).isEqualTo(1);
        assertThat(reviewPage(authorB, placeId).get("averageRating").asDouble()).isEqualTo(5.0);
        assertThat(reviewIds(authorC, placeId)).containsExactlyInAnyOrder(reviewA, reviewB);
        assertThat(reviewPage(authorC, placeId).get("averageRating").asDouble()).isEqualTo(4.5);
        assertThat(reviewPage(null, placeId).get("averageRating").asDouble()).isEqualTo(4.5);

        // Public dog cards: directory/search hidden mutually; direct link is 404 for the blocked pair.
        assertThat(publicDogIds(authorA, cityId)).containsExactly(dogA);
        assertThat(publicDogIds(authorB, cityId)).containsExactly(dogB);
        assertThat(publicDogIds(authorC, cityId)).containsExactlyInAnyOrder(dogA, dogB);
        assertThat(publicDogIds(null, cityId)).containsExactlyInAnyOrder(dogA, dogB);
        assertThat(publicDogPage(authorA, cityId).get("total").asLong()).isEqualTo(1);
        assertThat(publicDogPage(authorB, cityId).get("total").asLong()).isEqualTo(1);
        assertError(getWithToken("/api/v1/public/dogs/" + dogB, authorA), 404, "dog_not_found");
        assertError(getWithToken("/api/v1/public/dogs/" + dogA, authorB), 404, "dog_not_found");
        assertThat(getWithToken("/api/v1/public/dogs/" + dogB, authorC).getResponse().getStatus()).isEqualTo(200);
        assertThat(getWithToken("/api/v1/public/dogs/" + dogA, null).getResponse().getStatus()).isEqualTo(200);

        // Unblock restores all surfaces.
        mockMvc.perform(delete("/api/v1/blocks/" + blockId).header(AUTH, authorA.bearer()))
                .andExpect(status().isNoContent());
        assertThat(lostPetFeedIds(authorA, cityId)).containsExactlyInAnyOrder(reportA, reportB);
        assertThat(lostPetFeedIds(authorB, cityId)).containsExactlyInAnyOrder(reportA, reportB);
        assertThat(getWithToken("/api/v1/lost-pet-reports/" + reportB, authorA).getResponse().getStatus())
                .isEqualTo(200);
        assertThat(reviewIds(authorA, placeId)).containsExactlyInAnyOrder(reviewA, reviewB);
        assertThat(publicDogIds(authorA, cityId)).containsExactlyInAnyOrder(dogA, dogB);
        assertThat(getWithToken("/api/v1/public/dogs/" + dogB, authorA).getResponse().getStatus())
                .isEqualTo(200);
        assertThat(feedIds(authorA)).containsExactlyInAnyOrder(postA, postB);

        // 2. Block via a lost pet report.
        MvcResult blockedByReport = postBlock(authorA, "LOST_PET_REPORT", reportB);
        assertThat(blockedByReport.getResponse().getStatus()).isEqualTo(201);
        assertThat(readJson(blockedByReport).get("targetType").asText()).isEqualTo("LOST_PET_REPORT");
        String reportBlockId = readJson(blockedByReport).get("id").asText();
        assertThat(listBlockTypes(authorA)).containsExactly("LOST_PET_REPORT");
        assertThat(lostPetFeedIds(authorA, cityId)).containsExactly(reportA);
        assertThat(publicDogIds(authorA, cityId)).containsExactly(dogA);
        assertThat(reviewIds(authorA, placeId)).containsExactly(reviewA);
        mockMvc.perform(delete("/api/v1/blocks/" + reportBlockId).header(AUTH, authorA.bearer()))
                .andExpect(status().isNoContent());

        // 3. Block via a place review.
        MvcResult blockedByReview = postBlock(authorA, "PLACE_REVIEW", reviewB);
        assertThat(blockedByReview.getResponse().getStatus()).isEqualTo(201);
        assertThat(readJson(blockedByReview).get("targetType").asText()).isEqualTo("PLACE_REVIEW");
        String reviewBlockId = readJson(blockedByReview).get("id").asText();
        assertThat(listBlockTypes(authorA)).containsExactly("PLACE_REVIEW");
        assertThat(reviewIds(authorA, placeId)).containsExactly(reviewA);
        assertThat(lostPetFeedIds(authorA, cityId)).containsExactly(reportA);
        assertThat(publicDogIds(authorA, cityId)).containsExactly(dogA);
        assertThat(feedIds(authorA)).containsExactly(postA);
        mockMvc.perform(delete("/api/v1/blocks/" + reviewBlockId).header(AUTH, authorA.bearer()))
                .andExpect(status().isNoContent());
        assertThat(lostPetFeedIds(authorA, cityId)).containsExactlyInAnyOrder(reportA, reportB);
        assertThat(publicDogIds(authorA, cityId)).containsExactlyInAnyOrder(dogA, dogB);
        assertThat(reviewIds(authorA, placeId)).containsExactlyInAnyOrder(reviewA, reviewB);
    }

    // --- helpers ---

    private String createLostPet(Account author, String type, String petName, String description) throws Exception {
        MvcResult created = postJson("/api/v1/lost-pet-reports", Map.of(
                "reportType", type,
                "petName", petName,
                "description", description,
                "approximateArea", "Район парка",
                "eventAt", java.time.Instant.now().minusSeconds(3600).toString(),
                "contact", "+7 913 000-00-01"
        ), author);
        assertThat(created.getResponse().getStatus()).isEqualTo(201);
        return readJson(created).get("id").asText();
    }

    private void approveLostPet(Account moderator, String reportId) throws Exception {
        mockMvc.perform(post("/api/v1/moderation/lost-pet-reports/" + reportId + "/approve")
                        .header(AUTH, moderator.bearer()))
                .andExpect(status().isOk());
    }

    private String createApprovedPlace(Account author, Account moderator) throws Exception {
        MvcResult created = postJson("/api/v1/places/suggestions", Map.of(
                "name", "Парк для проверки блокировок",
                "categorySlug", "park",
                "address", "ул. Тестовая, 1",
                "lat", 55.751,
                "lon", 37.618,
                "description", "Синтетическое место для интеграционного теста."
        ), author);
        assertThat(created.getResponse().getStatus()).isEqualTo(201);
        JsonNode suggestion = readJson(created);
        String suggestionId = suggestion.get("id").asText();
        String placeId = suggestion.get("placeId").asText();
        mockMvc.perform(post("/api/v1/moderation/place-suggestions/" + suggestionId + "/approve")
                        .header(AUTH, moderator.bearer()))
                .andExpect(status().isOk());
        return placeId;
    }

    private String createApprovedReview(
            Account author,
            Account moderator,
            String placeId,
            int rating,
            String text
    ) throws Exception {
        MvcResult created = postJson("/api/v1/places/" + placeId + "/reviews",
                Map.of("rating", rating, "text", text), author);
        assertThat(created.getResponse().getStatus()).isEqualTo(201);
        String reviewId = readJson(created).get("id").asText();
        mockMvc.perform(post("/api/v1/moderation/reviews/" + reviewId + "/approve")
                        .header(AUTH, moderator.bearer()))
                .andExpect(status().isOk());
        return reviewId;
    }

    private String createDog(Account owner, String name, boolean isPublic) throws Exception {
        MvcResult created = postJson("/api/v1/dogs", Map.of(
                "name", name, "breed", "Метис", "sex", "MALE"
        ), owner);
        assertThat(created.getResponse().getStatus()).isEqualTo(201);
        String dogId = readJson(created).get("id").asText();
        if (isPublic) {
            mockMvc.perform(patch("/api/v1/dogs/" + dogId + "/visibility")
                            .header(AUTH, owner.bearer())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of("publicProfile", true))))
                    .andExpect(status().isOk());
        }
        return dogId;
    }

    private MvcResult getWithToken(String path, Account account) throws Exception {
        var request = get(path);
        if (account != null) {
            request.header(AUTH, account.bearer());
        }
        return mockMvc.perform(request).andReturn();
    }

    private Set<String> lostPetFeedIds(Account viewer, String cityId) throws Exception {
        return ids(lostPetFeed(viewer, cityId).get("items"));
    }

    private long lostPetFeedTotal(Account viewer, String cityId) throws Exception {
        return lostPetFeed(viewer, cityId).get("total").asLong();
    }

    private JsonNode lostPetFeed(Account viewer, String cityId) throws Exception {
        MvcResult result = viewer == null
                ? mockMvc.perform(get("/api/v1/lost-pet-reports").param("cityId", cityId))
                        .andExpect(status().isOk()).andReturn()
                : mockMvc.perform(get("/api/v1/lost-pet-reports").header(AUTH, viewer.bearer()))
                        .andExpect(status().isOk()).andReturn();
        return readJson(result);
    }

    private JsonNode reviewPage(Account viewer, String placeId) throws Exception {
        MvcResult result = getWithToken("/api/v1/places/" + placeId + "/reviews", viewer);
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        return readJson(result);
    }

    private Set<String> reviewIds(Account viewer, String placeId) throws Exception {
        return ids(reviewPage(viewer, placeId).get("items"));
    }

    private JsonNode publicDogPage(Account viewer, String cityId) throws Exception {
        MvcResult result = viewer == null
                ? mockMvc.perform(get("/api/v1/public/dogs").param("cityId", cityId))
                        .andExpect(status().isOk()).andReturn()
                : getWithToken("/api/v1/public/dogs", viewer);
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        return readJson(result);
    }

    private Set<String> publicDogIds(Account viewer, String cityId) throws Exception {
        return ids(publicDogPage(viewer, cityId).get("items"));
    }

    private List<String> listBlockTypes(Account account) throws Exception {
        JsonNode list = readJson(mockMvc.perform(get("/api/v1/blocks").header(AUTH, account.bearer()))
                .andExpect(status().isOk()).andReturn());
        List<String> types = new java.util.ArrayList<>();
        for (JsonNode item : list) {
            types.add(item.get("targetType").asText());
        }
        return types;
    }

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
        return feedIdsInCity(viewer, MOSCOW_CITY_ID, extraParams);
    }

    private Set<String> feedIdsInCity(Account viewer, String cityId, String... extraParams) throws Exception {
        MockHttpServletRequestBuilder request = get("/api/v1/community/posts");
        if (viewer != null) {
            request.header(AUTH, viewer.bearer());
        } else {
            request.param("cityId", cityId);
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

    private Account registerAndOnboardCity(String prefix, String cityId) throws Exception {
        Account account = register(prefix);
        mockMvc.perform(patch("/api/v1/me/onboarding")
                        .header(AUTH, account.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("cityId", cityId, "locale", "ru"))))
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
