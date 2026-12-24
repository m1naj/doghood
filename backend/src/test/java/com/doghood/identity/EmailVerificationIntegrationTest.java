package com.doghood.identity;

import com.doghood.notifications.email.EmailGateway;
import com.doghood.notifications.email.EmailOutboxService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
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
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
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
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@Import(EmailVerificationIntegrationTest.FakeEmailConfig.class)
class EmailVerificationIntegrationTest {

    private static final String AUTH = "Authorization";
    private static final String PASSWORD = "Sup3rSecret!";
    private static final Pattern TOKEN_PATTERN =
            Pattern.compile("/verify-email\\?token=([A-Za-z0-9_-]+)");

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(
            DockerImageName.parse("postgis/postgis:16-3.4").asCompatibleSubstituteFor("postgres"))
            .withDatabaseName("doghood")
            .withUsername("doghood")
            .withPassword("doghood");

    @TestConfiguration(proxyBeanMethods = false)
    static class FakeEmailConfig {
        @Bean
        @Primary
        RecordingEmailGateway recordingEmailGateway() {
            return new RecordingEmailGateway();
        }
    }

    static class RecordingEmailGateway implements EmailGateway {
        record SentEmail(String to, String subject, String body) {
        }

        final List<SentEmail> sent = new CopyOnWriteArrayList<>();
        volatile boolean failNext = false;

        @Override
        public void send(String to, String subject, String body) {
            if (failNext) {
                failNext = false;
                throw new IllegalStateException("SMTP unavailable");
            }
            sent.add(new SentEmail(to, subject, body));
        }

        void reset() {
            sent.clear();
            failNext = false;
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EmailOutboxService outbox;

    @Autowired
    private RecordingEmailGateway gateway;

    @BeforeEach
    void resetGateway() {
        gateway.reset();
    }

    @Test
    @Order(1)
    void registrationRequiresEmailConfirmationAndVerifiesThroughEmailLink() throws Exception {
        String email = "confirm-flow@example.com";
        MvcResult registered = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", email, "password", PASSWORD))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.verificationSent").value(true))
                .andExpect(jsonPath("$.token").doesNotExist())
                .andExpect(jsonPath("$.profile").doesNotExist())
                .andReturn();
        String registeredText = registered.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(registeredText).doesNotContain(PASSWORD, "token");

