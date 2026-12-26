package com.doghood.places;

import com.doghood.moderation.domain.ModerationAction;
import com.doghood.moderation.domain.ModerationActionType;
import com.doghood.moderation.domain.ModerationTargetType;
import com.doghood.moderation.repo.ModerationActionRepository;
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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * P3-2: ADMIN-only import of real place candidates (synthetic test fixtures
 * only; no real-world places are seeded here). Covers auth gates, validation,
 * duplicate skipping, pending/hidden state, queue attribution, approval and
 * rejection through the existing moderation flow, audit and test cleanup.
 */
@SpringBootTest(properties = {
        "doghood.places.demo-fixtures-enabled=false",
        "doghood.notifications.scheduling-enabled=false",
        "doghood.rate-limit.enabled=false"
})
@AutoConfigureMockMvc
@Testcontainers
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class PlaceImportIntegrationTest {

    private static final String AUTH = "Authorization";
    private static final String IMPORT_PATH = "/api/v1/admin/places/import";
    private static final String SYNTHETIC_SOURCE_NAME = "Синтетический тестовый источник (P3-2)";
    private static final String SYNTHETIC_SOURCE_REFERENCE =
            "https://example.test/datasets/p3-2-synthetic-import";
    private static final String VALIDATION_SOURCE_NAME = "Синтетический источник проверки (P3-2)";
    private static final String VALIDATION_SOURCE_REFERENCE =
            "https://example.test/datasets/p3-2-validation";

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
    private ModerationActionRepository moderationActionRepository;

    @Test
    @Order(1)
    void importEndpointIsAdminOnlyAndRejectsInvalidInputAtomically() throws Exception {
        String owner = register("import-validation-owner@example.com");
        String moderator = register("import-validation-moderator@example.com");
        jdbcTemplate.update("UPDATE app_users SET role = 'MODERATOR' WHERE email = ?",
                "import-validation-moderator@example.com");
        String admin = register("import-validation-admin@example.com");
        jdbcTemplate.update("UPDATE app_users SET role = 'ADMIN' WHERE email = ?",
                "import-validation-admin@example.com");

        Map<String, Object> validRow = row(
                "Импорт-валидация: место (синтетика)", "clinic",
                "ул. Проверочная, 1 (синтетика)", 55.0302, 82.9204);
        Map<String, Object> validRequest = importBody(
                VALIDATION_SOURCE_NAME, VALIDATION_SOURCE_REFERENCE, List.of(validRow));

        // Anonymous, USER and MODERATOR are all rejected; only ADMIN may import.
        mockMvc.perform(post(IMPORT_PATH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(validRequest)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("unauthenticated"));
        mockMvc.perform(post(IMPORT_PATH)
                        .header(AUTH, owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(validRequest)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("forbidden"));
        mockMvc.perform(post(IMPORT_PATH)
                        .header(AUTH, moderator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(validRequest)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("forbidden"));

        // Malformed JSON / missing body / invalid source attribution and shapes.
        List<String> invalidBodies = new ArrayList<>();
        invalidBodies.add("{not-json");
        invalidBodies.add("[]");
        invalidBodies.add("{}");
        invalidBodies.add(json(importBody("", VALIDATION_SOURCE_REFERENCE, List.of(validRow))));
        invalidBodies.add(json(importBody("   ", VALIDATION_SOURCE_REFERENCE, List.of(validRow))));
        invalidBodies.add(json(importBody("x".repeat(161), VALIDATION_SOURCE_REFERENCE, List.of(validRow))));
        invalidBodies.add(json(importBody("Плохой\nисточник", VALIDATION_SOURCE_REFERENCE, List.of(validRow))));
        invalidBodies.add(json(importBody(VALIDATION_SOURCE_NAME, "", List.of(validRow))));
        invalidBodies.add(json(importBody(VALIDATION_SOURCE_NAME, "x".repeat(501), List.of(validRow))));
        invalidBodies.add(json(importBody(VALIDATION_SOURCE_NAME, "ref\tcontrol", List.of(validRow))));
        invalidBodies.add(json(importBody(VALIDATION_SOURCE_NAME, VALIDATION_SOURCE_REFERENCE, List.of())));
        invalidBodies.add(json(importBody(VALIDATION_SOURCE_NAME, VALIDATION_SOURCE_REFERENCE, null)));
        invalidBodies.add(json(Map.of(
                "sourceName", VALIDATION_SOURCE_NAME,
                "sourceReference", VALIDATION_SOURCE_REFERENCE)));
        invalidBodies.add(json(importBody(VALIDATION_SOURCE_NAME, VALIDATION_SOURCE_REFERENCE,
                new ArrayList<>(List.of(validRow)).stream()
                        .flatMap(row -> java.util.stream.IntStream.range(0, 101)
                                .mapToObj(index -> with(row, "name", "Импорт-лимит " + index + " (синтетика)")))
                        .toList())));

        for (String invalid : invalidBodies) {
            MvcResult result = mockMvc.perform(post(IMPORT_PATH)
                            .header(AUTH, admin)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(invalid))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").isNotEmpty())
                    .andExpect(jsonPath("$.message").isNotEmpty())
                    .andReturn();
            assertThat(result.getResponse().getContentAsString(StandardCharsets.UTF_8))
                    .doesNotContain("import-validation-admin@example.com");
        }

        // Malformed rows are rejected with a clear row-scoped unified error and
        // never echo user-supplied values.
        Map<String, Object> badWebsite = with(validRow, "website", "javascript:alert(1)");
        List<Map<String, Object>> malformedRows = List.of(
                with(validRow, "categorySlug", "secret-slug-xyz"),
                with(validRow, "lat", 91.0),
                with(validRow, "lon", -181.0),
                with(validRow, "lat", null),
                with(validRow, "name", "а"),
                with(validRow, "address", "   "),
                with(validRow, "description", "я".repeat(2001)),
                with(validRow, "phone", "1".repeat(41)),
                with(validRow, "website", "secret-website-value"),
                badWebsite
        );
        for (Map<String, Object> malformed : malformedRows) {
            MvcResult result = mockMvc.perform(post(IMPORT_PATH)
                            .header(AUTH, admin)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(importBody(
                                    VALIDATION_SOURCE_NAME, VALIDATION_SOURCE_REFERENCE, List.of(malformed)))))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("validation_error"))
                    .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("row 1")))
                    .andReturn();
            assertThat(result.getResponse().getContentAsString(StandardCharsets.UTF_8))
                    .doesNotContain("secret-slug-xyz", "secret-website-value", "javascript");
        }
        MvcResult nullRow = mockMvc.perform(post(IMPORT_PATH)
                        .header(AUTH, admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sourceName\":\"" + VALIDATION_SOURCE_NAME
                                + "\",\"sourceReference\":\"" + VALIDATION_SOURCE_REFERENCE
                                + "\",\"places\":[null]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_error"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("row 1")))
                .andReturn();
        assertThat(nullRow.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("import-validation-admin@example.com");

        // A valid row followed by an invalid row rolls back the whole batch.
        Map<String, Object> secondRow = row(
                "Импорт-валидация: второе место (синтетика)", "park",
                "ул. Проверочная, 2 (синтетика)", 55.0304, 82.9206);
        mockMvc.perform(post(IMPORT_PATH)
                        .header(AUTH, admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(importBody(VALIDATION_SOURCE_NAME, VALIDATION_SOURCE_REFERENCE,
                                List.of(validRow, with(secondRow, "categorySlug", "missing-category"))))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_error"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("row 2")));

        assertThat(countRows("places", "source_reference", VALIDATION_SOURCE_REFERENCE)).isZero();
        assertThat(countRows("place_suggestions", "source_reference", VALIDATION_SOURCE_REFERENCE)).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM moderation_actions WHERE target_type = 'PLACE_SUGGESTION'",
                Long.class)).isZero();
    }

    @Test
    @Order(2)
    void importedPlacesStayHiddenUntilModerationCarryAttributionAndSkipDuplicates() throws Exception {
        String adminEmail = "import-admin@example.com";
        String moderatorEmail = "import-moderator@example.com";
        String admin = register(adminEmail);
        jdbcTemplate.update("UPDATE app_users SET role = 'ADMIN' WHERE email = ?", adminEmail);
        String moderator = register(moderatorEmail);
        jdbcTemplate.update("UPDATE app_users SET role = 'MODERATOR' WHERE email = ?", moderatorEmail);
        UUID adminId = jdbcTemplate.queryForObject(
                "SELECT id FROM app_users WHERE email = ?", UUID.class, adminEmail);
        UUID moderatorId = jdbcTemplate.queryForObject(
                "SELECT id FROM app_users WHERE email = ?", UUID.class, moderatorEmail);

        // The import always targets the single pilot launch city (Новосибирск),
        // independent of the importing admin's own profile city.
        Map<String, Object> launchCity = jdbcTemplate.queryForMap(
                "SELECT id, name FROM cities WHERE is_launch_city");
        UUID launchCityId = (UUID) launchCity.get("id");
        assertThat(launchCity.get("name")).isEqualTo("Новосибирск");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT city_id FROM owner_profiles WHERE user_id = ?", UUID.class, adminId))
                .isNotEqualTo(launchCityId);

        Map<String, Object> clinic = row(
                "Импорт-тест: клиника (синтетика)", "clinic",
                "ул. Импортная, 1 (синтетика)", 55.0302, 82.9204);
        clinic.put("description", "Синтетическое описание импортированной карточки");
        clinic.put("visitingRules", "Синтетические правила: только на поводке");
        clinic.put("phone", "+7 000 111-22-33");
        clinic.put("website", "https://example.test/import-clinic");
        clinic.put("openingHours", "круглосуточно (синтетика)");
        Map<String, Object> park = row(
                "Импорт-тест: парк (синтетика)", "park",
                "ул. Импортная, 2 (синтетика)", 55.0310, 82.9210);
        Map<String, Object> inBatchDuplicate = row(
                "  импорт-тест: КЛИНИКА (синтетика)  ", "clinic",
                "  УЛ. ИМПОРТНАЯ, 1 (СИНТЕТИКА)  ", 55.0302, 82.9204);
        Map<String, Object> cafe = row(
                "Импорт-тест: кафе (синтетика)", "cafe",
                "ул. Импортная, 3 (синтетика)", 55.0314, 82.9214);

        Map<String, Object> requestBody = importBody(
                SYNTHETIC_SOURCE_NAME,
                SYNTHETIC_SOURCE_REFERENCE,
                List.of(clinic, park, inBatchDuplicate, cafe));

        MvcResult imported = mockMvc.perform(post(IMPORT_PATH)
                        .header(AUTH, admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(requestBody)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.created").value(3))
                .andExpect(jsonPath("$.skipped").value(1))
                .andExpect(jsonPath("$.suggestionIds", hasSize(3)))
                .andReturn();
        String importedBody = imported.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(importedBody)
                .doesNotContain(adminEmail, adminId.toString(), "suggestedBy", "sourceReference");
        List<String> suggestionIds = new ArrayList<>();
        for (JsonNode id : readJson(imported).get("suggestionIds")) {
            suggestionIds.add(id.asText());
        }
        assertThat(suggestionIds).doesNotHaveDuplicates();

        // Every created row is a PENDING suggestion + hidden NEEDS_REVIEW place
        // attributed to the importing ADMIN, with source metadata recorded.
        List<Map<String, Object>> suggestionRows = jdbcTemplate.queryForList(
                "SELECT ps.id, ps.place_id, ps.suggested_by, ps.status, ps.imported_at, "
                        + "ps.source_name, ps.source_reference, p.city_id, p.source, "
                        + "p.verification_status, p.last_verified_at, p.source_name AS place_source_name, "
                        + "p.source_reference AS place_source_reference, p.is_demo, p.name, p.address "
                        + "FROM place_suggestions ps JOIN places p ON p.id = ps.place_id "
                        + "WHERE ps.source_reference = ? ORDER BY p.name",
                SYNTHETIC_SOURCE_REFERENCE);
        assertThat(suggestionRows).hasSize(3);
        for (Map<String, Object> suggestion : suggestionRows) {
            assertThat(suggestion.get("suggested_by")).isEqualTo(adminId);
            assertThat(suggestion.get("status")).isEqualTo("PENDING");
            assertThat(suggestion.get("imported_at")).isNotNull();
            assertThat(suggestion.get("source_name")).isEqualTo(SYNTHETIC_SOURCE_NAME);
            assertThat(suggestion.get("source_reference")).isEqualTo(SYNTHETIC_SOURCE_REFERENCE);
            assertThat(suggestion.get("city_id")).isEqualTo(launchCityId);
            assertThat(suggestion.get("source")).isEqualTo("MODERATOR_IMPORT");
            assertThat(suggestion.get("verification_status")).isEqualTo("NEEDS_REVIEW");
            assertThat(suggestion.get("last_verified_at")).isNull();
            assertThat(suggestion.get("place_source_name")).isEqualTo(SYNTHETIC_SOURCE_NAME);
            assertThat(suggestion.get("place_source_reference")).isEqualTo(SYNTHETIC_SOURCE_REFERENCE);
            assertThat(suggestion.get("is_demo")).isEqualTo(false);
        }
        UUID clinicSuggestionId = suggestionIdByName(suggestionRows, "Импорт-тест: клиника (синтетика)");
        UUID parkSuggestionId = suggestionIdByName(suggestionRows, "Импорт-тест: парк (синтетика)");
        UUID cafeSuggestionId = suggestionIdByName(suggestionRows, "Импорт-тест: кафе (синтетика)");
        UUID clinicPlaceId = placeIdBySuggestion(suggestionRows, clinicSuggestionId);
        UUID parkPlaceId = placeIdBySuggestion(suggestionRows, parkSuggestionId);
        UUID cafePlaceId = placeIdBySuggestion(suggestionRows, cafeSuggestionId);

        // Re-importing the same batch skips every row without new suggestions.
        mockMvc.perform(post(IMPORT_PATH)
                        .header(AUTH, admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(requestBody)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.created").value(0))
                .andExpect(jsonPath("$.skipped").value(4))
                .andExpect(jsonPath("$.suggestionIds", hasSize(0)));
        assertThat(countRows("place_suggestions", "source_reference", SYNTHETIC_SOURCE_REFERENCE))
                .isEqualTo(3);

        // Pending imported places stay hidden from public detail and search.
        mockMvc.perform(get("/api/v1/places/{id}", clinicPlaceId.toString()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("place_not_found"));
        mockMvc.perform(get("/api/v1/places/{id}", clinicPlaceId.toString()).header(AUTH, admin))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("place_not_found"));
        mockMvc.perform(get("/api/v1/places/nearby")
                        .param("lat", "55.0302")
                        .param("lon", "82.9204")
                        .param("radiusMeters", "1000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));

        // The existing moderation queue shows imported suggestions with source
        // attribution but never the importing admin's identity.
        MvcResult queueResult = mockMvc.perform(get("/api/v1/moderation/queue")
                        .header(AUTH, moderator)
                        .param("type", "PLACE_SUGGESTION"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items", hasSize(3)))
                .andReturn();
        String queueBody = queueResult.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(queueBody)
                .doesNotContain(adminEmail, adminId.toString(), "suggestedBy", "suggestedByEmail");
        JsonNode clinicQueueItem = findQueueItemByPlace(readJson(queueResult), clinicPlaceId);
        assertThat(clinicQueueItem).isNotNull();
        assertThat(clinicQueueItem.get("type").asText()).isEqualTo("PLACE_SUGGESTION");
        assertThat(clinicQueueItem.get("id").asText()).isEqualTo(clinicSuggestionId.toString());
        JsonNode queuePlace = clinicQueueItem.get("place");
        assertThat(queuePlace.get("name").asText()).isEqualTo("Импорт-тест: клиника (синтетика)");
        assertThat(queuePlace.get("category").get("slug").asText()).isEqualTo("clinic");
        assertThat(queuePlace.get("sourceName").asText()).isEqualTo(SYNTHETIC_SOURCE_NAME);
        assertThat(queuePlace.get("sourceReference").asText()).isEqualTo(SYNTHETIC_SOURCE_REFERENCE);
        assertThat(queuePlace.get("description").asText())
                .isEqualTo("Синтетическое описание импортированной карточки");
        assertThat(queuePlace.get("website").asText()).isEqualTo("https://example.test/import-clinic");

        // Ordinary user suggestions keep source attribution null.
        mockMvc.perform(get("/api/v1/moderation/queue")
                        .header(AUTH, moderator)
                        .param("type", "PLACE_REVIEW"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));

        // Approve the clinic: public detail becomes MODERATOR_VERIFIED and keeps
        // the source name/reference carried from the imported suggestion.
        MvcResult approved = mockMvc.perform(post("/api/v1/moderation/place-suggestions/{id}/approve",
                        clinicSuggestionId)
                        .header(AUTH, moderator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andReturn();
        String clinicDecidedAt = readJson(approved).get("decidedAt").asText();

        MvcResult clinicDetail = mockMvc.perform(get("/api/v1/places/{id}", clinicPlaceId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Импорт-тест: клиника (синтетика)"))
                .andExpect(jsonPath("$.address").value("ул. Импортная, 1 (синтетика)"))
                .andExpect(jsonPath("$.category.slug").value("clinic"))
                .andExpect(jsonPath("$.source").value("MODERATOR_IMPORT"))
                .andExpect(jsonPath("$.verificationStatus").value("MODERATOR_VERIFIED"))
                .andExpect(jsonPath("$.demo").value(false))
                .andExpect(jsonPath("$.sourceName").value(SYNTHETIC_SOURCE_NAME))
                .andExpect(jsonPath("$.sourceReference").value(SYNTHETIC_SOURCE_REFERENCE))
                .andExpect(jsonPath("$.lastVerifiedAt").value(clinicDecidedAt))
                .andExpect(jsonPath("$.description")
                        .value("Синтетическое описание импортированной карточки"))
                .andExpect(jsonPath("$.visitingRules")
                        .value("Синтетические правила: только на поводке"))
                .andExpect(jsonPath("$.phone").value("+7 000 111-22-33"))
                .andExpect(jsonPath("$.website").value("https://example.test/import-clinic"))
                .andExpect(jsonPath("$.openingHours").value("круглосуточно (синтетика)"))
                .andExpect(jsonPath("$.attributes", hasSize(0)))
                .andReturn();
        assertThat(clinicDetail.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain(adminEmail, adminId.toString(), "suggestedBy", "importedAt");
        mockMvc.perform(get("/api/v1/places/nearby")
                        .param("lat", "55.0302")
                        .param("lon", "82.9204")
                        .param("radiusMeters", "1000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(clinicPlaceId.toString()))
                .andExpect(jsonPath("$.items[0].verificationStatus").value("MODERATOR_VERIFIED"));

        // Reject the park: the card stays hidden and a reason is required.
        mockMvc.perform(post("/api/v1/moderation/place-suggestions/{id}/reject", parkSuggestionId)
                        .header(AUTH, moderator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"INACCURATE\",\"comment\":\"Синтетическая проверка отклонения\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));
        mockMvc.perform(get("/api/v1/places/{id}", parkPlaceId.toString()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("place_not_found"));
        mockMvc.perform(get("/api/v1/places/nearby")
                        .param("lat", "55.0302")
                        .param("lon", "82.9204")
                        .param("radiusMeters", "1000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(clinicPlaceId.toString()));

        // The minimal cafe row has no invented optional facts and keeps attribution.
        mockMvc.perform(post("/api/v1/moderation/place-suggestions/{id}/approve", cafeSuggestionId)
                        .header(AUTH, moderator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));
        mockMvc.perform(get("/api/v1/places/{id}", cafePlaceId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationStatus").value("MODERATOR_VERIFIED"))
                .andExpect(jsonPath("$.source").value("MODERATOR_IMPORT"))
                .andExpect(jsonPath("$.sourceName").value(SYNTHETIC_SOURCE_NAME))
                .andExpect(jsonPath("$.sourceReference").value(SYNTHETIC_SOURCE_REFERENCE))
                .andExpect(jsonPath("$.description").value(nullValue()))
                .andExpect(jsonPath("$.visitingRules").value(nullValue()))
                .andExpect(jsonPath("$.phone").value(nullValue()))
                .andExpect(jsonPath("$.website").value(nullValue()))
                .andExpect(jsonPath("$.openingHours").value(nullValue()))
                .andExpect(jsonPath("$.attributes", hasSize(0)));

        // Queue is empty after both decisions; duplicates now skip even against
        // already published (and rejected) rows.
        mockMvc.perform(get("/api/v1/moderation/queue")
                        .header(AUTH, moderator)
                        .param("type", "PLACE_SUGGESTION"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
        mockMvc.perform(post(IMPORT_PATH)
                        .header(AUTH, admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(requestBody)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.created").value(0))
                .andExpect(jsonPath("$.skipped").value(4))
                .andExpect(jsonPath("$.suggestionIds", hasSize(0)));

        // Existing moderation audit rows cover approval/rejection only (no
        // misleading verification/import audit action was invented).
        List<ModerationAction> actions = moderationActionRepository.findAll().stream()
                .filter(action -> action.getTargetType() == ModerationTargetType.PLACE_SUGGESTION)
                .filter(action -> action.getTargetId().equals(clinicSuggestionId)
                        || action.getTargetId().equals(parkSuggestionId)
                        || action.getTargetId().equals(cafeSuggestionId))
                .toList();
        assertThat(actions).hasSize(3);
        assertThat(actions).extracting(ModerationAction::getAction)
                .containsExactlyInAnyOrder(
                        ModerationActionType.PLACE_APPROVED,
                        ModerationActionType.PLACE_APPROVED,
                        ModerationActionType.PLACE_REJECTED);
        assertThat(actions).allSatisfy(action -> {
            assertThat(action.getModeratorId()).isEqualTo(moderatorId);
            assertThat(action.getTargetType()).isEqualTo(ModerationTargetType.PLACE_SUGGESTION);
        });
        ModerationAction rejectedAction = actions.stream()
                .filter(action -> action.getAction() == ModerationActionType.PLACE_REJECTED)
                .findFirst()
                .orElseThrow();
        assertThat(rejectedAction.getTargetId()).isEqualTo(parkSuggestionId);
        assertThat(rejectedAction.getDetails()).isEqualTo("reason=INACCURATE");

        // Test cleanup: remove the synthetic rows created by this test. The
        // append-only audit rows are intentionally left untouched.
        jdbcTemplate.update("DELETE FROM place_suggestions WHERE source_reference = ?",
                SYNTHETIC_SOURCE_REFERENCE);
        jdbcTemplate.update("DELETE FROM places WHERE source_reference = ?",
                SYNTHETIC_SOURCE_REFERENCE);
        assertThat(countRows("place_suggestions", "source_reference", SYNTHETIC_SOURCE_REFERENCE)).isZero();
        assertThat(countRows("places", "source_reference", SYNTHETIC_SOURCE_REFERENCE)).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM moderation_actions WHERE target_id IN (?, ?, ?)",
                Long.class, clinicSuggestionId, parkSuggestionId, cafeSuggestionId)).isEqualTo(3);
    }

    private Map<String, Object> row(
            String name,
            String categorySlug,
            String address,
            double lat,
            double lon
    ) {
        Map<String, Object> row = new HashMap<>();
        row.put("name", name);
        row.put("categorySlug", categorySlug);
        row.put("address", address);
        row.put("lat", lat);
        row.put("lon", lon);
        return row;
    }

    private static Map<String, Object> importBody(
            String sourceName,
            String sourceReference,
            List<Map<String, Object>> places
    ) {
        Map<String, Object> body = new HashMap<>();
        body.put("sourceName", sourceName);
        body.put("sourceReference", sourceReference);
        body.put("places", places);
        return body;
    }

    private static Map<String, Object> with(Map<String, Object> source, String key, Object value) {
        Map<String, Object> copy = new HashMap<>(source);
        copy.put(key, value);
        return copy;
    }

    private static UUID suggestionIdByName(List<Map<String, Object>> rows, String name) {
        return rows.stream()
                .filter(row -> name.equals(row.get("name")))
                .map(row -> (UUID) row.get("id"))
                .findFirst()
                .orElseThrow();
    }

    private static UUID placeIdBySuggestion(List<Map<String, Object>> rows, UUID suggestionId) {
        return rows.stream()
                .filter(row -> suggestionId.equals(row.get("id")))
                .map(row -> (UUID) row.get("place_id"))
                .findFirst()
                .orElseThrow();
    }

    private static JsonNode findQueueItemByPlace(JsonNode queue, UUID placeId) {
        for (JsonNode item : queue.get("items")) {
            JsonNode place = item.get("place");
            if (place != null && placeId.toString().equals(place.get("placeId").asText())) {
                return item;
            }
        }
        return null;
    }

    private long countRows(String table, String column, String value) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM " + table + " WHERE " + column + " = ?", Long.class, value);
        return count == null ? 0L : count;
    }

    private String register(String email) throws Exception {
        return "Bearer " + AuthTestSupport.registerVerified(mockMvc, objectMapper, jdbcTemplate, email);
    }

    private JsonNode readJson(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }
}
