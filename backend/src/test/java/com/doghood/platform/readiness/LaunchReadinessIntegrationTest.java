package com.doghood.platform.readiness;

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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * P3-3: ADMIN-only launch readiness report. Checks auth gates, the launch-city
 * check, honest failure reporting under local defaults, and that secret values
 * never appear in the response.
 */
@SpringBootTest(properties = {
        "doghood.places.demo-fixtures-enabled=false",
        "doghood.notifications.scheduling-enabled=false",
        "doghood.rate-limit.enabled=false",
        "doghood.rate-limit.pepper=integration-test-secret-pepper-value-123456",
        "spring.mail.password=integration-test-smtp-secret-never-return"
})
@AutoConfigureMockMvc
@Testcontainers
class LaunchReadinessIntegrationTest {

    private static final String READINESS_PATH = "/api/v1/admin/launch-readiness";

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
    void launchReadinessIsAdminOnlyAndReportsChecksWithoutSecrets() throws Exception {
        String owner = register("readiness-owner@example.com");
        String moderator = register("readiness-moderator@example.com");
        jdbcTemplate.update("UPDATE app_users SET role = 'MODERATOR' WHERE email = ?",
                "readiness-moderator@example.com");
        String admin = register("readiness-admin@example.com");
        jdbcTemplate.update("UPDATE app_users SET role = 'ADMIN' WHERE email = ?",
                "readiness-admin@example.com");

        mockMvc.perform(get(READINESS_PATH))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("unauthenticated"));
        mockMvc.perform(get(READINESS_PATH).header("Authorization", owner))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("forbidden"));
        mockMvc.perform(get(READINESS_PATH).header("Authorization", moderator))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("forbidden"));

        MvcResult result = mockMvc.perform(get(READINESS_PATH).header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ready").value(false))
                .andExpect(jsonPath("$.profile").value("default"))
                .andExpect(jsonPath("$.failed").isNumber())
                .andExpect(jsonPath("$.checks").isArray())
                .andReturn();
        String body = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        JsonNode json = objectMapper.readTree(body);
        JsonNode launchCity = findById(json.get("checks"), "launch-city");
        assertThat(launchCity).isNotNull();
        assertThat(launchCity.get("status").asText()).isEqualTo("PASS");
        assertThat(launchCity.get("title").asText()).isEqualTo("Пилотный город");
        assertThat(launchCity.get("detail").asText()).contains("Новосибирск");
        assertThat(findById(json.get("checks"), "datasource").get("status").asText()).isEqualTo("FAIL");
        assertThat(body).doesNotContain("integration-test-smtp-secret-never-return");
        assertThat(body).doesNotContain("integration-test-secret-pepper-value-123456");
        assertThat(body).doesNotContain("change-me-locally");
        assertThat(json.get("passed").asInt() + json.get("warnings").asInt() + json.get("failed").asInt())
                .isEqualTo(json.get("checks").size());

        // P3-3: missing resources (for example disabled API docs in prod) are an
        // honest unified 404, not an internal error.
        mockMvc.perform(get("/api/v1/api-docs/disabled-in-prod"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("not_found"));
    }

    private String register(String email) throws Exception {
        return "Bearer " + AuthTestSupport.registerVerified(mockMvc, objectMapper, jdbcTemplate, email);
    }

    private static JsonNode findById(JsonNode checks, String id) {
        for (JsonNode check : checks) {
            if (id.equals(check.get("id").asText())) {
                return check;
            }
        }
        return null;
    }
}
