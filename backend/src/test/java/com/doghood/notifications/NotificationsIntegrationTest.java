package com.doghood.notifications;

import com.doghood.notifications.domain.PushOutboxMessage;
import com.doghood.notifications.push.PushDeliveryException;
import com.doghood.notifications.push.PushGateway;
import com.doghood.notifications.push.WebPushCrypto;
import com.doghood.notifications.repo.PushOutboxRepository;
import com.doghood.notifications.service.PushDeliveryService;
import com.doghood.notifications.service.ReminderNotificationScheduler;
import com.doghood.testsupport.AuthTestSupport;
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
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "doghood.notifications.scheduling-enabled=false",
        "doghood.files.antivirus.mode=disabled",
        "doghood.rate-limit.enabled=false",
        "doghood.notifications.frontend-base-url=http://localhost:3000",
        "doghood.notifications.push.allowed-hosts=fcm.googleapis.com,push.example.test",
        "doghood.notifications.push.retry-base-delay=PT1S",
        "doghood.moderation.appeal-window-days=14"
})
@AutoConfigureMockMvc
@Testcontainers
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@Import(NotificationsIntegrationTest.FakePushConfig.class)
class NotificationsIntegrationTest {

    private static final String AUTH = "Authorization";
    private static final String PASSWORD = "Sup3rSecret!";
    private static final String MOSCOW_CITY_ID = "11111111-1111-4111-8111-111111111111";
    private static final KeyPair VAPID_KEYS = WebPushCrypto.generateKeyPair();
    private static final Pattern INVITE_TOKEN =
            Pattern.compile("/family\\?invite=([A-Za-z0-9_-]+)");

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(
            DockerImageName.parse("postgis/postgis:16-3.4").asCompatibleSubstituteFor("postgres"))
            .withDatabaseName("doghood")
            .withUsername("doghood")
            .withPassword("doghood");

