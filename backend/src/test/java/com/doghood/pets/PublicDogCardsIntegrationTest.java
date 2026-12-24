package com.doghood.pets;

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
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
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
class PublicDogCardsIntegrationTest {

    private static final String AUTH = "Authorization";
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
    void publicDogDirectoryIsCityScopedSearchableOptInAndHidesBlockedOwners() throws Exception {
        List<String> cities = jdbcTemplate.queryForList(
                "SELECT id::text FROM cities ORDER BY featured_order ASC NULLS LAST, name ASC, id ASC LIMIT 2",
                String.class);
        String cityMoscow = cities.get(0);
        String citySpb = cities.get(1);

        Account ownerMoscow = register("dir-owner-msk");
        Account ownerSpb = register("dir-owner-spb");
        Account ownerBlocked = register("dir-owner-blocked");
        Account viewerMoscow = register("dir-viewer-msk");
        Account unonboarded = register("dir-unonboarded");
        onboard(ownerMoscow, cityMoscow);
        onboard(ownerSpb, citySpb);
        onboard(ownerBlocked, cityMoscow);
        onboard(viewerMoscow, cityMoscow);

        String notes = "Секретные заметки о поведении собаки";
        String bimId = createDog(ownerMoscow, "Бим", "Корги", "MALE", LocalDate.now().minusYears(2).toString(), notes, true);
        String laikaId = createDog(ownerMoscow, "Лайка", null, "FEMALE", null, null, true);
        String secretId = createDog(ownerMoscow, "Секрет", "Корги", "MALE", null, null, false);
        String blockedId = createDog(ownerBlocked, "Закрытый", null, "UNKNOWN", null, null, true);
        String spbBimId = createDog(ownerSpb, "Бим", "Корги", "MALE", null, null, true);
        jdbcTemplate.update(
                "UPDATE app_users SET enabled = false, blocked_at = now(), blocked_by = id, "
                        + "block_reason = 'test block' WHERE id = ?::uuid",
                UUID.fromString(ownerBlocked.id()));

        // Guests must pass a valid city; invalid filters are rejected without echoing input.
        assertError(anonymousGet("/api/v1/public/dogs"), 400, "city_required");
        assertError(anonymousGet("/api/v1/public/dogs?cityId=not-a-uuid"), 400, "invalid_filter");
        assertError(anonymousGet("/api/v1/public/dogs?cityId=" + UNKNOWN_ID), 400, "invalid_filter");
        for (String query : List.of(
                "q=" + "я".repeat(81),
                "sex=OTHER",
                "limit=0",
                "limit=51",
                "limit=abc",
                "offset=-1",
                "offset=10001",
                "offset=abc"
        )) {
            MvcResult invalid = anonymousGet("/api/v1/public/dogs?cityId=" + cityMoscow + "&" + query);
            assertThat(invalid.getResponse().getStatus()).isEqualTo(400);
            assertThat(readJson(invalid).get("code").asText()).isEqualTo("invalid_filter");
        }

        // City-scoped opt-in directory: only active public cards of onboarded, active owners.
        MvcResult moscow = anonymousGet("/api/v1/public/dogs?cityId=" + cityMoscow);
        assertThat(moscow.getResponse().getStatus()).isEqualTo(200);
        JsonNode moscowJson = readJson(moscow);
        assertThat(moscowJson.get("total").asLong()).isEqualTo(2);
        assertThat(moscowJson.get("limit").asInt()).isEqualTo(20);
        assertThat(moscowJson.get("offset").asInt()).isZero();
        Set<String> moscowIds = ids(moscowJson.get("items"));
        assertThat(moscowIds).containsExactlyInAnyOrder(bimId, laikaId);
        assertThat(moscowIds).doesNotContain(secretId, blockedId, spbBimId);
        String moscowText = moscow.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(moscowText)
                .doesNotContain(notes)
                .doesNotContain(ownerMoscow.email())
                .doesNotContain(ownerMoscow.id())
                .doesNotContain("ownerId")
                .doesNotContain("birthDate")
                .doesNotContain("notes");
        JsonNode bim = findItem(moscowJson.get("items"), bimId);
        assertThat(bim.get("name").asText()).isEqualTo("Бим");
        assertThat(bim.get("breed").asText()).isEqualTo("Корги");
        assertThat(bim.get("sex").asText()).isEqualTo("MALE");
        assertThat(bim.get("ageMonths").asInt()).isBetween(23, 25);
        assertThat(bim.get("photo").isNull()).isTrue();
        assertThat(findItem(moscowJson.get("items"), laikaId).get("breed").isNull()).isTrue();

        // Name/breed search is trimmed, case-insensitive, escaped and never matches private cards.
        assertThat(search(cityMoscow, "  бим  ", null)).containsExactly(bimId);
        assertThat(search(cityMoscow, "КОРГ", null)).containsExactly(bimId);
        assertThat(search(cityMoscow, "лайк", null)).containsExactly(laikaId);
        assertThat(search(cityMoscow, "секрет", null)).isEmpty();
        assertThat(search(cityMoscow, "закрыт", null)).isEmpty();
        assertThat(search(cityMoscow, "%", null)).isEmpty();
        assertThat(search(cityMoscow, "_", null)).isEmpty();
        assertThat(search(cityMoscow, null, "FEMALE")).containsExactly(laikaId);
        assertThat(search(cityMoscow, null, "MALE")).containsExactly(bimId);
        assertThat(search(cityMoscow, null, "UNKNOWN")).isEmpty();


        // Pagination applies to matching public cards only.
        MvcResult secondPage = anonymousGet("/api/v1/public/dogs?cityId=" + cityMoscow + "&limit=1&offset=1");
        assertThat(secondPage.getResponse().getStatus()).isEqualTo(200);
        JsonNode secondPageJson = readJson(secondPage);
        assertThat(secondPageJson.get("total").asLong()).isEqualTo(2);
        assertThat(secondPageJson.get("items").size()).isEqualTo(1);
        assertThat(ids(secondPageJson.get("items"))).isSubsetOf(bimId, laikaId);
        assertThat(anonymousGet("/api/v1/public/dogs?cityId=" + cityMoscow + "&limit=50")
                .getResponse().getStatus()).isEqualTo(200);

        // Authenticated callers fall back to their completed profile city; no city -> city_required.
        MvcResult viewerFallback = mockMvc.perform(get("/api/v1/public/dogs").header(AUTH, viewerMoscow.bearer()))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(readJson(viewerFallback).get("total").asLong()).isEqualTo(2);
        assertError(mockMvc.perform(get("/api/v1/public/dogs").header(AUTH, unonboarded.bearer())),
                400, "city_required");
        JsonNode spbSearch = readJson(mockMvc.perform(get("/api/v1/public/dogs")
                        .param("cityId", citySpb)
                        .header(AUTH, viewerMoscow.bearer()))
                .andExpect(status().isOk())
                .andReturn());
        assertThat(spbSearch.get("total").asLong()).isEqualTo(1);
        assertThat(ids(spbSearch.get("items"))).containsExactly(spbBimId);

        // Direct cards: public visible, private/blocked indistinguishable 404.
        assertThat(anonymousGet("/api/v1/public/dogs/" + bimId).getResponse().getStatus()).isEqualTo(200);
        assertError(anonymousGet("/api/v1/public/dogs/" + secretId), 404, "dog_not_found");
        assertError(anonymousGet("/api/v1/public/dogs/" + blockedId), 404, "dog_not_found");
        assertThat(anonymousGet("/api/v1/public/dogs/" + spbBimId).getResponse().getStatus()).isEqualTo(200);

        // Withdrawing consent removes the card from search and direct link immediately.
        mockMvc.perform(patch("/api/v1/dogs/" + bimId + "/visibility")
                        .header(AUTH, ownerMoscow.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("publicProfile", false))))
                .andExpect(status().isOk());
        assertThat(search(cityMoscow, null, null)).containsExactly(laikaId);
        assertError(anonymousGet("/api/v1/public/dogs/" + bimId), 404, "dog_not_found");
        mockMvc.perform(patch("/api/v1/dogs/" + bimId + "/visibility")
                        .header(AUTH, ownerMoscow.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("publicProfile", true))))
                .andExpect(status().isOk());
        assertThat(search(cityMoscow, null, null)).containsExactlyInAnyOrder(bimId, laikaId);

        // Private dog routes stay protected.
        assertThat(anonymousGet("/api/v1/dogs").getResponse().getStatus()).isEqualTo(401);
        assertThat(anonymousGet("/api/v1/dogs/" + bimId).getResponse().getStatus()).isEqualTo(401);
    }

    @Test
    void usersCanReportPublicDogCardsAndAdminSeesThemInTheReportQueue() throws Exception {
        String cityId = jdbcTemplate.queryForObject(
                "SELECT id::text FROM cities ORDER BY featured_order ASC NULLS LAST, name ASC, id ASC LIMIT 1",
                String.class);
        Account owner = register("report-dog-owner");
        Account reporter = register("report-dog-reporter");
        Account admin = register("report-dog-admin");
        onboard(owner, cityId);
        jdbcTemplate.update("UPDATE app_users SET role = 'ADMIN' WHERE id = ?::uuid", UUID.fromString(admin.id()));
        String publicDogId = createDog(owner, "Бим", "Корги", "MALE", null, "Личные заметки", true);
        String privateDogId = createDog(owner, "Секрет", "Метис", "FEMALE", null, null, false);

        // Only a currently public card can be reported; own card and duplicates are rejected.
        MvcResult created = postJson("/api/v1/reports", Map.of(
                "targetType", "PUBLIC_DOG_CARD",
                "targetId", publicDogId,
                "reason", "PERSONAL_DATA",
                "comment", "В описании карточки замечены личные данные"
        ), reporter);
        assertThat(created.getResponse().getStatus()).isEqualTo(201);
        JsonNode report = readJson(created);
        assertThat(report.get("targetType").asText()).isEqualTo("PUBLIC_DOG_CARD");
        assertThat(report.get("targetId").asText()).isEqualTo(publicDogId);
        assertThat(report.get("status").asText()).isEqualTo("OPEN");
        MvcResult duplicateResult = postJson("/api/v1/reports", Map.of(
                "targetType", "PUBLIC_DOG_CARD", "targetId", publicDogId, "reason", "SPAM"
        ), reporter);
        assertThat(duplicateResult.getResponse().getStatus()).isEqualTo(409);
        assertThat(readJson(duplicateResult).get("code").asText()).isEqualTo("report_already_exists");
        MvcResult ownResult = postJson("/api/v1/reports", Map.of(
                "targetType", "PUBLIC_DOG_CARD", "targetId", publicDogId, "reason", "SPAM"
        ), owner);
        assertThat(ownResult.getResponse().getStatus()).isEqualTo(400);
        assertThat(readJson(ownResult).get("code").asText()).isEqualTo("report_own_content");
        assertError(postJson("/api/v1/reports", Map.of(
                "targetType", "PUBLIC_DOG_CARD", "targetId", privateDogId, "reason", "SPAM"
        ), reporter), 404, "report_target_not_found");
        assertError(postJson("/api/v1/reports", Map.of(
                "targetType", "PUBLIC_DOG_CARD", "targetId", UNKNOWN_ID, "reason", "SPAM"
        ), reporter), 404, "report_target_not_found");
        assertError(postJson("/api/v1/reports", Map.of(
                "targetType", "PUBLIC_DOG_CARD", "targetId", publicDogId, "reason", "SPAM"
        ), reporter), 409, "report_already_exists");

        // Regular users cannot read the admin report queue.
        mockMvc.perform(get("/api/v1/admin/reports").header(AUTH, reporter.bearer()))
                .andExpect(status().isForbidden());

        MvcResult adminQueue = mockMvc.perform(get("/api/v1/admin/reports")
                        .param("status", "OPEN")
                        .header(AUTH, admin.bearer()))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode queue = readJson(adminQueue);
        JsonNode item = findItem(queue.get("items"), report.get("id").asText());
        assertThat(item).isNotNull();
        assertThat(item.get("targetType").asText()).isEqualTo("PUBLIC_DOG_CARD");
        assertThat(item.get("targetTitle").asText()).isEqualTo("Публичная карточка собаки");
        assertThat(item.get("targetPreview").asText()).contains("Бим").contains("Корги");
        assertThat(item.get("targetAuthorEmail").asText()).isEqualTo(owner.email());
        assertThat(item.get("reporterEmail").asText()).isEqualTo(reporter.email());
        String adminText = adminQueue.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(adminText).doesNotContain("Личные заметки");

        MvcResult resolved = postJson("/api/v1/admin/reports/" + report.get("id").asText() + "/resolve",
                Map.of("note", "Карточка проверена администратором"), admin);
        assertThat(resolved.getResponse().getStatus()).isEqualTo(200);
        assertThat(readJson(resolved).get("status").asText()).isEqualTo("RESOLVED");
        MvcResult resolvedAgain = postJson("/api/v1/admin/reports/" + report.get("id").asText() + "/resolve",
                Map.of("note", "Повторное решение"), admin);
        assertThat(resolvedAgain.getResponse().getStatus()).isEqualTo(409);
        assertThat(readJson(resolvedAgain).get("code").asText()).isEqualTo("report_conflict");

        JsonNode openAfter = readJson(mockMvc.perform(get("/api/v1/admin/reports")
                        .param("status", "OPEN")
                        .header(AUTH, admin.bearer()))
                .andExpect(status().isOk())
                .andReturn());
        assertThat(findItem(openAfter.get("items"), report.get("id").asText())).isNull();
        JsonNode allAfter = readJson(mockMvc.perform(get("/api/v1/admin/reports")
                        .param("status", "ALL")
                        .header(AUTH, admin.bearer()))
                .andExpect(status().isOk())
                .andReturn());
        JsonNode closed = findItem(allAfter.get("items"), report.get("id").asText());
        assertThat(closed).isNotNull();
        assertThat(closed.get("status").asText()).isEqualTo("RESOLVED");
    }

    // --- helpers ---

    private MvcResult anonymousGet(String path) throws Exception {
        return mockMvc.perform(get(path)).andReturn();
    }

    private void assertError(MvcResult result, int status, String code) throws Exception {
        assertThat(result.getResponse().getStatus()).isEqualTo(status);
        assertThat(readJson(result).get("code").asText()).isEqualTo(code);
    }

    private void assertError(org.springframework.test.web.servlet.ResultActions actions, int status, String code)
            throws Exception {
        MvcResult result = actions.andReturn();
        assertError(result, status, code);
    }

    private Set<String> search(String cityId, String q, String sex) throws Exception {
        var request = get("/api/v1/public/dogs").param("cityId", cityId);
        if (q != null) {
            request.param("q", q);
        }
        if (sex != null) {
            request.param("sex", sex);
        }
        MvcResult result = mockMvc.perform(request).andReturn();
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        return ids(readJson(result).get("items"));
    }

    private Set<String> ids(JsonNode items) {
        Set<String> result = new HashSet<>();
        for (JsonNode item : items) {
            result.add(item.get("id").asText());
        }
        return result;
    }

    private JsonNode findItem(JsonNode items, String id) {
        for (JsonNode item : items) {
            if (id.equals(item.get("id").asText())) {
                return item;
            }
        }
        return null;
    }

    private Account register(String prefix) throws Exception {
        String email = "p15-" + prefix + "-" + seq.getAndIncrement() + "@example.com";
        String token = AuthTestSupport.registerVerified(mockMvc, objectMapper, jdbcTemplate, email);
        String id = jdbcTemplate.queryForObject(
                "SELECT id::text FROM app_users WHERE email = ?", String.class, email);
        return new Account(id, email, "Bearer " + token);
    }

    private void onboard(Account account, String cityId) throws Exception {
        mockMvc.perform(patch("/api/v1/me/onboarding")
                        .header(AUTH, account.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("cityId", cityId, "locale", "ru"))))
                .andExpect(status().isOk());
    }

    private String createDog(
            Account owner,
            String name,
            String breed,
            String sex,
            String birthDate,
            String notes,
            boolean publicProfile
    ) throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("name", name);
        if (breed != null) {
            body.put("breed", breed);
        }
        body.put("sex", sex);
        if (birthDate != null) {
            body.put("birthDate", birthDate);
        }
        if (notes != null) {
            body.put("notes", notes);
        }
        MvcResult created = postJson("/api/v1/dogs", body, owner);
        assertThat(created.getResponse().getStatus()).isEqualTo(201);
        String dogId = readJson(created).get("id").asText();
        if (publicProfile) {
            mockMvc.perform(patch("/api/v1/dogs/" + dogId + "/visibility")
                            .header(AUTH, owner.bearer())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of("publicProfile", true))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.publicProfile").value(true));
        }
        return dogId;
    }

    private MvcResult postJson(String path, Object body, Account account) throws Exception {
        return mockMvc.perform(post(path)
                        .header(AUTH, account.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body)))
                .andReturn();
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    private JsonNode readJson(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

}
