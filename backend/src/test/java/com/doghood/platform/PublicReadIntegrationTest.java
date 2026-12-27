package com.doghood.platform;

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
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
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
class PublicReadIntegrationTest {

    private static final String AUTH = "Authorization";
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

    private final AtomicInteger emailSeq = new AtomicInteger(1);

    record Account(String id, String email, String token) {
    }

    @Test
    void anonymousCanReadPublishedPlacesReviewsAndCannotSeePendingOrWrite() throws Exception {
        Account owner = registerVerified("places-owner");
        Account moderator = registerModerator("places-moderator");
        onboard(owner, firstCityId());

        List<Map<String, Object>> suggestions = List.of(
                Map.of("name", "Публичное место P05", "categorySlug", "park",
                        "address", "ул. Публичная, 1", "lat", 55.03, "lon", 82.92,
                        "description", "Синтетическое место для публичного чтения."),
                Map.of("name", "Скрытое место P05", "categorySlug", "park",
                        "address", "ул. Скрытая, 2", "lat", 55.04, "lon", 82.93,
                        "description", "Ожидает модерации и не должно быть публичным.")
        );
        MvcResult createdPlace = postJson("/api/v1/places/suggestions", suggestions.get(0), owner.token());
        assertThat(createdPlace.getResponse().getStatus()).isEqualTo(201);
        String suggestionId = readJson(createdPlace).get("id").asText();
        String placeId = readJson(createdPlace).get("placeId").asText();
        MvcResult pendingPlace = postJson("/api/v1/places/suggestions", suggestions.get(1), owner.token());
        assertThat(pendingPlace.getResponse().getStatus()).isEqualTo(201);
        String hiddenPlaceId = readJson(pendingPlace).get("placeId").asText();

        // Categories and pending place are not leaked before approval.
        MvcResult categories = anonymousGet("/api/v1/places/categories");
        assertThat(categories.getResponse().getStatus()).isEqualTo(200);
        assertThat(readJson(categories).size()).isGreaterThan(0);
        MvcResult hidden = anonymousGet("/api/v1/places/" + hiddenPlaceId);
        assertThat(hidden.getResponse().getStatus()).isEqualTo(404);
        assertThat(readJson(hidden).get("code").asText()).isEqualTo("place_not_found");

        assertThat(postJson("/api/v1/moderation/place-suggestions/" + suggestionId + "/approve",
                null, moderator.token()).getResponse().getStatus()).isEqualTo(200);

        // Anonymous catalog reads work.
        MvcResult nearby = mockMvc.perform(get("/api/v1/places/nearby")
                        .param("lat", "55.03")
                        .param("lon", "82.92")
                        .param("radiusMeters", "5000"))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(containsId(readJson(nearby).get("items"), placeId)).isTrue();

        MvcResult detail = anonymousGet("/api/v1/places/" + placeId);
        assertThat(detail.getResponse().getStatus()).isEqualTo(200);
        assertThat(readJson(detail).get("id").asText()).isEqualTo(placeId);
        assertThat(readJson(detail).get("name").asText()).isEqualTo("Публичное место P05");
        assertThat(readJson(detail).get("demo").asBoolean()).isFalse();

        MvcResult emptyReviews = anonymousGet("/api/v1/places/" + placeId + "/reviews");
        assertThat(emptyReviews.getResponse().getStatus()).isEqualTo(200);
        assertThat(readJson(emptyReviews).get("total").asInt()).isEqualTo(0);

        // Review creation is authenticated; pending review is hidden until approved.
        MvcResult reviewCreated = postJson("/api/v1/places/" + placeId + "/reviews",
                Map.of("rating", 5, "text", "Отличное место для прогулки с собакой."), owner.token());
        assertThat(reviewCreated.getResponse().getStatus()).isEqualTo(201);
        String reviewId = readJson(reviewCreated).get("id").asText();
        assertThat(readJson(anonymousGet("/api/v1/places/" + placeId + "/reviews"))
                .get("total").asInt()).isEqualTo(0);

        assertThat(postJson("/api/v1/moderation/reviews/" + reviewId + "/approve",
                null, moderator.token()).getResponse().getStatus()).isEqualTo(200);

        MvcResult publishedReviews = anonymousGet("/api/v1/places/" + placeId + "/reviews");
        assertThat(publishedReviews.getResponse().getStatus()).isEqualTo(200);
        String reviewsText = publishedReviews.getResponse().getContentAsString(StandardCharsets.UTF_8);
        JsonNode reviewPage = readJson(publishedReviews);
        assertThat(reviewPage.get("total").asInt()).isEqualTo(1);
        assertThat(reviewPage.get("averageRating").asDouble()).isEqualTo(5.0);
        assertThat(reviewPage.get("items").get(0).get("rating").asInt()).isEqualTo(5);
        assertThat(reviewPage.get("items").get(0).get("moderationStatus").asText())
                .isEqualTo("PUBLISHED");
        assertThat(reviewsText)
                .doesNotContain(owner.email())
                .doesNotContain(owner.id())
                .doesNotContain("userId");

        // Writes and private/own collections remain protected.
        assertThat(postJson("/api/v1/places/" + placeId + "/reviews",
                Map.of("rating", 4, "text", "Анонимный отзыв не должен пройти."), null)
                .getResponse().getStatus()).isEqualTo(401);
        assertThat(anonymousGet("/api/v1/places/" + placeId + "/reviews/me")
                .getResponse().getStatus()).isEqualTo(401);
        assertThat(anonymousGet("/api/v1/places/suggestions").getResponse().getStatus())
                .isEqualTo(401);
        assertThat(postJson("/api/v1/places/suggestions", suggestions.get(0), null)
                .getResponse().getStatus()).isEqualTo(401);
        MvcResult missing = anonymousGet("/api/v1/places/" + UUID.randomUUID());
        assertThat(missing.getResponse().getStatus()).isEqualTo(404);
        assertThat(readJson(missing).get("code").asText()).isEqualTo("place_not_found");
    }

