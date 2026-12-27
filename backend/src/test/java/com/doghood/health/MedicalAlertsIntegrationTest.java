package com.doghood.health;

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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "doghood.notifications.scheduling-enabled=false",
        "doghood.files.antivirus.mode=disabled",
        "doghood.rate-limit.enabled=false"
})
@AutoConfigureMockMvc
@Testcontainers
class MedicalAlertsIntegrationTest {

    private static final String AUTH = "Authorization";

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
    void structuredAlertsRespectHouseholdPermissionsAndAreExported() throws Exception {
        String ownerEmail = "alert-owner@example.com";
        String memberEmail = "alert-member@example.com";
        String adminEmail = "alert-admin@example.com";
        String outsiderEmail = "alert-outsider@example.com";
        String owner = register(ownerEmail);
        String member = register(memberEmail);
        String familyAdmin = register(adminEmail);
        String outsider = register(outsiderEmail);
        String ownerId = userId(ownerEmail);
        addHouseholdMember(ownerId, userId(memberEmail), "MEMBER");
        addHouseholdMember(ownerId, userId(adminEmail), "FAMILY_ADMIN");
        String dogId = createDog(owner, "Бим");
        String alertsUrl = "/api/v1/dogs/" + dogId + "/medical-alerts";

        // Owner creates a structured allergy; text is trimmed, severity defaults to UNKNOWN.
        MvcResult created = mockMvc.perform(post(alertsUrl)
                        .header(AUTH, owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "kind", "ALLERGY",
                                "title", "  Курица  ",
                                "details", "  Отёк морды после корма  "))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.kind").value("ALLERGY"))
                .andExpect(jsonPath("$.title").value("Курица"))
                .andExpect(jsonPath("$.details").value("Отёк морды после корма"))
                .andExpect(jsonPath("$.severity").value("UNKNOWN"))
                .andReturn();
        String allergyId = readJson(created).get("id").asText();

        // Validation and role checks.
        for (Map<String, ?> invalid : java.util.List.of(
                Map.<String, Object>of("kind", "OTHER", "title", "Курица"),
                Map.<String, Object>of("kind", "ALLERGY", "title", " "),
                Map.<String, Object>of("kind", "ALLERGY", "title", "Курица", "severity", "CRITICAL")
        )) {
            mockMvc.perform(post(alertsUrl)
                            .header(AUTH, owner)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(invalid)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("validation_error"));
        }
        mockMvc.perform(get(alertsUrl).header(AUTH, outsider))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("dog_not_found"));
        mockMvc.perform(post(alertsUrl)
                        .header(AUTH, outsider)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("kind", "ALLERGY", "title", "Чужое"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("dog_not_found"));

        // MEMBER may read but not write; FAMILY_ADMIN may write.
        mockMvc.perform(get(alertsUrl).header(AUTH, member))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(allergyId));
        mockMvc.perform(post(alertsUrl)
                        .header(AUTH, member)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("kind", "ALLERGY", "title", "Нельзя"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete(alertsUrl + "/" + allergyId).header(AUTH, member))
                .andExpect(status().isForbidden());
        MvcResult adminCreated = mockMvc.perform(post(alertsUrl)
                        .header(AUTH, familyAdmin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "kind", "CONTRAINDICATION",
                                "title", "Беременность",
                                "details", "Не применять препарат X",
                                "severity", "MODERATE"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.severity").value("MODERATE"))
                .andReturn();
        String contraindicationId = readJson(adminCreated).get("id").asText();
        mockMvc.perform(delete(alertsUrl + "/" + allergyId).header(AUTH, familyAdmin))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete(alertsUrl + "/" + contraindicationId).header(AUTH, familyAdmin))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete(alertsUrl + "/" + contraindicationId).header(AUTH, owner))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("medical_alert_not_found"));
        mockMvc.perform(get(alertsUrl).header(AUTH, owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        // Export contains the alert records.
        mockMvc.perform(post(alertsUrl)
                        .header(AUTH, owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("kind", "ALLERGY", "title", "Курица"))))
                .andExpect(status().isCreated());
        MvcResult exported = mockMvc.perform(get("/api/v1/me/export").header(AUTH, owner))
                .andReturn();
        assertThat(exported.getResponse().getStatus()).isEqualTo(200);
        JsonNode export = readJson(exported);
        assertThat(export.get("medicalAlerts").size()).isEqualTo(1);
        assertThat(export.get("medicalAlerts").get(0).get("title").asText()).isEqualTo("Курица");
        String exportText = export.toString();
        assertThat(exportText).doesNotContain(memberEmail, adminEmail, "alert-member");
    }

    private void addHouseholdMember(String ownerId, String memberId, String role) {
        jdbcTemplate.update(
                "INSERT INTO household_members (id, owner_id, member_user_id, role, created_at, updated_at) "
                        + "VALUES (?, ?::uuid, ?::uuid, ?, now(), now())",
                UUID.randomUUID(), ownerId, memberId, role);
    }

    private String register(String email) throws Exception {
        return "Bearer " + AuthTestSupport.registerVerified(mockMvc, objectMapper, jdbcTemplate, email);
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
