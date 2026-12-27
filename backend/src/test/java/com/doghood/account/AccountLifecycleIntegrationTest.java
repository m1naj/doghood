package com.doghood.account;

import com.doghood.testsupport.AuthTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.S3Exception;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "doghood.notifications.scheduling-enabled=false",
        "doghood.files.antivirus.mode=disabled",
        "doghood.rate-limit.enabled=false"
})
@AutoConfigureMockMvc
@Testcontainers
class AccountLifecycleIntegrationTest {

    private static final String AUTH = "Authorization";
    private static final String PASSWORD = "Sup3rSecret!";
    private static final String CONFIRMATION = "УДАЛИТЬ";
    private static final String BUCKET = "doghood-test-private";

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(
            DockerImageName.parse("postgis/postgis:16-3.4").asCompatibleSubstituteFor("postgres"))
            .withDatabaseName("doghood")
            .withUsername("doghood")
            .withPassword("doghood");

    @Container
    static GenericContainer<?> minio = new GenericContainer<>(
            DockerImageName.parse("bitnamilegacy/minio:latest"))
            .withEnv("MINIO_ROOT_USER", "doghood-test")
            .withEnv("MINIO_ROOT_PASSWORD", "doghood-test-secret")
            .withExposedPorts(9000)
            .waitingFor(Wait.forHttp("/minio/health/ready").forPort(9000).forStatusCode(200));

