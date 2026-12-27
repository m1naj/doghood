package com.doghood.admin;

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
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "doghood.places.demo-fixtures-enabled=false",
        "doghood.notifications.scheduling-enabled=false",
        "doghood.rate-limit.enabled=false"
})
@AutoConfigureMockMvc
@Testcontainers
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ModerationAdminIntegrationTest {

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

    @Test
    @Order(1)
    void rejectionReasonsSlaAndAppealsWorkForAllPublicationTypes() throws Exception {
        String ownerA = registerAndOnboard("p02-owner-a@example.com");
        String ownerB = registerAndOnboard("p02-owner-b@example.com");
        String moderator = registerWithRole("p02-moderator@example.com", "MODERATOR");
        String admin = registerWithRole("p02-admin@example.com", "ADMIN");

        // Non-admins never reach the admin panel; admins never lose moderation queue access.
        mockMvc.perform(get("/api/v1/admin/overview"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/admin/overview").header(AUTH, ownerA))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/overview").header(AUTH, moderator))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/appeals").header(AUTH, moderator))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/overview").header(AUTH, admin))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/moderation/queue").header(AUTH, moderator))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/moderation/queue").header(AUTH, admin))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/moderation/queue")
                        .header(AUTH, moderator)
                        .param("type", "USER"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_filter"));

        // --- Place suggestion: SLA fields, rejection reason validation, appeal overturn ---
        JsonNode suggestion = createSuggestion(ownerA, "P02: тестовая карточка для апелляции");
        String suggestionId = suggestion.get("id").asText();
        String placeId = suggestion.get("placeId").asText();

        MvcResult queueBefore = mockMvc.perform(get("/api/v1/moderation/queue")
                        .header(AUTH, moderator)
                        .param("type", "PLACE_SUGGESTION")
                        .param("limit", "50"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode queueItem = findById(readJson(queueBefore).get("items"), suggestionId);
        assertThat(queueItem).isNotNull();
        assertThat(queueItem.get("slaDueAt").asText()).isNotBlank();
        assertThat(queueItem.get("overdue").asBoolean()).isFalse();

        // Backdate: the queue and admin panel must show the 24h SLA as overdue.
        jdbcTemplate.update(
                "UPDATE place_suggestions SET created_at = now() - interval '25 hours' WHERE id = ?",
                UUID.fromString(suggestionId));
        MvcResult overdueQueue = mockMvc.perform(get("/api/v1/moderation/queue")
                        .header(AUTH, moderator)
                        .param("type", "PLACE_SUGGESTION")
                        .param("limit", "50"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode overdueItem = findById(readJson(overdueQueue).get("items"), suggestionId);
        assertThat(overdueItem.get("overdue").asBoolean()).isTrue();

        // Rejection requires a body, a reason and a sane comment.
        mockMvc.perform(post("/api/v1/moderation/place-suggestions/{id}/reject", suggestionId)
                        .header(AUTH, moderator))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"));
        mockMvc.perform(post("/api/v1/moderation/place-suggestions/{id}/reject", suggestionId)
                        .header(AUTH, moderator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_error"));
        mockMvc.perform(post("/api/v1/moderation/place-suggestions/{id}/reject", suggestionId)
                        .header(AUTH, moderator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("reason", "UNKNOWN"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"));
        mockMvc.perform(post("/api/v1/moderation/place-suggestions/{id}/reject", suggestionId)
                        .header(AUTH, moderator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("reason", "SPAM", "comment", " x "))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_error"));
        mockMvc.perform(post("/api/v1/moderation/place-suggestions/{id}/reject", suggestionId)
                        .header(AUTH, moderator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("reason", "SPAM", "comment", "  Реклама без адреса  "))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));

        mockMvc.perform(get("/api/v1/places/suggestions").header(AUTH, ownerA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].status").value("REJECTED"))
                .andExpect(jsonPath("$[0].rejectionReason").value("SPAM"))
                .andExpect(jsonPath("$[0].rejectionComment").value("Реклама без адреса"));
        mockMvc.perform(get("/api/v1/places/{id}", placeId).header(AUTH, ownerA))
                .andExpect(status().isNotFound());

        // Appeal validation: owner only, window, length, reason required.
        mockMvc.perform(post("/api/v1/appeals")
                        .header(AUTH, ownerB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(appealBody("PLACE_SUGGESTION", suggestionId, "Чужое предложение пытается обжаловать.")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("appeal_target_not_found"));
        mockMvc.perform(post("/api/v1/appeals")
                        .header(AUTH, ownerA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(appealBody("PLACE_SUGGESTION", suggestionId, "коротко")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_error"));
        mockMvc.perform(post("/api/v1/appeals")
                        .header(AUTH, ownerA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(appealBody("USER", suggestionId, "Некорректный тип цели для апелляции.")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_error"));
        MvcResult appealCreated = mockMvc.perform(post("/api/v1/appeals")
                        .header(AUTH, ownerA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(appealBody("PLACE_SUGGESTION", suggestionId,
                                "  Карточка реальная, прошу проверить повторно.  ")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.targetType").value("PLACE_SUGGESTION"))
                .andExpect(jsonPath("$.targetId").value(suggestionId))
                .andExpect(jsonPath("$.text").value("Карточка реальная, прошу проверить повторно."))
                .andExpect(jsonPath("$.decidedAt").value(nullValue()))
                .andReturn();
        String appealId = readJson(appealCreated).get("id").asText();
        assertThat(appealCreated.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("p02-owner-a@example.com", "appellantId", "decidedBy");

        mockMvc.perform(post("/api/v1/appeals")
                        .header(AUTH, ownerA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(appealBody("PLACE_SUGGESTION", suggestionId,
                                "Повторная апелляция на ту же публикацию.")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("appeal_already_exists"));
        mockMvc.perform(get("/api/v1/appeals/mine").header(AUTH, ownerA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(appealId))
                .andExpect(jsonPath("$[0].status").value("SUBMITTED"));
        mockMvc.perform(get("/api/v1/appeals/mine").header(AUTH, ownerB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        // Admin appeal queue shows target preview and appellant email; only ADMIN decides.
        MvcResult adminAppeals = mockMvc.perform(get("/api/v1/admin/appeals")
                        .header(AUTH, admin)
                        .param("limit", "50"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode adminAppeal = findById(readJson(adminAppeals).get("items"), appealId);
        assertThat(adminAppeal).isNotNull();
        assertThat(adminAppeal.get("appellantEmail").asText()).isEqualTo("p02-owner-a@example.com");
        assertThat(adminAppeal.get("targetTitle").asText()).contains("P02: тестовая карточка");
        assertThat(adminAppeal.get("status").asText()).isEqualTo("SUBMITTED");
        mockMvc.perform(post("/api/v1/admin/appeals/{id}/overturn", appealId)
                        .header(AUTH, moderator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("note", "Нельзя, нет прав."))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/admin/appeals/{id}/overturn", appealId)
                        .header(AUTH, admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("note", " x "))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_error"));
        mockMvc.perform(post("/api/v1/admin/appeals/{id}/overturn", appealId)
                        .header(AUTH, admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("note", "  Повторная проверка подтвердила карточку  "))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OVERTURNED"))
                .andExpect(jsonPath("$.decisionNote").value("Повторная проверка подтвердила карточку"));
        mockMvc.perform(post("/api/v1/admin/appeals/{id}/overturn", appealId)
                        .header(AUTH, admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("appeal_conflict"));
        mockMvc.perform(post("/api/v1/admin/appeals/{id}/uphold", appealId)
                        .header(AUTH, admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("appeal_conflict"));

        mockMvc.perform(get("/api/v1/places/suggestions").header(AUTH, ownerA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("APPROVED"))
                .andExpect(jsonPath("$[0].rejectionReason").value(nullValue()))
                .andExpect(jsonPath("$[0].rejectionComment").value(nullValue()));
        mockMvc.perform(get("/api/v1/places/{id}", placeId).header(AUTH, ownerB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationStatus").value("MODERATOR_VERIFIED"))
                .andExpect(jsonPath("$.lastVerifiedAt").isNotEmpty());
        mockMvc.perform(get("/api/v1/appeals/mine").header(AUTH, ownerA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("OVERTURNED"))
                .andExpect(jsonPath("$[0].decidedAt").isNotEmpty())
                .andExpect(jsonPath("$[0].decisionNote").value("Повторная проверка подтвердила карточку"));

        // --- Place review: rejected -> appeal upheld keeps it hidden ---
        JsonNode secondPlace = createSuggestion(ownerA, "P02: второе место для отзывов");
        String secondSuggestionId = secondPlace.get("id").asText();
        String secondPlaceId = secondPlace.get("placeId").asText();
        mockMvc.perform(post("/api/v1/moderation/place-suggestions/{id}/approve", secondSuggestionId)
                        .header(AUTH, moderator))
                .andExpect(status().isOk());
        String reviewId = createReview(ownerB, secondPlaceId);
        mockMvc.perform(post("/api/v1/moderation/reviews/{id}/reject", reviewId)
                        .header(AUTH, moderator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("reason", "INACCURATE", "comment", "Нет подтверждения фактов."))))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/places/{id}/reviews/me", secondPlaceId).header(AUTH, ownerB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.moderationStatus").value("REJECTED"))
                .andExpect(jsonPath("$.rejectionReason").value("INACCURATE"))
                .andExpect(jsonPath("$.rejectionComment").value("Нет подтверждения фактов."));
        String reviewAppealId = submitAppeal(ownerB, "PLACE_REVIEW", reviewId,
                "Отзыв основан на личном визите, прошу пересмотреть.");
        mockMvc.perform(post("/api/v1/admin/appeals/{id}/uphold", reviewAppealId)
                        .header(AUTH, admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("note", "Нарушение подтверждено."))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UPHELD"));
        mockMvc.perform(get("/api/v1/places/{id}/reviews/me", secondPlaceId).header(AUTH, ownerB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.moderationStatus").value("REJECTED"))
                .andExpect(jsonPath("$.rejectionReason").value("INACCURATE"));
        mockMvc.perform(get("/api/v1/places/{id}/reviews", secondPlaceId).header(AUTH, ownerA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));

        // --- Community post: rejected -> appeal overturned publishes it ---
        String postId = createCommunityPost(ownerA, "P02: публикация для проверки апелляции в ленте.");
        mockMvc.perform(post("/api/v1/moderation/community-posts/{id}/reject", postId)
                        .header(AUTH, moderator))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"));
        mockMvc.perform(post("/api/v1/moderation/community-posts/{id}/reject", postId)
                        .header(AUTH, moderator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("reason", "OFF_TOPIC", "comment", "Не по теме города."))))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/community/posts/mine").header(AUTH, ownerA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(postId))
                .andExpect(jsonPath("$[0].status").value("REJECTED"))
                .andExpect(jsonPath("$[0].rejectionReason").value("OFF_TOPIC"))
                .andExpect(jsonPath("$[0].rejectionComment").value("Не по теме города."));
        String postAppealId = submitAppeal(ownerA, "COMMUNITY_POST", postId,
                "Публикация про прогулки с собакой в нашем городе, это по теме.");
        mockMvc.perform(post("/api/v1/admin/appeals/{id}/overturn", postAppealId)
                        .header(AUTH, admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OVERTURNED"));
        mockMvc.perform(get("/api/v1/community/posts/mine").header(AUTH, ownerA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("PUBLISHED"))
                .andExpect(jsonPath("$[0].rejectionReason").value(nullValue()));
        mockMvc.perform(get("/api/v1/community/posts").header(AUTH, ownerB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(postId))
                .andExpect(jsonPath("$.items[0].status").value("PUBLISHED"));

        // --- Lost pet report: appeal window expiry, then overturn on a fresh report ---
        String expiredReportId = createLostPetReport(ownerA, "P02: объявление для проверки срока апелляции.");
        mockMvc.perform(post("/api/v1/moderation/lost-pet-reports/{id}/reject", expiredReportId)
                        .header(AUTH, moderator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("reason", "INACCURATE"))))
                .andExpect(status().isOk());
        jdbcTemplate.update(
                "UPDATE lost_pet_reports SET moderated_at = now() - interval '15 days' WHERE id = ?",
                UUID.fromString(expiredReportId));
        mockMvc.perform(post("/api/v1/appeals")
                        .header(AUTH, ownerA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(appealBody("LOST_PET_REPORT", expiredReportId,
                                "Поздняя апелляция после истечения окна в 14 дней.")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("appeal_window_expired"));

        String reportId = createLostPetReport(ownerA, "P02: объявление, отклонённое и восстановленное.");
        mockMvc.perform(post("/api/v1/moderation/lost-pet-reports/{id}/reject", reportId)
                        .header(AUTH, moderator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("reason", "INACCURATE", "comment", "Недостаточно данных."))))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/lost-pet-reports/mine").header(AUTH, ownerA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(reportId))
                .andExpect(jsonPath("$[0].status").value("REJECTED"))
                .andExpect(jsonPath("$[0].rejectionReason").value("INACCURATE"));
        String reportAppealId = submitAppeal(ownerA, "LOST_PET_REPORT", reportId,
                "Данные в объявлении верные, приложите проверку, пожалуйста.");
        mockMvc.perform(post("/api/v1/admin/appeals/{id}/overturn", reportAppealId)
                        .header(AUTH, admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("note", "Проверено, публикуем."))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OVERTURNED"));
        mockMvc.perform(get("/api/v1/lost-pet-reports/{id}", reportId).header(AUTH, ownerB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.publishedAt").isNotEmpty())
                .andExpect(jsonPath("$.expiresAt").isNotEmpty())
                .andExpect(jsonPath("$.rejectionReason").value(nullValue()));
        mockMvc.perform(get("/api/v1/lost-pet-reports/mine").header(AUTH, ownerA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(reportId))
                .andExpect(jsonPath("$[0].status").value("ACTIVE"));

        // Admin publication read model reflects approved/rejected items and author emails.
        MvcResult adminPublications = mockMvc.perform(get("/api/v1/admin/publications")
                        .header(AUTH, admin)
                        .param("type", "COMMUNITY_POST")
                        .param("state", "PUBLISHED")
                        .param("limit", "50"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode publishedPost = findById(readJson(adminPublications).get("items"), postId);
        assertThat(publishedPost).isNotNull();
        assertThat(publishedPost.get("authorEmail").asText()).isEqualTo("p02-owner-a@example.com");
        assertThat(publishedPost.get("rejectionReason").isNull()).isTrue();

        // Audit entries for appeals carry only ids/codes (no free-text notes).
        String overturnAudit = jdbcTemplate.queryForObject(
                "SELECT details FROM moderation_actions WHERE action = 'PLACE_APPEAL_OVERTURNED' AND target_id = ?",
                String.class, UUID.fromString(suggestionId));
        assertThat(overturnAudit).isEqualTo("appealId=" + appealId);
        Long adminAudit = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM moderation_actions a JOIN app_users u ON u.id = a.moderator_id "
                        + "WHERE u.email = ? AND a.action IN ('PLACE_APPEAL_UPHELD','PLACE_APPEAL_OVERTURNED',"
                        + "'REVIEW_APPEAL_UPHELD','REVIEW_APPEAL_OVERTURNED','LOST_PET_APPEAL_UPHELD',"
                        + "'LOST_PET_APPEAL_OVERTURNED','COMMUNITY_POST_APPEAL_UPHELD','COMMUNITY_POST_APPEAL_OVERTURNED')",
                Long.class, "p02-admin@example.com");
        assertThat(adminAudit).isEqualTo(4L);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM moderation_actions WHERE details LIKE '%Проверено%' OR details LIKE '%Нарушение%'",
                Long.class)).isZero();
    }

    @Test
    @Order(2)
    void adminManagesReportsUsersBlocksAndAuditJournal() throws Exception {
        String admin = registerWithRole("p02-admin-2@example.com", "ADMIN");
        String admin2 = registerWithRole("p02-admin-3@example.com", "ADMIN");
        String moderator = registerWithRole("p02-moderator-2@example.com", "MODERATOR");
        String ownerC = registerAndOnboard("p02-owner-c@example.com");
        String ownerD = registerAndOnboard("p02-owner-d@example.com");
        UUID ownerDId = idOf("p02-owner-d@example.com");

        // Owner C owns a published place; owner D creates published content to report.
        JsonNode place = createSuggestion(ownerC, "P02: место для жалоб на контент");
        String placeSuggestionId = place.get("id").asText();
        String placeId = place.get("placeId").asText();
        mockMvc.perform(post("/api/v1/moderation/place-suggestions/{id}/approve", placeSuggestionId)
                        .header(AUTH, moderator))
                .andExpect(status().isOk());

        // A pending post must not be reportable.
        String pendingPostId = createCommunityPost(ownerD, "P02: черновик на модерации, его нельзя жаловаться.");
        mockMvc.perform(post("/api/v1/reports")
                        .header(AUTH, ownerC)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reportBody("COMMUNITY_POST", pendingPostId, "SPAM", null)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("report_target_not_found"));

        String reviewId = createReview(ownerD, placeId);
        mockMvc.perform(post("/api/v1/moderation/reviews/{id}/approve", reviewId)
                        .header(AUTH, moderator))
                .andExpect(status().isOk());
        String postId = createCommunityPost(ownerD, "P02: опубликованная публикация для жалобы.");
        mockMvc.perform(post("/api/v1/moderation/community-posts/{id}/approve", postId)
                        .header(AUTH, moderator))
                .andExpect(status().isOk());
        String reportLostPetId = createLostPetReport(ownerD, "P02: опубликованное объявление для жалобы.");
        mockMvc.perform(post("/api/v1/moderation/lost-pet-reports/{id}/approve", reportLostPetId)
                        .header(AUTH, moderator))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/reports"))
                .andExpect(status().isUnauthorized());

        // Reason validation and own-content rule.
        mockMvc.perform(post("/api/v1/reports")
                        .header(AUTH, ownerC)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reportBody("PLACE_REVIEW", reviewId, "OTHER", "   ")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_error"));
        mockMvc.perform(post("/api/v1/reports")
                        .header(AUTH, ownerC)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reportBody("PLACE_REVIEW", reviewId, "SPAM", " x ")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_error"));
        mockMvc.perform(post("/api/v1/reports")
                        .header(AUTH, ownerD)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reportBody("PLACE_REVIEW", reviewId, "SPAM", null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("report_own_content"));
        mockMvc.perform(post("/api/v1/reports")
                        .header(AUTH, ownerC)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reportBody("PLACE_REVIEW", UUID.randomUUID().toString(), "SPAM", null)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("report_target_not_found"));

        // Submit reports on all three user-generated content types.
        MvcResult reviewReportCreated = mockMvc.perform(post("/api/v1/reports")
                        .header(AUTH, ownerC)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reportBody("PLACE_REVIEW", reviewId, "SPAM", "  Рекламный отзыв  ")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.reason").value("SPAM"))
                .andExpect(jsonPath("$.comment").value("Рекламный отзыв"))
                .andReturn();
        String reviewReportId = readJson(reviewReportCreated).get("id").asText();
        assertThat(reviewReportCreated.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("p02-owner-c@example.com", "reporterId", "authorId");
        mockMvc.perform(post("/api/v1/reports")
                        .header(AUTH, ownerC)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reportBody("PLACE_REVIEW", reviewId, "OFFENSIVE", null)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("report_already_exists"));
        String lostPetReportId = readJson(mockMvc.perform(post("/api/v1/reports")
                        .header(AUTH, ownerC)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reportBody("LOST_PET_REPORT", reportLostPetId, "OFFENSIVE", "  Оскорбления  ")))
                .andExpect(status().isCreated())
                .andReturn()).get("id").asText();
        String postReportId = readJson(mockMvc.perform(post("/api/v1/reports")
                        .header(AUTH, ownerC)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reportBody("COMMUNITY_POST", postId, "OTHER", "  Другое нарушение  ")))
                .andExpect(status().isCreated())
                .andReturn()).get("id").asText();

        // Reports queue is ADMIN-only and contains previews + emails (admin panel scope).
        mockMvc.perform(get("/api/v1/admin/reports").header(AUTH, moderator))
                .andExpect(status().isForbidden());
        MvcResult adminReports = mockMvc.perform(get("/api/v1/admin/reports")
                        .header(AUTH, admin)
                        .param("limit", "50"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode reportItem = findById(readJson(adminReports).get("items"), reviewReportId);
        assertThat(reportItem).isNotNull();
        assertThat(reportItem.get("reporterEmail").asText()).isEqualTo("p02-owner-c@example.com");
        assertThat(reportItem.get("targetAuthorEmail").asText()).isEqualTo("p02-owner-d@example.com");
        assertThat(reportItem.get("targetTitle").asText()).contains("P02: место для жалоб");
        assertThat(reportItem.get("targetPreview").asText()).contains("P02: тестовый отзыв");
        assertThat(findById(readJson(adminReports).get("items"), postReportId)).isNotNull();
        assertThat(findById(readJson(adminReports).get("items"), lostPetReportId)).isNotNull();

        mockMvc.perform(post("/api/v1/admin/reports/{id}/resolve", reviewReportId)
                        .header(AUTH, moderator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/admin/reports/{id}/resolve", reviewReportId)
                        .header(AUTH, admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("note", "  Жалоба подтверждена, отзыв отклонён модератором позже  "))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"));
        mockMvc.perform(post("/api/v1/admin/reports/{id}/resolve", reviewReportId)
                        .header(AUTH, admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("report_conflict"));
        mockMvc.perform(post("/api/v1/admin/reports/{id}/dismiss", lostPetReportId)
                        .header(AUTH, admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("note", "Нарушений не найдено."))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISMISSED"));
        mockMvc.perform(post("/api/v1/admin/reports/{id}/dismiss", UUID.randomUUID().toString())
                        .header(AUTH, admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("report_not_found"));

        MvcResult resolvedReports = mockMvc.perform(get("/api/v1/admin/reports")
                        .header(AUTH, admin)
                        .param("status", "RESOLVED")
                        .param("limit", "50"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode resolvedItem = findById(readJson(resolvedReports).get("items"), reviewReportId);
        assertThat(resolvedItem).isNotNull();
        assertThat(resolvedItem.get("resolvedByEmail").asText()).isEqualTo("p02-admin-2@example.com");
        assertThat(resolvedItem.get("resolutionNote").asText()).contains("Жалоба подтверждена");
        MvcResult allReports = mockMvc.perform(get("/api/v1/admin/reports")
                        .header(AUTH, admin)
                        .param("status", "ALL")
                        .param("limit", "50"))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(findById(readJson(allReports).get("items"), postReportId)).isNotNull();
        assertThat(findById(readJson(allReports).get("items"), lostPetReportId)
                .get("status").asText()).isEqualTo("DISMISSED");

        // --- Users admin: search, roles, blocks ---
        mockMvc.perform(get("/api/v1/admin/users").header(AUTH, moderator))
                .andExpect(status().isForbidden());
        MvcResult userSearch = mockMvc.perform(get("/api/v1/admin/users")
                        .header(AUTH, admin)
                        .param("q", "p02-owner-d"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].email").value("p02-owner-d@example.com"))
                .andExpect(jsonPath("$.items[0].role").value("USER"))
                .andExpect(jsonPath("$.items[0].enabled").value(true))
                .andExpect(jsonPath("$.items[0].emailVerified").value(true))
                .andExpect(jsonPath("$.items[0].blockReason").value(nullValue()))
                .andReturn();
        assertThat(userSearch.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("password", "token");
        mockMvc.perform(get("/api/v1/admin/users")
                        .header(AUTH, admin)
                        .param("q", "%"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
        mockMvc.perform(get("/api/v1/admin/users")
                        .header(AUTH, admin)
                        .param("q", "_"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
        mockMvc.perform(get("/api/v1/admin/users")
                        .header(AUTH, admin)
                        .param("role", "SUPERUSER"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_filter"));
        mockMvc.perform(get("/api/v1/admin/users")
                        .header(AUTH, admin)
                        .param("limit", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_filter"));

        // Promote/demote moderators; ADMIN role is never grantable/editable via API.
        mockMvc.perform(patch("/api/v1/admin/users/{id}/role", ownerDId)
                        .header(AUTH, admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("role", "ADMIN"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_error"));
        mockMvc.perform(patch("/api/v1/admin/users/{id}/role", ownerDId)
                        .header(AUTH, moderator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("role", "MODERATOR"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/v1/admin/users/{id}/role", ownerDId)
                        .header(AUTH, admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("role", "MODERATOR"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("MODERATOR"));
        mockMvc.perform(get("/api/v1/moderation/queue").header(AUTH, ownerD))
                .andExpect(status().isOk());
        mockMvc.perform(patch("/api/v1/admin/users/{id}/role", ownerDId)
                        .header(AUTH, admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("role", "MODERATOR"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("admin_conflict"));
        mockMvc.perform(patch("/api/v1/admin/users/{id}/role", ownerDId)
                        .header(AUTH, admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("role", "USER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("USER"));
        mockMvc.perform(get("/api/v1/moderation/queue").header(AUTH, ownerD))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/v1/admin/users/{id}/role", idOf("p02-admin-2@example.com"))
                        .header(AUTH, admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("role", "USER"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("admin_conflict"));
        mockMvc.perform(patch("/api/v1/admin/users/{id}/role", idOf("p02-admin-3@example.com"))
                        .header(AUTH, admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("role", "MODERATOR"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("admin_conflict"));
        mockMvc.perform(patch("/api/v1/admin/users/{id}/role", UUID.randomUUID().toString())
                        .header(AUTH, admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("role", "MODERATOR"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("user_not_found"));

        // Blocking requires a reason, revokes sessions and blocks login with account_blocked.
        mockMvc.perform(post("/api/v1/admin/users/{id}/block", ownerDId)
                        .header(AUTH, admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("reason", "  "))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_error"));
        mockMvc.perform(post("/api/v1/admin/users/{id}/block", idOf("p02-admin-3@example.com"))
                        .header(AUTH, admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("reason", "Попытка заблокировать администратора."))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("admin_conflict"));
        mockMvc.perform(post("/api/v1/admin/users/{id}/block", idOf("p02-admin-2@example.com"))
                        .header(AUTH, admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("reason", "Попытка заблокировать себя."))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("admin_conflict"));
        mockMvc.perform(post("/api/v1/admin/users/{id}/block", ownerDId)
                        .header(AUTH, admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("reason", "  Спам и оскорбления в публикациях  "))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false))
                .andExpect(jsonPath("$.blockReason").value("Спам и оскорбления в публикациях"))
                .andExpect(jsonPath("$.blockedAt").isNotEmpty())
                .andExpect(jsonPath("$.blockedByEmail").value("p02-admin-2@example.com"));
        mockMvc.perform(get("/api/v1/me").header(AUTH, ownerD))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", "p02-owner-d@example.com", "password", PASSWORD))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("account_blocked"));
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", "p02-owner-d@example.com", "password", "wrong-password"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_credentials"));
        mockMvc.perform(post("/api/v1/admin/users/{id}/block", ownerDId)
                        .header(AUTH, admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("reason", "Повторная блокировка."))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("admin_conflict"));
        mockMvc.perform(get("/api/v1/admin/users")
                        .header(AUTH, admin)
                        .param("status", "BLOCKED")
                        .param("q", "p02-owner-d"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].enabled").value(false))
                .andExpect(jsonPath("$.items[0].blockedByEmail").value("p02-admin-2@example.com"));

        mockMvc.perform(get("/api/v1/admin/users/{id}/block", ownerDId).header(AUTH, admin))
                .andExpect(status().isMethodNotAllowed());

        // Overview sees the blocked user and pending/overdue publications.
        jdbcTemplate.update(
                "UPDATE community_posts SET created_at = now() - interval '26 hours' WHERE id = ?",
                UUID.fromString(pendingPostId));
        MvcResult overview = mockMvc.perform(get("/api/v1/admin/overview").header(AUTH, admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pendingPublications").isNumber())
                .andExpect(jsonPath("$.overduePublications").isNumber())
                .andExpect(jsonPath("$.openReports").isNumber())
                .andExpect(jsonPath("$.submittedAppeals").isNumber())
                .andExpect(jsonPath("$.blockedUsers").isNumber())
                .andReturn();
        JsonNode overviewJson = readJson(overview);
        assertThat(overviewJson.get("blockedUsers").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(overviewJson.get("pendingPublications").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(overviewJson.get("overduePublications").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(overviewJson.get("openReports").asLong()).isGreaterThanOrEqualTo(1);

        // Admin publications list supports state/type filters and shows overdue SLA.
        MvcResult pendingPublications = mockMvc.perform(get("/api/v1/admin/publications")
                        .header(AUTH, admin)
                        .param("type", "COMMUNITY_POST")
                        .param("state", "PENDING")
                        .param("limit", "50"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode pendingItem = findById(readJson(pendingPublications).get("items"), pendingPostId);
        assertThat(pendingItem).isNotNull();
        assertThat(pendingItem.get("overdue").asBoolean()).isTrue();
        assertThat(pendingItem.get("slaDueAt").asText()).isNotBlank();
        assertThat(pendingItem.get("authorEmail").asText()).isEqualTo("p02-owner-d@example.com");
        mockMvc.perform(get("/api/v1/admin/publications")
                        .header(AUTH, admin)
                        .param("type", "USER"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_filter"));
        mockMvc.perform(get("/api/v1/admin/publications")
                        .header(AUTH, admin)
                        .param("state", "BOGUS"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_filter"));

        // Unblock restores login; old revoked token stays invalid.
        mockMvc.perform(post("/api/v1/admin/users/{id}/unblock", ownerDId)
                        .header(AUTH, admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.blockedAt").value(nullValue()))
                .andExpect(jsonPath("$.blockReason").value(nullValue()));
        mockMvc.perform(post("/api/v1/admin/users/{id}/unblock", ownerDId)
                        .header(AUTH, admin))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("admin_conflict"));
        MvcResult loginAgain = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", "p02-owner-d@example.com", "password", PASSWORD))))
                .andExpect(status().isOk())
                .andReturn();
        String newOwnerDToken = "Bearer " + readJson(loginAgain).get("token").asText();
        mockMvc.perform(get("/api/v1/me").header(AUTH, newOwnerDToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("p02-owner-d@example.com"));
        mockMvc.perform(get("/api/v1/me").header(AUTH, ownerD))
                .andExpect(status().isUnauthorized());

        // Audit journal: ADMIN-only, newest first, actor/target emails without free-text notes.
        mockMvc.perform(get("/api/v1/admin/audit").header(AUTH, moderator))
                .andExpect(status().isForbidden());
        MvcResult journal = mockMvc.perform(get("/api/v1/admin/audit")
                        .header(AUTH, admin)
                        .param("limit", "50"))
                .andExpect(status().isOk())
                .andReturn();
        List<JsonNode> entries = new ArrayList<>();
        readJson(journal).get("items").forEach(entries::add);
        List<String> actions = new ArrayList<>();
        entries.forEach(entry -> actions.add(entry.get("action").asText()));
        assertThat(actions).contains("USER_ROLE_CHANGED", "USER_BLOCKED", "USER_UNBLOCKED",
                "REPORT_RESOLVED", "REPORT_DISMISSED");
        JsonNode blockEntry = entries.stream()
                .filter(entry -> entry.get("action").asText().equals("USER_BLOCKED"))
                .findFirst().orElseThrow();
        assertThat(blockEntry.get("actorEmail").asText()).isEqualTo("p02-admin-2@example.com");
        assertThat(blockEntry.get("actorRole").asText()).isEqualTo("ADMIN");
        assertThat(blockEntry.get("targetType").asText()).isEqualTo("USER");
        assertThat(blockEntry.get("targetId").asText()).isEqualTo(ownerDId.toString());
        assertThat(blockEntry.get("targetEmail").asText()).isEqualTo("p02-owner-d@example.com");
        assertThat(blockEntry.get("details").isNull()).isTrue();
        String journalText = journal.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(journalText).doesNotContain("Спам и оскорбления", "Жалоба подтверждена",
                "Повторная проверка", PASSWORD);
        assertThat(actions.stream().filter("USER_ROLE_CHANGED"::equals).count()).isGreaterThanOrEqualTo(2L);
        mockMvc.perform(get("/api/v1/admin/audit")
                        .header(AUTH, admin)
                        .param("limit", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_filter"));
    }

    // --- helpers ---

    private String register(String email) throws Exception {
        return "Bearer " + AuthTestSupport.registerVerified(mockMvc, objectMapper, jdbcTemplate, email);
    }

    private String registerWithRole(String email, String role) throws Exception {
        String bearer = register(email);
        jdbcTemplate.update("UPDATE app_users SET role = ? WHERE email = ?", role, email);
        return bearer;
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
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.onboardingCompleted").value(true));
        return bearer;
    }

    private UUID idOf(String email) {
        return jdbcTemplate.queryForObject("SELECT id FROM app_users WHERE email = ?", UUID.class, email);
    }

    private JsonNode createSuggestion(String bearer, String name) throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("name", name);
        body.put("categorySlug", "park");
        body.put("address", "ул. Тестовая, 1");
        body.put("lat", 55.75);
        body.put("lon", 37.62);
        body.put("description", "Тестовое описание для интеграционной проверки.");
        MvcResult result = mockMvc.perform(post("/api/v1/places/suggestions")
                        .header(AUTH, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body)))
                .andExpect(status().isCreated())
                .andReturn();
        return readJson(result);
    }

    private String createReview(String bearer, String placeId) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/places/{id}/reviews", placeId)
                        .header(AUTH, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("rating", 5, "text", "P02: тестовый отзыв для проверки модерации."))))
                .andExpect(status().isCreated())
                .andReturn();
        return readJson(result).get("id").asText();
    }

    private String createCommunityPost(String bearer, String body) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/community/posts")
                        .header(AUTH, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("body", body))))
                .andExpect(status().isCreated())
                .andReturn();
        return readJson(result).get("id").asText();
    }

    private String createLostPetReport(String bearer, String description) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/lost-pet-reports")
                        .header(AUTH, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "reportType", "FOUND",
                                "petName", "Тестовый пёс",
                                "description", description,
                                "approximateArea", "Тестовая зона у дома",
                                "eventAt", java.time.Instant.now().minusSeconds(3600).toString(),
                                "contact", "+7 913 000-00-01"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        return readJson(result).get("id").asText();
    }

    private String appealBody(String targetType, String targetId, String text) throws Exception {
        return json(Map.of("targetType", targetType, "targetId", targetId, "text", text));
    }

    private String submitAppeal(String bearer, String targetType, String targetId, String text) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/appeals")
                        .header(AUTH, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(appealBody(targetType, targetId, text)))
                .andExpect(status().isCreated())
                .andReturn();
        return readJson(result).get("id").asText();
    }

    private String reportBody(String targetType, String targetId, String reason, String comment) throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("targetType", targetType);
        body.put("targetId", targetId);
        body.put("reason", reason);
        if (comment != null) {
            body.put("comment", comment);
        }
        return json(body);
    }

    private static JsonNode findById(JsonNode items, String id) {
        for (JsonNode item : items) {
            if (id.equals(item.path("id").asText())) {
                return item;
            }
        }
        return null;
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    private JsonNode readJson(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }
}
