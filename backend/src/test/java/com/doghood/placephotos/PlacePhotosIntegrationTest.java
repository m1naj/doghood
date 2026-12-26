package com.doghood.placephotos;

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
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest(properties = {
        "doghood.notifications.scheduling-enabled=false",
        "doghood.rate-limit.enabled=false",
        "doghood.places.demo-fixtures-enabled=false",
        "doghood.files.antivirus.quarantine-enabled=true"
})
@AutoConfigureMockMvc
@Testcontainers
@Import(PlacePhotosIntegrationTest.ScannerConfig.class)
class PlacePhotosIntegrationTest {

    private static final String AUTH = "Authorization";
    private static final String MOSCOW_CITY_ID = "11111111-1111-4111-8111-111111111111";
    private static final String BUCKET = "doghood-test-private";
    private static final String PASSWORD = "Sup3rSecret!";
    private static final String PNG_BASE64 =
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=";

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
        enum Mode { CLEAN, INFECTED, UNAVAILABLE }

        private volatile Mode mode = Mode.CLEAN;

        void reset(Mode next) {
            this.mode = next;
        }

        @Override
        public ScanResult scan(byte[] content) {
            if (mode == Mode.UNAVAILABLE) {
                throw new AntivirusUnavailableException();
            }
            if (mode == Mode.INFECTED) {
                return ScanResult.infected("Eicar-Test-Signature");
            }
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
    void placePhotosAreModeratedFilteredStrippedLimitedAppealedDeletedAndExported() throws Exception {
        scanner.reset(StubAntivirusScanner.Mode.CLEAN);
        Account moderator = register("moderator");
        Account admin = register("admin");
        jdbcTemplate.update("UPDATE app_users SET role = 'MODERATOR' WHERE id = ?::uuid", moderator.id());
        jdbcTemplate.update("UPDATE app_users SET role = 'ADMIN' WHERE id = ?::uuid", admin.id());
        Account author = registerAndOnboard("author");
        Account other = registerAndOnboard("other");
        Account placeOwner = registerAndOnboard("place-owner");

        String placeId = createPublishedPlace(placeOwner, moderator, "Парк фото-проверки");
        String secondPlaceId = createPublishedPlace(placeOwner, moderator, "Сквер фото-проверки");

        byte[] png = pngBytes();
        byte[] jpegRaw = jpegWithSecrets("P203_SECRET_GPS");

        // Upload guards and validation.
        expectError(upload(null, placeId, jpegRaw, "anon.jpg", "image/jpeg"), 401, "unauthenticated");
        expectError(upload(author, UUID.randomUUID().toString(), jpegRaw, "missing.jpg", "image/jpeg"),
                404, "place_not_found");
        expectError(upload(author, placeId, "%PDF-1.4 test".getBytes(StandardCharsets.US_ASCII), "doc.pdf", "application/pdf"),
                400, "unsupported_file_type");
        expectError(upload(author, placeId, new byte[0], "empty.jpg", "image/jpeg"), 400, "empty_file");
        expectError(upload(author, placeId, new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00}, "broken.jpg", "image/jpeg"),
                400, "invalid_file");
        assertThat(count("SELECT count(*) FROM place_photos WHERE place_id = ?", UUID.fromString(placeId))).isZero();

        // First clean JPEG: stripped, private, signed URL, pending moderation.
        MvcResult firstUpload = upload(author, placeId, jpegRaw, "private-place-photo.jpg", "image/jpeg");
        assertThat(firstUpload.getResponse().getStatus()).isEqualTo(201);
        JsonNode first = readJson(firstUpload);
        assertThat(first.get("moderationStatus").asText()).isEqualTo("NEEDS_REVIEW");
        assertThat(first.get("mimeType").asText()).isEqualTo("image/jpeg");
        assertThat(first.get("downloadUrl").asText()).isNotBlank();
        assertThat(firstUpload.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("storageKey", "storage_key", "private-place-photo", "P203_SECRET", "ownerId");
        String firstId = first.get("id").asText();
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT author_id, storage_key, metadata_stripped, (antivirus_checked_at IS NOT NULL) AS scanned FROM place_photos WHERE id = ?::uuid",
                firstId);
        assertThat(row.get("author_id").toString()).isEqualTo(author.id());
        String firstKey = (String) row.get("storage_key");
        assertThat(firstKey).matches("^[0-9a-f-]{36}\\.jpg$");
        assertThat(row.get("metadata_stripped")).isEqualTo(true);
        assertThat(row.get("scanned")).isEqualTo(true);
        assertThat(objectExists(firstKey)).isTrue();
        byte[] firstDownload = fetch(first.get("downloadUrl").asText());
        String firstText = new String(firstDownload, StandardCharsets.ISO_8859_1);
        assertThat(firstDownload[0]).isEqualTo((byte) 0xFF);
        assertThat(firstDownload[1]).isEqualTo((byte) 0xD8);
        assertThat(firstText).doesNotContain("Exif", "P203_SECRET_GPS", "P203_SECRET_COMMENT", "P203_SECRET_TRAILING");
        assertThat(firstDownload.length).isEqualTo(first.get("sizeBytes").asLong());

        MvcResult secondUpload = upload(author, placeId, png, "second-place.png", "image/png");
        assertThat(secondUpload.getResponse().getStatus()).isEqualTo(201);
        JsonNode second = readJson(secondUpload);
        String secondId = second.get("id").asText();
        String secondKey = jdbcTemplate.queryForObject(
                "SELECT storage_key FROM place_photos WHERE id = ?::uuid", String.class, secondId);
        assertThat(secondKey).endsWith(".png");
        assertThat(fetch(second.get("downloadUrl").asText())).isEqualTo(png);

        // Pending photos are hidden publicly, shown to author and moderation queue.
        assertThat(publicPhotos(placeId).get("total").asLong()).isZero();
        JsonNode mine = readJson(getJson("/api/v1/places/" + placeId + "/photos/mine", author));
        assertThat(mine.size()).isEqualTo(2);
        assertThat(mine.get(0).get("moderationStatus").asText()).isEqualTo("NEEDS_REVIEW");
        JsonNode queue = readJson(getJson("/api/v1/moderation/queue?type=PLACE_PHOTO", moderator));
        JsonNode queueItem = findById(queue.get("items"), firstId);
        assertThat(queueItem.get("placePhoto").get("placeId").asText()).isEqualTo(placeId);
        assertThat(queueItem.get("placePhoto").get("placeName").asText()).isEqualTo("Парк фото-проверки");
        assertThat(queueItem.get("placePhoto").get("photo").get("id").asText()).isEqualTo(firstId);
        assertThat(queueItem.get("placePhoto").get("photo").get("downloadUrl").asText()).isNotBlank();
        assertThat(queue.get("items").toString()).doesNotContain("private-place-photo", "P203_SECRET", author.email());

        // Approve: becomes public. Reject + appeal + overturn on the second place.
        assertThat(postJson("/api/v1/moderation/place-photos/" + firstId + "/approve", null, moderator)
                .getResponse().getStatus()).isEqualTo(200);
        JsonNode publicOne = publicPhotos(placeId);
        assertThat(publicOne.get("total").asLong()).isEqualTo(1);
        assertThat(publicOne.get("items").get(0).get("id").asText()).isEqualTo(firstId);
        assertThat(fetch(publicOne.get("items").get(0).get("downloadUrl").asText())).isEqualTo(firstDownload);
        assertThat(publicOne.toString()).doesNotContain("storageKey", author.email(), author.id(), "authorId");

        MvcResult rejectPhoto = upload(other, secondPlaceId, png, "rejected-place.png", "image/png");
        assertThat(rejectPhoto.getResponse().getStatus()).isEqualTo(201);
        String rejectedId = readJson(rejectPhoto).get("id").asText();
        MvcResult rejected = postJson("/api/v1/moderation/place-photos/" + rejectedId + "/reject",
                Map.of("reason", "SPAM", "comment", "Фото не по теме места."), moderator);
        assertThat(rejected.getResponse().getStatus()).isEqualTo(200);
        assertThat(publicPhotos(secondPlaceId).get("total").asLong()).isZero();
        JsonNode otherMine = readJson(getJson("/api/v1/places/" + secondPlaceId + "/photos/mine", other));
        assertThat(otherMine.get(0).get("moderationStatus").asText()).isEqualTo("REJECTED");
        assertThat(otherMine.get(0).get("rejectionReason").asText()).isEqualTo("SPAM");
        assertThat(otherMine.get(0).get("rejectionComment").asText()).isEqualTo("Фото не по теме места.");
        MvcResult appeal = postJson("/api/v1/appeals",
                Map.of("targetType", "PLACE_PHOTO", "targetId", rejectedId, "text", "Фото сделано у входа в сквер, прошу пересмотреть."), other);
        assertThat(appeal.getResponse().getStatus()).isEqualTo(201);
        String appealId = readJson(appeal).get("id").asText();
        JsonNode adminAppeals = readJson(getJson("/api/v1/admin/appeals", admin));
        JsonNode adminAppeal = findById(adminAppeals.get("items"), appealId);
        assertThat(adminAppeal.get("targetType").asText()).isEqualTo("PLACE_PHOTO");
        assertThat(adminAppeal.get("targetTitle").asText()).isEqualTo("Фото места");
        assertThat(adminAppeal.get("targetPreview").asText()).contains("Сквер фото-проверки");
        MvcResult overturn = postJson("/api/v1/admin/appeals/" + appealId + "/overturn",
                Map.of("note", "Проверено администратором."), admin);
        assertThat(overturn.getResponse().getStatus()).isEqualTo(200);
        assertThat(publicPhotos(secondPlaceId).get("total").asLong()).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT moderation_status FROM place_photos WHERE id = ?::uuid", String.class, rejectedId))
                .isEqualTo("PUBLISHED");

        // Per-place active limit (6) and slot reuse after delete.
        for (int index = 0; index < 4; index++) {
            assertThat(upload(author, placeId, png, "extra-" + index + ".png", "image/png").getResponse().getStatus())
                    .isEqualTo(201);
        }
        assertThat(publicPhotos(placeId).get("total").asLong()).isEqualTo(1);
        expectError(upload(author, placeId, png, "extra-over.png", "image/png"), 409, "place_photo_limit_reached");

        // Delete a pending photo to free a slot, then approve a replacement.
        assertThat(deletePhoto(author, placeId, secondId).getResponse().getStatus()).isEqualTo(204);
        assertThat(objectExists(secondKey)).isFalse();
        MvcResult thirdUpload = upload(author, placeId, png, "third-place.png", "image/png");
        assertThat(thirdUpload.getResponse().getStatus()).isEqualTo(201);
        String thirdId = readJson(thirdUpload).get("id").asText();
        assertThat(postJson("/api/v1/moderation/place-photos/" + thirdId + "/approve", null, moderator)
                .getResponse().getStatus()).isEqualTo(200);
        assertThat(publicPhotos(placeId).get("total").asLong()).isEqualTo(2);
        assertThat(postJson("/api/v1/moderation/place-photos/" + thirdId + "/approve", null, moderator)
                .getResponse().getStatus()).isEqualTo(409);

        // Author delete removes row and private object; foreign delete is hidden.
        assertError(deletePhoto(other, placeId, firstId), 404, "place_photo_not_found");
        assertThat(deletePhoto(author, placeId, firstId).getResponse().getStatus()).isEqualTo(204);
        assertThat(objectExists(firstKey)).isFalse();
        assertThat(count("SELECT count(*) FROM place_photos WHERE id = ?::uuid", firstId)).isZero();
        assertError(deletePhoto(author, placeId, firstId), 404, "place_photo_not_found");
        MvcResult replacement = upload(author, placeId, png, "replacement-place.png", "image/png");
        assertThat(replacement.getResponse().getStatus()).isEqualTo(201);
        assertThat(readJson(replacement).get("moderationStatus").asText()).isEqualTo("NEEDS_REVIEW");
        assertThat(publicPhotos(placeId).get("total").asLong()).isEqualTo(1);

        // Export includes own place photos for any status, without keys/filenames.
        MvcResult export = getJson("/api/v1/me/export", author);
        JsonNode exported = readJson(export).get("placePhotos");
        assertThat(exported.size()).isEqualTo(6);
        assertThat(exported.get(0).get("placeId").asText()).isEqualTo(placeId);
        assertThat(exported.get(0).get("mimeType").asText()).isIn("image/jpeg", "image/png");
        assertThat(exported.get(0).get("downloadUrl").asText()).isNotBlank();
        assertThat(export.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("storageKey", "storage_key", "private-place-photo", "P203_SECRET");

        // Erasing uploader removes own photo rows + private objects.
        String otherKey = jdbcTemplate.queryForObject(
                "SELECT storage_key FROM place_photos WHERE id = ?::uuid", String.class, rejectedId);
        assertThat(postJson("/api/v1/me/delete",
                Map.of("password", PASSWORD, "confirmation", "УДАЛИТЬ"), other).getResponse().getStatus())
                .isEqualTo(204);
        assertThat(count("SELECT count(*) FROM place_photos WHERE author_id = ?::uuid", other.id())).isZero();
        assertThat(objectExists(otherKey)).isFalse();
        assertThat(publicPhotos(secondPlaceId).get("total").asLong()).isZero();

        // Audit action codes are written for all moderation/appeal decisions.
        List<String> actions = jdbcTemplate.queryForList(
                "SELECT action FROM moderation_actions WHERE target_type = 'PLACE_PHOTO'", String.class);
        assertThat(actions).contains("PLACE_PHOTO_PUBLISHED", "PLACE_PHOTO_REJECTED", "PLACE_PHOTO_APPEAL_OVERTURNED");
    }

    @Test
    void infectedPlacePhotoIsQuarantinedAndPlaceEraseCascadesPhotosQuarantineAndObjects() throws Exception {
        scanner.reset(StubAntivirusScanner.Mode.CLEAN);
        Account admin = register("q-admin");
        Account moderator = register("q-moderator");
        jdbcTemplate.update("UPDATE app_users SET role = 'ADMIN' WHERE id = ?::uuid", admin.id());
        jdbcTemplate.update("UPDATE app_users SET role = 'MODERATOR' WHERE id = ?::uuid", moderator.id());
        Account uploader = registerAndOnboard("q-uploader");
        Account placeOwner = registerAndOnboard("q-place-owner");
        String placeId = createPublishedPlace(placeOwner, moderator, "Парк карантина фото");
        byte[] png = pngBytes();

        // Scanner outage fails closed without rows.
        scanner.reset(StubAntivirusScanner.Mode.UNAVAILABLE);
        expectError(upload(uploader, placeId, png, "outage.png", "image/png"), 503, "file_scan_unavailable");
        assertThat(count("SELECT count(*) FROM place_photos WHERE place_id = ?::uuid", placeId)).isZero();
        assertThat(count("SELECT count(*) FROM quarantined_files WHERE place_id = ?::uuid", placeId)).isZero();

        // Infected upload is quarantined against the place with no photo row.
        scanner.reset(StubAntivirusScanner.Mode.INFECTED);
        byte[] infectedPng = concat(png, new byte[]{1, 2, 3});
        MvcResult infected = upload(uploader, placeId, infectedPng, "infected-place.png", "image/png");
        expectError(infected, 422, "file_infected");
        assertThat(infected.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("infected-place.png", "quarantine/", "Eicar", "P203_INFECT");
        assertThat(count("SELECT count(*) FROM place_photos WHERE place_id = ?::uuid", placeId)).isZero();
        Map<String, Object> q = jdbcTemplate.queryForMap("""
                SELECT id, owner_id, place_id, storage_key, mime_type, status, signature,
                       (dog_id IS NULL) AS no_dog, (lost_pet_report_id IS NULL) AS no_report,
                       (community_post_id IS NULL) AS no_post, (avatar_user_id IS NULL) AS no_avatar,
                       (community_comment_id IS NULL) AS no_comment
                FROM quarantined_files WHERE place_id = ?::uuid
                """, placeId);
        UUID quarantineId = (UUID) q.get("id");
        String quarantineKey = (String) q.get("storage_key");
        assertThat(q.get("owner_id").toString()).isEqualTo(uploader.id());
        assertThat(q.get("place_id").toString()).isEqualTo(placeId);
        assertThat(quarantineKey).matches("^quarantine/[0-9a-f-]{36}\\.png$");
        assertThat(q.get("mime_type")).isEqualTo("image/png");
        assertThat(q.get("status")).isEqualTo("QUARANTINED");
        assertThat(q.get("signature")).isEqualTo("Eicar-Test-Signature");
        assertThat(q.get("no_dog")).isEqualTo(true);
        assertThat(q.get("no_report")).isEqualTo(true);
        assertThat(q.get("no_post")).isEqualTo(true);
        assertThat(q.get("no_avatar")).isEqualTo(true);
        assertThat(q.get("no_comment")).isEqualTo(true);
        assertThat(objectExists(quarantineKey)).isTrue();

        MvcResult adminList = getJson("/api/v1/admin/quarantine?status=QUARANTINED", admin);
        JsonNode adminItem = findById(readJson(adminList).get("items"), quarantineId.toString());
        assertThat(adminItem.get("placeId").asText()).isEqualTo(placeId);
        assertThat(adminItem.get("communityCommentId").isNull()).isTrue();
        assertThat(adminList.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("storageKey", "storage_key", "quarantine/", "infected-place.png");
        assertThat(postJson("/api/v1/admin/quarantine/" + quarantineId + "/purge", null, admin)
                .getResponse().getStatus()).isEqualTo(200);
        assertThat(objectExists(quarantineKey)).isFalse();

        // Clean upload + second quarantine; erasing the place's suggested owner (no reviews)
        // cascades place photos and quarantine rows and removes both private objects.
        scanner.reset(StubAntivirusScanner.Mode.CLEAN);
        MvcResult clean = upload(uploader, placeId, png, "clean-place.png", "image/png");
        assertThat(clean.getResponse().getStatus()).isEqualTo(201);
        String cleanKey = jdbcTemplate.queryForObject(
                "SELECT storage_key FROM place_photos WHERE id = ?::uuid", String.class,
                UUID.fromString(readJson(clean).get("id").asText()));
        scanner.reset(StubAntivirusScanner.Mode.INFECTED);
        expectError(upload(uploader, placeId, infectedPng, "infected-again.png", "image/png"), 422, "file_infected");
        String q2Key = jdbcTemplate.queryForObject(
                "SELECT storage_key FROM quarantined_files WHERE place_id = ?::uuid AND status = 'QUARANTINED'",
                String.class, placeId);
        assertThat(objectExists(cleanKey)).isTrue();
        assertThat(objectExists(q2Key)).isTrue();
        assertThat(postJson("/api/v1/me/delete",
                Map.of("password", PASSWORD, "confirmation", "УДАЛИТЬ"), placeOwner).getResponse().getStatus())
                .isEqualTo(204);
        assertThat(count("SELECT count(*) FROM places WHERE id = ?::uuid", placeId)).isZero();
        assertThat(count("SELECT count(*) FROM place_photos WHERE place_id = ?::uuid", placeId)).isZero();
        assertThat(count("SELECT count(*) FROM quarantined_files WHERE place_id = ?::uuid", placeId)).isZero();
        assertThat(objectExists(cleanKey)).isFalse();
        assertThat(objectExists(q2Key)).isFalse();
    }

    // --- helpers ---

    private record Account(String id, String email, String bearer) {
    }

    private Account register(String prefix) throws Exception {
        String email = "p213-" + prefix + "-" + seq.getAndIncrement() + "@example.com";
        String token = AuthTestSupport.registerVerified(mockMvc, objectMapper, jdbcTemplate, email);
        String id = jdbcTemplate.queryForObject("SELECT id::text FROM app_users WHERE email = ?", String.class, email);
        return new Account(id, email, "Bearer " + token);
    }

    private Account registerAndOnboard(String prefix) throws Exception {
        Account account = register(prefix);
        MvcResult result = mockMvc.perform(patch("/api/v1/me/onboarding")
                        .header(AUTH, account.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("cityId", MOSCOW_CITY_ID, "locale", "ru"))))
                .andReturn();
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        return account;
    }

    private String createPublishedPlace(Account author, Account moderator, String name) throws Exception {
        MvcResult suggestion = postJson("/api/v1/places/suggestions", Map.of(
                "name", name,
                "categorySlug", "park",
                "address", "ул. Фото-Проверочная, 13",
                "lat", 55.751,
                "lon", 37.618,
                "description", "Синтетическое место для проверки фото мест."
        ), author);
        assertThat(suggestion.getResponse().getStatus()).isEqualTo(201);
        JsonNode body = readJson(suggestion);
        MvcResult approved = postJson(
                "/api/v1/moderation/place-suggestions/" + body.get("id").asText() + "/approve", null, moderator);
        assertThat(approved.getResponse().getStatus()).isEqualTo(200);
        return body.get("placeId").asText();
    }

    private JsonNode publicPhotos(String placeId) throws Exception {
        return readJson(mockMvc.perform(get("/api/v1/places/" + placeId + "/photos")).andReturn());
    }

    private MvcResult upload(Account account, String placeId, byte[] bytes, String filename, String mime)
            throws Exception {
        var builder = multipart(HttpMethod.POST, "/api/v1/places/" + placeId + "/photos")
                .file(new MockMultipartFile("file", filename, mime, bytes));
        if (account != null) {
            builder.header(AUTH, account.bearer());
        }
        return mockMvc.perform(builder).andReturn();
    }

    private MvcResult deletePhoto(Account account, String placeId, String photoId) throws Exception {
        return mockMvc.perform(delete("/api/v1/places/" + placeId + "/photos/" + photoId)
                        .header(AUTH, account.bearer()))
                .andReturn();
    }

    private MvcResult getJson(String path, Account account) throws Exception {
        return mockMvc.perform(get(path).header(AUTH, account.bearer())).andReturn();
    }

    private MvcResult postJson(String path, Object body, Account account) throws Exception {
        var request = post(path).header(AUTH, account.bearer());
        if (body != null) {
            request = request.contentType(MediaType.APPLICATION_JSON).content(json(body));
        }
        return mockMvc.perform(request).andReturn();
    }

    private void expectError(MvcResult result, int status, String code) throws Exception {
        assertThat(result.getResponse().getStatus())
                .as(result.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .isEqualTo(status);
        assertThat(readJson(result).get("code").asText()).isEqualTo(code);
    }

    private void assertError(MvcResult result, int status, String code) throws Exception {
        expectError(result, status, code);
    }

    private JsonNode readJson(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    private JsonNode findById(JsonNode items, String id) {
        for (JsonNode item : items) {
            if (id.equals(item.path("id").asText())) {
                return item;
            }
        }
        throw new AssertionError("Item not found: " + id);
    }

    private long count(String sql, Object... args) {
        Long value = jdbcTemplate.queryForObject(sql, Long.class, args);
        return value == null ? 0 : value;
    }

    private byte[] pngBytes() {
        return Base64.getDecoder().decode(PNG_BASE64);
    }

    private byte[] fetch(String url) throws Exception {
        Exception last = null;
        for (int attempt = 1; attempt <= 5; attempt++) {
            try {
                HttpResponse<byte[]> response = http.send(
                        HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(10)).GET().build(),
                        HttpResponse.BodyHandlers.ofByteArray());
                if (response.statusCode() == 200) {
                    return response.body();
                }
                last = new IllegalStateException("Presigned GET returned " + response.statusCode());
            } catch (Exception exception) {
                last = exception;
            }
            Thread.sleep(150L * attempt);
        }
        throw last == null ? new IllegalStateException("Presigned GET failed") : last;
    }

    private boolean objectExists(String key) {
        try {
            s3Client.headObject(builder -> builder.bucket(BUCKET).key(key));
            return true;
        } catch (S3Exception exception) {
            if (exception.statusCode() == 404) {
                return false;
            }
            throw exception;
        }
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

    private static byte[] jpegWithSecrets(String marker) {
        byte[] app0 = segment(0xE0, new byte[]{
                'J', 'F', 'I', 'F', 0x00, 0x01, 0x01, 0x00, 0x00, 0x01, 0x00, 0x01, 0x00, 0x00
        });
        byte[] app1 = segment(0xE1, concat(
                "Exif\0\0".getBytes(StandardCharsets.ISO_8859_1),
                marker.getBytes(StandardCharsets.ISO_8859_1)
        ));
        byte[] comment = segment(0xFE, "P203_SECRET_COMMENT".getBytes(StandardCharsets.ISO_8859_1));
        return concat(
                new byte[]{(byte) 0xFF, (byte) 0xD8},
                app0,
                app1,
                comment,
                new byte[]{(byte) 0xFF, (byte) 0xDA, 0x00, 0x08, 0x01, 0x01, 0x00, 0x00, 0x3F, 0x00},
                new byte[]{0x00, 0x11, 0x22, 0x33},
                new byte[]{(byte) 0xFF, (byte) 0xD9},
                "P203_SECRET_TRAILING".getBytes(StandardCharsets.ISO_8859_1)
        );
    }
}
