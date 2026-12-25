package com.doghood.community;

import com.doghood.filesecurity.antivirus.AntivirusScanner;
import com.doghood.filesecurity.api.exception.AntivirusUnavailableException;
import com.doghood.testsupport.AuthTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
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
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "doghood.notifications.scheduling-enabled=false",
        "doghood.rate-limit.enabled=false",
        "doghood.files.antivirus.quarantine-enabled=true"
})
@AutoConfigureMockMvc
@Testcontainers
@Import(CommunityPostPhotosIntegrationTest.ScannerConfig.class)
class CommunityPostPhotosIntegrationTest {

    private static final String AUTH = "Authorization";
    private static final String MOSCOW_CITY_ID = "11111111-1111-4111-8111-111111111111";
    private static final String BUCKET = "doghood-test-private";
    private static final String PASSWORD = "Sup3rSecret!";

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

    @TestConfiguration(proxyBeanMethods = false)
    static class ScannerConfig {
        @Bean
        @Primary
        StubAntivirusScanner stubAntivirusScanner() {
            return new StubAntivirusScanner();
        }
    }

    static class StubAntivirusScanner implements AntivirusScanner {
        enum Mode {
            CLEAN,
            INFECTED,
            UNAVAILABLE
        }

        private volatile Mode mode = Mode.CLEAN;
        private final List<byte[]> scanned = new ArrayList<>();

        void setMode(Mode next) {
            this.mode = next;
        }

        void reset(Mode next) {
            this.mode = next;
            this.scanned.clear();
        }

        List<byte[]> scanned() {
            return scanned;
        }

