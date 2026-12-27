package com.doghood.reminders;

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
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.nullValue;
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
class CareCalendarIntegrationTest {

    private static final String AUTH = "Authorization";
    private static final String MOSCOW_CITY_ID = "11111111-1111-4111-8111-111111111111";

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
    void careReminderSupportsCategoryDetailsAndHouseholdAssignee() throws Exception {
        String ownerEmail = "care-owner@example.com";
        String memberEmail = "care-member@example.com";
        String outsiderEmail = "care-outsider@example.com";
        String owner = registerOnboard(ownerEmail);
        String member = registerOnboard(memberEmail);
        String outsider = registerOnboard(outsiderEmail);
        String ownerId = userId(ownerEmail);
        String memberId = userId(memberEmail);
        jdbcTemplate.update(
                "INSERT INTO household_members (id, owner_id, member_user_id, role, created_at, updated_at) "
                        + "VALUES (?, ?::uuid, ?::uuid, 'MEMBER', now(), now())",
                UUID.randomUUID(), ownerId, memberId);
        String dogId = createDog(owner, "Бим");

        // Random non-household users cannot be assigned without leaking whether they exist.
        mockMvc.perform(post("/api/v1/reminders")
                        .header(AUTH, owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(reminderBody(
                                dogId, "Дать лекарство", "2099-01-01T09:00", "DAILY",
                                "MEDICATION", "  1 таблетка после еды  ", UUID.randomUUID().toString()))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_error"));
        mockMvc.perform(post("/api/v1/reminders")
                        .header(AUTH, owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(reminderBody(
                                dogId, "Дать лекарство", "2099-01-01T09:00", "DAILY",
                                "MEDICATION", "1 таблетка", userId(outsiderEmail)))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_error"));

        // Invalid category and overlong details are rejected by validation.
        mockMvc.perform(post("/api/v1/reminders")
                        .header(AUTH, owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(reminderBody(
                                dogId, "Дать лекарство", "2099-01-01T09:00", "DAILY",
                                "UNKNOWN", null, null))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_error"));
        mockMvc.perform(post("/api/v1/reminders")
                        .header(AUTH, owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(reminderBody(
                                dogId, "Дать лекарство", "2099-01-01T09:00", "DAILY",
                                "MEDICATION", "я".repeat(501), null))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_error"));

        // Owner assigns a medication reminder to a household member.
        MvcResult created = mockMvc.perform(post("/api/v1/reminders")
                        .header(AUTH, owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(reminderBody(
                                dogId, "  Дать лекарство  ", "2099-01-01T09:00", "DAILY",
                                "MEDICATION", "  1 таблетка после еды  ", memberId))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.category").value("MEDICATION"))
                .andExpect(jsonPath("$.details").value("1 таблетка после еды"))
                .andExpect(jsonPath("$.assigneeUserId").value(memberId))
                .andExpect(jsonPath("$.assigneeEmail").value(memberEmail))
                .andExpect(jsonPath("$.recurrence").value("DAILY"))
                .andReturn();
        String reminderId = readJson(created).get("id").asText();

        // Legacy-shaped requests still work and default to OTHER.
        mockMvc.perform(post("/api/v1/reminders")
                        .header(AUTH, owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "dogId", dogId,
                                "title", "Обычное напоминание",
                                "dueLocal", "2099-01-02T10:00",
                                "recurrence", "NONE"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.category").value("OTHER"))
                .andExpect(jsonPath("$.details").value(nullValue()))
                .andExpect(jsonPath("$.assigneeUserId").value(nullValue()))
                .andExpect(jsonPath("$.assigneeEmail").value(nullValue()));

        // The assignee member sees the shared reminder and can mark the daily dose done.
        mockMvc.perform(get("/api/v1/reminders").header(AUTH, member))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[?(@.id == '" + reminderId + "')].dogName", hasItem("Бим")))
                .andExpect(jsonPath("$[?(@.id == '" + reminderId + "')].assigneeEmail", hasItem(memberEmail)))
                .andExpect(jsonPath("$[?(@.id == '" + reminderId + "')].category", hasItem("MEDICATION")));
        mockMvc.perform(post("/api/v1/reminders/" + reminderId + "/complete").header(AUTH, member))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.history.length()").value(1))
                .andExpect(jsonPath("$.history[0].nextDueAt").isNotEmpty());
        mockMvc.perform(post("/api/v1/reminders/" + reminderId + "/complete").header(AUTH, outsider))
                .andExpect(status().isNotFound());

        // A MEMBER still cannot create reminders for the shared dog.
        mockMvc.perform(post("/api/v1/reminders")
                        .header(AUTH, member)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(reminderBody(
                                dogId, "Нельзя", "2099-01-03T09:00", "NONE", "CARE", null, null))))
                .andExpect(status().isForbidden());

        // Owner sees the assignee and the completion history too.
        mockMvc.perform(get("/api/v1/reminders").header(AUTH, owner).param("dogId", dogId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + reminderId + "')].assigneeEmail", hasItem(memberEmail)))
                .andExpect(jsonPath("$[?(@.id == '" + reminderId + "')].history.length()", hasItem(1)));
        assertThat(jdbcTemplate.queryForObject(
                "SELECT assignee_user_id::text FROM reminders WHERE id = ?::uuid",
                String.class, reminderId)).isEqualTo(memberId);
    }

    private Map<String, Object> reminderBody(
            String dogId,
            String title,
            String dueLocal,
            String recurrence,
            String category,
            String details,
            String assigneeUserId
    ) {
        Map<String, Object> body = new HashMap<>();
        body.put("dogId", dogId);
        body.put("title", title);
        body.put("dueLocal", dueLocal);
        body.put("recurrence", recurrence);
        if (category != null) {
            body.put("category", category);
        }
        if (details != null) {
            body.put("details", details);
        }
        if (assigneeUserId != null) {
            body.put("assigneeUserId", assigneeUserId);
        }
        return body;
    }

    private String registerOnboard(String email) throws Exception {
        String token = AuthTestSupport.registerVerified(mockMvc, objectMapper, jdbcTemplate, email);
        mockMvc.perform(patch("/api/v1/me/onboarding")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("cityId", MOSCOW_CITY_ID, "locale", "ru"))))
                .andExpect(status().isOk());
        return "Bearer " + token;
    }

    private String createDog(String bearer, String name) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/dogs")
                        .header(AUTH, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", name, "sex", "MALE"))))
                .andExpect(status().isCreated())
                .andReturn();
        return readJson(result).get("id").asText();
    }

    private String userId(String email) {
        return jdbcTemplate.queryForObject(
                "SELECT id::text FROM app_users WHERE email = ?", String.class, email);
    }

    private JsonNode readJson(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }
}
