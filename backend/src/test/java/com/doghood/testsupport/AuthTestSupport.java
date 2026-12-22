package com.doghood.testsupport;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Test-only registration helper: registers through the real API, reads the
 * verification link from the outbox and confirms the email through the real
 * verify-email endpoint. Returns the issued raw session token.
 */
public final class AuthTestSupport {

    private static final String PASSWORD = "Sup3rSecret!";
    private static final Pattern VERIFY_LINK =
            Pattern.compile("/verify-email\\?token=([A-Za-z0-9_-]+)");

    private AuthTestSupport() {
    }

    public static String registerVerified(
            MockMvc mockMvc,
            ObjectMapper objectMapper,
            JdbcTemplate jdbcTemplate,
            String email
    ) throws Exception {
        MvcResult registered = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", PASSWORD
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode registeredBody = objectMapper.readTree(
                registered.getResponse().getContentAsString(StandardCharsets.UTF_8));
        if (!registeredBody.path("verificationSent").asBoolean()
                || !email.equalsIgnoreCase(registeredBody.path("email").asText())) {
            throw new IllegalStateException("Unexpected registration response");
        }

        String outboxBody = jdbcTemplate.queryForObject(
                "SELECT body_text FROM email_outbox WHERE recipient_email = ? "
                        + "ORDER BY created_at DESC, id DESC LIMIT 1",
                String.class,
                email.trim().toLowerCase(Locale.ROOT)
        );
        Matcher matcher = VERIFY_LINK.matcher(outboxBody == null ? "" : outboxBody);
        if (!matcher.find()) {
            throw new IllegalStateException("Verification link is missing from the outbox");
        }

        MvcResult verified = mockMvc.perform(post("/api/v1/auth/verify-email")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "token", matcher.group(1)
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(
                        verified.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .get("token")
                .asText();
    }
}
