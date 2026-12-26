package com.doghood.identity;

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
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Settings security: authenticated password change with current-password
 * verification, session revocation for other devices, validation and per-user
 * rate limiting.
 */
@SpringBootTest(properties = {
        "doghood.notifications.scheduling-enabled=false",
        "doghood.rate-limit.enabled=true",
        "doghood.rate-limit.pepper=integration-test-change-password-pepper-123456",
        "doghood.rate-limit.change-password-user.limit=3"
})
@AutoConfigureMockMvc
@Testcontainers
class ChangePasswordIntegrationTest {

    private static final String OLD_PASSWORD = "Sup3rSecret!";
    private static final String NEW_PASSWORD = "N3wSecretPass!";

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
    void passwordChangeVerifiesCurrentPasswordRevokesOtherSessionsAndIsRateLimited() throws Exception {
        String email = "change-password@example.com";
        String session1 = AuthTestSupport.registerVerified(mockMvc, objectMapper, jdbcTemplate, email);
        String session2 = login(email, OLD_PASSWORD);
        String session3 = login(email, OLD_PASSWORD);
        assertThat(session1).isNotEqualTo(session2).isNotEqualTo(session3);

        // Unauthenticated requests are rejected.
        mockMvc.perform(patch("/api/v1/me/password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("currentPassword", OLD_PASSWORD, "newPassword", NEW_PASSWORD))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("unauthenticated"));

        // New password policy is validated before consuming the change attempt.
        changePassword(session1, OLD_PASSWORD, "short")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_error"));

        // Attempt 1: wrong current password.
        changePassword(session1, "WrongCurrent1!", NEW_PASSWORD)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("invalid_password"));

        // Attempt 2: same password is rejected without changing the hash.
        changePassword(session1, OLD_PASSWORD, OLD_PASSWORD)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("password_unchanged"));

        // Attempt 3: valid change succeeds and keeps the current session.
        changePassword(session1, OLD_PASSWORD, NEW_PASSWORD)
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + session1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email));
        mockMvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + session2))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("unauthenticated"));
        mockMvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + session3))
                .andExpect(status().isUnauthorized());

        // Old password no longer works; the new one does.
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", email, "password", OLD_PASSWORD))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_credentials"));
        String freshSession = login(email, NEW_PASSWORD);
        mockMvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + freshSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email));

        // Fourth attempt in the window is rate-limited (limit 3/hour by default env override).
        changePassword(session1, NEW_PASSWORD, "An0therSecretPass!")
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("rate_limited"));

        String storedHash = jdbcTemplate.queryForObject(
                "SELECT password_hash FROM app_users WHERE email = ?", String.class, email);
        assertThat(storedHash).startsWith("$2");
        assertThat(storedHash).doesNotContain(NEW_PASSWORD);
    }

    private ResultActions changePassword(String bearer, String currentPassword, String newPassword) throws Exception {
        return mockMvc.perform(patch("/api/v1/me/password")
                .header("Authorization", "Bearer " + bearer)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of(
                        "currentPassword", currentPassword,
                        "newPassword", newPassword
                ))));
    }

    private String login(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", email, "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .get("token").asText();
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }
}