        // No session exists before confirmation.
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM auth_sessions s JOIN app_users u ON u.id = s.user_id WHERE u.email = ?",
                Integer.class, email)).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT email_verified_at IS NULL FROM app_users WHERE email = ?",
                Boolean.class, email)).isTrue();

        // Login checks the password first and does not issue a session before confirmation.
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", email, "password", PASSWORD))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("email_not_verified"));
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", email, "password", "wrong-password"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_credentials"));

        // Invalid tokens and malformed requests do not verify the account.
        mockMvc.perform(post("/api/v1/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("token", "not-a-real-token"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_verification_token"));
        mockMvc.perform(post("/api/v1/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("token", ""))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_error"));
        mockMvc.perform(post("/api/v1/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{not-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"));

        // The verification email is queued in the outbox and delivered by the dispatcher.
        String outboxBody = outboxBodyFor(email);
        assertThat(outboxBody).contains("http://localhost:3000/verify-email?token=");
        EmailOutboxService.DispatchResult dispatched = outbox.dispatchPending(Instant.now());
        assertThat(dispatched.sent()).isGreaterThanOrEqualTo(1);
        assertThat(dispatched.failed()).isZero();
        RecordingEmailGateway.SentEmail sent = gateway.sent.stream()
                .filter(message -> message.to().equals(email))
                .findFirst()
                .orElseThrow();
        assertThat(sent.subject()).isEqualTo("Подтвердите email в Doghood");
        assertThat(sent.body()).contains("http://localhost:3000/verify-email?token=");
        assertThat(sent.body()).doesNotContain(PASSWORD);

        Map<String, Object> outboxRow = jdbcTemplate.queryForMap(
                "SELECT attempts, sent_at, last_attempt_at, body_text FROM email_outbox "
                        + "WHERE recipient_email = ? ORDER BY created_at DESC, id DESC LIMIT 1",
                email);
        assertThat(outboxRow.get("attempts")).isEqualTo(1);
        assertThat(outboxRow.get("sent_at")).isNotNull();
        assertThat(outboxRow.get("last_attempt_at")).isNotNull();
        assertThat(outboxRow.get("body_text")).isNull();

        long sentBeforeSecondDispatch = gateway.sent.size();
        outbox.dispatchPending(Instant.now());
        assertThat(gateway.sent).hasSize((int) sentBeforeSecondDispatch);

        String rawToken = tokenFromBody(sent.body());
        MvcResult verified = mockMvc.perform(post("/api/v1/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("token", rawToken))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.profile.email").value(email))
                .andExpect(jsonPath("$.profile.emailVerified").value(true))
                .andExpect(jsonPath("$.profile.onboardingCompleted").value(false))
                .andReturn();
        String verifiedText = verified.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(verifiedText).doesNotContain(rawToken, PASSWORD);
        String sessionToken = readJson(verified).get("token").asText();

        // Token is single-use; the confirmed account can log in and use authenticated endpoints.
        mockMvc.perform(post("/api/v1/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("token", rawToken))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_verification_token"));
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM email_verification_tokens t JOIN app_users u ON u.id = t.user_id "
                        + "WHERE u.email = ? AND t.used_at IS NOT NULL",
                Integer.class, email)).isEqualTo(1);

        MvcResult login = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", email, "password", PASSWORD))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.profile.emailVerified").value(true))
                .andReturn();
        String loginToken = readJson(login).get("token").asText();
        mockMvc.perform(get("/api/v1/me").header(AUTH, "Bearer " + loginToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.emailVerified").value(true));
        mockMvc.perform(get("/api/v1/me").header(AUTH, "Bearer " + sessionToken))
                .andExpect(status().isOk());
    }

    @Test
    @Order(2)
    void resendIsGenericRateLimitedAndInvalidatesPreviousUnusedTokens() throws Exception {
        String email = "resend-flow@example.com";
        register(email);
        String firstOutboxBody = outboxBodyFor(email);
        String oldToken = tokenFromBody(firstOutboxBody);

        // Immediate resend is accepted generically but rate-limited (no new email).
        MvcResult limited = mockMvc.perform(post("/api/v1/auth/resend-verification")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", email))))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("accepted"))
                .andReturn();
        assertThat(outboxCountFor(email)).isEqualTo(1);

        // Unknown and already-verified emails produce the same generic response and no mail.
        MvcResult unknown = mockMvc.perform(post("/api/v1/auth/resend-verification")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", "nobody@example.com"))))
                .andExpect(status().isAccepted())
                .andReturn();
        assertThat(unknown.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .isEqualTo(limited.getResponse().getContentAsString(StandardCharsets.UTF_8));
        assertThat(outboxCountFor("nobody@example.com")).isZero();
        mockMvc.perform(post("/api/v1/auth/resend-verification")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", "not-an-email"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_error"));

        // After the cooldown a fresh link is sent and the old unused token is invalidated.
        jdbcTemplate.update(
                "UPDATE email_verification_tokens SET created_at = now() - interval '2 minutes' "
                        + "WHERE user_id = (SELECT id FROM app_users WHERE email = ?) AND used_at IS NULL",
                email);
        MvcResult resent = mockMvc.perform(post("/api/v1/auth/resend-verification")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", email))))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("accepted"))
                .andReturn();
        assertThat(outboxCountFor(email)).isEqualTo(2);
        assertThat(resent.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .isEqualTo(unknown.getResponse().getContentAsString(StandardCharsets.UTF_8));

        String newestBody = outboxBodyFor(email);
        String freshToken = tokenFromBody(newestBody);
        assertThat(freshToken).isNotEqualTo(oldToken);

        mockMvc.perform(post("/api/v1/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("token", oldToken))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_verification_token"));
        mockMvc.perform(post("/api/v1/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("token", freshToken))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profile.emailVerified").value(true));

        // Already-verified email: generic 202, no further mail.
        mockMvc.perform(post("/api/v1/auth/resend-verification")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", email))))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("accepted"));
        assertThat(outboxCountFor(email)).isEqualTo(2);
    }

    @Test
    @Order(3)
    void failedDeliveryIsRetriedWithoutLosingTheMessageAndStopsAfterFiveAttempts() throws Exception {
        // Drain any pending messages left by earlier tests.
        outbox.dispatchPending(Instant.now());
        gateway.reset();

        String email = "retry-flow@example.com";
        register(email);
        gateway.failNext = true;
        EmailOutboxService.DispatchResult firstAttempt = outbox.dispatchPending(Instant.now());
        assertThat(firstAttempt.failed()).isGreaterThanOrEqualTo(1);
        assertThat(gateway.sent).noneMatch(message -> message.to().equals(email));

        Map<String, Object> failedRow = jdbcTemplate.queryForMap(
                "SELECT attempts, sent_at, body_text FROM email_outbox "
                        + "WHERE recipient_email = ? ORDER BY created_at DESC, id DESC LIMIT 1",
                email);
        assertThat(failedRow.get("attempts")).isEqualTo(1);
        assertThat(failedRow.get("sent_at")).isNull();
        assertThat((String) failedRow.get("body_text")).contains("/verify-email?token=");

        EmailOutboxService.DispatchResult secondAttempt = outbox.dispatchPending(Instant.now());
        assertThat(secondAttempt.sent()).isGreaterThanOrEqualTo(1);
        RecordingEmailGateway.SentEmail sent = gateway.sent.stream()
                .filter(message -> message.to().equals(email))
                .findFirst()
                .orElseThrow();
        assertThat(sent.body()).contains("/verify-email?token=");
        Map<String, Object> sentRow = jdbcTemplate.queryForMap(
                "SELECT attempts, sent_at, body_text FROM email_outbox "
                        + "WHERE recipient_email = ? ORDER BY created_at DESC, id DESC LIMIT 1",
                email);
        assertThat(sentRow.get("attempts")).isEqualTo(2);
        assertThat(sentRow.get("sent_at")).isNotNull();
        assertThat(sentRow.get("body_text")).isNull();

        // A message that already failed five times is no longer attempted.
        outbox.enqueue("cap-flow@example.com", "Subject", "Body");
        jdbcTemplate.update(
                "UPDATE email_outbox SET attempts = 5, last_attempt_at = now() WHERE recipient_email = ?",
                "cap-flow@example.com");
        gateway.reset();
        outbox.dispatchPending(Instant.now());
        assertThat(gateway.sent).noneMatch(message -> message.to().equals("cap-flow@example.com"));
        assertThat(jdbcTemplate.queryForObject(
                "SELECT attempts FROM email_outbox WHERE recipient_email = ?",
                Integer.class, "cap-flow@example.com")).isEqualTo(5);
    }

    @Test
    @Order(4)
    void expiredTokenIsRejectedAndLeavesTheAccountUnverified() throws Exception {
        String email = "expired-flow@example.com";
        register(email);
        String rawToken = tokenFromBody(outboxBodyFor(email));
        jdbcTemplate.update(
                "UPDATE email_verification_tokens SET created_at = now() - interval '2 days', "
                        + "expires_at = now() - interval '1 day' "
                        + "WHERE user_id = (SELECT id FROM app_users WHERE email = ?) AND used_at IS NULL",
                email);

        mockMvc.perform(post("/api/v1/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("token", rawToken))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_verification_token"));
        assertThat(jdbcTemplate.queryForObject(
                "SELECT email_verified_at IS NULL FROM app_users WHERE email = ?",
                Boolean.class, email)).isTrue();
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", email, "password", PASSWORD))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("email_not_verified"));
    }

    private void register(String email) throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", email, "password", PASSWORD))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.verificationSent").value(true))
                .andExpect(jsonPath("$.token").doesNotExist());
    }

    private String outboxBodyFor(String email) {
        return jdbcTemplate.queryForObject(
                "SELECT body_text FROM email_outbox WHERE recipient_email = ? "
                        + "ORDER BY created_at DESC, id DESC LIMIT 1",
                String.class, email);
    }

    private int outboxCountFor(String email) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM email_outbox WHERE recipient_email = ?",
                Integer.class, email);
        return count == null ? 0 : count;
    }

    private static String tokenFromBody(String body) {
        Matcher matcher = TOKEN_PATTERN.matcher(body);
        if (!matcher.find()) {
            throw new IllegalStateException("Verification link token missing");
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
