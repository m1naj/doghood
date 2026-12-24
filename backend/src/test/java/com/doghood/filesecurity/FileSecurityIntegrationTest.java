package com.doghood.filesecurity;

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
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.S3Exception;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.zip.CRC32;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "doghood.notifications.scheduling-enabled=false",
        "doghood.rate-limit.enabled=false"
})
@AutoConfigureMockMvc
@Testcontainers
@Import(FileSecurityIntegrationTest.ScannerConfig.class)
class FileSecurityIntegrationTest {

    private static final String AUTH = "Authorization";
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
        private final List<byte[]> scanned = new CopyOnWriteArrayList<>();

        void reset(Mode nextMode) {
            this.mode = nextMode;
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
    private S3Client s3Client;

    @Autowired
    private StubAntivirusScanner scanner;

    private final HttpClient http = HttpClient.newHttpClient();

    @Test
    void cleanUploadsAreScannedSanitizedAndStoredPrivately() throws Exception {
        String owner = bearer("p03-clean-owner@example.com");
        scanner.reset(StubAntivirusScanner.Mode.CLEAN);
        String dogId = createDog(owner, "Чистый пёс");

        // JPEG with EXIF/GPS, ICC, comment and trailing polyglot bytes -> stripped before storage.
        byte[] jpegRaw = concat(
                jpeg(jfifApp0(),
                        segment(0xE1, concat("Exif\0\0".getBytes(StandardCharsets.ISO_8859_1),
                                "GPS_SECRET_55.75_37.61".getBytes(StandardCharsets.ISO_8859_1))),
                        segment(0xE2, "ICC_PROFILE_SECRET".getBytes(StandardCharsets.ISO_8859_1)),
                        segment(0xFE, "SECRET_COMMENT".getBytes(StandardCharsets.ISO_8859_1))),
                "TRAILING_SECRET".getBytes(StandardCharsets.ISO_8859_1)
        );
        MvcResult photoResult = mockMvc.perform(multipart(HttpMethod.PUT, "/api/v1/dogs/" + dogId + "/photo")
                        .file(new MockMultipartFile("file", "private-name.jpg", "image/jpeg", jpegRaw))
                        .header(AUTH, owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.photo.mimeType").value("image/jpeg"))
                .andReturn();
        assertThat(scanner.scanned()).hasSize(1);
        assertThat(new String(scanner.scanned().get(0), StandardCharsets.ISO_8859_1))
                .contains("GPS_SECRET_55.75_37.61", "SECRET_COMMENT");
        JsonNode photo = readJson(photoResult).get("photo");
        String photoId = photo.get("id").asText();
        String photoUrl = photo.get("downloadUrl").asText();
        byte[] storedPhoto = httpGet(photoUrl).body();
        assertThat(storedPhoto).isEqualTo(jpeg(plainJfifApp0()));
        assertThat(photo.get("sizeBytes").asLong()).isEqualTo(storedPhoto.length);
        String photoText = new String(storedPhoto, StandardCharsets.ISO_8859_1);
        assertThat(photoText)
                .doesNotContain("Exif")
                .doesNotContain("GPS_SECRET")
                .doesNotContain("ICC_PROFILE_SECRET")
                .doesNotContain("SECRET_COMMENT")
                .doesNotContain("TRAILING_SECRET");
        Map<String, Object> photoRow = attachmentRow(UUID.fromString(photoId));
        assertThat(photoRow.get("metadata_stripped")).isEqualTo(true);
        assertThat(photoRow.get("antivirus_checked_at")).isNotNull();
        assertThat((String) photoRow.get("storage_key")).endsWith(".jpg").doesNotContain("private-name");

        // PNG with tEXt/eXIf/tIME/unknown ancillary -> metadata chunks removed, pixels/basic chunks kept.
        scanner.reset(StubAntivirusScanner.Mode.CLEAN);
        byte[] pngRaw = png(true);
        MvcResult pngResult = mockMvc.perform(multipart("/api/v1/dogs/" + dogId + "/attachments")
                        .file(new MockMultipartFile("file", "scan.png", "image/png", pngRaw))
                        .header(AUTH, owner))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.mimeType").value("image/png"))
                .andReturn();
        JsonNode pngJson = readJson(pngResult);
        byte[] storedPng = httpGet(pngJson.get("downloadUrl").asText()).body();
        assertThat(storedPng).isEqualTo(png(false));
        assertThat(new String(storedPng, StandardCharsets.ISO_8859_1))
                .doesNotContain("SECRET_TEXT").doesNotContain("SECRET_EXIF")
                .doesNotContain("SECRET_TIME").doesNotContain("SECRET_UNKNOWN");
        Map<String, Object> pngRow = attachmentRow(UUID.fromString(pngJson.get("id").asText()));
        assertThat(pngRow.get("metadata_stripped")).isEqualTo(true);
        assertThat(pngRow.get("antivirus_checked_at")).isNotNull();
        assertThat((String) pngRow.get("storage_key")).doesNotContain("scan.png");

        // WebP with VP8X flags + EXIF/XMP/ICC chunks -> chunks removed and flags cleared.
        scanner.reset(StubAntivirusScanner.Mode.CLEAN);
        byte[] webpRaw = webp(withMetadataChunks());
        MvcResult webpResult = mockMvc.perform(multipart("/api/v1/dogs/" + dogId + "/attachments")
                        .file(new MockMultipartFile("file", "photo.webp", "image/webp", webpRaw))
                        .header(AUTH, owner))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.mimeType").value("image/webp"))
                .andReturn();
        JsonNode webpJson = readJson(webpResult);
        byte[] storedWebp = httpGet(webpJson.get("downloadUrl").asText()).body();
        assertThat(storedWebp).isEqualTo(webp(cleanWebpChunks()));
        assertThat(new String(storedWebp, StandardCharsets.ISO_8859_1))
                .doesNotContain("EXIF").doesNotContain("XMP_SECRET")
                .doesNotContain("ICC_SECRET").doesNotContain("GPS_SECRET");
        assertThat((boolean) attachmentRow(UUID.fromString(webpJson.get("id").asText())).get("metadata_stripped")).isTrue();

        // PDF is kept byte-for-byte, still scanned and private.
        scanner.reset(StubAntivirusScanner.Mode.CLEAN);
        byte[] pdf = "%PDF-1.4\n% private health document test\n".getBytes(StandardCharsets.US_ASCII);
        MvcResult pdfResult = mockMvc.perform(multipart("/api/v1/dogs/" + dogId + "/attachments")
                        .file(new MockMultipartFile("file", "analysis.pdf", "application/pdf", pdf))
                        .header(AUTH, owner))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.mimeType").value("application/pdf"))
                .andReturn();
        JsonNode pdfJson = readJson(pdfResult);
        byte[] downloadedPdf = httpGet(pdfJson.get("downloadUrl").asText()).body();
        assertThat(downloadedPdf).isEqualTo(pdf);
        Map<String, Object> pdfRow = attachmentRow(UUID.fromString(pdfJson.get("id").asText()));
        assertThat(pdfRow.get("metadata_stripped")).isEqualTo(false);
        assertThat(pdfRow.get("antivirus_checked_at")).isNotNull();
        assertThat(scanner.scanned()).hasSize(1);
        assertThat(scanner.scanned().get(0)).isEqualTo(pdf);
        assertThat(pdfResult.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("storageKey", "analysis.pdf");
        assertThat(pngResult.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("storageKey", "scan.png");

        // Attachments remain owner-only even after sanitization.
        String stranger = bearer("p03-clean-stranger@example.com");
        mockMvc.perform(get("/api/v1/attachments/{id}/download-url", pngJson.get("id").asText())
                        .header(AUTH, stranger))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("attachment_not_found"));
    }

    @Test
    void infectedUploadsAreRejectedQuarantinedListedPurgedAndCleanedOnDogDelete() throws Exception {
        String owner = bearer("p03-infected-owner@example.com");
        String admin = bearerWithRole("p03-infected-admin@example.com", "ADMIN");
        long baselineQuarantine = adminOverviewQuarantined(admin);
        String dogId = createDog(owner, "Заражённый пёс");
        UUID dogUuid = UUID.fromString(dogId);

        scanner.reset(StubAntivirusScanner.Mode.INFECTED);
        byte[] infectedBytes = jpeg(plainJfifApp0());
        MvcResult rejected = mockMvc.perform(multipart(HttpMethod.PUT, "/api/v1/dogs/" + dogId + "/photo")
                        .file(new MockMultipartFile("file", "infected-photo.jpg", "image/jpeg", infectedBytes))
                        .header(AUTH, owner))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("file_infected"))
                .andReturn();
        assertThat(rejected.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("Eicar", "infected-photo.jpg", "quarantine/");

        // Normal attachment metadata was not created; the dog still has no photo.
        assertThat(count("SELECT count(*) FROM attachments WHERE dog_id = ?", dogUuid)).isZero();
        mockMvc.perform(get("/api/v1/dogs/" + dogId).header(AUTH, owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.photo").value(org.hamcrest.Matchers.nullValue()));

        Map<String, Object> quarantineRow = jdbcTemplate.queryForMap(
                "SELECT id, owner_id, dog_id, storage_key, mime_type, size_bytes, signature, status, purged_at "
                        + "FROM quarantined_files WHERE dog_id = ?",
                dogUuid
        );
        UUID quarantineId = (UUID) quarantineRow.get("id");
        String storageKey = (String) quarantineRow.get("storage_key");
        assertThat(storageKey).startsWith("quarantine/");
        assertThat(quarantineRow.get("signature")).isEqualTo("Eicar-Test-Signature");
        assertThat(quarantineRow.get("status")).isEqualTo("QUARANTINED");
        assertThat(quarantineRow.get("mime_type")).isEqualTo("image/jpeg");
        assertThat(quarantineRow.get("purged_at")).isNull();
        assertThat(storageObject(storageKey)).isEqualTo(infectedBytes);
        assertThat(adminOverviewQuarantined(admin)).isEqualTo(baselineQuarantine + 1);

        // Quarantine metadata is ADMIN-only and never exposes the storage key or content.
        mockMvc.perform(get("/api/v1/admin/quarantine").header(AUTH, owner))
                .andExpect(status().isForbidden());
        MvcResult adminList = mockMvc.perform(get("/api/v1/admin/quarantine").header(AUTH, admin))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode items = readJson(adminList).get("items");
        JsonNode item = findById(items, quarantineId.toString());
        assertThat(item).isNotNull();
        assertThat(item.get("ownerEmail").asText()).isEqualTo("p03-infected-owner@example.com");
        assertThat(item.get("dogId").asText()).isEqualTo(dogId);
        assertThat(item.get("mimeType").asText()).isEqualTo("image/jpeg");
        assertThat(item.get("sizeBytes").asLong()).isEqualTo(infectedBytes.length);
        assertThat(item.get("signature").asText()).isEqualTo("Eicar-Test-Signature");
        assertThat(item.get("status").asText()).isEqualTo("QUARANTINED");
        assertThat(item.path("storageKey").isMissingNode()).isTrue();
        assertThat(item.path("downloadUrl").isMissingNode()).isTrue();
        assertThat(adminList.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("storageKey", "quarantine/", "infected-photo.jpg");

        // Purge is ADMIN-only, deletes the object, audits the action and is one-way.
        mockMvc.perform(post("/api/v1/admin/quarantine/" + quarantineId + "/purge")
                        .header(AUTH, owner))
                .andExpect(status().isForbidden());
        MvcResult purged = mockMvc.perform(post("/api/v1/admin/quarantine/" + quarantineId + "/purge")
                        .header(AUTH, admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PURGED"))
                .andReturn();
        assertThat(readJson(purged).get("purgedAt").asText()).isNotBlank();
        assertThat(storageObjectExists(storageKey)).isFalse();
        mockMvc.perform(post("/api/v1/admin/quarantine/" + quarantineId + "/purge")
                        .header(AUTH, admin))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("quarantine_conflict"));
        mockMvc.perform(post("/api/v1/admin/quarantine/" + UUID.randomUUID() + "/purge")
                        .header(AUTH, admin))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("quarantine_file_not_found"));
        assertThat(adminOverviewQuarantined(admin)).isEqualTo(baselineQuarantine);

        MvcResult purgedList = mockMvc.perform(get("/api/v1/admin/quarantine?status=PURGED&limit=50")
                        .header(AUTH, admin))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode purgedItem = findById(readJson(purgedList).get("items"), quarantineId.toString());
        assertThat(purgedItem).isNotNull();
        assertThat(purgedItem.get("purgedByEmail").asText()).isEqualTo("p03-infected-admin@example.com");
        assertThat(purgedItem.get("purgedAt").asText()).isNotBlank();
        MvcResult openList = mockMvc.perform(get("/api/v1/admin/quarantine?limit=50").header(AUTH, admin))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(findById(readJson(openList).get("items"), quarantineId.toString())).isNull();
        mockMvc.perform(get("/api/v1/admin/quarantine?status=UNKNOWN").header(AUTH, admin))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_filter"));

        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM moderation_actions WHERE action = 'QUARANTINE_PURGED' "
                        + "AND target_type = 'QUARANTINE_FILE' AND target_id = ? AND details IS NULL",
                Integer.class, quarantineId)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM moderation_actions WHERE action = 'QUARANTINE_PURGED' "
                        + "AND moderator_id = (SELECT id FROM app_users WHERE email = ?)",
                Integer.class, "p03-infected-admin@example.com")).isEqualTo(1);

        // Deleting the dog cascades quarantine records and removes the isolated object.
        scanner.reset(StubAntivirusScanner.Mode.INFECTED);
        mockMvc.perform(multipart("/api/v1/dogs/" + dogId + "/attachments")
                        .file(new MockMultipartFile("file", "infected.pdf", "application/pdf",
                                "%PDF-1.4\n".getBytes(StandardCharsets.US_ASCII)))
                        .header(AUTH, owner))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("file_infected"));
        Map<String, Object> secondRow = jdbcTemplate.queryForMap(
                "SELECT storage_key FROM quarantined_files WHERE dog_id = ? AND status = 'QUARANTINED'",
                dogUuid
        );
        String secondKey = (String) secondRow.get("storage_key");
        assertThat(storageObjectExists(secondKey)).isTrue();
        mockMvc.perform(delete("/api/v1/dogs/" + dogId).header(AUTH, owner))
                .andExpect(status().isNoContent());
        assertThat(count("SELECT count(*) FROM quarantined_files WHERE dog_id = ?", dogUuid)).isZero();
        assertThat(storageObjectExists(secondKey)).isFalse();
    }

    @Test
    void scannerOutageFailsClosedAndMalformedFilesAreRejected() throws Exception {
        String owner = bearer("p03-outage-owner@example.com");
        String dogId = createDog(owner, "Пёс проверки");
        UUID dogUuid = UUID.fromString(dogId);
        byte[] pdf = "%PDF-1.4\n% scan outage test\n".getBytes(StandardCharsets.US_ASCII);

        scanner.reset(StubAntivirusScanner.Mode.UNAVAILABLE);
        MvcResult unavailable = mockMvc.perform(multipart("/api/v1/dogs/" + dogId + "/attachments")
                        .file(new MockMultipartFile("file", "doc.pdf", "application/pdf", pdf))
                        .header(AUTH, owner))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("file_scan_unavailable"))
                .andReturn();
        assertThat(unavailable.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("doc.pdf", "Exception");
        assertThat(count("SELECT count(*) FROM attachments WHERE dog_id = ?", dogUuid)).isZero();
        assertThat(count("SELECT count(*) FROM quarantined_files WHERE dog_id = ?", dogUuid)).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM attachments WHERE dog_id = ? AND antivirus_checked_at IS NULL",
                Integer.class, dogUuid)).isZero();

        // When the scanner recovers the same upload succeeds.
        scanner.reset(StubAntivirusScanner.Mode.CLEAN);
        mockMvc.perform(multipart("/api/v1/dogs/" + dogId + "/attachments")
                        .file(new MockMultipartFile("file", "doc.pdf", "application/pdf", pdf))
                        .header(AUTH, owner))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.mimeType").value("application/pdf"));
        assertThat(count("SELECT count(*) FROM attachments WHERE dog_id = ?", dogUuid)).isEqualTo(1);

        // Structurally damaged scanned image is rejected without storage or metadata rows.
        scanner.reset(StubAntivirusScanner.Mode.CLEAN);
        long attachmentsBefore = count("SELECT count(*) FROM attachments WHERE dog_id = ?", dogUuid);
        byte[] malformedJpeg = concat(
                new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE1, 0x00, 0x10},
                "Exif\0\0broken".getBytes(StandardCharsets.ISO_8859_1),
                new byte[]{(byte) 0xFF, (byte) 0xD9}
        );
        mockMvc.perform(multipart(HttpMethod.PUT, "/api/v1/dogs/" + dogId + "/photo")
                        .file(new MockMultipartFile("file", "broken.jpg", "image/jpeg", malformedJpeg))
                        .header(AUTH, owner))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_file"));
        assertThat(scanner.scanned()).hasSize(1);
        assertThat(count("SELECT count(*) FROM attachments WHERE dog_id = ?", dogUuid)).isEqualTo(attachmentsBefore);
        assertThat(count("SELECT count(*) FROM quarantined_files WHERE dog_id = ?", dogUuid)).isZero();

        // A PDF still cannot be used as a profile photo.
        mockMvc.perform(multipart(HttpMethod.PUT, "/api/v1/dogs/" + dogId + "/photo")
                        .file(new MockMultipartFile("file", "avatar.pdf", "application/pdf", pdf))
                        .header(AUTH, owner))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("unsupported_file_type"));
        // Scanner is not called again for a rejected file type.
        assertThat(scanner.scanned()).hasSize(1);
    }

    // --- helpers ---

    private String bearer(String email) throws Exception {
        return "Bearer " + AuthTestSupport.registerVerified(mockMvc, objectMapper, jdbcTemplate, email);
    }

    private String bearerWithRole(String email, String role) throws Exception {
        String bearer = bearer(email);
        jdbcTemplate.update("UPDATE app_users SET role = ? WHERE email = ?", role, email);
        return bearer;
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

    private long adminOverviewQuarantined(String adminBearer) throws Exception {
        MvcResult overview = mockMvc.perform(get("/api/v1/admin/overview").header(AUTH, adminBearer))
                .andExpect(status().isOk())
                .andReturn();
        return readJson(overview).get("quarantinedFiles").asLong();
    }

    private Map<String, Object> attachmentRow(UUID attachmentId) {
        return jdbcTemplate.queryForMap(
                "SELECT storage_key, mime_type, size_bytes, purpose, antivirus_checked_at, metadata_stripped "
                        + "FROM attachments WHERE id = ?",
                attachmentId
        );
    }

    private byte[] storageObject(String key) {
        return withS3Retry(() -> {
            ResponseBytes<GetObjectResponse> bytes = s3Client.getObjectAsBytes(
                    builder -> builder.bucket(BUCKET).key(key));
            return bytes.asByteArray();
        });
    }

    private boolean storageObjectExists(String key) {
        return withS3Retry(() -> {
            try {
                s3Client.headObject(builder -> builder.bucket(BUCKET).key(key));
                return true;
            } catch (S3Exception exception) {
                if (exception.statusCode() == 404) {
                    return false;
                }
                throw exception;
            }
        });
    }

    private static <T> T withS3Retry(java.util.function.Supplier<T> action) {
        software.amazon.awssdk.core.exception.SdkException lastFailure = null;
        for (int attempt = 1; attempt <= 3; attempt++) {
            try {
                return action.get();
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

    private JsonNode findById(JsonNode items, String id) {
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

    private JsonNode readJson(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    // --- binary fixtures ---

    private static byte[] jfifApp0() {
        return segment(0xE0, new byte[]{
                'J', 'F', 'I', 'F', 0x00, 0x01, 0x01, 0x00,
                0x00, 0x01, 0x00, 0x01, 0x00, 0x00
        });
    }

    private static byte[] plainJfifApp0() {
        return jfifApp0();
    }

    private static byte[] jpeg(byte[]... headerSegments) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(0xFF);
        out.write(0xD8);
        for (byte[] segment : headerSegments) {
            out.writeBytes(segment);
        }
        out.writeBytes(new byte[]{
                (byte) 0xFF, (byte) 0xDA, 0x00, 0x08,
                0x01, 0x01, 0x00, 0x00, 0x3F, 0x00,
                0x00, 0x11, 0x22, 0x33,
                (byte) 0xFF, (byte) 0xD9
        });
        return out.toByteArray();
    }

    private static byte[] segment(int marker, byte[] payload) {
        int length = payload.length + 2;
        byte[] result = new byte[4 + payload.length];
        result[0] = (byte) 0xFF;
        result[1] = (byte) marker;
        result[2] = (byte) ((length >> 8) & 0xFF);
        result[3] = (byte) (length & 0xFF);
        System.arraycopy(payload, 0, result, 4, payload.length);
        return result;
    }

    private static byte[] png(boolean withMetadata) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A});
        out.writeBytes(pngChunk("IHDR", new byte[]{
                0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x01,
                0x08, 0x02, 0x00, 0x00, 0x00
        }));
        if (withMetadata) {
            out.writeBytes(pngChunk("tEXt", "Comment\0SECRET_TEXT".getBytes(StandardCharsets.ISO_8859_1)));
            out.writeBytes(pngChunk("eXIf", "SECRET_EXIF_GPS".getBytes(StandardCharsets.ISO_8859_1)));
            out.writeBytes(pngChunk("tIME", "SECRET_TIME".getBytes(StandardCharsets.ISO_8859_1)));
            out.writeBytes(pngChunk("vpAg", "SECRET_UNKNOWN".getBytes(StandardCharsets.ISO_8859_1)));
        }
        out.writeBytes(pngChunk("IDAT", new byte[]{0x78, (byte) 0x9C, 0x03, 0x00, 0x00, 0x00, 0x00, 0x01}));
        out.writeBytes(pngChunk("IEND", new byte[0]));
        return out.toByteArray();
    }

    private static byte[] pngChunk(String type, byte[] data) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] typeBytes = type.getBytes(StandardCharsets.US_ASCII);
        writeIntBe(out, data.length);
        out.writeBytes(typeBytes);
        out.writeBytes(data);
        CRC32 crc = new CRC32();
        crc.update(typeBytes);
        crc.update(data);
        writeIntBe(out, (int) crc.getValue());
        return out.toByteArray();
    }

    private static void writeIntBe(ByteArrayOutputStream out, int value) {
        out.write((value >>> 24) & 0xFF);
        out.write((value >>> 16) & 0xFF);
        out.write((value >>> 8) & 0xFF);
        out.write(value & 0xFF);
    }

    private static ByteArrayOutputStream[] withMetadataChunks() {
        return new ByteArrayOutputStream[]{
                webpChunk("VP8X", vp8xPayload(0x2C)),
                webpChunk("VP8L", new byte[]{0x2F, 0x01, 0x02, 0x03, 0x04}),
                webpChunk("EXIF", "GPS_SECRET_EXIF".getBytes(StandardCharsets.ISO_8859_1)),
                webpChunk("XMP ", "XMP_SECRET".getBytes(StandardCharsets.ISO_8859_1)),
                webpChunk("ICCP", "ICC_SECRET".getBytes(StandardCharsets.ISO_8859_1))
        };
    }

    private static ByteArrayOutputStream[] cleanWebpChunks() {
        return new ByteArrayOutputStream[]{
                webpChunk("VP8X", vp8xPayload(0x00)),
                webpChunk("VP8L", new byte[]{0x2F, 0x01, 0x02, 0x03, 0x04})
        };
    }

    private static byte[] webp(ByteArrayOutputStream[] chunks) {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.writeBytes("WEBP".getBytes(StandardCharsets.US_ASCII));
        for (ByteArrayOutputStream chunk : chunks) {
            body.writeBytes(chunk.toByteArray());
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes("RIFF".getBytes(StandardCharsets.US_ASCII));
        int size = body.size();
        out.write(size & 0xFF);
        out.write((size >>> 8) & 0xFF);
        out.write((size >>> 16) & 0xFF);
        out.write((size >>> 24) & 0xFF);
        out.writeBytes(body.toByteArray());
        return out.toByteArray();
    }

    private static ByteArrayOutputStream webpChunk(String fourcc, byte[] payload) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(fourcc.getBytes(StandardCharsets.US_ASCII));
        int size = payload.length;
        out.write(size & 0xFF);
        out.write((size >>> 8) & 0xFF);
        out.write((size >>> 16) & 0xFF);
        out.write((size >>> 24) & 0xFF);
        out.writeBytes(payload);
        if ((size & 1) == 1) {
            out.write(0);
        }
        return out;
    }

    private static byte[] vp8xPayload(int flags) {
        return new byte[]{(byte) flags, 0x00, 0x00, 0x00, 0x4F, 0x00, 0x00, 0x4F, 0x00, 0x00};
    }

    private static byte[] concat(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] part : parts) {
            out.writeBytes(part);
        }
        return out.toByteArray();
    }
}
