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
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "doghood.notifications.scheduling-enabled=false",
        "doghood.rate-limit.enabled=false"
})
@AutoConfigureMockMvc
@Testcontainers
class PasswordResetIntegrationTest {

    private static final String AUTH = "Authorization";
    private static final String PASSWORD = "Sup3rSecret!";
    private static final String NEW_PASSWORD = "N3wSecret!Pass";
    private static final Pattern RESET_TOKEN =
            Pattern.compile("/reset-password\\?token=([A-Za-z0-9_-]+)");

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
    void forgotPasswordIsGenericAndResetIsSingleUseRevokesSessionsAndChangesPassword() throws Exception {
        String email = "reset-flow@example.com";
        String session = AuthTestSupport.registerVerified(mockMvc, objectMapper, jdbcTemplate, email);
        MvcResult secondLogin = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", email, "password", PASSWORD))))
                .andExpect(status().isOk())
                .andReturn();
        String secondSession = readJson(secondLogin).get("token").asText();
        mockMvc.perform(get("/api/v1/me").header(AUTH, "Bearer " + session))
                .andExpect(status().isOk());

        // Unknown emails get the same generic accepted response and no email.
        long outboxBefore = outboxCount("nobody@example.com");
        mockMvc.perform(post("/api/v1/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", "nobody@example.com"))))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("accepted"))
                .andExpect(jsonPath("$.token").doesNotExist());
        assertThat(outboxCount("nobody@example.com")).isEqualTo(outboxBefore);

        // Invalid payloads are rejected without revealing anything.
        mockMvc.perform(post("/api/v1/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", "not-an-email"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_error"));

        // A known verified account receives one reset link; only its hash is stored.
        MvcResult requested = mockMvc.perform(post("/api/v1/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", email.toUpperCase()))))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("accepted"))
                .andReturn();
        assertThat(requested.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain(email, PASSWORD, "token");
        String body = latestOutboxBody(email);
        assertThat(body).contains("http://localhost:3000/reset-password?token=");
        String rawToken = tokenFromBody(body);
        String rawCount = jdbcTemplate.queryForObject(
                "SELECT count(*)::text FROM password_reset_tokens WHERE token_hash = ?",
                String.class, rawToken);
        assertThat(rawCount).isEqualTo("0");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM password_reset_tokens t JOIN app_users u ON u.id = t.user_id "
                        + "WHERE u.email = ? AND length(t.token_hash) = 64 AND t.used_at IS NULL",
                Integer.class, email)).isEqualTo(1);

        // A newer link invalidates the older unused one.
        String firstToken = rawToken;
        mockMvc.perform(post("/api/v1/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", email))))
                .andExpect(status().isAccepted());
        String secondToken = tokenFromBody(latestOutboxBody(email));
        assertThat(secondToken).isNotEqualTo(firstToken);
        mockMvc.perform(post("/api/v1/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("token", firstToken, "newPassword", NEW_PASSWORD))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_password_reset_token"));

        // Invalid/expired/blank tokens and invalid passwords fail safely.
        mockMvc.perform(post("/api/v1/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("token", "not-a-token", "newPassword", NEW_PASSWORD))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_password_reset_token"));
        mockMvc.perform(post("/api/v1/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("token", secondToken, "newPassword", "short"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_error"));

        // The current password cannot be reused; this does not consume the token.
        mockMvc.perform(post("/api/v1/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("token", secondToken, "newPassword", PASSWORD))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("password_unchanged"));

        // Successful reset: token consumed, all existing sessions revoked, new password works.
        long resetOutboxCount = outboxCount(email);
        mockMvc.perform(post("/api/v1/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("token", secondToken, "newPassword", NEW_PASSWORD))))
                .andExpect(status().isNoContent());
        assertThat(jdbcTemplate.queryForObject(
                "SELECT used_at IS NOT NULL FROM password_reset_tokens t JOIN app_users u ON u.id = t.user_id "
                        + "WHERE u.email = ? ORDER BY t.created_at DESC, t.id DESC LIMIT 1",
                Boolean.class, email)).isTrue();
        mockMvc.perform(get("/api/v1/me").header(AUTH, "Bearer " + session))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/me").header(AUTH, "Bearer " + secondSession))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", email, "password", PASSWORD))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_credentials"));
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", email, "password", NEW_PASSWORD))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());
        mockMvc.perform(post("/api/v1/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("token", secondToken, "newPassword", "Another!Pass123"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_password_reset_token"));
        assertThat(outboxCount(email)).isEqualTo(resetOutboxCount);
        assertThat(latestOutboxBody(email)).doesNotContain(NEW_PASSWORD, PASSWORD);
    }

    @Test
    void unverifiedAndDisabledAccountsDoNotReceiveResetLinks() throws Exception {
        String unverified = "reset-unverified@example.com";
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", unverified, "password", PASSWORD))))
                .andExpect(status().isCreated());
        long before = outboxCount(unverified);
        mockMvc.perform(post("/api/v1/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", unverified))))
                .andExpect(status().isAccepted());
        assertThat(outboxCount(unverified)).isEqualTo(before);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM password_reset_tokens t JOIN app_users u ON u.id = t.user_id "
                        + "WHERE u.email = ?", Integer.class, unverified)).isZero();

        String disabled = "reset-disabled@example.com";
        AuthTestSupport.registerVerified(mockMvc, objectMapper, jdbcTemplate, disabled);
        jdbcTemplate.update(
                "UPDATE app_users SET enabled = false, blocked_at = now(), blocked_by = id, "
                        + "block_reason = 'test block' WHERE email = ?",
                disabled);
        long disabledBefore = outboxCount(disabled);
        mockMvc.perform(post("/api/v1/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", disabled))))
                .andExpect(status().isAccepted());
        assertThat(outboxCount(disabled)).isEqualTo(disabledBefore);
    }

    private long outboxCount(String email) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM email_outbox WHERE recipient_email = ?", Long.class, email);
        return count == null ? 0 : count;
    }

    private String latestOutboxBody(String email) {
        return jdbcTemplate.queryForObject(
                "SELECT body_text FROM email_outbox WHERE recipient_email = ? "
                        + "AND subject = ? ORDER BY created_at DESC, id DESC LIMIT 1",
                String.class, email, "Восстановление пароля в Doghood");
    }

    private String tokenFromBody(String body) {
        Matcher matcher = RESET_TOKEN.matcher(body == null ? "" : body);
        if (!matcher.find()) {
            throw new IllegalStateException("Reset link is missing from the outbox body");
        }
        return matcher.group(1);
    }

    private JsonNode readJson(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }
}