        @Override
        public ScanResult scan(byte[] content) {
            if (mode == Mode.UNAVAILABLE) {
                throw new AntivirusUnavailableException();
            }
            if (mode == Mode.INFECTED) {
                return ScanResult.infected("Eicar-Test-Signature");
            }
            scanned.add(content.clone());
            return ScanResult.clean();
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private StubAntivirusScanner scanner;

    @Autowired
    private S3Client s3Client;

    private final AtomicInteger seq = new AtomicInteger(1);
    private final HttpClient http = HttpClient.newHttpClient();

    @Test
    void pendingPostPhotosAreScannedSanitizedModeratedDeletedAndExported() throws Exception {
        scanner.reset(StubAntivirusScanner.Mode.CLEAN);
        Account owner = registerAndOnboard("owner");
        Account other = registerAndOnboard("other");
        Account moderator = registerAccount("moderator");
        Account admin = registerAccount("admin");
        Account trusted = registerAndOnboard("trusted");
        jdbcTemplate.update("UPDATE app_users SET role = 'MODERATOR' WHERE id = ?::uuid", moderator.id());
        jdbcTemplate.update("UPDATE app_users SET role = 'ADMIN' WHERE id = ?::uuid", admin.id());

        String postId = createPost(owner, "Публикация с фотографиями: гуляем в парке у реки каждый вечер.");
        UUID postUuid = UUID.fromString(postId);
        byte[] jpegRaw = jpegWithSecrets();
        byte[] png = pngBytes();

        // Auth and validation: no token, foreign/missing post, empty/non-image/corrupt files.
        mockMvc.perform(multipart(HttpMethod.POST, "/api/v1/community/posts/" + postId + "/photos")
                        .file(new MockMultipartFile("file", "anonymous.jpg", "image/jpeg", jpegRaw)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("unauthenticated"));
        assertError(upload(other, postId, "other.jpg", "image/jpeg", jpegRaw), 404, "post_not_found");
        assertError(upload(owner, UUID.randomUUID().toString(), "missing.jpg", "image/jpeg", jpegRaw),
                404, "post_not_found");
        assertError(upload(owner, postId, "empty.jpg", "image/jpeg", new byte[0]), 400, "empty_file");
        assertError(upload(owner, postId, "doc.pdf", "application/pdf", "%PDF-1.4 test".getBytes(StandardCharsets.US_ASCII)),
                400, "unsupported_file_type");
        assertError(upload(owner, postId, "broken.jpg", "image/jpeg",
                        new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00}),
                400, "invalid_file");
        assertThat(count("SELECT count(*) FROM community_post_photos WHERE post_id = ?", postUuid)).isZero();

        // Clean JPEG with EXIF/GPS/comment/trailing secret: scanned raw, stripped before storage.
        MvcResult firstUpload = upload(owner, postId, "private-post-photo.jpg", "image/jpeg", jpegWithSecrets());
        assertThat(firstUpload.getResponse().getStatus()).isEqualTo(201);
        String firstText = firstUpload.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(firstText)
                .doesNotContain("storageKey", "storage_key", "private-post-photo", "POST_SECRET_GPS")
                .doesNotContain("ownerId", "postId");
        JsonNode photo1 = readJson(firstUpload);
        String photo1Id = photo1.get("id").asText();
        String photo1Url = photo1.get("downloadUrl").asText();
        assertThat(photo1.get("mimeType").asText()).isEqualTo("image/jpeg");
        assertThat(photo1.get("downloadUrlExpiresAt").asText()).isNotBlank();
        assertThat(scanner.scanned()).anySatisfy(bytes ->
                assertThat(new String(bytes, StandardCharsets.ISO_8859_1))
                        .contains("POST_SECRET_GPS", "POST_SECRET_COMMENT"));
        byte[] storedJpeg = fetch(photo1Url);
        assertThat(storedJpeg).startsWith((byte) 0xFF, (byte) 0xD8);
        assertThat(storedJpeg).hasSize((int) photo1.get("sizeBytes").asLong());
        String storedJpegText = new String(storedJpeg, StandardCharsets.ISO_8859_1);
        assertThat(storedJpegText)
                .doesNotContain("Exif", "POST_SECRET_GPS", "POST_SECRET_COMMENT", "POST_TRAILING_SECRET");
        Map<String, Object> row1 = jdbcTemplate.queryForMap(
                "SELECT post_id, owner_id, storage_key, mime_type, size_bytes, metadata_stripped, "
                        + "antivirus_checked_at FROM community_post_photos WHERE id = ?",
                UUID.fromString(photo1Id));
        assertThat(row1.get("post_id")).isEqualTo(postUuid);
        assertThat(row1.get("owner_id").toString()).isEqualTo(owner.id());
        assertThat(row1.get("storage_key")).asString().endsWith(".jpg").doesNotContain("private-post-photo");
        assertThat(row1.get("mime_type")).isEqualTo("image/jpeg");
        assertThat(row1.get("size_bytes")).isEqualTo((long) storedJpeg.length);
        assertThat(row1.get("metadata_stripped")).isEqualTo(true);
        assertThat(row1.get("antivirus_checked_at")).isNotNull();
        String photo1Key = (String) row1.get("storage_key");

        // Second photo: PNG, stored unchanged and listed after the JPEG.
        MvcResult secondUpload = upload(owner, postId, "second-photo.png", "image/png", png);
        assertThat(secondUpload.getResponse().getStatus()).isEqualTo(201);
        JsonNode photo2 = readJson(secondUpload);
        String photo2Id = photo2.get("id").asText();
        assertThat(photo2.get("mimeType").asText()).isEqualTo("image/png");
        assertThat(fetch(photo2.get("downloadUrl").asText())).isEqualTo(png);

        // Own list and moderation queue expose signed photos, never storage keys/emails.
        JsonNode mine = readJson(mockMvc.perform(get("/api/v1/community/posts/mine").header(AUTH, owner.bearer()))
                .andExpect(status().isOk())
                .andReturn());
        JsonNode minePost = findById(mine, postId);
        assertThat(minePost.get("photos").size()).isEqualTo(2);
        assertThat(minePost.get("photos").get(0).get("id").asText()).isEqualTo(photo1Id);
        assertThat(minePost.get("photos").get(0).get("mimeType").asText()).isEqualTo("image/jpeg");
        assertThat(minePost.get("photos").get(1).get("id").asText()).isEqualTo(photo2Id);
        assertThat(minePost.get("photos").get(1).get("mimeType").asText()).isEqualTo("image/png");

        MvcResult queueResult = mockMvc.perform(get("/api/v1/moderation/queue")
                        .param("type", "COMMUNITY_POST")
                        .header(AUTH, moderator.bearer()))
                .andExpect(status().isOk())
                .andReturn();
        String queueText = queueResult.getResponse().getContentAsString(StandardCharsets.UTF_8);
        JsonNode queueItem = findById(readJson(queueResult).get("items"), postId);
        assertThat(queueItem.path("communityPost").path("photos").size()).isEqualTo(2);
        assertThat(queueItem.path("communityPost").path("photos").get(0).path("id").asText()).isEqualTo(photo1Id);
        assertThat(queueItem.path("communityPost").path("photos").get(0).path("mimeType").asText())
                .isEqualTo("image/jpeg");
        assertThat(queueItem.path("communityPost").path("photos").get(1).path("mimeType").asText())
                .isEqualTo("image/png");
        assertThat(queueText)
                .doesNotContain("storageKey", "storage_key", owner.email(), "private-post-photo")
                .doesNotContain("POST_SECRET_GPS");
        assertThat(fetch(queueItem.path("communityPost").path("photos").get(0).path("downloadUrl").asText()))
                .isEqualTo(storedJpeg);

        // Pending post stays out of the public city feed.
        JsonNode pendingFeed = readJson(mockMvc.perform(get("/api/v1/community/posts")
                        .param("cityId", MOSCOW_CITY_ID))
                .andExpect(status().isOk())
                .andReturn());
        assertThat(findByIdOrNull(pendingFeed.get("items"), postId)).isNull();

        // Rejected posts also reject new photos; own list still shows the uploaded photo.
        String rejectedPostId = createPost(owner, "Публикация для отклонения: тестовый текст о прогулке с собакой.");
        assertThat(upload(owner, rejectedPostId, "rejected.png", "image/png", png).getResponse().getStatus())
                .isEqualTo(201);
        mockMvc.perform(post("/api/v1/moderation/community-posts/" + rejectedPostId + "/reject")
                        .header(AUTH, moderator.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("reason", "OFF_TOPIC", "comment", "Не по теме города."))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));
        assertError(upload(owner, rejectedPostId, "late.png", "image/png", png), 409, "post_photo_not_allowed");

        // Moderator approval publishes post + photos into the public feed with signed URLs.
        mockMvc.perform(post("/api/v1/moderation/community-posts/" + postId + "/approve")
                        .header(AUTH, moderator.bearer()))
                .andExpect(status().isOk());
        MvcResult feedResult = mockMvc.perform(get("/api/v1/community/posts")
                        .param("cityId", MOSCOW_CITY_ID))
                .andExpect(status().isOk())
                .andReturn();
        String feedText = feedResult.getResponse().getContentAsString(StandardCharsets.UTF_8);
        JsonNode feedPost = findById(readJson(feedResult).get("items"), postId);
        assertThat(feedPost).isNotNull();
        assertThat(feedPost.get("photos").size()).isEqualTo(2);
        assertThat(feedPost.get("photos").get(0).get("id").asText()).isEqualTo(photo1Id);
        assertThat(fetch(feedPost.get("photos").get(0).get("downloadUrl").asText())).isEqualTo(storedJpeg);
        assertThat(fetch(feedPost.get("photos").get(1).get("downloadUrl").asText())).isEqualTo(png);
        assertThat(feedText)
                .doesNotContain("storageKey", "storage_key", owner.email(), "private-post-photo", "authorId");

        // Once moderated, regular author cannot add more photos, but can remove own photo.
        assertError(upload(owner, postId, "late.png", "image/png", png), 409, "post_photo_not_allowed");
        assertThat(count("SELECT count(*) FROM community_post_photos WHERE post_id = ?", postUuid)).isEqualTo(2);
        assertError(deletePhoto(other, postId, photo1Id), 404, "post_not_found");
        assertError(deletePhoto(owner, postId, UUID.randomUUID().toString()), 404, "photo_not_found");
        mockMvc.perform(delete("/api/v1/community/posts/" + postId + "/photos/" + photo1Id)
                        .header(AUTH, owner.bearer()))
                .andExpect(status().isNoContent());
        assertThat(objectExists(photo1Key)).isFalse();
        assertThat(count("SELECT count(*) FROM community_post_photos WHERE post_id = ?", postUuid)).isEqualTo(1);
        assertError(deletePhoto(owner, postId, photo1Id), 404, "photo_not_found");
        JsonNode feedAfterDelete = readJson(mockMvc.perform(get("/api/v1/community/posts")
                        .param("cityId", MOSCOW_CITY_ID))
                .andExpect(status().isOk())
                .andReturn());
        JsonNode feedAfterDeletePost = findById(feedAfterDelete.get("items"), postId);
        assertThat(feedAfterDeletePost.get("photos").size()).isEqualTo(1);
        assertThat(feedAfterDeletePost.get("photos").get(0).get("id").asText()).isEqualTo(photo2Id);
        assertThat(feedAfterDeletePost.get("photos").get(0).get("mimeType").asText()).isEqualTo("image/png");

        // Export includes own post photos as short-lived links without storage keys or original names.
        MvcResult export = mockMvc.perform(get("/api/v1/me/export").header(AUTH, owner.bearer()))
                .andExpect(status().isOk())
                .andReturn();
        String exportText = export.getResponse().getContentAsString(StandardCharsets.UTF_8);
        JsonNode exportPhotos = readJson(export).get("communityPostPhotos");
        assertThat(exportPhotos.size()).isEqualTo(2);
        JsonNode exportedMain = null;
        for (JsonNode item : exportPhotos) {
            if (item.path("postId").asText().equals(postId)) {
                exportedMain = item;
            }
        }
        assertThat(exportedMain).isNotNull();
        assertThat(exportedMain.get("mimeType").asText()).isEqualTo("image/png");
        assertThat(exportedMain.get("metadataStripped").isBoolean()).isTrue();
        assertThat(fetch(exportedMain.get("downloadUrl").asText())).isEqualTo(png);
        assertThat(exportText).doesNotContain("storageKey", "storage_key", "community_post_photos", "second-photo");

        // Limit: 4 photos per post; removing one frees a slot for a replacement.
        String limitPostId = createPost(owner, "Лимит фотографий: проверяем максимум четыре снимка в публикации.");
        List<String> limitPhotoIds = new ArrayList<>();
        for (int index = 1; index <= 4; index++) {
            MvcResult uploaded = upload(owner, limitPostId, "limit-" + index + ".png", "image/png", png);
            assertThat(uploaded.getResponse().getStatus()).isEqualTo(201);
            limitPhotoIds.add(readJson(uploaded).get("id").asText());
        }
        assertError(upload(owner, limitPostId, "limit-5.png", "image/png", png), 409, "post_photo_limit_reached");
        assertThat(count("SELECT count(*) FROM community_post_photos WHERE post_id = ?",
                UUID.fromString(limitPostId))).isEqualTo(4);
        mockMvc.perform(delete("/api/v1/community/posts/" + limitPostId + "/photos/" + limitPhotoIds.get(0))
                        .header(AUTH, owner.bearer()))
                .andExpect(status().isNoContent());
        MvcResult replacement = upload(owner, limitPostId, "limit-replacement.png", "image/png", png);
        assertThat(replacement.getResponse().getStatus()).isEqualTo(201);
        assertThat(count("SELECT count(*) FROM community_post_photos WHERE post_id = ?",
                UUID.fromString(limitPostId))).isEqualTo(4);

        // Deleting a pending post with photos removes rows and private storage objects.
        String planPostId = createPost(owner, "Удаляемая публикация с фото: проверяем очистку файлов при удалении.");
        JsonNode planPhoto = readJson(upload(owner, planPostId, "plan.png", "image/png", png));
        CollectionKey planKey = new CollectionKey(jdbcTemplate.queryForObject(
                "SELECT storage_key FROM community_post_photos WHERE id = ?",
                String.class, UUID.fromString(planPhoto.get("id").asText())));
        assertThat(objectExists(planKey.key())).isTrue();
        mockMvc.perform(delete("/api/v1/community/posts/" + planPostId).header(AUTH, owner.bearer()))
                .andExpect(status().isNoContent());
        assertThat(count("SELECT count(*) FROM community_post_photos WHERE post_id = ?",
                UUID.fromString(planPostId))).isZero();
        assertThat(objectExists(planKey.key())).isFalse();

        // Trusted author publishes immediately and can attach/remove photos while still trusted.
        mockMvc.perform(patch("/api/v1/admin/users/" + trusted.id() + "/trust")
                        .header(AUTH, admin.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("trusted", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trustedPublisher").value(true));
        MvcResult trustedCreated = postJson("/api/v1/community/posts",
                Map.of("body", "Доверенный автор: публикация с фото сразу появляется в ленте города."),
                trusted.bearer());
        assertThat(trustedCreated.getResponse().getStatus()).isEqualTo(201);
        JsonNode trustedPost = readJson(trustedCreated);
        assertThat(trustedPost.get("status").asText()).isEqualTo("PUBLISHED");
        String trustedPostId = trustedPost.get("id").asText();
        MvcResult trustedUpload = upload(trusted, trustedPostId, "trusted.png", "image/png", png);
        assertThat(trustedUpload.getResponse().getStatus()).isEqualTo(201);
        JsonNode trustedPhoto = readJson(trustedUpload);
        String trustedPhotoId = trustedPhoto.get("id").asText();
        String trustedKey = jdbcTemplate.queryForObject(
                "SELECT storage_key FROM community_post_photos WHERE id = ?",
                String.class, UUID.fromString(trustedPhotoId));
        JsonNode trustedFeed = readJson(mockMvc.perform(get("/api/v1/community/posts")
                        .param("cityId", MOSCOW_CITY_ID))
                .andExpect(status().isOk())
                .andReturn());
        assertThat(findById(trustedFeed.get("items"), trustedPostId).get("photos").size()).isEqualTo(1);

        mockMvc.perform(patch("/api/v1/admin/users/" + trusted.id() + "/trust")
                        .header(AUTH, admin.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("trusted", false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trustedPublisher").value(false));
        assertError(upload(trusted, trustedPostId, "late-trusted.png", "image/png", png),
                409, "post_photo_not_allowed");
        mockMvc.perform(delete("/api/v1/community/posts/" + trustedPostId + "/photos/" + trustedPhotoId)
                        .header(AUTH, trusted.bearer()))
                .andExpect(status().isNoContent());
        assertThat(objectExists(trustedKey)).isFalse();
        JsonNode trustedFeedAfterDelete = readJson(mockMvc.perform(get("/api/v1/community/posts")
                        .param("cityId", MOSCOW_CITY_ID))
                .andExpect(status().isOk())
                .andReturn());
        assertThat(findById(trustedFeedAfterDelete.get("items"), trustedPostId).get("photos").size()).isZero();

        // Account erasure deletes all post photos, posts, rows and private storage objects.
        List<String> ownerKeys = jdbcTemplate.queryForList(
                "SELECT storage_key FROM community_post_photos WHERE owner_id = ?::uuid",
                String.class, owner.id());
        assertThat(ownerKeys).hasSize(6);
        mockMvc.perform(post("/api/v1/me/delete")
                        .header(AUTH, owner.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("password", PASSWORD, "confirmation", "УДАЛИТЬ"))))
                .andExpect(status().isNoContent());
        assertThat(count("SELECT count(*) FROM community_post_photos WHERE owner_id = ?::uuid", owner.id())).isZero();
        assertThat(count("SELECT count(*) FROM community_posts WHERE author_id = ?::uuid", owner.id())).isZero();
        for (String key : ownerKeys) {
            assertThat(objectExists(key)).as("storage key %s removed after erasure", key).isFalse();
        }
    }

    @Test
    void infectedCommunityPhotoIsQuarantinedListedAndDeletedWithPost() throws Exception {
        scanner.reset(StubAntivirusScanner.Mode.CLEAN);
        Account owner = registerAndOnboard("quarantine-owner");
        Account admin = registerAccount("quarantine-admin");
        jdbcTemplate.update("UPDATE app_users SET role = 'ADMIN' WHERE id = ?::uuid", admin.id());
        String postId = createPost(owner, "Публикация для проверки карантина: загружаем заражённый файл.");
        UUID postUuid = UUID.fromString(postId);

        // Scanner outage fails closed and stores nothing.
        scanner.setMode(StubAntivirusScanner.Mode.UNAVAILABLE);
        assertError(upload(owner, postId, "outage.jpg", "image/jpeg", jpegWithSecrets()),
                503, "file_scan_unavailable");
        assertThat(count("SELECT count(*) FROM community_post_photos WHERE post_id = ?", postUuid)).isZero();
        assertThat(count("SELECT count(*) FROM quarantined_files WHERE community_post_id = ?", postUuid)).isZero();

        // Infected upload is rejected, not saved as a photo, and quarantined privately.
        scanner.setMode(StubAntivirusScanner.Mode.INFECTED);
        MvcResult infected = upload(owner, postId, "infected-post.jpg", "image/jpeg", jpegWithSecrets());
        assertThat(infected.getResponse().getStatus()).isEqualTo(422);
        assertThat(readJson(infected).get("code").asText()).isEqualTo("file_infected");
        assertThat(infected.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("infected-post.jpg", "quarantine/", "Eicar", "POST_SECRET_GPS");
        assertThat(count("SELECT count(*) FROM community_post_photos WHERE post_id = ?", postUuid)).isZero();

        Map<String, Object> quarantineRow = jdbcTemplate.queryForMap(
                "SELECT id, owner_id, dog_id, lost_pet_report_id, community_post_id, storage_key, "
                        + "mime_type, status, signature FROM quarantined_files WHERE community_post_id = ?",
                postUuid);
        UUID quarantineId = (UUID) quarantineRow.get("id");
        String storageKey = (String) quarantineRow.get("storage_key");
        assertThat(quarantineRow.get("owner_id").toString()).isEqualTo(owner.id());
        assertThat(quarantineRow.get("dog_id")).isNull();
        assertThat(quarantineRow.get("lost_pet_report_id")).isNull();
        assertThat(quarantineRow.get("community_post_id")).isEqualTo(postUuid);
        assertThat(storageKey).startsWith("quarantine/");
        assertThat(quarantineRow.get("mime_type")).isEqualTo("image/jpeg");
        assertThat(quarantineRow.get("status")).isEqualTo("QUARANTINED");
        assertThat(quarantineRow.get("signature")).isEqualTo("Eicar-Test-Signature");
        assertThat(objectExists(storageKey)).isTrue();

        // Admin quarantine list identifies the post target without keys, URLs or filenames.
        MvcResult adminList = mockMvc.perform(get("/api/v1/admin/quarantine")
                        .param("status", "QUARANTINED")
                        .header(AUTH, admin.bearer()))
                .andExpect(status().isOk())
                .andReturn();
        String adminText = adminList.getResponse().getContentAsString(StandardCharsets.UTF_8);
        JsonNode item = findById(readJson(adminList).get("items"), quarantineId.toString());
        assertThat(item.get("communityPostId").asText()).isEqualTo(postId);
        assertThat(item.get("lostPetReportId").isNull()).isTrue();
        assertThat(item.get("dogId").isNull()).isTrue();
        assertThat(adminText)
                .contains("Eicar-Test-Signature")
                .doesNotContain("storageKey", "quarantine/", "infected-post.jpg");
        mockMvc.perform(get("/api/v1/admin/quarantine").header(AUTH, owner.bearer()))
                .andExpect(status().isForbidden());

        // The infected upload does not block a subsequent clean photo.
        scanner.setMode(StubAntivirusScanner.Mode.CLEAN);
        MvcResult clean = upload(owner, postId, "clean.png", "image/png", pngBytes());
        assertThat(clean.getResponse().getStatus()).isEqualTo(201);
        mockMvc.perform(post("/api/v1/admin/quarantine/" + quarantineId + "/purge").header(AUTH, admin.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PURGED"))
                .andExpect(jsonPath("$.purgedAt").isNotEmpty());
        assertThat(objectExists(storageKey)).isFalse();

        // A second infected upload is cleaned up (row + private object) when the post is deleted.
        scanner.setMode(StubAntivirusScanner.Mode.INFECTED);
        MvcResult infectedAgain = upload(owner, postId, "infected-again.jpg", "image/jpeg", jpegWithSecrets());
        assertThat(infectedAgain.getResponse().getStatus()).isEqualTo(422);
        Map<String, Object> secondRow = jdbcTemplate.queryForMap(
                "SELECT id, storage_key FROM quarantined_files WHERE community_post_id = ? AND status = 'QUARANTINED'",
                postUuid);
        UUID secondQuarantineId = (UUID) secondRow.get("id");
        String secondKey = (String) secondRow.get("storage_key");
        assertThat(objectExists(secondKey)).isTrue();
        mockMvc.perform(delete("/api/v1/community/posts/" + postId).header(AUTH, owner.bearer()))
                .andExpect(status().isNoContent());
        assertThat(count("SELECT count(*) FROM quarantined_files WHERE id = ?", secondQuarantineId)).isZero();
        assertThat(count("SELECT count(*) FROM community_post_photos WHERE post_id = ?", postUuid)).isZero();
        assertThat(objectExists(secondKey)).isFalse();
    }

    private record Account(String id, String email, String bearer) {
    }

    private record CollectionKey(String key) {
    }

    private Account registerAccount(String prefix) throws Exception {
        String email = "p28-" + prefix + "-" + seq.getAndIncrement() + "@example.com";
        String token = AuthTestSupport.registerVerified(mockMvc, objectMapper, jdbcTemplate, email);
        String id = jdbcTemplate.queryForObject(
                "SELECT id::text FROM app_users WHERE email = ?", String.class, email);
        return new Account(id, email, "Bearer " + token);
    }

    private Account registerAndOnboard(String prefix) throws Exception {
        Account account = registerAccount(prefix);
        mockMvc.perform(patch("/api/v1/me/onboarding")
                        .header(AUTH, account.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("cityId", MOSCOW_CITY_ID, "locale", "ru"))))
                .andExpect(status().isOk());
        return account;
    }

    private String createPost(Account author, String body) throws Exception {
        MvcResult result = postJson("/api/v1/community/posts", Map.of("body", body), author.bearer());
        assertThat(result.getResponse().getStatus()).isEqualTo(201);
        JsonNode node = readJson(result);
        assertThat(node.get("status").asText()).isEqualTo("NEEDS_REVIEW");
        assertThat(node.get("photos").size()).isZero();
        return node.get("id").asText();
    }

    private MvcResult upload(Account author, String postId, String filename, String mimeType, byte[] bytes)
            throws Exception {
        return mockMvc.perform(multipart(HttpMethod.POST,
                        "/api/v1/community/posts/" + postId + "/photos")
                        .file(new MockMultipartFile("file", filename, mimeType, bytes))
                        .header(AUTH, author.bearer()))
                .andReturn();
    }

    private MvcResult deletePhoto(Account caller, String postId, String photoId) throws Exception {
        return mockMvc.perform(delete("/api/v1/community/posts/" + postId + "/photos/" + photoId)
                        .header(AUTH, caller.bearer()))
                .andReturn();
    }

    private MvcResult postJson(String path, Object body, String bearer) throws Exception {
        return mockMvc.perform(post(path)
                        .header(AUTH, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body)))
                .andReturn();
    }

    private void assertError(MvcResult result, int status, String code) throws Exception {
        assertThat(result.getResponse().getStatus()).isEqualTo(status);
        assertThat(readJson(result).get("code").asText()).isEqualTo(code);
    }

    private byte[] fetch(String url) throws Exception {
        Exception lastFailure = null;
        for (int attempt = 1; attempt <= 5; attempt++) {
            try {
                HttpResponse<byte[]> response = http.send(
                        HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(10)).GET().build(),
                        HttpResponse.BodyHandlers.ofByteArray());
                if (response.statusCode() == 200) {
                    return response.body();
                }
                lastFailure = new IllegalStateException("Presigned object GET returned " + response.statusCode());
            } catch (Exception exception) {
                lastFailure = exception;
            }
            Thread.sleep(150L * attempt);
        }
        throw lastFailure == null ? new IllegalStateException("Presigned object GET failed") : lastFailure;
    }

    private boolean objectExists(String storageKey) {
        try {
            s3Client.headObject(builder -> builder.bucket(BUCKET).key(storageKey));
            return true;
        } catch (S3Exception exception) {
            if (exception.statusCode() == 404) {
                return false;
            }
            throw exception;
        }
    }

    private long count(String sql, Object... args) {
        Long value = jdbcTemplate.queryForObject(sql, Long.class, args);
        return value == null ? 0 : value;
    }

    private JsonNode readJson(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private JsonNode findById(JsonNode items, String id) {
        JsonNode item = findByIdOrNull(items, id);
        if (item == null) {
            throw new AssertionError("Item not found: " + id);
        }
        return item;
    }

    private JsonNode findByIdOrNull(JsonNode items, String id) {
        for (JsonNode item : items) {
            if (id.equals(item.path("id").asText())) {
                return item;
            }
        }
        return null;
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    private static byte[] segment(int marker, byte[] payload) {
        byte[] out = new byte[4 + payload.length];
        out[0] = (byte) 0xFF;
        out[1] = (byte) marker;
        out[2] = (byte) ((payload.length + 2) >> 8);
        out[3] = (byte) (payload.length + 2);
        System.arraycopy(payload, 0, out, 4, payload.length);
        return out;
    }

    private static byte[] concat(byte[]... parts) {
        int length = 0;
        for (byte[] part : parts) {
            length += part.length;
        }
        byte[] result = new byte[length];
        int offset = 0;
        for (byte[] part : parts) {
            System.arraycopy(part, 0, result, offset, part.length);
            offset += part.length;
        }
        return result;
    }

    private static byte[] jpegWithSecrets() {
        byte[] app0 = segment(0xE0, new byte[]{
                'J', 'F', 'I', 'F', 0x00, 0x01, 0x01, 0x00, 0x00, 0x01, 0x00, 0x01, 0x00, 0x00
        });
        byte[] app1 = segment(0xE1, concat(
                "Exif\0\0".getBytes(StandardCharsets.ISO_8859_1),
                "POST_SECRET_GPS".getBytes(StandardCharsets.ISO_8859_1)
        ));
        byte[] comment = segment(0xFE, "POST_SECRET_COMMENT".getBytes(StandardCharsets.ISO_8859_1));
        return concat(
                new byte[]{(byte) 0xFF, (byte) 0xD8},
                app0,
                app1,
                comment,
                new byte[]{(byte) 0xFF, (byte) 0xDA, 0x00, 0x08, 0x01, 0x01, 0x00, 0x00, 0x3F, 0x00},
                new byte[]{0x00, 0x11, 0x22, 0x33},
                new byte[]{(byte) 0xFF, (byte) 0xD9},
                "POST_TRAILING_SECRET".getBytes(StandardCharsets.ISO_8859_1)
        );
    }

    private static byte[] pngBytes() {
        return Base64.getDecoder().decode(
                "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII="
        );
    }
}
