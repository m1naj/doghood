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
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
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
class HealthStructuredFieldsIntegrationTest {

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
    void visitedAndVaccinationFieldsAreTypedNormalizedAndExported() throws Exception {
        String email = "health-structured@example.com";
        String token = "Bearer " + AuthTestSupport.registerVerified(
                mockMvc, objectMapper, jdbcTemplate, email);
        String dogId = createDog(token, "Бим");
        String eventsUrl = "/api/v1/dogs/" + dogId + "/health-events";

        // Structured VISIT fields work and are trimmed.
        mockMvc.perform(post(eventsUrl)
                        .header(AUTH, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(visitBody(
                                "VISIT", "2026-12-01",
                                "  Ветлекарь  ", "  Иванов И.И.  ", "  Осмотр  ",
                                "  Продолжить лечение  ", "1250.50"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("VISIT"))
                .andExpect(jsonPath("$.clinicName").value("Ветлекарь"))
                .andExpect(jsonPath("$.vetName").value("Иванов И.И."))
                .andExpect(jsonPath("$.visitReason").value("Осмотр"))
                .andExpect(jsonPath("$.recommendations").value("Продолжить лечение"))
                .andExpect(jsonPath("$.costRub").value(1250.5))
                .andExpect(jsonPath("$.vaccineName").value((Object) null))
                .andExpect(jsonPath("$.nextDueDate").value((Object) null));

        // Structured VACCINATION fields work; nextDueDate must not precede the event.
        mockMvc.perform(post(eventsUrl)
                        .header(AUTH, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(vaccineBody("2026-12-10", "  Нобивак DHPPi  ", "2027-12-10"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("VACCINATION"))
                .andExpect(jsonPath("$.vaccineName").value("Нобивак DHPPi"))
                .andExpect(jsonPath("$.nextDueDate").value("2027-12-10"))
                .andExpect(jsonPath("$.clinicName").value((Object) null));

        mockMvc.perform(post(eventsUrl)
                        .header(AUTH, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(vaccineBody("2026-12-10", "Вакцина", "2026-12-09"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_error"));

        // Fields are rejected on a mismatched event type.
        mockMvc.perform(post(eventsUrl)
                        .header(AUTH, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(visitBody(
                                "NOTE", "2026-12-01", "Клиника", null, null, null, null))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_error"));
        mockMvc.perform(post(eventsUrl)
                        .header(AUTH, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(visitBody(
                                "VACCINATION", "2026-12-01", "Клиника", null, null, null, null))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_error"));
        Map<String, Object> vaccineOnVisit = vaccineBody("2026-12-01", "Вакцина", "2027-01-01");
        vaccineOnVisit.put("type", "VISIT");
        mockMvc.perform(post(eventsUrl)
                        .header(AUTH, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(vaccineOnVisit)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_error"));
        mockMvc.perform(post(eventsUrl)
                        .header(AUTH, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(visitBody(
                                "VISIT", "2026-12-01", "Клиника", null, null, null, "-1"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_error"));

        // The journal and the JSON account export expose the same fields.
        mockMvc.perform(get(eventsUrl).header(AUTH, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].type").value("VACCINATION"))
                .andExpect(jsonPath("$[0].vaccineName").value("Нобивак DHPPi"))
                .andExpect(jsonPath("$[1].clinicName").value("Ветлекарь"))
                .andExpect(jsonPath("$[1].costRub").value(1250.5));

        MvcResult exported = mockMvc.perform(get("/api/v1/me/export")
                        .header(AUTH, token))
                .andReturn();
        assertThat(exported.getResponse().getStatus()).isEqualTo(200);
        JsonNode export = readJson(exported);
        String exportText = export.toString();
        assertThat(exportText).contains("Ветлекарь", "Иванов И.И.", "Нобивак DHPPi", "1250.5");
    }

    private Map<String, Object> visitBody(
            String type,
            String eventDate,
            String clinicName,
            String vetName,
            String visitReason,
            String recommendations,
            String costRub
    ) {
        Map<String, Object> body = new HashMap<>();
        body.put("type", type);
        body.put("eventDate", eventDate);
        if (clinicName != null) body.put("clinicName", clinicName);
        if (vetName != null) body.put("vetName", vetName);
        if (visitReason != null) body.put("visitReason", visitReason);
        if (recommendations != null) body.put("recommendations", recommendations);
        if (costRub != null) body.put("costRub", new java.math.BigDecimal(costRub));
        return body;
    }

    private Map<String, Object> vaccineBody(String eventDate, String vaccineName, String nextDueDate) {
        Map<String, Object> body = new HashMap<>();
        body.put("type", "VACCINATION");
        body.put("eventDate", eventDate);
        body.put("vaccineName", vaccineName);
        body.put("nextDueDate", nextDueDate);
        return body;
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

    private JsonNode readJson(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }
}