    @DynamicPropertySource
    static void storageProperties(DynamicPropertyRegistry registry) {
        registry.add("doghood.storage.endpoint",
                () -> "http://" + minio.getHost() + ":" + minio.getMappedPort(9000));
        registry.add("doghood.storage.access-key", () -> "doghood-test");
        registry.add("doghood.storage.secret-key", () -> "doghood-test-secret");
        registry.add("doghood.storage.bucket", () -> BUCKET);
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private S3Client s3Client;

    private final HttpClient http = HttpClient.newHttpClient();

    record Seed(
            String ownerEmail,
            UUID ownerId,
            String ownerBearer,
            String moderatorEmail,
            UUID moderatorId,
            String moderatorBearer,
            String author2Email,
            String author2PostId,
            String dogId,
            String photoId,
            String pngAttachmentId,
            String suggestionId,
            String placeId,
            String reviewId,
            String postPublishedId,
            String postRejectedId,
            String appealId,
            String lostReportId,
            String reminderId,
            String reportId,
            String photoStorageKey,
            String pngStorageKey
    ) {
    }

    @Test
    void exportContainsAllOwnerDataWithTemporaryFileLinksAndNoSecrets() throws Exception {
        String ownerEmail = "p04-export-owner@example.com";
        Seed seed = seedLifecycleData(
                ownerEmail,
                "p04-export-moderator@example.com",
                "p04-export-author2@example.com"
        );

        // Export requires authentication.
        mockMvc.perform(get("/api/v1/me/export"))
                .andExpect(status().isUnauthorized());

        Instant before = Instant.now();
        MvcResult result = mockMvc.perform(get("/api/v1/me/export").header(AUTH, seed.ownerBearer()))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", org.hamcrest.Matchers.containsString("application/json")))
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.containsString("attachment")))
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.containsString("doghood-export-")))
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.containsString(".json")))
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")))
                .andReturn();
        String bodyText = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        JsonNode body = readJson(result);

        assertThat(body.get("exportVersion").asInt()).isEqualTo(1);
        assertThat(body.get("generatedAt").asText()).isNotBlank();
        assertThat(body.get("notice").asText()).contains("Attachment download links expire");
        assertThat(body.get("account").get("email").asText()).isEqualTo(ownerEmail);
        assertThat(body.get("account").get("role").asText()).isEqualTo("USER");
        assertThat(body.get("account").get("emailVerified").asBoolean()).isTrue();
        assertThat(body.get("account").get("onboardingCompleted").asBoolean()).isTrue();
        assertThat(body.get("account").get("locale").asText()).isEqualTo("ru");
        assertThat(body.get("account").get("city").get("id").asText()).isNotBlank();

        assertThat(body.get("dogs")).hasSize(1);
        JsonNode dog = body.get("dogs").get(0);
        assertThat(dog.get("id").asText()).isEqualTo(seed.dogId());
        assertThat(dog.get("name").asText()).isEqualTo("Экспортный пёс");
        assertThat(dog.get("photoAttachmentId").asText()).isEqualTo(seed.photoId());

        assertThat(body.get("attachments")).hasSize(2);
        JsonNode photoLink = null;
        JsonNode pngLink = null;
        for (JsonNode attachment : body.get("attachments")) {
            if (seed.photoId().equals(attachment.get("id").asText())) {
                photoLink = attachment;
            }
            if (seed.pngAttachmentId().equals(attachment.get("id").asText())) {
                pngLink = attachment;
            }
        }
        assertThat(photoLink).isNotNull();
        assertThat(pngLink).isNotNull();
        for (JsonNode attach : new JsonNode[]{photoLink, pngLink}) {
            assertThat(attach.get("downloadUrl").asText()).startsWith("http");
            Instant expires = Instant.parse(attach.get("downloadUrlExpiresAt").asText());
            assertThat(Duration.between(before, expires)).isBetween(Duration.ofMinutes(55), Duration.ofMinutes(65));
            assertThat(attach.has("storageKey")).isFalse();
        }
        assertThat(photoLink.get("purpose").asText()).isEqualTo("PROFILE_PHOTO");
        assertThat(pngLink.get("purpose").asText()).isEqualTo("HEALTH_EVENT");
        assertThat(pngLink.get("mimeType").asText()).isEqualTo("image/png");
        assertThat(pngLink.get("metadataStripped").asBoolean()).isFalse();
        HttpResponse<byte[]> downloadedPhoto = httpGet(photoLink.get("downloadUrl").asText());
        assertThat(downloadedPhoto.statusCode()).isEqualTo(200);
        assertThat(downloadedPhoto.body()).isEqualTo(jpegBytes());
        HttpResponse<byte[]> downloadedPng = httpGet(pngLink.get("downloadUrl").asText());
        assertThat(downloadedPng.statusCode()).isEqualTo(200);
        assertThat(downloadedPng.body()).isEqualTo(pngBytes());

        assertThat(body.get("healthEvents")).hasSize(1);
        JsonNode health = body.get("healthEvents").get(0);
        assertThat(health.get("dogId").asText()).isEqualTo(seed.dogId());
        assertThat(health.get("type").asText()).isEqualTo("VACCINATION");
        assertThat(health.get("notes").asText()).isEqualTo("Плановая прививка");
        assertThat(health.get("attachmentId").asText()).isEqualTo(seed.pngAttachmentId());

        assertThat(body.get("reminders")).hasSize(1);
        JsonNode reminder = body.get("reminders").get(0);
        assertThat(reminder.get("id").asText()).isEqualTo(seed.reminderId());
        assertThat(reminder.get("title").asText()).isEqualTo("Обработка от клещей");
        assertThat(reminder.get("recurrence").asText()).isEqualTo("MONTHLY");
        assertThat(reminder.get("history")).hasSize(1);
        assertThat(reminder.get("history").get(0).get("completedAt").asText()).isNotBlank();

        assertThat(body.get("placeSuggestions")).hasSize(1);
        assertThat(body.get("placeSuggestions").get(0).get("status").asText()).isEqualTo("APPROVED");
        assertThat(body.get("placeReviews")).hasSize(1);
        assertThat(body.get("placeReviews").get(0).get("rating").asInt()).isEqualTo(5);
        assertThat(body.get("placeReviews").get(0).get("placeName").asText()).isEqualTo("Экспортное место");
        assertThat(body.get("placeReviews").get(0).get("moderationStatus").asText()).isEqualTo("NEEDS_REVIEW");

        assertThat(body.get("lostPetReports")).hasSize(1);
        assertThat(body.get("lostPetReports").get(0).get("description").asText()).contains("Найден пёс");
        assertThat(body.get("communityPosts")).hasSize(2);
        boolean sawRejected = false;
        for (JsonNode post : body.get("communityPosts")) {
            if ("REJECTED".equals(post.get("status").asText())) {
                sawRejected = true;
                assertThat(post.get("rejectionReason").asText()).isEqualTo("SPAM");
                assertThat(post.get("rejectionComment").asText()).isEqualTo("Реклама");
            }
        }
        assertThat(sawRejected).isTrue();

        assertThat(body.get("appeals")).hasSize(1);
        assertThat(body.get("appeals").get(0).get("targetType").asText()).isEqualTo("COMMUNITY_POST");
        assertThat(body.get("appeals").get(0).get("targetId").asText()).isEqualTo(seed.postRejectedId());
        assertThat(body.get("appeals").get(0).get("status").asText()).isEqualTo("SUBMITTED");
        assertThat(body.get("reportsSubmitted")).hasSize(1);
        assertThat(body.get("reportsSubmitted").get(0).get("targetType").asText()).isEqualTo("COMMUNITY_POST");
        assertThat(body.get("reportsSubmitted").get(0).get("targetId").asText()).isEqualTo(seed.author2PostId());
        assertThat(body.get("reportsSubmitted").get(0).get("comment").asText()).isEqualTo("Спам в ленте");

        // Secrets, storage internals and other users' data are never exported.
        String ownerPasswordHash = jdbcTemplate.queryForObject(
                "SELECT password_hash FROM app_users WHERE id = ?", String.class, seed.ownerId());
        assertThat(bodyText)
                .doesNotContain(PASSWORD)
                .doesNotContain(ownerPasswordHash)
                .doesNotContain("passwordHash")
                .doesNotContain("\"storageKey\"")
                .doesNotContain("quarantine/")
                .doesNotContain(seed.ownerBearer().substring("Bearer ".length()))
                .doesNotContain(seed.moderatorEmail())
                .doesNotContain(seed.author2Email());
    }

    @Test
    void deleteAccountErasesDataFilesAndFreesEmailWhileKeepingAnonymizedAudit() throws Exception {
        String ownerEmail = "p04-delete-owner@example.com";
        String moderatorEmail = "p04-delete-moderator@example.com";
        String adminEmail = "p04-delete-admin@example.com";
        Seed seed = seedLifecycleData(ownerEmail, moderatorEmail, "p04-delete-author2@example.com");
        String adminBearer = registerWithRole(adminEmail, "ADMIN");
        String originalOwnerHash = jdbcTemplate.queryForObject(
                "SELECT password_hash FROM app_users WHERE id = ?", String.class, seed.ownerId());
        long baselineBlocked = readJson(mockMvc.perform(get("/api/v1/admin/overview").header(AUTH, adminBearer))
                .andExpect(status().isOk()).andReturn()).get("blockedUsers").asLong();

        assertThat(storageObjectExists(seed.photoStorageKey())).isTrue();
        assertThat(storageObjectExists(seed.pngStorageKey())).isTrue();
        String quarantineKey = "quarantine/test-" + UUID.randomUUID() + ".pdf";
        s3Client.putObject(
                builder -> builder.bucket(BUCKET).key(quarantineKey),
                RequestBody.fromBytes("%PDF-1.4\n".getBytes(StandardCharsets.US_ASCII))
        );
        jdbcTemplate.update(
                "INSERT INTO quarantined_files (id, owner_id, dog_id, storage_key, mime_type, "
                        + "size_bytes, signature, status, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                UUID.randomUUID(), seed.ownerId(), UUID.fromString(seed.dogId()),
                quarantineKey, "application/pdf", 9L, "Test.Signature", "QUARANTINED",
                java.sql.Timestamp.from(Instant.now())
        );
        assertThat(storageObjectExists(quarantineKey)).isTrue();

        // Validation: wrong phrase, wrong password, blank fields leave everything intact.
        mockMvc.perform(post("/api/v1/me/delete")
                        .header(AUTH, seed.ownerBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(deleteBody(PASSWORD, "delete")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("confirmation_mismatch"));
        mockMvc.perform(post("/api/v1/me/delete")
                        .header(AUTH, seed.ownerBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(deleteBody("wrong-password", CONFIRMATION)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("invalid_password"));
        mockMvc.perform(post("/api/v1/me/delete")
                        .header(AUTH, seed.ownerBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"\",\"confirmation\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_error"));
        mockMvc.perform(get("/api/v1/me").header(AUTH, seed.ownerBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(ownerEmail));
        mockMvc.perform(post("/api/v1/me/delete")
                        .header(AUTH, seed.ownerBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(deleteBody(PASSWORD, "  " + CONFIRMATION + "  ")))
                .andExpect(status().isNoContent());

        // Existing sessions and credentials stop working; export is gone.
        mockMvc.perform(get("/api/v1/me").header(AUTH, seed.ownerBearer()))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/me/export").header(AUTH, seed.ownerBearer()))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", ownerEmail, "password", PASSWORD))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_credentials"));
        mockMvc.perform(post("/api/v1/auth/resend-verification")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", ownerEmail))))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("accepted"));

        // Non-personal tombstone keeps referential integrity without original PII.
        Map<String, Object> tombstone = jdbcTemplate.queryForMap(
                "SELECT email, enabled, role, deleted_at, blocked_at, blocked_by, block_reason, password_hash "
                        + "FROM app_users WHERE id = ?",
                seed.ownerId());
        assertThat(tombstone.get("email")).isEqualTo("deleted+" + seed.ownerId() + "@deleted.invalid");
        assertThat(tombstone.get("enabled")).isEqualTo(false);
        assertThat(tombstone.get("role")).isEqualTo("USER");
        assertThat(tombstone.get("deleted_at")).isNotNull();
        assertThat(tombstone.get("blocked_at")).isNotNull();
        assertThat(tombstone.get("blocked_by")).isEqualTo(seed.ownerId());
        assertThat(tombstone.get("block_reason")).isEqualTo("account_deleted");
        assertThat(tombstone.get("password_hash")).isNotEqualTo(originalOwnerHash);

        // All owned personal rows and objects are gone.
        UUID dogUuid = UUID.fromString(seed.dogId());
        UUID suggestionId = UUID.fromString(seed.suggestionId());
        UUID placeId = UUID.fromString(seed.placeId());
        UUID reminderId = UUID.fromString(seed.reminderId());
        assertThat(count("SELECT count(*) FROM owner_profiles WHERE user_id = ?", seed.ownerId())).isZero();
        assertThat(count("SELECT count(*) FROM auth_sessions WHERE user_id = ?", seed.ownerId())).isZero();
        assertThat(count("SELECT count(*) FROM email_verification_tokens WHERE user_id = ?", seed.ownerId())).isZero();
        assertThat(count("SELECT count(*) FROM dogs WHERE owner_id = ?", seed.ownerId())).isZero();
        assertThat(count("SELECT count(*) FROM attachments WHERE owner_id = ?", seed.ownerId())).isZero();
        assertThat(count("SELECT count(*) FROM health_events WHERE dog_id = ?", dogUuid)).isZero();
        assertThat(count("SELECT count(*) FROM reminders WHERE dog_id = ?", dogUuid)).isZero();
        assertThat(count("SELECT count(*) FROM reminder_completions WHERE reminder_id = ?", reminderId)).isZero();
        assertThat(count("SELECT count(*) FROM quarantined_files WHERE owner_id = ?", seed.ownerId())).isZero();
        assertThat(count("SELECT count(*) FROM place_suggestions WHERE suggested_by = ?", seed.ownerId())).isZero();
        assertThat(count("SELECT count(*) FROM place_reviews WHERE user_id = ?", seed.ownerId())).isZero();
        assertThat(count("SELECT count(*) FROM places WHERE id = ?", placeId)).isZero();
        assertThat(count("SELECT count(*) FROM lost_pet_reports WHERE author_id = ?", seed.ownerId())).isZero();
        assertThat(count("SELECT count(*) FROM community_posts WHERE author_id = ?", seed.ownerId())).isZero();
        assertThat(count("SELECT count(*) FROM moderation_appeals WHERE appellant_id = ?", seed.ownerId())).isZero();
        assertThat(count("SELECT count(*) FROM content_reports WHERE reporter_id = ?", seed.ownerId())).isZero();
        assertThat(count("SELECT count(*) FROM email_outbox WHERE lower(recipient_email) = lower(?)", ownerEmail)).isZero();
        assertThat(storageObjectExists(seed.photoStorageKey())).isFalse();
        assertThat(storageObjectExists(seed.pngStorageKey())).isFalse();
        assertThat(storageObjectExists(quarantineKey)).isFalse();

        // Other users' content remains; anonymized audit row records the erasure.
        assertThat(count("SELECT count(*) FROM community_posts WHERE id = ?", UUID.fromString(seed.author2PostId()))).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM moderation_actions WHERE action = 'ACCOUNT_DELETED' "
                        + "AND moderator_id = ? AND target_id = ? AND target_type = 'USER' AND details IS NULL",
                seed.ownerId(), seed.ownerId())).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM moderation_actions WHERE moderator_id = ? AND action IN "
                        + "('PLACE_APPROVED','COMMUNITY_POST_PUBLISHED','COMMUNITY_POST_REJECTED')",
                seed.moderatorId())).isGreaterThanOrEqualTo(3);

        // Admin projections hide tombstoned emails and no longer list/find the account.
        MvcResult journal = mockMvc.perform(get("/api/v1/admin/audit?limit=50").header(AUTH, adminBearer))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode deletedEntry = null;
        for (JsonNode entry : readJson(journal).get("items")) {
            if ("ACCOUNT_DELETED".equals(entry.get("action").asText())
                    && seed.ownerId().toString().equals(entry.get("targetId").asText())) {
                deletedEntry = entry;
            }
        }
        assertThat(deletedEntry).isNotNull();
        assertThat(deletedEntry.path("actorEmail").isNull() || deletedEntry.path("actorEmail").isMissingNode()).isTrue();
        assertThat(deletedEntry.path("targetEmail").isNull() || deletedEntry.path("targetEmail").isMissingNode()).isTrue();
        assertThat(deletedEntry.get("actorRole").asText()).isEqualTo("USER");
        assertThat(deletedEntry.path("details").isNull() || deletedEntry.path("details").isMissingNode()).isTrue();
        String journalText = journal.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(journalText)
                .doesNotContain(ownerEmail)
                .doesNotContain("deleted+" + seed.ownerId());
        mockMvc.perform(get("/api/v1/admin/users")
                        .header(AUTH, adminBearer)
                        .param("q", seed.ownerId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
        long blockedAfter = readJson(mockMvc.perform(get("/api/v1/admin/overview").header(AUTH, adminBearer))
                .andExpect(status().isOk()).andReturn()).get("blockedUsers").asLong();
        assertThat(blockedAfter).isEqualTo(baselineBlocked);

        // Deleting a moderator keeps anonymized moderation audit references only.
        mockMvc.perform(post("/api/v1/me/delete")
                        .header(AUTH, seed.moderatorBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(deleteBody(PASSWORD, CONFIRMATION)))
                .andExpect(status().isNoContent());
        assertThat(count("SELECT count(*) FROM moderation_actions WHERE moderator_id = ? AND action = 'PLACE_APPROVED' "
                        + "AND target_id = ?", seed.moderatorId(), suggestionId)).isEqualTo(1);
        MvcResult journalAfterModerator = mockMvc.perform(get("/api/v1/admin/audit?limit=50").header(AUTH, adminBearer))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode moderatorAction = null;
        for (JsonNode entry : readJson(journalAfterModerator).get("items")) {
            if ("PLACE_APPROVED".equals(entry.get("action").asText())
                    && suggestionId.toString().equals(entry.get("targetId").asText())) {
                moderatorAction = entry;
            }
        }
        assertThat(moderatorAction).isNotNull();
        assertThat(moderatorAction.get("actorId").asText()).isEqualTo(seed.moderatorId().toString());
        assertThat(moderatorAction.path("actorEmail").isNull() || moderatorAction.path("actorEmail").isMissingNode()).isTrue();
        assertThat(journalAfterModerator.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain(moderatorEmail);

        // The freed email can be registered again as a clean account.
        String newOwnerBearer = "Bearer " + AuthTestSupport.registerVerified(
                mockMvc, objectMapper, jdbcTemplate, ownerEmail);
        MvcResult newProfile = mockMvc.perform(get("/api/v1/me").header(AUTH, newOwnerBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(ownerEmail))
                .andExpect(jsonPath("$.onboardingCompleted").value(false))
                .andReturn();
        assertThat(readJson(newProfile).get("id").asText()).isNotEqualTo(seed.ownerId().toString());
        mockMvc.perform(get("/api/v1/dogs").header(AUTH, newOwnerBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
        assertThat(count("SELECT count(*) FROM app_users WHERE lower(email) = lower(?) AND deleted_at IS NULL", ownerEmail))
                .isEqualTo(1);
        String newOwnerAppUserId = jdbcTemplate.queryForObject(
                "SELECT id::text FROM app_users WHERE lower(email) = lower(?) AND deleted_at IS NULL",
                String.class,
                ownerEmail
        );
        assertThat(newOwnerAppUserId).isNotEqualTo(seed.ownerId().toString());
        assertThat(count("SELECT count(*) FROM app_users WHERE id = ? AND deleted_at IS NOT NULL", seed.ownerId()))
                .isEqualTo(1);
    }

    @Test
    void deleteKeepsPlaceThatAnotherOwnerAlreadyReviewed() throws Exception {
        String moderatorEmail = "p04-shared-place-moderator@example.com";
        String moderatorBearer = registerWithRole(moderatorEmail, "MODERATOR");
        String ownerEmail = "p04-shared-place-owner@example.com";
        String ownerToken = AuthTestSupport.registerVerified(mockMvc, objectMapper, jdbcTemplate, ownerEmail);
        String ownerBearer = "Bearer " + ownerToken;
        onboard(ownerBearer);
        UUID ownerId = UUID.fromString(jdbcTemplate.queryForObject(
                "SELECT id::text FROM app_users WHERE email = ?", String.class, ownerEmail));

        String otherEmail = "p04-shared-place-reviewer@example.com";
        String otherBearer = "Bearer " + AuthTestSupport.registerVerified(
                mockMvc, objectMapper, jdbcTemplate, otherEmail);
        onboard(otherBearer);

        Map<String, Object> suggestionBody = new HashMap<>();
        suggestionBody.put("name", "Общее место для прогулок");
        suggestionBody.put("categorySlug", "park");
        suggestionBody.put("address", "ул. Общая, 7");
        suggestionBody.put("lat", 55.03);
        suggestionBody.put("lon", 82.92);
        suggestionBody.put("description", "Место, которое позже оценил другой владелец.");
        MvcResult suggestionResult = mockMvc.perform(post("/api/v1/places/suggestions")
                        .header(AUTH, ownerBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(suggestionBody)))
                .andExpect(status().isCreated())
                .andReturn();
        String suggestionId = readJson(suggestionResult).get("id").asText();
        String placeId = readJson(suggestionResult).get("placeId").asText();
        mockMvc.perform(post("/api/v1/moderation/place-suggestions/" + suggestionId + "/approve")
                        .header(AUTH, moderatorBearer))
                .andExpect(status().isOk());

        MvcResult reviewResult = mockMvc.perform(post("/api/v1/places/" + placeId + "/reviews")
                        .header(AUTH, otherBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("rating", 4, "text", "Хорошее место, но мало урн."))))
                .andExpect(status().isCreated())
                .andReturn();
        String reviewId = readJson(reviewResult).get("id").asText();

        mockMvc.perform(post("/api/v1/me/delete")
                        .header(AUTH, ownerBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(deleteBody(PASSWORD, CONFIRMATION)))
                .andExpect(status().isNoContent());

        assertThat(count("SELECT count(*) FROM place_suggestions WHERE id = ?", UUID.fromString(suggestionId))).isZero();
        assertThat(count("SELECT count(*) FROM places WHERE id = ?", UUID.fromString(placeId))).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM place_reviews WHERE id = ?", UUID.fromString(reviewId))).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM app_users WHERE id = ? AND deleted_at IS NOT NULL", ownerId)).isEqualTo(1);
    }

    // --- seed helper ---

    private Seed seedLifecycleData(String ownerEmail, String moderatorEmail, String author2Email) throws Exception {
        String moderatorBearer = registerWithRole(moderatorEmail, "MODERATOR");
        UUID moderatorId = UUID.fromString(jdbcTemplate.queryForObject(
                "SELECT id::text FROM app_users WHERE email = ?", String.class, moderatorEmail));

        String author2Bearer = "Bearer " + AuthTestSupport.registerVerified(mockMvc, objectMapper, jdbcTemplate, author2Email);
        onboard(author2Bearer);
        String author2PostId = createPost(author2Bearer, "Публикация другого автора для проверки экспорта.");
        mockMvc.perform(post("/api/v1/moderation/community-posts/" + author2PostId + "/approve")
                        .header(AUTH, moderatorBearer))
                .andExpect(status().isOk());

        String ownerToken = AuthTestSupport.registerVerified(mockMvc, objectMapper, jdbcTemplate, ownerEmail);
        String ownerBearer = "Bearer " + ownerToken;
        UUID ownerId = UUID.fromString(jdbcTemplate.queryForObject(
                "SELECT id::text FROM app_users WHERE email = ?", String.class, ownerEmail));
        onboard(ownerBearer);

        String dogId = createDog(ownerBearer, "Экспортный пёс");
        MvcResult photoResult = mockMvc.perform(multipart(HttpMethod.PUT, "/api/v1/dogs/" + dogId + "/photo")
                        .file(new MockMultipartFile("file", "avatar.jpg", "image/jpeg", jpegBytes()))
                        .header(AUTH, ownerBearer))
                .andExpect(status().isOk())
                .andReturn();
        String photoId = readJson(photoResult).get("photo").get("id").asText();
        String photoStorageKey = jdbcTemplate.queryForObject(
                "SELECT storage_key FROM attachments WHERE id = ?", String.class, UUID.fromString(photoId));

        MvcResult pngResult = mockMvc.perform(multipart("/api/v1/dogs/" + dogId + "/attachments")
                        .file(new MockMultipartFile("file", "health.png", "image/png", pngBytes()))
                        .header(AUTH, ownerBearer))
                .andExpect(status().isCreated())
                .andReturn();
        String pngAttachmentId = readJson(pngResult).get("id").asText();
        String pngStorageKey = jdbcTemplate.queryForObject(
                "SELECT storage_key FROM attachments WHERE id = ?", String.class, UUID.fromString(pngAttachmentId));

        mockMvc.perform(post("/api/v1/dogs/" + dogId + "/health-events")
                        .header(AUTH, ownerBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "type", "VACCINATION",
                                "eventDate", LocalDate.now().toString(),
                                "notes", "Плановая прививка",
                                "attachmentId", pngAttachmentId
                        ))))
                .andExpect(status().isCreated());

        MvcResult reminderResult = mockMvc.perform(post("/api/v1/reminders")
                        .header(AUTH, ownerBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "dogId", dogId,
                                "title", "Обработка от клещей",
                                "dueLocal", "2099-01-31T09:00",
                                "recurrence", "MONTHLY"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        String reminderId = readJson(reminderResult).get("id").asText();
        mockMvc.perform(post("/api/v1/reminders/" + reminderId + "/complete").header(AUTH, ownerBearer))
                .andExpect(status().isOk());

        Map<String, Object> suggestionBody = new HashMap<>();
        suggestionBody.put("name", "Экспортное место");
        suggestionBody.put("categorySlug", "park");
        suggestionBody.put("address", "ул. Экспортная, 1");
        suggestionBody.put("lat", 55.75);
        suggestionBody.put("lon", 37.62);
        suggestionBody.put("description", "Тестовое описание места для экспорта.");
        MvcResult suggestionResult = mockMvc.perform(post("/api/v1/places/suggestions")
                        .header(AUTH, ownerBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(suggestionBody)))
                .andExpect(status().isCreated())
                .andReturn();
        String suggestionId = readJson(suggestionResult).get("id").asText();
        String placeId = readJson(suggestionResult).get("placeId").asText();
        mockMvc.perform(post("/api/v1/moderation/place-suggestions/" + suggestionId + "/approve")
                        .header(AUTH, moderatorBearer))
                .andExpect(status().isOk());

        MvcResult reviewResult = mockMvc.perform(post("/api/v1/places/" + placeId + "/reviews")
                        .header(AUTH, ownerBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("rating", 5, "text", "Отличное место для прогулки с собакой."))))
                .andExpect(status().isCreated())
                .andReturn();
        String reviewId = readJson(reviewResult).get("id").asText();

        MvcResult lostResult = mockMvc.perform(post("/api/v1/lost-pet-reports")
                        .header(AUTH, ownerBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "reportType", "FOUND",
                                "petName", "Найденный пёс",
                                "description", "Найден пёс в ошейнике возле парка, ищем хозяев.",
                                "approximateArea", "Район парка",
                                "eventAt", java.time.Instant.now().minusSeconds(3600).toString(),
                                "contact", "+7 913 000-00-01"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        String lostReportId = readJson(lostResult).get("id").asText();

        String postPublishedId = createPost(ownerBearer, "Опубликованная публикация для экспорта.");
        mockMvc.perform(post("/api/v1/moderation/community-posts/" + postPublishedId + "/approve")
                        .header(AUTH, moderatorBearer))
                .andExpect(status().isOk());
        String postRejectedId = createPost(ownerBearer, "Отклонённая публикация для экспорта.");
        mockMvc.perform(post("/api/v1/moderation/community-posts/" + postRejectedId + "/reject")
                        .header(AUTH, moderatorBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("reason", "SPAM", "comment", "Реклама"))))
                .andExpect(status().isOk());
        MvcResult appealResult = mockMvc.perform(post("/api/v1/appeals")
                        .header(AUTH, ownerBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "targetType", "COMMUNITY_POST",
                                "targetId", postRejectedId,
                                "text", "Прошу пересмотреть: публикация по теме города."
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        String appealId = readJson(appealResult).get("id").asText();

        MvcResult reportResult = mockMvc.perform(post("/api/v1/reports")
                        .header(AUTH, ownerBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "targetType", "COMMUNITY_POST",
                                "targetId", author2PostId,
                                "reason", "SPAM",
                                "comment", "Спам в ленте"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        String reportId = readJson(reportResult).get("id").asText();

        return new Seed(
                ownerEmail,
                ownerId,
                ownerBearer,
                moderatorEmail,
                moderatorId,
                moderatorBearer,
                author2Email,
                author2PostId,
                dogId,
                photoId,
                pngAttachmentId,
                suggestionId,
                placeId,
                reviewId,
                postPublishedId,
                postRejectedId,
                appealId,
                lostReportId,
                reminderId,
                reportId,
                photoStorageKey,
                pngStorageKey
        );
    }

    // --- request helpers ---

    private String registerWithRole(String email, String role) throws Exception {
        String token = AuthTestSupport.registerVerified(mockMvc, objectMapper, jdbcTemplate, email);
        jdbcTemplate.update("UPDATE app_users SET role = ? WHERE email = ?", role, email);
        return "Bearer " + token;
    }

    private void onboard(String bearer) throws Exception {
        MvcResult cities = mockMvc.perform(get("/api/v1/cities").header(AUTH, bearer))
                .andExpect(status().isOk())
                .andReturn();
        String cityId = readJson(cities).get(0).get("id").asText();
        mockMvc.perform(patch("/api/v1/me/onboarding")
                        .header(AUTH, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("cityId", cityId, "locale", "ru"))))
                .andExpect(status().isOk());
    }

    private String createDog(String bearer, String name) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/dogs")
                        .header(AUTH, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", name, "sex", "UNKNOWN"))))
                .andExpect(status().isCreated())
                .andReturn();
        return readJson(result).get("id").asText();
    }

    private String createPost(String bearer, String body) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/community/posts")
                        .header(AUTH, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("body", body))))
                .andExpect(status().isCreated())
                .andReturn();
        return readJson(result).get("id").asText();
    }

    private String deleteBody(String password, String confirmation) throws Exception {
        return json(Map.of("password", password, "confirmation", confirmation));
    }

    private byte[] jpegBytes() {
        return new byte[]{
                (byte) 0xFF, (byte) 0xD8,
                (byte) 0xFF, (byte) 0xE0, 0x00, 0x10,
                0x4A, 0x46, 0x49, 0x46, 0x00, 0x01, 0x01, 0x00,
                0x00, 0x01, 0x00, 0x01, 0x00, 0x00,
                (byte) 0xFF, (byte) 0xDA, 0x00, 0x08,
                0x01, 0x01, 0x00, 0x00, 0x3F, 0x00,
                0x00, 0x11, 0x22, 0x33,
                (byte) 0xFF, (byte) 0xD9
        };
    }

    private byte[] pngBytes() {
        return Base64.getDecoder().decode(
                "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII="
        );
    }

    private HttpResponse<byte[]> httpGet(String url) throws Exception {
        java.io.IOException lastFailure = null;
        for (int attempt = 1; attempt <= 3; attempt++) {
            try {
                HttpRequest request = HttpRequest.newBuilder(URI.create(url)).GET().build();
                return http.send(request, HttpResponse.BodyHandlers.ofByteArray());
            } catch (java.io.IOException exception) {
                lastFailure = exception;
                if (attempt < 3) {
                    Thread.sleep(100L * attempt);
                }
            }
        }
        throw lastFailure;
    }

    private boolean storageObjectExists(String key) {
        software.amazon.awssdk.core.exception.SdkException lastFailure = null;
        for (int attempt = 1; attempt <= 3; attempt++) {
            try {
                try {
                    s3Client.headObject(builder -> builder.bucket(BUCKET).key(key));
                } catch (S3Exception exception) {
                    if (exception.statusCode() == 404) {
                        return false;
                    }
                    throw exception;
                }
                return true;
            } catch (software.amazon.awssdk.core.exception.SdkException exception) {
                lastFailure = exception;
                if (attempt < 3) {
                    try {
                        Thread.sleep(150L * attempt);
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
        }
        throw lastFailure;
    }

    private long count(String sql, Object... args) {
        Long value = jdbcTemplate.queryForObject(sql, Long.class, args);
        return value == null ? 0L : value;
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    private JsonNode readJson(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }
}