    @Test
    void anonymousPublicDogCardIsAvailableOnlyAfterOwnerOptIn() throws Exception {
        Account owner = registerVerified("dog-owner");
        String notes = "Секретные заметки владельца о характере собаки";
        MvcResult dogCreated = postJson("/api/v1/dogs", Map.of(
                "name", "Карди",
                "breed", "Корги",
                "sex", "MALE",
                "birthDate", LocalDate.now().minusYears(2).toString(),
                "notes", notes
        ), owner.token());
        assertThat(dogCreated.getResponse().getStatus()).isEqualTo(201);
        String dogId = readJson(dogCreated).get("id").asText();

        MvcResult hidden = anonymousGet("/api/v1/public/dogs/" + dogId);
        assertThat(hidden.getResponse().getStatus()).isEqualTo(404);
        assertThat(readJson(hidden).get("code").asText()).isEqualTo("dog_not_found");

        mockMvc.perform(patch("/api/v1/dogs/" + dogId + "/visibility")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("publicProfile", true))))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/api/v1/dogs/" + dogId + "/visibility")
                        .header(AUTH, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("publicProfile", true))))
                .andExpect(status().isOk());

        MvcResult publicCard = anonymousGet("/api/v1/public/dogs/" + dogId);
        assertThat(publicCard.getResponse().getStatus()).isEqualTo(200);
        JsonNode card = readJson(publicCard);
        String cardText = publicCard.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(card.get("id").asText()).isEqualTo(dogId);
        assertThat(card.get("name").asText()).isEqualTo("Карди");
        assertThat(card.get("breed").asText()).isEqualTo("Корги");
        assertThat(card.get("sex").asText()).isEqualTo("MALE");
        assertThat(card.has("ageMonths")).isTrue();
        assertThat(card.has("notes")).isFalse();
        assertThat(card.has("birthDate")).isFalse();
        assertThat(card.has("ownerId")).isFalse();
        assertThat(cardText)
                .doesNotContain(notes)
                .doesNotContain(owner.email())
                .doesNotContain(owner.id());

        assertThat(anonymousGet("/api/v1/dogs/" + dogId).getResponse().getStatus())
                .isEqualTo(401);
        assertThat(anonymousGet("/api/v1/dogs").getResponse().getStatus()).isEqualTo(401);
        assertThat(anonymousGet("/api/v1/dogs/" + dogId + "/health-events")
                .getResponse().getStatus()).isEqualTo(401);

        // Hiding the card again makes the public URL look identical to a missing dog.
        assertThat(mockMvc.perform(patch("/api/v1/dogs/" + dogId + "/visibility")
                        .header(AUTH, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("publicProfile", false))))
                .andExpect(status().isOk()));
        assertThat(anonymousGet("/api/v1/public/dogs/" + dogId).getResponse().getStatus())
                .isEqualTo(404);
    }

    @Test
    void anonymousCommunityAndLostPetFeedsRequireCityAndHidePendingContent() throws Exception {
        List<String> cities = jdbcTemplate.queryForList(
                "SELECT id::text FROM cities ORDER BY featured_order ASC NULLS LAST, name ASC, id ASC LIMIT 2",
                String.class);
        String city0 = cities.get(0);
        String city1 = cities.get(1);
        Account owner = registerVerified("feed-owner");
        Account other = registerVerified("feed-other");
        Account moderator = registerModerator("feed-moderator");
        onboard(owner, city0);
        onboard(other, city1);

        // Community posts: published visible, pending hidden, city-isolated.
        MvcResult post1 = postJson("/api/v1/community/posts",
                Map.of("body", "Опубликованная городская публикация для гостей."), owner.token());
        assertThat(post1.getResponse().getStatus()).isEqualTo(201);
        String post1Id = readJson(post1).get("id").asText();
        MvcResult pendingPost = postJson("/api/v1/community/posts",
                Map.of("body", "Публикация на модерации, которую не должен видеть гость."), owner.token());
        assertThat(pendingPost.getResponse().getStatus()).isEqualTo(201);
        String pendingPostId = readJson(pendingPost).get("id").asText();
        MvcResult otherPost = postJson("/api/v1/community/posts",
                Map.of("body", "Публикация другого города для проверки фильтра."), other.token());
        assertThat(otherPost.getResponse().getStatus()).isEqualTo(201);
        String otherPostId = readJson(otherPost).get("id").asText();
        for (String postId : new String[]{post1Id, otherPostId}) {
            assertThat(postJson("/api/v1/moderation/community-posts/" + postId + "/approve",
                    null, moderator.token()).getResponse().getStatus()).isEqualTo(200);
        }

        // Lost-pet report: active visible, pending hidden, city-isolated.
        MvcResult report1 = postJson("/api/v1/lost-pet-reports", Map.of(
                "reportType", "LOST",
                "petName", "Рекс",
                "description", "Потерялся пёс около парка, очень ласковый и контактный.",
                "approximateArea", "Район парка",
                "approxLat", 55.123456,
                "approxLon", 82.923456,
                "eventAt", java.time.Instant.now().minusSeconds(3600).toString(),
                "contact", "+7 913 000-00-01"
        ), owner.token());
        assertThat(report1.getResponse().getStatus()).isEqualTo(201);
        String report1Id = readJson(report1).get("id").asText();
        MvcResult pendingReport = postJson("/api/v1/lost-pet-reports", Map.of(
                "reportType", "FOUND",
                "petName", "Найдёныш",
                "description", "Найдена собака в ошейнике, ищем хозяев.",
                "approximateArea", "У метро",
                "eventAt", java.time.Instant.now().minusSeconds(3600).toString(),
                "contact", "+7 913 000-00-01"
        ), owner.token());
        assertThat(pendingReport.getResponse().getStatus()).isEqualTo(201);
        String pendingReportId = readJson(pendingReport).get("id").asText();
        assertThat(postJson("/api/v1/moderation/lost-pet-reports/" + report1Id + "/approve",
                null, moderator.token()).getResponse().getStatus()).isEqualTo(200);

        // Community feed anonymous reads.
        assertCityRequired(anonymousGet("/api/v1/community/posts"));
        assertInvalidFilter(anonymousGet("/api/v1/community/posts?cityId=not-a-uuid"));
        assertInvalidFilter(anonymousGet("/api/v1/community/posts?cityId=" + UUID.randomUUID()));

        MvcResult communityCity0 = anonymousGet("/api/v1/community/posts?cityId=" + city0);
        assertThat(communityCity0.getResponse().getStatus()).isEqualTo(200);
        JsonNode community0 = readJson(communityCity0);
        String community0Text = communityCity0.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(community0.get("total").asInt()).isEqualTo(1);
        assertThat(community0.get("items").get(0).get("id").asText()).isEqualTo(post1Id);
        assertThat(community0Text)
                .doesNotContain(pendingPostId)
                .doesNotContain(otherPostId)
                .doesNotContain(owner.email())
                .doesNotContain(owner.id());

        MvcResult communityCity1 = anonymousGet("/api/v1/community/posts?cityId=" + city1);
        assertThat(communityCity1.getResponse().getStatus()).isEqualTo(200);
        JsonNode community1 = readJson(communityCity1);
        assertThat(community1.get("total").asInt()).isEqualTo(1);
        assertThat(community1.get("items").get(0).get("id").asText()).isEqualTo(otherPostId);

        assertThat(anonymousGet("/api/v1/community/posts/mine").getResponse().getStatus())
                .isEqualTo(401);
        assertThat(postJson("/api/v1/community/posts",
                Map.of("body", "Анонимная публикация не должна создаться."), null)
                .getResponse().getStatus()).isEqualTo(401);
        assertThat(mockMvc.perform(delete("/api/v1/community/posts/" + post1Id))
                .andReturn().getResponse().getStatus()).isEqualTo(401);

        // Lost-pet feed anonymous reads.
        assertCityRequired(anonymousGet("/api/v1/lost-pet-reports"));
        assertInvalidFilter(anonymousGet("/api/v1/lost-pet-reports?cityId=not-a-uuid"));
        assertInvalidFilter(anonymousGet("/api/v1/lost-pet-reports?cityId=" + UUID.randomUUID()));

        MvcResult lostCity0 = anonymousGet("/api/v1/lost-pet-reports?cityId=" + city0);
        assertThat(lostCity0.getResponse().getStatus()).isEqualTo(200);
        JsonNode lost0 = readJson(lostCity0);
        String lost0Text = lostCity0.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(lost0.get("total").asInt()).isEqualTo(1);
        JsonNode lostItem = lost0.get("items").get(0);
        assertThat(lostItem.get("id").asText()).isEqualTo(report1Id);
        assertThat(lostItem.get("approxLat").asDouble()).isEqualTo(55.12);
        assertThat(lostItem.get("approxLon").asDouble()).isEqualTo(82.92);
        assertThat(lost0Text)
                .doesNotContain(pendingReportId)
                .doesNotContain(owner.email())
                .doesNotContain(owner.id())
                .doesNotContain("authorId");

        assertThat(readJson(anonymousGet(
                "/api/v1/lost-pet-reports?cityId=" + city0 + "&type=FOUND")).get("total").asInt())
                .isEqualTo(0);
        assertThat(readJson(anonymousGet(
                "/api/v1/lost-pet-reports?cityId=" + city0 + "&type=LOST")).get("total").asInt())
                .isEqualTo(1);
        assertThat(readJson(anonymousGet(
                "/api/v1/lost-pet-reports?cityId=" + city1)).get("total").asInt())
                .isEqualTo(0);

        MvcResult detail = anonymousGet("/api/v1/lost-pet-reports/" + report1Id);
        assertThat(detail.getResponse().getStatus()).isEqualTo(200);
        assertThat(readJson(detail).get("id").asText()).isEqualTo(report1Id);
        String detailText = detail.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(detailText)
                .doesNotContain(owner.email())
                .doesNotContain(owner.id())
                .doesNotContain("authorId");
        MvcResult hiddenDetail = anonymousGet("/api/v1/lost-pet-reports/" + pendingReportId);
        assertThat(hiddenDetail.getResponse().getStatus()).isEqualTo(404);
        assertThat(readJson(hiddenDetail).get("code").asText())
                .isEqualTo("lost_pet_report_not_found");
        assertThat(anonymousGet("/api/v1/lost-pet-reports/" + UUID.randomUUID())
                .getResponse().getStatus()).isEqualTo(404);

        assertThat(anonymousGet("/api/v1/lost-pet-reports/mine").getResponse().getStatus())
                .isEqualTo(401);
        assertThat(postJson("/api/v1/lost-pet-reports", Map.of(
                "reportType", "LOST", "petName", "Аноним",
                "description", "Анонимное объявление не должно пройти.",
                "approximateArea", "Парк"), null).getResponse().getStatus()).isEqualTo(401);
        assertThat(postJson("/api/v1/lost-pet-reports/" + report1Id + "/close", null, null)
                .getResponse().getStatus()).isEqualTo(401);
        assertThat(anonymousGet("/api/v1/moderation/queue").getResponse().getStatus())
                .isEqualTo(401);
    }

    @Test
    void privateAccountHealthAndAdminEndpointsRemainProtected() throws Exception {
        List<String> privateGets = List.of(
                "/api/v1/me",
                "/api/v1/me/export",
                "/api/v1/dogs",
                "/api/v1/dogs/" + UUID.randomUUID(),
                "/api/v1/dogs/" + UUID.randomUUID() + "/health-events",
                "/api/v1/reminders",
                "/api/v1/appeals/mine",
                "/api/v1/moderation/queue",
                "/api/v1/admin/overview",
                "/api/v1/admin/audit",
                "/api/v1/places/suggestions",
                "/api/v1/community/posts/mine",
                "/api/v1/lost-pet-reports/mine",
                "/api/v1/attachments/" + UUID.randomUUID() + "/download-url"
        );
        for (String path : privateGets) {
            MvcResult result = anonymousGet(path);
            assertThat(result.getResponse().getStatus()).as("GET %s", path).isEqualTo(401);
            assertThat(readJson(result).get("code").asText()).isEqualTo("unauthenticated");
        }

        List<String> privatePosts = List.of(
                "/api/v1/me/delete",
                "/api/v1/dogs",
                "/api/v1/lost-pet-reports",
                "/api/v1/community/posts",
                "/api/v1/appeals",
                "/api/v1/reports",
                "/api/v1/places/suggestions",
                "/api/v1/places/" + UUID.randomUUID() + "/reviews",
                "/api/v1/auth/logout"
        );
        for (String path : privatePosts) {
            MvcResult result = postJson(path, Map.of(), null);
            assertThat(result.getResponse().getStatus()).as("POST %s", path).isEqualTo(401);
            assertThat(readJson(result).get("code").asText()).isEqualTo("unauthenticated");
        }

        assertThat(mockMvc.perform(get("/api/v1/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("unauthenticated")));
        assertThat(mockMvc.perform(get("/api/v1/me").header(AUTH, "Bearer invalid-token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("unauthenticated")));
    }

    // --- helpers ---

    private Account registerVerified(String prefix) throws Exception {
        String email = uniqueEmail(prefix);
        String token = AuthTestSupport.registerVerified(mockMvc, objectMapper, jdbcTemplate, email);
        String id = jdbcTemplate.queryForObject(
                "SELECT id::text FROM app_users WHERE email = ?", String.class, email);
        return new Account(id, email, token);
    }

    private Account registerModerator(String prefix) throws Exception {
        Account account = registerVerified(prefix);
        jdbcTemplate.update("UPDATE app_users SET role = 'MODERATOR' WHERE id = ?",
                UUID.fromString(account.id()));
        return account;
    }

    private void onboard(Account account, String cityId) throws Exception {
        MvcResult result = mockMvc.perform(patch("/api/v1/me/onboarding")
                        .header(AUTH, "Bearer " + account.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("cityId", cityId, "locale", "ru"))))
                .andReturn();
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
    }

    private String firstCityId() {
        return jdbcTemplate.queryForObject(
                "SELECT id::text FROM cities ORDER BY featured_order ASC NULLS LAST, name ASC, id ASC LIMIT 1",
                String.class);
    }

    private MvcResult anonymousGet(String path) throws Exception {
        return mockMvc.perform(get(path)).andReturn();
    }

    private MvcResult postJson(String path, Object body, String token) throws Exception {
        var builder = post(path);
        if (body != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(json(body));
        }
        if (token != null) {
            builder.header(AUTH, "Bearer " + token);
        }
        return mockMvc.perform(builder).andReturn();
    }

    private void assertCityRequired(MvcResult result) throws Exception {
        assertThat(result.getResponse().getStatus()).isEqualTo(400);
        assertThat(readJson(result).get("code").asText()).isEqualTo("city_required");
    }

    private void assertInvalidFilter(MvcResult result) throws Exception {
        assertThat(result.getResponse().getStatus()).isEqualTo(400);
        assertThat(readJson(result).get("code").asText()).isEqualTo("invalid_filter");
    }

    private boolean containsId(JsonNode items, String id) {
        if (items == null || !items.isArray()) {
            return false;
        }
        for (JsonNode item : items) {
            if (id.equals(item.get("id").asText())) {
                return true;
            }
        }
        return false;
    }

    private String uniqueEmail(String prefix) {
        return "p05-public-" + prefix + "-" + emailSeq.getAndIncrement() + "@example.com";
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    private JsonNode readJson(MvcResult result) throws Exception {
        return objectMapper.readTree(
                result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }
}
