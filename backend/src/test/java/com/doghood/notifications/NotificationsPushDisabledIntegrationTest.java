package com.doghood.notifications;

import com.doghood.notifications.push.WebPushCrypto;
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
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "doghood.notifications.scheduling-enabled=false",
        "doghood.rate-limit.enabled=false",
        "doghood.files.antivirus.mode=disabled",
        "doghood.geocoding.enabled=false"
})
@AutoConfigureMockMvc
@Testcontainers
class NotificationsPushDisabledIntegrationTest {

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
    void pushIsUnavailableWithoutVapidKeysWhileEmailPreferencesStillWork() throws Exception {
        String email = "p13-push-disabled@example.com";
        String token = AuthTestSupport.registerVerified(mockMvc, objectMapper, jdbcTemplate, email);
        String bearer = "Bearer " + token;

        mockMvc.perform(get("/api/v1/notifications/settings").header(AUTH, bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reminders.email").value(true))
                .andExpect(jsonPath("$.reminders.push").value(true))
                .andExpect(jsonPath("$.community.email").value(false))
                .andExpect(jsonPath("$.push.configured").value(false))
                .andExpect(jsonPath("$.push.vapidPublicKey").doesNotExist())
                .andExpect(jsonPath("$.push.subscriptions").value(0));

        KeyPair receiver = WebPushCrypto.generateKeyPair();
        byte[] auth = new byte[16];
        new SecureRandom().nextBytes(auth);
        MvcResult subscribe = mockMvc.perform(post("/api/v1/notifications/push/subscriptions")
                        .header(AUTH, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "endpoint", "https://fcm.googleapis.com/fcm/send/disabled",
                                "p256dh", WebPushCrypto.encodePublicKey(receiver.getPublic()),
                                "auth", Base64.getUrlEncoder().withoutPadding().encodeToString(auth)
                        ))))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("push_unavailable"))
                .andReturn();
        assertThat(subscribe.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("fcm.googleapis.com");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM push_subscriptions WHERE user_id = "
                        + "(SELECT id FROM app_users WHERE email = ?)",
                Long.class, email)).isZero();

        MvcResult updated = mockMvc.perform(patch("/api/v1/notifications/preferences")
                        .header(AUTH, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "reminders", Map.of("email", true, "push", false),
                                "lostPets", Map.of("email", false, "push", false),
                                "moderation", Map.of("email", true, "push", false),
                                "community", Map.of("email", true, "push", true)
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.community.email").value(true))
                .andExpect(jsonPath("$.push.configured").value(false))
                .andReturn();
        assertThat(updated.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .contains("\"configured\":false");

        mockMvc.perform(delete("/api/v1/notifications/push/subscriptions")
                        .header(AUTH, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isNoContent());
    }
}
