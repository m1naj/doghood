package com.doghood.places;

import com.doghood.testsupport.AuthTestSupport;
import com.doghood.moderation.domain.ModerationAction;
import com.doghood.moderation.domain.ModerationActionType;
import com.doghood.moderation.domain.ModerationTargetType;
import com.doghood.places.domain.Place;
import com.doghood.places.domain.PlaceCategory;
import com.doghood.places.domain.PlaceSource;
import com.doghood.places.domain.PlaceVerificationStatus;
import com.doghood.places.repo.PlaceCategoryRepository;
import com.doghood.places.repo.PlaceRepository;
import com.doghood.moderation.repo.ModerationActionRepository;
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
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "doghood.places.demo-fixtures-enabled=true",
        "doghood.notifications.scheduling-enabled=false",
        "doghood.rate-limit.enabled=false"
})
@AutoConfigureMockMvc
@Testcontainers
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class PlacesModerationIntegrationTest {

    private static final String AUTH = "Authorization";
    private static final String DEMO_CITY_ID = "11111111-1111-4111-8111-111111111111";
    private static final UUID DEMO_PARK_ID = UUID.fromString("d0000000-0000-4000-8000-000000000001");
    private static final UUID REVIEWABLE_PLACE_ID = UUID.fromString("e5000000-0000-4000-8000-000000000001");
    private static final UUID MISSING_ID = UUID.fromString("00000000-0000-4000-8000-000000000000");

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

    @Autowired
    private PlaceRepository placeRepository;

    @Autowired
    private PlaceCategoryRepository categoryRepository;

    @Autowired
    private ModerationActionRepository moderationActionRepository;

    @Test
    @Order(1)
    void placeSuggestionIsModeratedAuditedAndPublishedForTheCity() throws Exception {
        String owner = registerAndOnboard("suggest-owner@example.com");
        String moderator = registerModerator("suggest-moderator@example.com");

        // Anonymous access is rejected everywhere.
        Map<String, Object> suggestionBody = suggestionBody(
                "Тестовая клиника (интеграционный тест)", "clinic",
                "ул. Тестовая, 10", 55.8000, 37.7000);

        mockMvc.perform(post("/api/v1/places/suggestions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(suggestionBody)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("unauthenticated"));
        mockMvc.perform(get("/api/v1/places/suggestions"))
                .andExpect(status().isUnauthorized());

        // A registered user without a completed profile city cannot suggest a place.
        String fresh = register("suggest-fresh@example.com");
        mockMvc.perform(post("/api/v1/places/suggestions")
                        .header(AUTH, fresh)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(suggestionBody)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("profile_city_required"));

        // Server-side validation; rejected values are never echoed.
        List<String> invalidBodies = List.of(
                json(with(suggestionBody, "categorySlug", "unknown_slug")),
                json(with(suggestionBody, "lat", 91.0)),
                json(with(suggestionBody, "lon", 181.0)),
                json(with(suggestionBody, "name", "а")),
                json(with(suggestionBody, "website", "javascript:alert(1)")),
                json(with(suggestionBody, "address", "   ")),
                "{}",
                "{not-json"
        );
        for (String invalid : invalidBodies) {
            MvcResult result = mockMvc.perform(post("/api/v1/places/suggestions")
                            .header(AUTH, owner)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(invalid))
                    .andExpect(status().isBadRequest())
                    .andReturn();
            String responseBody = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat(responseBody).doesNotContain("unknown_slug", "javascript", "91.0", "181.0");
        }
        MvcResult unknownSlug = mockMvc.perform(post("/api/v1/places/suggestions")
                        .header(AUTH, owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(with(suggestionBody, "categorySlug", "unknown_slug"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_error"))
                .andReturn();
        assertThat(unknownSlug.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("unknown_slug");

        // Valid suggestion: stored as NEEDS_REVIEW, hidden from search and detail.
        MvcResult created = mockMvc.perform(post("/api/v1/places/suggestions")
                        .header(AUTH, owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(suggestionBody)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.name").value("Тестовая клиника (интеграционный тест)"))
                .andExpect(jsonPath("$.category.slug").value("clinic"))
                .andExpect(jsonPath("$.address").value("ул. Тестовая, 10"))
                .andExpect(jsonPath("$.moderatedAt").value(nullValue()))
                .andReturn();
        JsonNode createdJson = readJson(created);
        String suggestionId = createdJson.get("id").asText();
        String placeId = createdJson.get("placeId").asText();
        assertThat(created.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("suggest-owner@example.com", "ownerId", "suggestedBy");

        mockMvc.perform(get("/api/v1/places/nearby")
                        .header(AUTH, owner)
                        .param("lat", "55.80")
                        .param("lon", "37.70")
                        .param("radiusMeters", "500"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
        mockMvc.perform(get("/api/v1/places/{id}", placeId).header(AUTH, owner))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("place_not_found"));
        mockMvc.perform(get("/api/v1/places/{id}", placeId).header(AUTH, moderator))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("place_not_found"));

        mockMvc.perform(get("/api/v1/places/suggestions").header(AUTH, owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(suggestionId))
                .andExpect(jsonPath("$[0].status").value("PENDING"))
                .andExpect(jsonPath("$[0].placeId").value(placeId));
        mockMvc.perform(get("/api/v1/places/suggestions").header(AUTH, moderator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        // Only moderators/admins may see the queue or decide.
        mockMvc.perform(get("/api/v1/moderation/queue").header(AUTH, owner))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("forbidden"));
        mockMvc.perform(post("/api/v1/moderation/place-suggestions/{id}/approve", suggestionId)
                        .header(AUTH, owner))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/moderation/reviews/{id}/approve", MISSING_ID)
                        .header(AUTH, owner))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/moderation/queue"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("unauthenticated"));

        // Queue shows the suggestion without exposing the submitter.
        MvcResult queueResult = mockMvc.perform(get("/api/v1/moderation/queue").header(AUTH, moderator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.limit").value(20))
                .andExpect(jsonPath("$.offset").value(0))
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].type").value("PLACE_SUGGESTION"))
                .andExpect(jsonPath("$.items[0].id").value(suggestionId))
                .andExpect(jsonPath("$.items[0].review").value(nullValue()))
                .andExpect(jsonPath("$.items[0].place.placeId").value(placeId))
                .andExpect(jsonPath("$.items[0].place.name").value("Тестовая клиника (интеграционный тест)"))
                .andExpect(jsonPath("$.items[0].place.category.slug").value("clinic"))
                .andExpect(jsonPath("$.items[0].place.description").value("Описание тестовой карточки"))
                .andExpect(jsonPath("$.items[0].place.visitingRules").value("Правила: только на поводке"))
                .andExpect(jsonPath("$.items[0].place.phone").value("+7 000 000-00-00"))
                .andExpect(jsonPath("$.items[0].place.website").value("https://example.test/clinic"))
                .andExpect(jsonPath("$.items[0].place.openingHours").value("круглосуточно (тест)"))
                .andExpect(jsonPath("$.items[0].place.sourceName").value(nullValue()))
                .andExpect(jsonPath("$.items[0].place.sourceReference").value(nullValue()))
                .andReturn();
        assertThat(queueResult.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("suggest-owner@example.com", "suggestedBy", "ownerId");

        mockMvc.perform(get("/api/v1/moderation/queue")
                        .header(AUTH, moderator)
                        .param("type", "PLACE_SUGGESTION"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1));
        mockMvc.perform(get("/api/v1/moderation/queue")
                        .header(AUTH, moderator)
                        .param("type", "PLACE_REVIEW"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.items", hasSize(0)));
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
        mockMvc.perform(get("/api/v1/moderation/queue")
                        .header(AUTH, moderator)
                        .param("offset", "10001"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_filter"));

        // Approve: card becomes moderated/verified with an actual date and is public.
        mockMvc.perform(post("/api/v1/moderation/place-suggestions/{id}/approve", MISSING_ID)
                        .header(AUTH, moderator))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("suggestion_not_found"));
        MvcResult approved = mockMvc.perform(post("/api/v1/moderation/place-suggestions/{id}/approve", suggestionId)
                        .header(AUTH, moderator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("PLACE_SUGGESTION"))
                .andExpect(jsonPath("$.id").value(suggestionId))
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.decidedAt").isNotEmpty())
                .andReturn();
        String decidedAt = readJson(approved).get("decidedAt").asText();

        mockMvc.perform(post("/api/v1/moderation/place-suggestions/{id}/approve", suggestionId)
                        .header(AUTH, moderator))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("moderation_conflict"));
        mockMvc.perform(post("/api/v1/moderation/place-suggestions/{id}/reject", suggestionId)
                        .header(AUTH, moderator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"SPAM\",\"comment\":\"Нарушение правил\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("moderation_conflict"));

        mockMvc.perform(get("/api/v1/moderation/queue").header(AUTH, moderator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));

        mockMvc.perform(get("/api/v1/places/{id}", placeId).header(AUTH, owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationStatus").value("MODERATOR_VERIFIED"))
                .andExpect(jsonPath("$.source").value("USER_SUGGESTION"))
                .andExpect(jsonPath("$.demo").value(false))
                .andExpect(jsonPath("$.lastVerifiedAt").value(decidedAt))
                .andExpect(jsonPath("$.description").value("Описание тестовой карточки"))
                .andExpect(jsonPath("$.visitingRules").value("Правила: только на поводке"))
                .andExpect(jsonPath("$.phone").value("+7 000 000-00-00"))
                .andExpect(jsonPath("$.website").value("https://example.test/clinic"))
                .andExpect(jsonPath("$.openingHours").value("круглосуточно (тест)"))
                .andExpect(jsonPath("$.sourceName").value(nullValue()))
                .andExpect(jsonPath("$.sourceReference").value(nullValue()))
                .andExpect(jsonPath("$.attributes", hasSize(0)));

        mockMvc.perform(get("/api/v1/places/nearby")
                        .header(AUTH, owner)
                        .param("lat", "55.80")
                        .param("lon", "37.70")
                        .param("radiusMeters", "500"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(placeId))
                .andExpect(jsonPath("$.items[0].verificationStatus").value("MODERATOR_VERIFIED"))
                .andExpect(jsonPath("$.items[0].demo").value(false))
                .andExpect(jsonPath("$.items[0].lastVerifiedAt").value(decidedAt));
        mockMvc.perform(get("/api/v1/places/nearby")
                        .header(AUTH, owner)
                        .param("lat", "55.80")
                        .param("lon", "37.70")
                        .param("radiusMeters", "500")
                        .param("onlyVerified", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(placeId));

        // The author's own list reflects the decision.
        mockMvc.perform(get("/api/v1/places/suggestions").header(AUTH, owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("APPROVED"))
                .andExpect(jsonPath("$[0].moderatedAt").value(decidedAt));

        // Reject flow: a second suggestion stays hidden even after rejection.
        Map<String, Object> second = suggestionBody(
                "Отклонённая тестовая карточка", "shop", "ул. Отклонённая, 11", 55.8002, 37.7002);
        MvcResult secondCreated = mockMvc.perform(post("/api/v1/places/suggestions")
                        .header(AUTH, owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(second)))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode secondJson = readJson(secondCreated);
        String secondSuggestionId = secondJson.get("id").asText();
        String secondPlaceId = secondJson.get("placeId").asText();

        mockMvc.perform(post("/api/v1/moderation/place-suggestions/{id}/reject", secondSuggestionId)
                        .header(AUTH, moderator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"SPAM\",\"comment\":\"Нарушение правил\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));
        mockMvc.perform(post("/api/v1/moderation/place-suggestions/{id}/reject", secondSuggestionId)
                        .header(AUTH, moderator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"SPAM\",\"comment\":\"Нарушение правил\"}"))
                .andExpect(status().isConflict());
        mockMvc.perform(get("/api/v1/places/{id}", secondPlaceId).header(AUTH, owner))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("place_not_found"));
        mockMvc.perform(get("/api/v1/places/nearby")
                        .header(AUTH, owner)
                        .param("lat", "55.80")
                        .param("lon", "37.70")
                        .param("radiusMeters", "500"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(placeId));
        mockMvc.perform(get("/api/v1/places/suggestions").header(AUTH, owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].status").value("REJECTED"))
                .andExpect(jsonPath("$[1].status").value("APPROVED"));

        // Audit trail records the moderator's id and exact decisions (no free text/PII).
        // Failed repeated decisions above must not add extra audit rows.
        List<ModerationAction> actions = moderationActionRepository.findAll();
        UUID moderatorUserId = jdbcTemplate.queryForObject(
                "SELECT id FROM app_users WHERE email = ?", UUID.class, "suggest-moderator@example.com");
        assertThat(actions).hasSize(2);
        assertThat(actions).extracting(ModerationAction::getAction)
                .containsExactlyInAnyOrder(
                        ModerationActionType.PLACE_APPROVED,
                        ModerationActionType.PLACE_REJECTED);
        assertThat(actions).allSatisfy(action -> {
            assertThat(action.getTargetType().name()).isEqualTo("PLACE_SUGGESTION");
            assertThat(action.getModeratorId()).isEqualTo(moderatorUserId);
            assertThat(action.getTargetId().toString()).isIn(suggestionId, secondSuggestionId);
        });
        Long auditCount = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM moderation_actions WHERE moderator_id = ?",
                Long.class, moderatorUserId);
        assertThat(auditCount).isEqualTo(2L);
    }

    @Test
    @Order(2)
    void reviewsAreModeratedAndOnlyPublishedOnesAreVisibleAndAggregated() throws Exception {
        // Public non-demo place created directly in the DB for review checks.
        PlaceCategory clinic = categoryRepository.findBySlug("clinic").orElseThrow();
        Instant now = Instant.parse("2026-12-21T09:00:00Z");
        Instant verifiedAt = Instant.parse("2026-12-10T09:00:00Z");
        placeRepository.save(new Place(
                REVIEWABLE_PLACE_ID,
                UUID.fromString(DEMO_CITY_ID),
                clinic.getId(),
                "Тестовая карточка для отзывов",
                "ул. Отзывная, 20",
                55.7650,
                37.6450,
                "Описание для проверки отзывов",
                "Правила: только на поводке",
                null,
                null,
                null,
                PlaceSource.MODERATOR_IMPORT,
                PlaceVerificationStatus.MODERATOR_VERIFIED,
                null,
                null,
                false,
                verifiedAt,
                now,
                now
        ));

        String authorA = registerAndOnboard("review-author-a@example.com");
        String authorB = registerAndOnboard("review-author-b@example.com");
        String authorC = registerAndOnboard("review-author-c@example.com");
        String moderator = registerModerator("review-moderator@example.com");
        String placeId = REVIEWABLE_PLACE_ID.toString();

        // Published reviews are publicly readable; creating/own review stay authenticated.
        mockMvc.perform(get("/api/v1/places/{id}/reviews", placeId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.items").isEmpty());
        mockMvc.perform(post("/api/v1/places/{id}/reviews", placeId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("rating", 5, "text", "Анонимный отзыв не пройдёт"))))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/places/{id}/reviews/me", placeId))
                .andExpect(status().isUnauthorized());

        // Demo places cannot be reviewed; hidden/missing places stay 404.
        mockMvc.perform(post("/api/v1/places/{id}/reviews", DEMO_PARK_ID)
                        .header(AUTH, authorA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("rating", 5, "text", "Отзыв о демо-парке не нужен"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("review_not_allowed"));
        mockMvc.perform(post("/api/v1/places/{id}/reviews", MISSING_ID)
                        .header(AUTH, authorA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("rating", 5, "text", "Отзыв о несуществующем месте"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("place_not_found"));
        mockMvc.perform(get("/api/v1/places/{id}/reviews", MISSING_ID).header(AUTH, authorA))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("place_not_found"));
        mockMvc.perform(get("/api/v1/places/{id}/reviews", DEMO_PARK_ID).header(AUTH, authorA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.averageRating").value(nullValue()));

        // Validation of rating/text happens before anything is stored.
        String validText = "Тестовый отзыв: место подходит для прогулок с собакой.";
        List<String> invalidReviews = List.of(
                json(Map.of("rating", 0, "text", validText)),
                json(Map.of("rating", 6, "text", validText)),
                json(Map.of("rating", 4, "text", "коротко")),
                json(Map.of("rating", 4, "text", " ".repeat(12))),
                "{\"rating\":\"abc\",\"text\":\"" + validText + "\"}"
        );
        for (String invalid : invalidReviews) {
            mockMvc.perform(post("/api/v1/places/{id}/reviews", placeId)
                            .header(AUTH, authorA)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(invalid))
                    .andExpect(status().isBadRequest());
        }

        // Author A sends a review: it stays private until moderated.
        MvcResult createdA = mockMvc.perform(post("/api/v1/places/{id}/reviews", placeId)
                        .header(AUTH, authorA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("rating", 4, "text", validText))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.placeId").value(placeId))
                .andExpect(jsonPath("$.rating").value(4))
                .andExpect(jsonPath("$.text").value(validText))
                .andExpect(jsonPath("$.moderationStatus").value("NEEDS_REVIEW"))
                .andReturn();
        String reviewAId = readJson(createdA).get("id").asText();
        assertThat(createdA.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("review-author-a@example.com", "userId", "storageKey");
        JsonNode createdAuthor = readJson(createdA).get("author");
        assertThat(createdAuthor.get("username").asText()).matches("^user_[0-9a-f]{12}$");
        assertThat(createdAuthor.has("id")).isFalse();

        mockMvc.perform(post("/api/v1/places/{id}/reviews", placeId)
                        .header(AUTH, authorA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("rating", 5, "text", validText))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("review_already_exists"));

        mockMvc.perform(get("/api/v1/places/{id}/reviews", placeId).header(AUTH, authorB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.items", hasSize(0)))
                .andExpect(jsonPath("$.averageRating").value(nullValue()))
                .andExpect(jsonPath("$.limit").value(10))
                .andExpect(jsonPath("$.offset").value(0));
        mockMvc.perform(get("/api/v1/places/{id}/reviews/me", placeId).header(AUTH, authorA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(reviewAId))
                .andExpect(jsonPath("$.moderationStatus").value("NEEDS_REVIEW"));
        mockMvc.perform(get("/api/v1/places/{id}/reviews/me", placeId).header(AUTH, authorB))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("review_not_found"));

        // Moderator queue shows the pending review with place name, no author.
        MvcResult queue = mockMvc.perform(get("/api/v1/moderation/queue")
                        .header(AUTH, moderator)
                        .param("type", "PLACE_REVIEW"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].type").value("PLACE_REVIEW"))
                .andExpect(jsonPath("$.items[0].id").value(reviewAId))
                .andExpect(jsonPath("$.items[0].place").value(nullValue()))
                .andExpect(jsonPath("$.items[0].review.reviewId").value(reviewAId))
                .andExpect(jsonPath("$.items[0].review.placeId").value(placeId))
                .andExpect(jsonPath("$.items[0].review.placeName").value("Тестовая карточка для отзывов"))
                .andExpect(jsonPath("$.items[0].review.rating").value(4))
                .andExpect(jsonPath("$.items[0].review.text").value(validText))
                .andReturn();
        assertThat(queue.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("review-author-a@example.com", "author", "userId");

        mockMvc.perform(post("/api/v1/moderation/place-suggestions/{id}/reject", reviewAId)
                        .header(AUTH, moderator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"SPAM\",\"comment\":\"Нарушение правил\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("suggestion_not_found"));
        mockMvc.perform(post("/api/v1/moderation/reviews/{id}/approve", reviewAId).header(AUTH, authorA))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/moderation/reviews/{id}/approve", MISSING_ID).header(AUTH, moderator))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("review_not_found"));

        // Publish review A.
        mockMvc.perform(post("/api/v1/moderation/reviews/{id}/approve", reviewAId).header(AUTH, moderator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("PLACE_REVIEW"))
                .andExpect(jsonPath("$.id").value(reviewAId))
                .andExpect(jsonPath("$.status").value("PUBLISHED"));
        mockMvc.perform(post("/api/v1/moderation/reviews/{id}/approve", reviewAId).header(AUTH, moderator))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("moderation_conflict"));
        mockMvc.perform(post("/api/v1/moderation/reviews/{id}/reject", reviewAId)
                        .header(AUTH, moderator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"SPAM\",\"comment\":\"Нарушение правил\"}"))
                .andExpect(status().isConflict());

        mockMvc.perform(get("/api/v1/places/{id}/reviews", placeId).header(AUTH, authorB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.averageRating").value(4.0))
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].id").value(reviewAId))
                .andExpect(jsonPath("$.items[0].rating").value(4))
                .andExpect(jsonPath("$.items[0].text").value(validText))
                .andExpect(jsonPath("$.items[0].moderationStatus").value("PUBLISHED"))
                .andExpect(jsonPath("$.items[0].createdAt").isNotEmpty());

        // Review B is rejected and never becomes public.
        String textB = "Второй тестовый отзыв: парковка рядом отсутствует.";
        MvcResult createdB = mockMvc.perform(post("/api/v1/places/{id}/reviews", placeId)
                        .header(AUTH, authorB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("rating", 5, "text", textB))))
                .andExpect(status().isCreated())
                .andReturn();
        String reviewBId = readJson(createdB).get("id").asText();
        mockMvc.perform(get("/api/v1/places/{id}/reviews", placeId).header(AUTH, authorA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.averageRating").value(4.0));
        mockMvc.perform(post("/api/v1/moderation/reviews/{id}/reject", reviewBId)
                        .header(AUTH, moderator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"SPAM\",\"comment\":\"Нарушение правил\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));
        mockMvc.perform(post("/api/v1/moderation/reviews/{id}/approve", reviewBId).header(AUTH, moderator))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("moderation_conflict"));
        mockMvc.perform(get("/api/v1/places/{id}/reviews", placeId).header(AUTH, authorA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.averageRating").value(4.0))
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].id").value(reviewAId));
        mockMvc.perform(get("/api/v1/places/{id}/reviews/me", placeId).header(AUTH, authorB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(reviewBId))
                .andExpect(jsonPath("$.moderationStatus").value("REJECTED"));

        // Review C (rating 3) is published: average 3.5, newest first, paging works.
        String textC = "Третий тестовый отзыв: есть миска с водой, но мало места.";
        MvcResult createdC = mockMvc.perform(post("/api/v1/places/{id}/reviews", placeId)
                        .header(AUTH, authorC)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("rating", 3, "text", textC))))
                .andExpect(status().isCreated())
                .andReturn();
        String reviewCId = readJson(createdC).get("id").asText();
        mockMvc.perform(post("/api/v1/moderation/reviews/{id}/approve", reviewCId).header(AUTH, moderator))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/places/{id}/reviews", placeId).header(AUTH, authorA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.averageRating").value(3.5))
                .andExpect(jsonPath("$.items", hasSize(2)))
                .andExpect(jsonPath("$.items[0].id").value(reviewCId))
                .andExpect(jsonPath("$.items[0].rating").value(3))
                .andExpect(jsonPath("$.items[1].id").value(reviewAId));
        mockMvc.perform(get("/api/v1/places/{id}/reviews", placeId)
                        .header(AUTH, authorA)
                        .param("limit", "1")
                        .param("offset", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.averageRating").value(3.5))
                .andExpect(jsonPath("$.limit").value(1))
                .andExpect(jsonPath("$.offset").value(1))
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].id").value(reviewAId));
        mockMvc.perform(get("/api/v1/places/{id}/reviews", placeId)
                        .header(AUTH, authorA)
                        .param("offset", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items", hasSize(0)));

        for (String[] invalid : new String[][]{
                {"limit", "0"}, {"limit", "51"}, {"limit", "abc"},
                {"offset", "-1"}, {"offset", "10001"}, {"offset", "abc"}
        }) {
            mockMvc.perform(get("/api/v1/places/{id}/reviews", placeId)
                            .header(AUTH, authorA)
                            .param(invalid[0], invalid[1]))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("invalid_filter"));
        }

        // Moderation does not alter the place's own verification date.
        Place place = placeRepository.findById(REVIEWABLE_PLACE_ID).orElseThrow();
        assertThat(place.getLastVerifiedAt()).isEqualTo(verifiedAt);
        assertThat(place.getVerificationStatus()).isEqualTo(PlaceVerificationStatus.MODERATOR_VERIFIED);

        // Audit trail: 2 publishes + 1 reject, all with the moderator id and target ids.
        List<ModerationAction> actions = moderationActionRepository.findAll().stream()
                .filter(action -> action.getTargetType() == ModerationTargetType.PLACE_REVIEW)
                .toList();
        assertThat(actions).hasSize(3);
        assertThat(actions).extracting(ModerationAction::getAction)
                .contains(
                        ModerationActionType.REVIEW_PUBLISHED,
                        ModerationActionType.REVIEW_REJECTED);
        UUID moderatorUserId = jdbcTemplate.queryForObject(
                "SELECT id FROM app_users WHERE email = ?", UUID.class, "review-moderator@example.com");
        assertThat(actions).allSatisfy(action -> {
            assertThat(action.getTargetType()).isEqualTo(ModerationTargetType.PLACE_REVIEW);
            assertThat(action.getModeratorId()).isEqualTo(moderatorUserId);
            assertThat(action.getTargetId().toString()).isIn(reviewAId, reviewBId, reviewCId);
        });
        assertThat(actions.stream().filter(action -> action.getAction() == ModerationActionType.REVIEW_PUBLISHED).count())
                .isEqualTo(2L);
        Long auditCount = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM moderation_actions WHERE moderator_id = ?",
                Long.class, moderatorUserId);
        assertThat(auditCount).isEqualTo(3L);
    }

    @Test
    @Order(3)
    void queueMergesBothTypesOldestFirstAndPagesStably() throws Exception {
        String owner = registerAndOnboard("queue-owner@example.com");
        String moderator = registerModerator("queue-moderator@example.com");

        // Two suggestions in the same city (the review from test 2 is in the same DB).
        Map<String, Object> first = suggestionBody(
                "Очередь: первое предложение", "park", "ул. Очередная, 1", 55.7700, 37.6500);
        Map<String, Object> second = suggestionBody(
                "Очередь: второе предложение", "cafe", "ул. Очередная, 2", 55.7702, 37.6502);
        String firstId = readJson(mockMvc.perform(post("/api/v1/places/suggestions")
                        .header(AUTH, owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(first)))
                .andExpect(status().isCreated())
                .andReturn()).get("id").asText();
        String secondId = readJson(mockMvc.perform(post("/api/v1/places/suggestions")
                        .header(AUTH, owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(second)))
                .andExpect(status().isCreated())
                .andReturn()).get("id").asText();

        // Test 2 left no pending review; add one so the merged queue has both types.
        String reviewText = "Очередь: отзыв для проверки объединённой ленты.";
        String reviewId = readJson(mockMvc.perform(post("/api/v1/places/{id}/reviews", REVIEWABLE_PLACE_ID)
                        .header(AUTH, owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("rating", 5, "text", reviewText))))
                .andExpect(status().isCreated())
                .andReturn()).get("id").asText();

        MvcResult allQueue = mockMvc.perform(get("/api/v1/moderation/queue").header(AUTH, moderator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items", hasSize(3)))
                .andReturn();
        JsonNode items = readJson(allQueue).get("items");
        assertThat(items.get(0).get("id").asText()).isEqualTo(firstId);
        assertThat(items.get(1).get("id").asText()).isEqualTo(secondId);
        assertThat(items.get(2).get("id").asText()).isEqualTo(reviewId);
        assertThat(items.get(2).get("type").asText()).isEqualTo("PLACE_REVIEW");
        assertThat(items.get(0).get("type").asText()).isEqualTo("PLACE_SUGGESTION");

        // Paging: limit 2 offset 0 then offset 2 returns the remaining item.
        MvcResult pageOne = mockMvc.perform(get("/api/v1/moderation/queue")
                        .header(AUTH, moderator)
                        .param("limit", "2")
                        .param("offset", "0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.limit").value(2))
                .andExpect(jsonPath("$.items", hasSize(2)))
                .andReturn();
        MvcResult pageTwo = mockMvc.perform(get("/api/v1/moderation/queue")
                        .header(AUTH, moderator)
                        .param("limit", "2")
                        .param("offset", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.offset").value(2))
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andReturn();
        assertThat(readJson(pageOne).get("items").get(0).get("id").asText()).isEqualTo(firstId);
        assertThat(readJson(pageOne).get("items").get(1).get("id").asText()).isEqualTo(secondId);
        assertThat(readJson(pageTwo).get("items").get(0).get("id").asText()).isEqualTo(reviewId);

        // Type filter + malformed UUID handling.
        mockMvc.perform(get("/api/v1/moderation/queue")
                        .header(AUTH, moderator)
                        .param("type", "place_suggestion"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items[0].type").value("PLACE_SUGGESTION"));
        mockMvc.perform(get("/api/v1/moderation/queue")
                        .header(AUTH, moderator)
                        .param("type", "PLACE_REVIEW"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].type").value("PLACE_REVIEW"));
        mockMvc.perform(post("/api/v1/moderation/place-suggestions/not-a-uuid/approve")
                        .header(AUTH, moderator))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"));
        mockMvc.perform(post("/api/v1/moderation/reviews/not-a-uuid/reject")
                        .header(AUTH, moderator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"SPAM\",\"comment\":\"Нарушение правил\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"));
        mockMvc.perform(get("/api/v1/moderation/queue")
                        .header(AUTH, moderator)
                        .param("q", "anything"))
                .andExpect(status().isOk());
    }

    private Map<String, Object> suggestionBody(
            String name,
            String categorySlug,
            String address,
            double lat,
            double lon
    ) {
        Map<String, Object> body = new HashMap<>();
        body.put("name", name);
        body.put("categorySlug", categorySlug);
        body.put("address", address);
        body.put("lat", lat);
        body.put("lon", lon);
        body.put("description", "Описание тестовой карточки");
        body.put("visitingRules", "Правила: только на поводке");
        body.put("phone", "+7 000 000-00-00");
        body.put("website", "https://example.test/clinic");
        body.put("openingHours", "круглосуточно (тест)");
        return body;
    }

    private static Map<String, Object> with(Map<String, Object> source, String key, Object value) {
        Map<String, Object> copy = new HashMap<>(source);
        copy.put(key, value);
        return copy;
    }

    private String register(String email) throws Exception {
        return "Bearer " + AuthTestSupport.registerVerified(mockMvc, objectMapper, jdbcTemplate, email);
    }

    private String registerAndOnboard(String email) throws Exception {
        String bearer = register(email);
        MvcResult cities = mockMvc.perform(get("/api/v1/cities").header(AUTH, bearer))
                .andExpect(status().isOk())
                .andReturn();
        String cityId = readJson(cities).get(0).get("id").asText();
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
