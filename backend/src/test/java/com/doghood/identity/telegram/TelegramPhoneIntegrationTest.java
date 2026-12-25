package com.doghood.identity.telegram;

import com.doghood.identity.telegram.service.TelegramPhoneService;
import com.doghood.identity.telegram.service.TelegramWebhookService;
import com.doghood.testsupport.AuthTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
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
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "doghood.notifications.scheduling-enabled=false",
        "doghood.rate-limit.enabled=false",
        "doghood.files.antivirus.mode=disabled",
        "doghood.geocoding.enabled=false",
        "doghood.phone.code-pepper=test-phone-pepper",
        "doghood.phone.test-email-delivery-enabled=false",
        "doghood.telegram.bot-token=test-bot-token",
        "doghood.telegram.bot-username=doghood_test_bot",
        "doghood.telegram.webhook-secret=test-webhook-secret",
        "doghood.telegram.link-ttl=PT10M"
})
@AutoConfigureMockMvc
@Testcontainers
class TelegramPhoneIntegrationTest {

    private static final String AUTH = "Authorization";
    private static final String WEBHOOK = "/api/v1/telegram/webhook";
    private static final String SECRET_HEADER = "X-Telegram-Bot-Api-Secret-Token";
    private static final String SECRET = "test-webhook-secret";
    private static final String PASSWORD = "Sup3rSecret!";
    private static final Pattern DEEP_LINK =
            Pattern.compile("^https://t\\.me/doghood_test_bot\\?start=([A-Za-z0-9_-]{40,64})$");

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

    @Autowired
    private RecordingTelegramBotClient bot;

    private final AtomicInteger seq = new AtomicInteger(1);

    @BeforeEach
    void resetBot() {
        bot.reset();
    }

    record Account(String id, String email, String bearer) {
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class RecordingBotConfig {
        @Bean
        @Primary
        RecordingTelegramBotClient recordingTelegramBotClient() {
            return new RecordingTelegramBotClient();
        }
    }

    static class RecordingTelegramBotClient implements TelegramBotClient {
        record Sent(long chatId, String text, Keyboard keyboard) {
        }

        final List<Sent> sent = new CopyOnWriteArrayList<>();
        volatile boolean failNext;

        @Override
        public void sendMessage(long chatId, String text, Keyboard keyboard) {
            if (failNext) {
                failNext = false;
                throw new RuntimeException("simulated telegram outage");
            }
            sent.add(new Sent(chatId, text, keyboard));
        }

        void reset() {
            sent.clear();
            failNext = false;
        }
    }

    @Test
    void telegramBotVerifiesPhoneAndAutoGrantsTrust() throws Exception {
        Account user = register("tg-user");
        Account second = register("tg-second");
        Account third = register("tg-third");

        // The legacy email-code test mode is disabled by default now.
        assertError(postJson("/api/v1/me/phone/request", Map.of("phone", "+79991234567"), user),
                503, "phone_test_mode_disabled");

        // Unauthenticated start/status and webhook security.
        assertError(mockMvc.perform(post("/api/v1/me/phone/telegram/start")).andReturn(),
                401, "unauthenticated");
        assertError(mockMvc.perform(get("/api/v1/me/phone/telegram/status")).andReturn(),
                401, "unauthenticated");
        assertError(webhook(null, "/start anything"), 403, "forbidden");
        assertError(webhook("wrong-secret", "/start anything"), 403, "forbidden");
        assertError(mockMvc.perform(post(WEBHOOK)
                        .header(SECRET_HEADER, SECRET)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("not-json"))
                .andReturn(), 400, "invalid_request");
        assertError(webhookJson(SECRET, Map.of("update_id", 1, "edited_message", Map.of("text", "/start x"))),
                200, null);

        // Initial status is NONE; starting creates a one-time deep link stored only as a hash.
        JsonNode statusBefore = readJson(getJsonResult("/api/v1/me/phone/telegram/status", user));
        assertThat(statusBefore.get("status").asText()).isEqualTo("NONE");
        assertThat(statusBefore.get("phoneVerified").asBoolean()).isFalse();
        MvcResult startResult = postJson("/api/v1/me/phone/telegram/start", null, user);
        assertThat(startResult.getResponse().getStatus()).isEqualTo(200);
        JsonNode started = readJson(startResult);
        assertThat(started.get("status").asText()).isEqualTo("link_ready");
        assertThat(started.get("botUsername").asText()).isEqualTo("doghood_test_bot");
        assertThat(started.get("expiresAt").asText()).isNotBlank();
        Matcher matcher = DEEP_LINK.matcher(started.get("deepLink").asText());
        assertThat(matcher.matches()).isTrue();
        String token = matcher.group(1);
        String tokenHash = TelegramPhoneService.sha256Hex(token);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT token_hash FROM telegram_phone_links WHERE user_id = ?::uuid AND status = 'PENDING'",
                String.class, user.id())).isEqualTo(tokenHash);
        assertThat(tokenHash).hasSize(64).isNotEqualTo(token);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM telegram_phone_links WHERE token_hash = ?", Integer.class, token)).isZero();
        JsonNode statusPending = readJson(getJsonResult("/api/v1/me/phone/telegram/status", user));
        assertThat(statusPending.get("status").asText()).isEqualTo("PENDING");
        assertThat(statusPending.get("expiresAt").asText()).isNotBlank();