    @DynamicPropertySource
    static void vapidProperties(DynamicPropertyRegistry registry) {
        registry.add("doghood.notifications.push.vapid-public-key",
                () -> WebPushCrypto.encodePublicKey(VAPID_KEYS.getPublic()));
        registry.add("doghood.notifications.push.vapid-private-key",
                () -> WebPushCrypto.encodePrivateKey(VAPID_KEYS.getPrivate()));
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class FakePushConfig {
        @Bean
        @Primary
        RecordingPushGateway recordingPushGateway() {
            return new RecordingPushGateway();
        }
    }

    static class RecordingPushGateway implements PushGateway {
        record SentPush(UUID userId, UUID subscriptionId, String payload) {
        }

        final List<SentPush> sent = new CopyOnWriteArrayList<>();
        final ConcurrentLinkedQueue<PushDeliveryException> failures = new ConcurrentLinkedQueue<>();
        volatile boolean configured = true;

        @Override
        public boolean isConfigured() {
            return configured;
        }

        @Override
        public void send(com.doghood.notifications.domain.PushSubscription subscription, String payload) {
            PushDeliveryException failure = failures.poll();
            if (failure != null) {
                throw failure;
            }
            sent.add(new SentPush(subscription.getUserId(), subscription.getId(), payload));
        }

        void reset() {
            sent.clear();
            failures.clear();
            configured = true;
        }
    }

    record Account(String id, String email, String token) {
        String bearer() {
            return "Bearer " + token;
        }
    }

    record PushKeys(String p256dh, String auth) {
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private RecordingPushGateway pushGateway;

    @Autowired
    private PushOutboxRepository pushOutbox;

    @Autowired
    private PushDeliveryService pushDelivery;

    @Autowired
    private ReminderNotificationScheduler reminderScheduler;

    private final AtomicInteger seq = new AtomicInteger(1);

    @BeforeEach
    void resetGateway() {
        pushGateway.reset();
    }

    @Test
    @Order(1)
    void pushDispatcherDeliversRetriesAndDropsGoneSubscriptions() throws Exception {
        Account user = register("dispatch");
        String subscriptionId = subscribePush(user, "https://fcm.googleapis.com/fcm/send/dispatch-" + seq.getAndIncrement());
        UUID userId = UUID.fromString(user.id());
        UUID subId = UUID.fromString(subscriptionId);
        Instant now = Instant.now();

        pushOutbox.save(new PushOutboxMessage(
                UUID.randomUUID(), userId, subId, "{\"topic\":\"REMINDERS\",\"title\":\"Test\"}", now));

        PushDeliveryService.DispatchResult first = pushDelivery.dispatchPending(now.plusSeconds(1));
        assertThat(first.sent()).isEqualTo(1);
        assertThat(first.failed()).isZero();
        assertThat(first.dropped()).isZero();
        assertThat(pushGateway.sent).hasSize(1);
        assertThat(pushGateway.sent.get(0).subscriptionId()).isEqualTo(subId);
        assertThat(count("SELECT count(*) FROM push_outbox WHERE subscription_id = ?", subId)).isZero();

        // Transient failure stays queued with incremented attempts and is retried later.
        pushOutbox.save(new PushOutboxMessage(
                UUID.randomUUID(), userId, subId, "{\"topic\":\"REMINDERS\",\"title\":\"Retry\"}", now));
        pushGateway.failures.add(new PushDeliveryException(false, "temporary"));
        PushDeliveryService.DispatchResult retry = pushDelivery.dispatchPending(now.plusSeconds(2));
        assertThat(retry.failed()).isEqualTo(1);
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT attempts, next_attempt_at FROM push_outbox WHERE subscription_id = ?", subId);
        assertThat(row.get("attempts")).isEqualTo(1);
        assertThat(((java.sql.Timestamp) row.get("next_attempt_at")).toInstant()).isAfter(now);
        PushDeliveryService.DispatchResult retried = pushDelivery.dispatchPending(now.plusSeconds(10));
        assertThat(retried.sent()).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM push_outbox WHERE subscription_id = ?", subId)).isZero();

        // 410/404 deletes the subscription (and its queued messages) permanently.
        pushOutbox.save(new PushOutboxMessage(
                UUID.randomUUID(), userId, subId, "{\"topic\":\"REMINDERS\",\"title\":\"Gone\"}", now));
        pushGateway.failures.add(new PushDeliveryException(true, "gone"));
        PushDeliveryService.DispatchResult gone = pushDelivery.dispatchPending(now.plusSeconds(20));
        assertThat(gone.dropped()).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM push_subscriptions WHERE id = ?", subId)).isZero();
        assertThat(count("SELECT count(*) FROM push_outbox WHERE subscription_id = ?", subId)).isZero();
    }

    @Test
    @Order(2)
    void settingsPreferencesAndPushSubscriptionLifecycle() throws Exception {
        Account user = register("settings");
        Account other = register("other-settings");
        String endpoint = "https://fcm.googleapis.com/fcm/send/lifecycle-" + seq.getAndIncrement();

        mockMvc.perform(get("/api/v1/notifications/settings"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("unauthenticated"));
        mockMvc.perform(post("/api/v1/notifications/push/subscriptions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("endpoint", endpoint, "p256dh", "x", "auth", "y"))))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/notifications/settings").header(AUTH, user.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reminders.email").value(true))
                .andExpect(jsonPath("$.reminders.push").value(true))
                .andExpect(jsonPath("$.lostPets.email").value(true))
                .andExpect(jsonPath("$.lostPets.push").value(true))
                .andExpect(jsonPath("$.moderation.email").value(true))
                .andExpect(jsonPath("$.moderation.push").value(true))
                .andExpect(jsonPath("$.community.email").value(false))
                .andExpect(jsonPath("$.community.push").value(false))
                .andExpect(jsonPath("$.push.configured").value(true))
                .andExpect(jsonPath("$.push.vapidPublicKey").value(WebPushCrypto.encodePublicKey(VAPID_KEYS.getPublic())))
                .andExpect(jsonPath("$.push.subscriptions").value(0));
        assertThat(count("SELECT count(*) FROM notification_preferences WHERE user_id = ?", UUID.fromString(user.id())))
                .isEqualTo(1);

        // Invalid bodies are rejected without echoing values.
        mockMvc.perform(patch("/api/v1/notifications/preferences")
                        .header(AUTH, user.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "reminders", Map.of("email", true, "push", true),
                                "lostPets", Map.of("email", true, "push", true),
                                "moderation", Map.of("email", true, "push", true)
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_error"));
        mockMvc.perform(patch("/api/v1/notifications/preferences")
                        .header(AUTH, user.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "reminders", Map.of("email", true),
                                "lostPets", Map.of("email", true, "push", true),
                                "moderation", Map.of("email", true, "push", true),
                                "community", Map.of("email", false, "push", false)
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_error"));

        updatePreferences(user, true, false, false, true, true, false, true, true);

        mockMvc.perform(get("/api/v1/notifications/settings").header(AUTH, user.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reminders.email").value(true))
                .andExpect(jsonPath("$.reminders.push").value(false))
                .andExpect(jsonPath("$.lostPets.email").value(false))
                .andExpect(jsonPath("$.lostPets.push").value(true))
                .andExpect(jsonPath("$.moderation.email").value(true))
                .andExpect(jsonPath("$.moderation.push").value(false))
                .andExpect(jsonPath("$.community.email").value(true))
                .andExpect(jsonPath("$.community.push").value(true));

        PushKeys keys = newPushKeys();
        // Invalid endpoints, keys and missing body.
        for (String badEndpoint : List.of(
                "http://fcm.googleapis.com/fcm/send/x",
                "https://evil.example/push",
                "https://fcm.googleapis.com:8443/fcm/send/x",
                "https://user@fcm.googleapis.com/fcm/send/x",
                "https://fcm.googleapis.com/fcm/send/x#fragment",
                "https://fcm.googleapis.com/fcm/send/x whitespace"
        )) {
            mockMvc.perform(post("/api/v1/notifications/push/subscriptions")
                            .header(AUTH, user.bearer())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of("endpoint", badEndpoint, "p256dh", keys.p256dh(), "auth", keys.auth()))))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("invalid_push_subscription"));
        }
        mockMvc.perform(post("/api/v1/notifications/push/subscriptions")
                        .header(AUTH, user.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("endpoint", endpoint, "p256dh", "not-a-key", "auth", keys.auth()))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_push_subscription"));
        mockMvc.perform(post("/api/v1/notifications/push/subscriptions")
                        .header(AUTH, user.bearer()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_push_subscription"));

        // Valid subscription: secrets never returned or echoed.
        MvcResult created = mockMvc.perform(post("/api/v1/notifications/push/subscriptions")
                        .header(AUTH, user.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("endpoint", endpoint, "p256dh", keys.p256dh(), "auth", keys.auth()))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andReturn();
        String createdText = created.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(createdText)
                .doesNotContain(endpoint)
                .doesNotContain(keys.p256dh())
                .doesNotContain(keys.auth());
        String subscriptionId = readJson(created).get("id").asText();
        assertThat(count("SELECT count(*) FROM push_subscriptions WHERE id = ? AND user_id = ?",
                UUID.fromString(subscriptionId), UUID.fromString(user.id()))).isEqualTo(1);
        mockMvc.perform(get("/api/v1/notifications/settings").header(AUTH, user.bearer()))
                .andExpect(jsonPath("$.push.subscriptions").value(1));

        // Idempotent re-subscribe of the same endpoint.
        MvcResult again = postJson("/api/v1/notifications/push/subscriptions",
                Map.of("endpoint", endpoint, "p256dh", keys.p256dh(), "auth", keys.auth()), user.bearer());
        assertThat(again.getResponse().getStatus()).isEqualTo(200);
        assertThat(readJson(again).get("id").asText()).isEqualTo(subscriptionId);
        assertThat(count("SELECT count(*) FROM push_subscriptions WHERE user_id = ?", UUID.fromString(user.id())))
                .isEqualTo(1);

        // A different account taking over the browser endpoint drops the old account's queued pushes.
        pushOutbox.save(new PushOutboxMessage(
                UUID.randomUUID(), UUID.fromString(user.id()), UUID.fromString(subscriptionId),
                "{\"title\":\"old-account\"}", Instant.now()));
        MvcResult transferred = postJson("/api/v1/notifications/push/subscriptions",
                Map.of("endpoint", endpoint, "p256dh", keys.p256dh(), "auth", keys.auth()), other.bearer());
        assertThat(transferred.getResponse().getStatus()).isEqualTo(200);
        assertThat(count("SELECT count(*) FROM push_subscriptions WHERE id = ? AND user_id = ?",
                UUID.fromString(subscriptionId), UUID.fromString(other.id()))).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM push_outbox WHERE subscription_id = ?",
                UUID.fromString(subscriptionId))).isZero();

        // Unsubscribe is idempotent and scoped to the owner.
        mockMvc.perform(delete("/api/v1/notifications/push/subscriptions")
                        .header(AUTH, user.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("endpoint", endpoint))))
                .andExpect(status().isNoContent());
        assertThat(count("SELECT count(*) FROM push_subscriptions WHERE id = ?", UUID.fromString(subscriptionId)))
                .isEqualTo(1);
        mockMvc.perform(delete("/api/v1/notifications/push/subscriptions")
                        .header(AUTH, other.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("endpoint", endpoint))))
                .andExpect(status().isNoContent());
        assertThat(count("SELECT count(*) FROM push_subscriptions WHERE id = ?", UUID.fromString(subscriptionId)))
                .isZero();

        // Limit of 10 subscriptions per user, then delete-all.
        for (int i = 0; i < 10; i++) {
            PushKeys extraKeys = newPushKeys();
            MvcResult extra = postJson("/api/v1/notifications/push/subscriptions",
                    Map.of(
                            "endpoint", "https://fcm.googleapis.com/fcm/send/limit-" + seq.getAndIncrement(),
                            "p256dh", extraKeys.p256dh(),
                            "auth", extraKeys.auth()
                    ), user.bearer());
            assertThat(extra.getResponse().getStatus()).isEqualTo(201);
        }
        PushKeys overflowKeys = newPushKeys();
        MvcResult overflow = postJson("/api/v1/notifications/push/subscriptions",
                Map.of(
                        "endpoint", "https://fcm.googleapis.com/fcm/send/overflow-" + seq.getAndIncrement(),
                        "p256dh", overflowKeys.p256dh(),
                        "auth", overflowKeys.auth()
                ), user.bearer());
        assertThat(overflow.getResponse().getStatus()).isEqualTo(409);
        assertThat(readJson(overflow).get("code").asText()).isEqualTo("push_subscription_limit");
        mockMvc.perform(delete("/api/v1/notifications/push/subscriptions")
                        .header(AUTH, user.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isNoContent());
        assertThat(count("SELECT count(*) FROM push_subscriptions WHERE user_id = ?", UUID.fromString(user.id())))
                .isZero();
    }

    @Test
    @Order(3)
    void moderationLostPetCommunityAndAppealNotificationsRespectTopicsAndCity() throws Exception {
        Account author = register("author");
        Account neighbor = register("neighbor");
        Account communityFan = register("community-fan");
        Account otherCity = register("other-city");
        Account moderator = register("moderator");
        Account admin = register("admin");
        onboard(author, MOSCOW_CITY_ID);
        onboard(neighbor, MOSCOW_CITY_ID);
        onboard(communityFan, MOSCOW_CITY_ID);
        String novosibirskId = jdbcTemplate.queryForObject(
                "SELECT id::text FROM cities WHERE name = ?", String.class, "Новосибирск");
        onboard(otherCity, novosibirskId);
        jdbcTemplate.update("UPDATE app_users SET role = 'MODERATOR' WHERE id = ?", UUID.fromString(moderator.id()));
        jdbcTemplate.update("UPDATE app_users SET role = 'ADMIN' WHERE id = ?", UUID.fromString(admin.id()));

        subscribePush(author, "https://fcm.googleapis.com/fcm/send/author-" + seq.getAndIncrement());
        subscribePush(neighbor, "https://fcm.googleapis.com/fcm/send/neighbor-" + seq.getAndIncrement());
        subscribePush(communityFan, "https://fcm.googleapis.com/fcm/send/fan-" + seq.getAndIncrement());
        subscribePush(otherCity, "https://fcm.googleapis.com/fcm/send/other-" + seq.getAndIncrement());
        updatePreferences(communityFan, true, true, false, false, true, true, true, true);

        // --- Lost pet publish: author moderation + city residents (excluding author), opt-out respected.
        String report1 = createLostPet(author, "Рекс", "Потерялся рыжий пёс, очень ласковый, был в ошейнике.", "Заельцовский район");
        mockMvc.perform(post("/api/v1/moderation/lost-pet-reports/" + report1 + "/approve")
                        .header(AUTH, moderator.bearer()))
                .andExpect(status().isOk());

        assertThat(emailCount(author.email(), "Публикация одобрена — Doghood", "объявление о потеряшке"))
                .isEqualTo(1);
        assertThat(emailCount(author.email(), "Потерялся питомец — Москва", null)).isZero();
        assertThat(emailCount(neighbor.email(), "Потерялся питомец — Москва", null)).isEqualTo(1);
        String neighborLostBody = latestEmailBody(neighbor.email(), "Потерялся питомец — Москва");
        assertThat(neighborLostBody)
                .contains("Рекс")
                .contains("Заельцовский район")
                .contains("http://localhost:3000/lost-pets")
                .contains("http://localhost:3000/notifications");
        assertThat(emailCount(communityFan.email(), "Потерялся питомец — Москва", null)).isZero();
        assertThat(emailCount(otherCity.email(), "Потерялся питомец — Москва", null)).isZero();
        assertThat(emailCount(moderator.email(), "Потерялся питомец — Москва", null)).isZero();

        List<JsonNode> authorPush = pushByTopic(author.id(), "MODERATION");
        assertThat(authorPush).hasSize(1);
        assertThat(authorPush.get(0).get("title").asText()).isEqualTo("Публикация одобрена");
        assertThat(authorPush.get(0).get("url").asText()).isEqualTo("/lost-pets");
        assertThat(authorPush.get(0).get("body").asText()).contains("объявление о потеряшке");
        List<JsonNode> neighborPush = pushByTopic(neighbor.id(), "LOST_PETS");
        assertThat(neighborPush).hasSize(1);
        assertThat(neighborPush.get(0).get("title").asText()).isEqualTo("Потерялся питомец: Рекс");
        assertThat(neighborPush.get(0).get("body").asText()).contains("Заельцовский район");
        assertThat(neighborPush.get(0).get("url").asText()).isEqualTo("/lost-pets");
        assertThat(pushByTopic(communityFan.id(), "LOST_PETS")).isEmpty();
        assertThat(pushByTopic(otherCity.id(), "LOST_PETS")).isEmpty();

        // Neighbor opts out of lost pets; a second approved report creates nothing for them.
        updatePreferences(neighbor, true, true, false, false, true, true, false, false);
        String report2 = createLostPet(author, "Лайка", "Потерялась белая собака с голубым ошейником.", "Центр");
        mockMvc.perform(post("/api/v1/moderation/lost-pet-reports/" + report2 + "/approve")
                        .header(AUTH, moderator.bearer()))
                .andExpect(status().isOk());
        assertThat(emailCount(neighbor.email(), "Потерялся питомец — Москва", null)).isEqualTo(1);
        assertThat(pushByTopic(neighbor.id(), "LOST_PETS")).hasSize(1);
        assertThat(pushByTopic(author.id(), "MODERATION")).hasSize(2);

        // --- Community publish: opt-in only, city-only, author excluded; rejection notifies only author.
        String post1 = createCommunityPost(author, "Соседям: в парке открылась новая площадка для собак.");
        mockMvc.perform(post("/api/v1/moderation/community-posts/" + post1 + "/approve")
                        .header(AUTH, moderator.bearer()))
                .andExpect(status().isOk());

        assertThat(emailCount(author.email(), "Публикация одобрена — Doghood", "публикация в сообществе"))
                .isEqualTo(1);
        assertThat(emailCount(author.email(), "Новое в сообществе — Москва", null)).isZero();
        assertThat(emailCount(communityFan.email(), "Новое в сообществе — Москва", null)).isEqualTo(1);
        String communityBody = latestEmailBody(communityFan.email(), "Новое в сообществе — Москва");
        assertThat(communityBody)
                .contains("новая площадка")
                .contains("http://localhost:3000/community")
                .contains("http://localhost:3000/notifications");
        assertThat(emailCount(neighbor.email(), "Новое в сообществе — Москва", null)).isZero();
        assertThat(emailCount(otherCity.email(), "Новое в сообществе — Москва", null)).isZero();
        List<JsonNode> fanCommunityPush = pushByTopic(communityFan.id(), "COMMUNITY");
        assertThat(fanCommunityPush).hasSize(1);
        assertThat(fanCommunityPush.get(0).get("title").asText()).isEqualTo("Новое в сообществе Москва");
        assertThat(fanCommunityPush.get(0).get("body").asText()).contains("новая площадка");
        assertThat(fanCommunityPush.get(0).get("url").asText()).isEqualTo("/community");
        assertThat(pushByTopic(neighbor.id(), "COMMUNITY")).isEmpty();
        assertThat(pushByTopic(otherCity.id(), "COMMUNITY")).isEmpty();
        assertThat(authorPush.size()).isLessThan(pushByTopic(author.id(), "MODERATION").size());
        assertThat(pushByTopic(author.id(), "COMMUNITY")).isEmpty();

        String post2 = createCommunityPost(author, "Срочно продам щенков, подробности в личных сообщениях.");
        MvcResult rejected = postJson("/api/v1/moderation/community-posts/" + post2 + "/reject",
                Map.of("reason", "SPAM", "comment", "Слишком много рекламы"), moderator.bearer());
        assertThat(rejected.getResponse().getStatus()).isEqualTo(200);
        assertThat(emailCount(author.email(), "Публикация отклонена — Doghood", "публикация в сообществе"))
                .isEqualTo(1);
        String rejectedBody = latestEmailBody(author.email(), "Публикация отклонена — Doghood");
        assertThat(rejectedBody)
                .contains("спам или реклама")
                .contains("Слишком много рекламы")
                .contains("14 дн.")
                .contains("http://localhost:3000/community");
        JsonNode rejectedPush = pushByTopic(author.id(), "MODERATION").stream()
                .filter(node -> "Публикация отклонена".equals(node.get("title").asText()))
                .findFirst()
                .orElseThrow();
        assertThat(rejectedPush.get("body").asText()).contains("спам или реклама");
        assertThat(rejectedPush.get("url").asText()).isEqualTo("/community");
        assertThat(emailCount(communityFan.email(), "Новое в сообществе — Москва", null)).isEqualTo(1);
        assertThat(pushByTopic(communityFan.id(), "COMMUNITY")).hasSize(1);

        // --- Appeal overturn: author gets one appeal decision (not a second approval) + city broadcast.
        MvcResult appeal1 = postJson("/api/v1/appeals",
                Map.of("targetType", "COMMUNITY_POST", "targetId", post2,
                        "text", "Публикация не является рекламой, это объявление о пристройстве."),
                author.bearer());
        assertThat(appeal1.getResponse().getStatus()).isEqualTo(201);
        String appeal1Id = readJson(appeal1).get("id").asText();
        MvcResult overturned = postJson("/api/v1/admin/appeals/" + appeal1Id + "/overturn",
                Map.of("note", "Публикация не нарушает правила."), admin.bearer());
        assertThat(overturned.getResponse().getStatus()).isEqualTo(200);

        assertThat(emailCount(author.email(), "Решение по апелляции — Doghood", "Апелляция удовлетворена"))
                .isEqualTo(1);
        String appealBody = latestEmailBody(author.email(), "Решение по апелляции — Doghood");
        assertThat(appealBody)
                .contains("Публикация не нарушает правила.")
                .contains("http://localhost:3000/community");
        assertThat(emailCount(author.email(), "Публикация одобрена — Doghood", "публикация в сообществе"))
                .isEqualTo(1);
        assertThat(emailCount(communityFan.email(), "Новое в сообществе — Москва", null)).isEqualTo(2);
        assertThat(pushByTopic(communityFan.id(), "COMMUNITY")).hasSize(2);
        assertThat(pushByTopic(author.id(), "MODERATION").stream()
                .filter(node -> "Апелляция удовлетворена".equals(node.get("title").asText())))
                .hasSize(1);
        assertThat(pushByTopic(author.id(), "MODERATION").stream()
                .filter(node -> "Публикация одобрена".equals(node.get("title").asText())))
                .hasSize(3); // two lost-pet approvals + first community post

        // --- Appeal upheld: author notified, no new broadcast.
        String post3 = createCommunityPost(author, "Ещё один пост, который модератор отклонит по причине спама.");
        postJson("/api/v1/moderation/community-posts/" + post3 + "/reject",
                Map.of("reason", "SPAM"), moderator.bearer());
        MvcResult appeal2 = postJson("/api/v1/appeals",
                Map.of("targetType", "COMMUNITY_POST", "targetId", post3,
                        "text", "Прошу пересмотреть решение, это не спам и не реклама."),
                author.bearer());
        assertThat(appeal2.getResponse().getStatus()).isEqualTo(201);
        String appeal2Id = readJson(appeal2).get("id").asText();
        MvcResult upheld = postJson("/api/v1/admin/appeals/" + appeal2Id + "/uphold",
                Map.of("note", "Оставляем решение без изменений."), admin.bearer());
        assertThat(upheld.getResponse().getStatus()).isEqualTo(200);
        assertThat(emailCount(author.email(), "Решение по апелляции — Doghood", "Апелляция отклонена"))
                .isEqualTo(1);
        assertThat(emailCount(communityFan.email(), "Новое в сообществе — Москва", null)).isEqualTo(2);
        assertThat(pushByTopic(communityFan.id(), "COMMUNITY")).hasSize(2);
        assertThat(pushByTopic(author.id(), "MODERATION").stream()
                .filter(node -> "Апелляция отклонена".equals(node.get("title").asText())))
                .hasSize(1);
    }

    @Test
    @Order(4)
    void reminderDueNotifiesOwnerAndFamilyMembersOnceWithTheirChannels() throws Exception {
        Account owner = register("reminder-owner");
        Account member = register("reminder-member");
        onboard(owner, MOSCOW_CITY_ID);
        onboard(member, MOSCOW_CITY_ID);

        assertThat(postJson("/api/v1/household/invitations",
                Map.of("email", member.email(), "role", "MEMBER"), owner.bearer()).getResponse().getStatus())
                .isEqualTo(201);
        String inviteBody = jdbcTemplate.queryForObject(
                "SELECT body_text FROM email_outbox WHERE recipient_email = ? "
                        + "AND subject = 'Приглашение в семейный доступ Doghood' "
                        + "ORDER BY created_at DESC, id DESC LIMIT 1",
                String.class, member.email());
        Matcher matcher = INVITE_TOKEN.matcher(inviteBody == null ? "" : inviteBody);
        assertThat(matcher.find()).isTrue();
        assertThat(postJson("/api/v1/household/invitations/" + matcher.group(1) + "/accept", null, member.bearer())
                .getResponse().getStatus()).isEqualTo(200);

        MvcResult dog = postJson("/api/v1/dogs",
                Map.of("name", "Бим", "breed", "Метис", "sex", "MALE"), owner.bearer());
        assertThat(dog.getResponse().getStatus()).isEqualTo(201);
        String dogId = readJson(dog).get("id").asText();

        subscribePush(owner, "https://fcm.googleapis.com/fcm/send/reminder-owner-" + seq.getAndIncrement());
        subscribePush(member, "https://fcm.googleapis.com/fcm/send/reminder-member-" + seq.getAndIncrement());
        // Member wants push only; owner keeps default email+push.
        updatePreferences(member, false, true, true, true, true, true, false, false);

        String title = "Обработка от клещей";
        String dueLocal = LocalDateTime.now(ZoneId.of("Europe/Moscow"))
                .plusDays(1).withSecond(0).withNano(0).toString();
        MvcResult reminder = postJson("/api/v1/reminders",
                Map.of("dogId", dogId, "title", title, "dueLocal", dueLocal, "recurrence", "NONE"),
                owner.bearer());
        assertThat(reminder.getResponse().getStatus()).isEqualTo(201);
        String reminderId = readJson(reminder).get("id").asText();
        jdbcTemplate.update(
                "UPDATE reminders SET due_at = now() - interval '1 second', last_notified_due_at = NULL WHERE id = ?",
                UUID.fromString(reminderId));

        int processed = reminderScheduler.scan(Instant.now());
        assertThat(processed).isGreaterThanOrEqualTo(1);

        assertThat(emailCount(owner.email(), "Напоминание Doghood: " + title, null)).isEqualTo(1);
        String ownerBody = latestEmailBody(owner.email(), "Напоминание Doghood: " + title);
        assertThat(ownerBody)
                .contains("Бим")
                .contains(title)
                .contains("http://localhost:3000/dog/" + dogId + "/reminders")
                .contains("http://localhost:3000/notifications");
        assertThat(emailCount(member.email(), "Напоминание Doghood: %", null)).isZero();

        List<JsonNode> ownerPush = pushByTopic(owner.id(), "REMINDERS");
        assertThat(ownerPush).hasSize(1);
        assertThat(ownerPush.get(0).get("title").asText()).isEqualTo("Напоминание Doghood");
        assertThat(ownerPush.get(0).get("body").asText()).contains(title).contains("Бим");
        assertThat(ownerPush.get(0).get("url").asText()).isEqualTo("/dog/" + dogId + "/reminders");
        List<JsonNode> memberPush = pushByTopic(member.id(), "REMINDERS");
        assertThat(memberPush).hasSize(1);
        assertThat(memberPush.get(0).get("body").asText()).contains(title).contains("Бим");

        Object markedAt = jdbcTemplate.queryForObject(
                "SELECT last_notified_due_at FROM reminders WHERE id = ?", Object.class, UUID.fromString(reminderId));
        assertThat(markedAt).isNotNull();
        assertThat(reminderScheduler.scan(Instant.now().plusSeconds(2))).isZero();
        assertThat(emailCount(owner.email(), "Напоминание Doghood: " + title, null)).isEqualTo(1);
        assertThat(pushByTopic(owner.id(), "REMINDERS")).hasSize(1);
        assertThat(pushByTopic(member.id(), "REMINDERS")).hasSize(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT last_notified_due_at FROM reminders WHERE id = ?", Object.class, UUID.fromString(reminderId)))
                .isEqualTo(markedAt);
    }

    @Test
    @Order(5)
    void accountExportIncludesPreferencesWithoutSecretsAndDeletionRemovesPushData() throws Exception {
        Account user = register("export");
        updatePreferences(user, true, false, true, true, true, true, true, true);
        PushKeys keys = newPushKeys();
        String endpoint = "https://fcm.googleapis.com/fcm/send/export-" + seq.getAndIncrement();
        MvcResult subscription = postJson("/api/v1/notifications/push/subscriptions",
                Map.of("endpoint", endpoint, "p256dh", keys.p256dh(), "auth", keys.auth()), user.bearer());
        assertThat(subscription.getResponse().getStatus()).isEqualTo(201);
        UUID userId = UUID.fromString(user.id());
        UUID subscriptionId = UUID.fromString(readJson(subscription).get("id").asText());
        pushOutbox.save(new PushOutboxMessage(
                UUID.randomUUID(), userId, subscriptionId, "{\"title\":\"queued\"}", Instant.now()));

        MvcResult export = mockMvc.perform(get("/api/v1/me/export").header(AUTH, user.bearer()))
                .andExpect(status().isOk())
                .andReturn();
        String exportText = export.getResponse().getContentAsString(StandardCharsets.UTF_8);
        JsonNode exportBody = objectMapper.readTree(exportText);
        JsonNode prefs = exportBody.get("notificationPreferences");
        assertThat(prefs.get("reminders").get("email").asBoolean()).isTrue();
        assertThat(prefs.get("reminders").get("push").asBoolean()).isFalse();
        assertThat(prefs.get("lostPets").get("email").asBoolean()).isTrue();
        assertThat(prefs.get("lostPets").get("push").asBoolean()).isTrue();
        assertThat(prefs.get("moderation").get("email").asBoolean()).isTrue();
        assertThat(prefs.get("moderation").get("push").asBoolean()).isTrue();
        assertThat(prefs.get("community").get("email").asBoolean()).isTrue();
        assertThat(prefs.get("community").get("push").asBoolean()).isTrue();
        assertThat(exportText)
                .doesNotContain(endpoint)
                .doesNotContain(keys.p256dh())
                .doesNotContain(keys.auth());

        MvcResult deleted = postJson("/api/v1/me/delete",
                Map.of("password", PASSWORD, "confirmation", "УДАЛИТЬ"), user.bearer());
        assertThat(deleted.getResponse().getStatus()).isEqualTo(204);
        assertThat(count("SELECT count(*) FROM notification_preferences WHERE user_id = ?", userId)).isZero();
        assertThat(count("SELECT count(*) FROM push_subscriptions WHERE user_id = ?", userId)).isZero();
        assertThat(count("SELECT count(*) FROM push_outbox WHERE user_id = ?", userId)).isZero();

        // Defaults are exported for an account that has never opened notification settings.
        Account fresh = register("export-defaults");
        MvcResult freshExport = mockMvc.perform(get("/api/v1/me/export").header(AUTH, fresh.bearer()))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode freshPrefs = objectMapper.readTree(
                freshExport.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .get("notificationPreferences");
        assertThat(freshPrefs.get("reminders").get("email").asBoolean()).isTrue();
        assertThat(freshPrefs.get("moderation").get("push").asBoolean()).isTrue();
        assertThat(freshPrefs.get("community").get("email").asBoolean()).isFalse();
        assertThat(freshPrefs.get("community").get("push").asBoolean()).isFalse();
    }

    @Test
    @Order(6)
    void communityNotificationsSkipBlockedAuthorsInBothDirections() throws Exception {
        Account author = register("block-note-author");
        Account blocked = register("block-note-blocked");
        Account fan = register("block-note-fan");
        Account moderator = register("block-note-moderator");
        onboard(author, MOSCOW_CITY_ID);
        onboard(blocked, MOSCOW_CITY_ID);
        onboard(fan, MOSCOW_CITY_ID);
        jdbcTemplate.update("UPDATE app_users SET role = 'MODERATOR' WHERE id = ?", UUID.fromString(moderator.id()));
        updatePreferences(author, true, true, true, true, true, true, true, true);
        updatePreferences(blocked, true, true, true, true, true, true, true, true);
        updatePreferences(fan, true, true, true, true, true, true, true, true);

        String blockedPost = createCommunityPost(blocked, "Пост заблокированного автора до блокировки.");
        assertThat(postJson("/api/v1/moderation/community-posts/" + blockedPost + "/approve", null, moderator.bearer())
                .getResponse().getStatus()).isEqualTo(200);
        assertThat(emailCount(author.email(), "Новое в сообществе — Москва", null)).isEqualTo(1);
        assertThat(emailCount(fan.email(), "Новое в сообществе — Москва", null)).isEqualTo(1);
        assertThat(emailCount(blocked.email(), "Новое в сообществе — Москва", null)).isZero();

        MvcResult block = postJson("/api/v1/blocks",
                Map.of("targetType", "COMMUNITY_POST", "targetId", blockedPost), author.bearer());
        assertThat(block.getResponse().getStatus()).isEqualTo(201);

        // Author's new post is not pushed/emailed to the blocked user.
        String authorPost = createCommunityPost(author, "Пост автора после блокировки одного из соседей.");
        assertThat(postJson("/api/v1/moderation/community-posts/" + authorPost + "/approve", null, moderator.bearer())
                .getResponse().getStatus()).isEqualTo(200);
        assertThat(emailCount(blocked.email(), "Новое в сообществе — Москва", null)).isZero();
        assertThat(emailCount(fan.email(), "Новое в сообществе — Москва", null)).isEqualTo(2);

        // Mutual: the blocker also does not receive notifications about the blocked author's new post.
        String blockedPost2 = createCommunityPost(blocked, "Второй пост заблокированного автора после блокировки.");
        assertThat(postJson("/api/v1/moderation/community-posts/" + blockedPost2 + "/approve", null, moderator.bearer())
                .getResponse().getStatus()).isEqualTo(200);
        assertThat(emailCount(author.email(), "Новое в сообществе — Москва", null)).isEqualTo(1);
        assertThat(emailCount(fan.email(), "Новое в сообществе — Москва", null)).isEqualTo(3);
    }

    @Test
    @Order(7)
    void lostPetNotificationsSkipBlockedAuthorsInBothDirections() throws Exception {
        Account blocker = register("block-lost-blocker");
        Account blocked = register("block-lost-blocked");
        Account fan = register("block-lost-fan");
        Account moderator = register("block-lost-moderator");
        onboard(blocker, MOSCOW_CITY_ID);
        onboard(blocked, MOSCOW_CITY_ID);
        onboard(fan, MOSCOW_CITY_ID);
        jdbcTemplate.update("UPDATE app_users SET role = 'MODERATOR' WHERE id = ?", UUID.fromString(moderator.id()));
        updatePreferences(blocker, true, false, true, false, true, false, false, false);
        updatePreferences(blocked, true, false, true, false, true, false, false, false);
        updatePreferences(fan, true, false, true, false, true, false, false, false);

        String blockedReport1 = createLostPet(blocked, "Рекс",
                "Потерялся Рекс около парка, очень ласковый и контактный.", "Район парка");
        assertThat(postJson("/api/v1/moderation/lost-pet-reports/" + blockedReport1 + "/approve",
                null, moderator.bearer()).getResponse().getStatus()).isEqualTo(200);
        assertThat(emailCount(blocker.email(), "Потерялся питомец — Москва", null)).isEqualTo(1);
        assertThat(emailCount(fan.email(), "Потерялся питомец — Москва", null)).isEqualTo(1);
        assertThat(emailCount(blocked.email(), "Потерялся питомец — Москва", null)).isZero();

        MvcResult block = postJson("/api/v1/blocks",
                Map.of("targetType", "LOST_PET_REPORT", "targetId", blockedReport1), blocker.bearer());
        assertThat(block.getResponse().getStatus()).isEqualTo(201);

        String blockedReport2 = createLostPet(blocked, "Лайка",
                "Потерялась Лайка в другом районе, очень контактная.", "Район сквера");
        assertThat(postJson("/api/v1/moderation/lost-pet-reports/" + blockedReport2 + "/approve",
                null, moderator.bearer()).getResponse().getStatus()).isEqualTo(200);
        assertThat(emailCount(blocker.email(), "Потерялся питомец — Москва", null)).isEqualTo(1);
        assertThat(emailCount(fan.email(), "Потерялся питомец — Москва", null)).isEqualTo(2);

        String blockerReport = createLostPet(blocker, "Бим",
                "Потерялся Бим около дома, очень ласковый и контактный.", "Район дома");
        assertThat(postJson("/api/v1/moderation/lost-pet-reports/" + blockerReport + "/approve",
                null, moderator.bearer()).getResponse().getStatus()).isEqualTo(200);
        assertThat(emailCount(blocked.email(), "Потерялся питомец — Москва", null)).isZero();
        assertThat(emailCount(blocker.email(), "Потерялся питомец — Москва", null)).isEqualTo(1);
        assertThat(emailCount(fan.email(), "Потерялся питомец — Москва", null)).isEqualTo(3);
    }

    // --- helpers ---

    private Account register(String prefix) throws Exception {
        String email = "p13-" + prefix + "-" + seq.getAndIncrement() + "@example.com";
        String token = AuthTestSupport.registerVerified(mockMvc, objectMapper, jdbcTemplate, email);
        String id = jdbcTemplate.queryForObject(
                "SELECT id::text FROM app_users WHERE email = ?", String.class, email);
        return new Account(id, email, token);
    }

    private void onboard(Account account, String cityId) throws Exception {
        MvcResult result = mockMvc.perform(patch("/api/v1/me/onboarding")
                        .header(AUTH, account.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("cityId", cityId, "locale", "ru"))))
                .andReturn();
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
    }

    private void updatePreferences(
            Account account,
            boolean remindersEmail,
            boolean remindersPush,
            boolean lostPetsEmail,
            boolean lostPetsPush,
            boolean moderationEmail,
            boolean moderationPush,
            boolean communityEmail,
            boolean communityPush
    ) throws Exception {
        MvcResult result = mockMvc.perform(patch("/api/v1/notifications/preferences")
                        .header(AUTH, account.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "reminders", Map.of("email", remindersEmail, "push", remindersPush),
                                "lostPets", Map.of("email", lostPetsEmail, "push", lostPetsPush),
                                "moderation", Map.of("email", moderationEmail, "push", moderationPush),
                                "community", Map.of("email", communityEmail, "push", communityPush)
                        ))))
                .andReturn();
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
    }

    private PushKeys newPushKeys() throws Exception {
        KeyPair receiver = WebPushCrypto.generateKeyPair();
        byte[] auth = new byte[16];
        new SecureRandom().nextBytes(auth);
        return new PushKeys(
                WebPushCrypto.encodePublicKey(receiver.getPublic()),
                Base64.getUrlEncoder().withoutPadding().encodeToString(auth)
        );
    }

    private String subscribePush(Account account, String endpoint) throws Exception {
        PushKeys keys = newPushKeys();
        MvcResult result = postJson("/api/v1/notifications/push/subscriptions",
                Map.of("endpoint", endpoint, "p256dh", keys.p256dh(), "auth", keys.auth()),
                account.bearer());
        assertThat(result.getResponse().getStatus()).isEqualTo(201);
        return readJson(result).get("id").asText();
    }

    private String createLostPet(Account author, String petName, String description, String area) throws Exception {
        MvcResult result = postJson("/api/v1/lost-pet-reports",
                Map.of(
                        "reportType", "LOST",
                        "petName", petName,
                        "description", description,
                        "approximateArea", area,
                        "eventAt", java.time.Instant.now().minusSeconds(3600).toString(),
                        "contact", "+7 913 000-00-01"
                ), author.bearer());
        assertThat(result.getResponse().getStatus()).isEqualTo(201);
        return readJson(result).get("id").asText();
    }

    private String createCommunityPost(Account author, String body) throws Exception {
        MvcResult result = postJson("/api/v1/community/posts", Map.of("body", body), author.bearer());
        assertThat(result.getResponse().getStatus()).isEqualTo(201);
        return readJson(result).get("id").asText();
    }

    private int emailCount(String recipient, String subjectPattern, String bodyPart) {
        String likeSubject = subjectPattern.contains("%") ? subjectPattern : subjectPattern;
        Integer count;
        if (bodyPart == null) {
            count = jdbcTemplate.queryForObject(
                    "SELECT count(*) FROM email_outbox WHERE recipient_email = ? AND subject LIKE ?",
                    Integer.class, recipient, likeSubject);
        } else {
            count = jdbcTemplate.queryForObject(
                    "SELECT count(*) FROM email_outbox WHERE recipient_email = ? AND subject ILIKE ? "
                            + "AND body_text ILIKE ?",
                    Integer.class, recipient, likeSubject, "%" + bodyPart + "%");
        }
        return count == null ? 0 : count;
    }

    private String latestEmailBody(String recipient, String subject) {
        return jdbcTemplate.queryForObject(
                "SELECT body_text FROM email_outbox WHERE recipient_email = ? AND subject = ? "
                        + "ORDER BY created_at DESC, id DESC LIMIT 1",
                String.class, recipient, subject);
    }

    private List<JsonNode> pushByTopic(String userId, String topic) {
        List<String> payloads = jdbcTemplate.queryForList(
                "SELECT payload FROM push_outbox WHERE user_id = ? ORDER BY created_at ASC, id ASC",
                String.class, UUID.fromString(userId));
        return payloads.stream()
                .map(payload -> objectMapper.readTree(payload))
                .filter(node -> topic.equals(node.path("topic").asText()))
                .toList();
    }

    private long count(String sql, Object... args) {
        Long value = jdbcTemplate.queryForObject(sql, Long.class, args);
        return value == null ? 0 : value;
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    private JsonNode readJson(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private MvcResult postJson(String path, Object body, String bearer) throws Exception {
        var builder = post(path);
        if (body != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(json(body));
        }
        return mockMvc.perform(builder.header(AUTH, bearer)).andReturn();
    }
}