        // /start without payload and with an unknown token are rejected politely.
        assertThat(webhookJson(SECRET, startUpdate(10, 777001, "/start")).getResponse().getStatus()).isEqualTo(200);
        assertThat(bot.sent.get(bot.sent.size() - 1).text()).isEqualTo(TelegramWebhookService.REPLY_START_HELP);
        assertThat(webhookJson(SECRET, startUpdate(11, 777001, "/start unknown-token")).getResponse().getStatus()).isEqualTo(200);
        assertThat(bot.sent.get(bot.sent.size() - 1).text()).isEqualTo(TelegramWebhookService.REPLY_LINK_INVALID);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM telegram_phone_links WHERE user_id = ?::uuid AND status = 'PENDING'",
                Integer.class, user.id())).isEqualTo(1);

        // /start <token> binds the Telegram user and asks to share the contact.
        int sentBeforeStart = bot.sent.size();
        assertThat(webhookJson(SECRET, startUpdate(12, 777001, "/start " + token)).getResponse().getStatus()).isEqualTo(200);
        assertThat(bot.sent.size()).isEqualTo(sentBeforeStart + 1);
        RecordingTelegramBotClient.Sent shareRequest = bot.sent.get(bot.sent.size() - 1);
        assertThat(shareRequest.chatId()).isEqualTo(777001L);
        assertThat(shareRequest.text()).isEqualTo(TelegramWebhookService.REPLY_SHARE_REQUEST);
        assertThat(shareRequest.keyboard()).isEqualTo(TelegramBotClient.Keyboard.SHARE_CONTACT);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT telegram_user_id FROM telegram_phone_links WHERE user_id = ?::uuid AND status = 'PENDING'",
                Long.class, user.id())).isEqualTo(777001L);

        // Another Telegram account cannot hijack the same token.
        assertThat(webhookJson(SECRET, startUpdate(13, 777002, "/start " + token)).getResponse().getStatus()).isEqualTo(200);
        assertThat(bot.sent.get(bot.sent.size() - 1).text()).isEqualTo(TelegramWebhookService.REPLY_LINK_OTHER_USER);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT telegram_user_id FROM telegram_phone_links WHERE user_id = ?::uuid AND status = 'PENDING'",
                Long.class, user.id())).isEqualTo(777001L);

        // A bot-authored message is ignored; a foreign contact is rejected without consuming the link.
        int sentBeforeIgnored = bot.sent.size();
        assertThat(webhookJson(SECRET, Map.of("update_id", 14, "message", Map.of(
                "message_id", 14,
                "chat", Map.of("id", 777001L, "type", "private"),
                "from", Map.of("id", 777001L, "is_bot", true, "first_name", "Bot"),
                "text", "/start " + token
        ))).getResponse().getStatus()).isEqualTo(200);
        assertThat(bot.sent.size()).isEqualTo(sentBeforeIgnored);

        assertThat(webhookJson(SECRET, contactUpdate(15, 777001, 777002L, "79991234567")).getResponse().getStatus()).isEqualTo(200);
        assertThat(bot.sent.get(bot.sent.size() - 1).text()).isEqualTo(TelegramWebhookService.REPLY_CONTACT_WRONG);
        assertThat(bot.sent.get(bot.sent.size() - 1).keyboard()).isEqualTo(TelegramBotClient.Keyboard.SHARE_CONTACT);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT phone_verified_at IS NULL FROM app_users WHERE id = ?::uuid", Boolean.class, user.id())).isTrue();

        // Contact from a Telegram user without an active link is ignored.
        assertThat(webhookJson(SECRET, contactUpdate(16, 777009, 777009L, "79990000009")).getResponse().getStatus()).isEqualTo(200);
        assertThat(bot.sent.get(bot.sent.size() - 1).text()).isEqualTo(TelegramWebhookService.REPLY_NO_ACTIVE_LINK);

        // Correct own contact verifies the E.164 phone, consumes the link and auto-grants trust.
        assertThat(webhookJson(SECRET, contactUpdate(17, 777001, 777001L, "8 (999) 123-45-67")).getResponse().getStatus()).isEqualTo(200);
        RecordingTelegramBotClient.Sent verifiedReply = bot.sent.get(bot.sent.size() - 1);
        assertThat(verifiedReply.chatId()).isEqualTo(777001L);
        assertThat(verifiedReply.text()).isEqualTo(TelegramWebhookService.REPLY_VERIFIED);
        assertThat(verifiedReply.keyboard()).isEqualTo(TelegramBotClient.Keyboard.REMOVE);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT phone_e164 || '|' || (phone_verified_at IS NOT NULL)::text || '|' || trusted_publisher::text "
                        + "|| '|' || trusted_source FROM app_users WHERE id = ?::uuid",
                String.class, user.id())).isEqualTo("+79991234567|true|true|PHONE_EMAIL");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT status || '|' || (consumed_at IS NOT NULL)::text FROM telegram_phone_links "
                        + "WHERE user_id = ?::uuid AND token_hash = ?",
                String.class, user.id(), tokenHash)).isEqualTo("CONSUMED|true");
        JsonNode profile = readJson(getJsonResult("/api/v1/me", user));
        assertThat(profile.get("phone").asText()).isEqualTo("+79991234567");
        assertThat(profile.get("phoneVerified").asBoolean()).isTrue();
        assertThat(profile.get("trustedPublisher").asBoolean()).isTrue();
        assertThat(profile.get("trustedSource").asText()).isEqualTo("PHONE_EMAIL");
        JsonNode statusVerified = readJson(getJsonResult("/api/v1/me/phone/telegram/status", user));
        assertThat(statusVerified.get("status").asText()).isEqualTo("VERIFIED");
        assertThat(statusVerified.get("phone").asText()).isEqualTo("+79991234567");
        assertThat(statusVerified.get("trustedPublisher").asBoolean()).isTrue();

        // Replayed contact/start after consumption do nothing.
        assertThat(webhookJson(SECRET, contactUpdate(18, 777001, 777001L, "79991234567")).getResponse().getStatus()).isEqualTo(200);
        assertThat(bot.sent.get(bot.sent.size() - 1).text()).isEqualTo(TelegramWebhookService.REPLY_NO_ACTIVE_LINK);
        assertThat(webhookJson(SECRET, startUpdate(19, 777001, "/start " + token)).getResponse().getStatus()).isEqualTo(200);
        assertThat(bot.sent.get(bot.sent.size() - 1).text()).isEqualTo(TelegramWebhookService.REPLY_LINK_INVALID);

        // A second Doghood account cannot verify a phone already used by the first one.
        String secondToken = startToken(second);
        assertThat(webhookJson(SECRET, startUpdate(20, 777001, "/start " + secondToken)).getResponse().getStatus()).isEqualTo(200);
        assertThat(webhookJson(SECRET, contactUpdate(21, 777001, 777001L, "79991234567")).getResponse().getStatus()).isEqualTo(200);
        assertThat(bot.sent.get(bot.sent.size() - 1).text()).isEqualTo(TelegramWebhookService.REPLY_PHONE_USED);
        assertThat(bot.sent.get(bot.sent.size() - 1).keyboard()).isEqualTo(TelegramBotClient.Keyboard.REMOVE);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT phone_verified_at IS NULL FROM app_users WHERE id = ?::uuid", Boolean.class, second.id())).isTrue();
        JsonNode secondStatus = readJson(getJsonResult("/api/v1/me/phone/telegram/status", second));
        assertThat(secondStatus.get("status").asText()).isEqualTo("FAILED");
        assertThat(secondStatus.get("errorCode").asText()).isEqualTo("phone_already_used");

        // Expired deep links are rejected on /start and reflected as EXPIRED in status.
        String expiredToken = startToken(second);
        String expiredHash = TelegramPhoneService.sha256Hex(expiredToken);
        jdbcTemplate.update("""
                UPDATE telegram_phone_links
                SET created_at = now() - interval '2 hours'
                WHERE user_id = ?::uuid AND token_hash <> ?
                """, second.id(), expiredHash);
        jdbcTemplate.update("""
                UPDATE telegram_phone_links
                SET created_at = now() - interval '10 minutes',
                    expires_at = now() - interval '1 minute'
                WHERE token_hash = ?
                """, expiredHash);
        JsonNode expiredStatus = readJson(getJsonResult("/api/v1/me/phone/telegram/status", second));
        assertThat(expiredStatus.get("status").asText()).isEqualTo("EXPIRED");
        assertThat(webhookJson(SECRET, startUpdate(22, 777001, "/start " + expiredToken)).getResponse().getStatus()).isEqualTo(200);
        assertThat(bot.sent.get(bot.sent.size() - 1).text()).isEqualTo(TelegramWebhookService.REPLY_LINK_INVALID);

        // Telegram API outage does not break verification or webhook delivery.
        String thirdToken = startToken(third);
        assertThat(webhookJson(SECRET, startUpdate(23, 777003, "/start " + thirdToken)).getResponse().getStatus()).isEqualTo(200);
        bot.failNext = true;
        assertThat(webhookJson(SECRET, contactUpdate(24, 777003, 777003L, "79990000003")).getResponse().getStatus()).isEqualTo(200);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT phone_e164 FROM app_users WHERE id = ?::uuid", String.class, third.id())).isEqualTo("+79990000003");

        // Account erasure removes Telegram links and tombstones phone/trust fields.
        assertThat(postJson("/api/v1/me/delete",
                Map.of("password", PASSWORD, "confirmation", "УДАЛИТЬ"), user)
                .getResponse().getStatus()).isEqualTo(204);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM telegram_phone_links WHERE user_id = ?::uuid", Integer.class, user.id())).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT phone_e164 IS NULL AND trusted_publisher = false FROM app_users WHERE id = ?::uuid",
                Boolean.class, user.id())).isTrue();
    }

    // --- helpers ---

    private String startToken(Account account) throws Exception {
        MvcResult result = postJson("/api/v1/me/phone/telegram/start", null, account);
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        String deepLink = readJson(result).get("deepLink").asText();
        Matcher matcher = DEEP_LINK.matcher(deepLink);
        assertThat(matcher.matches()).isTrue();
        return matcher.group(1);
    }

    private MvcResult webhook(String secret, String text) throws Exception {
        return webhookJson(secret, startUpdate(100, 777001, text));
    }

    private Map<String, Object> startUpdate(long updateId, long telegramUserId, String text) {
        return Map.of(
                "update_id", updateId,
                "message", Map.of(
                        "message_id", updateId,
                        "date", 1766700000,
                        "chat", Map.of("id", telegramUserId, "type", "private"),
                        "from", Map.of(
                                "id", telegramUserId,
                                "is_bot", false,
                                "first_name", "Test"
                        ),
                        "text", text
                )
        );
    }

    private Map<String, Object> contactUpdate(
            long updateId,
            long telegramUserId,
            Long contactUserId,
            String phone
    ) {
        Map<String, Object> contact = new java.util.LinkedHashMap<>();
        contact.put("phone_number", phone);
        contact.put("first_name", "Test");
        if (contactUserId != null) {
            contact.put("user_id", contactUserId);
        }
        return Map.of(
                "update_id", updateId,
                "message", Map.of(
                        "message_id", updateId,
                        "date", 1766700000,
                        "chat", Map.of("id", telegramUserId, "type", "private"),
                        "from", Map.of(
                                "id", telegramUserId,
                                "is_bot", false,
                                "first_name", "Test"
                        ),
                        "contact", contact
                )
        );
    }

    private MvcResult webhookJson(String secret, Object body) throws Exception {
        var request = post(WEBHOOK).contentType(MediaType.APPLICATION_JSON).content(json(body));
        if (secret != null) {
            request.header(SECRET_HEADER, secret);
        }
        return mockMvc.perform(request).andReturn();
    }

    private Account register(String prefix) throws Exception {
        String email = "p27-" + prefix + "-" + seq.getAndIncrement() + "@example.com";
        String token = AuthTestSupport.registerVerified(mockMvc, objectMapper, jdbcTemplate, email);
        String id = jdbcTemplate.queryForObject(
                "SELECT id::text FROM app_users WHERE email = ?", String.class, email);
        return new Account(id, email, "Bearer " + token);
    }

    private MvcResult getJsonResult(String path, Account account) throws Exception {
        var request = get(path);
        if (account != null) {
            request.header(AUTH, account.bearer());
        }
        return mockMvc.perform(request).andReturn();
    }

    private MvcResult postJson(String path, Object body, Account account) throws Exception {
        var request = post(path).header(AUTH, account.bearer());
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(json(body));
        }
        return mockMvc.perform(request).andReturn();
    }

    private void assertError(MvcResult result, int status, String code) throws Exception {
        assertThat(result.getResponse().getStatus()).isEqualTo(status);
        if (code != null) {
            assertThat(readJson(result).get("code").asText()).isEqualTo(code);
        }
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    private JsonNode readJson(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }
}
