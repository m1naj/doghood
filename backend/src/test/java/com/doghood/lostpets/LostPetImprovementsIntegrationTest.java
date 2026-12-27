package com.doghood.lostpets;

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
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HashMap;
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
        "doghood.files.antivirus.quarantine-enabled=true",
        "doghood.lost-pets.expiry-days=30",
        "doghood.lost-pets.extension-days=30"
})
@AutoConfigureMockMvc
@Testcontainers
@Import(LostPetImprovementsIntegrationTest.ScannerConfig.class)
class LostPetImprovementsIntegrationTest {

    private static final String AUTH = "Authorization";
    private static final String MOSCOW_CITY_ID = "11111111-1111-4111-8111-111111111111";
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

        void setMode(Mode next) {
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
    void activeReportExtendsOnceReceivesComplaintsAndClosesAfterFound() throws Exception {
        String owner = registerAndOnboard("extend-owner");
        String other = registerAndOnboard("extend-other");
        String moderator = registerModerator("extend-moderator");

        String reportId = createReport(owner, "LOST", null, "Бим", "Потерялся пёс Бим, рыжий, очень ласковый.", "Центр", null, null);
        MvcResult approved = mockMvc.perform(post("/api/v1/moderation/lost-pet-reports/" + reportId + "/approve")
                        .header(AUTH, moderator))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(approved.getResponse().getStatus()).isEqualTo(200);
        MvcResult beforeResult = mockMvc.perform(get("/api/v1/lost-pet-reports/" + reportId).header(AUTH, owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.extendedAt").value(org.hamcrest.Matchers.nullValue()))
                .andReturn();
        JsonNode before = readJson(beforeResult);
        Instant originalExpiry = Instant.parse(before.get("expiresAt").asText());
        assertThat(Duration.between(Instant.now(), originalExpiry).toDays()).isBetween(29L, 30L);

        // Foreign/missing and pending reports cannot be extended.
        mockMvc.perform(post("/api/v1/lost-pet-reports/" + reportId + "/extend").header(AUTH, other))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("lost_pet_report_not_found"));
        mockMvc.perform(post("/api/v1/lost-pet-reports/" + UUID.randomUUID() + "/extend").header(AUTH, owner))
                .andExpect(status().isNotFound());
        String pendingId = createReport(owner, "FOUND", null, "Найденный пёс", "Найден пёс без ошейника, сидит у магазина.", "Парк", null, null);
        mockMvc.perform(post("/api/v1/lost-pet-reports/" + pendingId + "/extend").header(AUTH, owner))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("report_not_active"));

        // One-time extension adds exactly 30 days and exposes extendedAt.
        MvcResult extendedResult = mockMvc.perform(post("/api/v1/lost-pet-reports/" + reportId + "/extend")
                        .header(AUTH, owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.extendedAt").isNotEmpty())
                .andReturn();
        JsonNode extended = readJson(extendedResult);
        assertThat(Instant.parse(extended.get("expiresAt").asText()))
                .isEqualTo(originalExpiry.plus(30, ChronoUnit.DAYS));
        assertThat(extended.get("updatedAt").asText()).isNotBlank();
        mockMvc.perform(post("/api/v1/lost-pet-reports/" + reportId + "/extend").header(AUTH, owner))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("report_already_extended"));
        assertThat(count("SELECT count(*) FROM lost_pet_reports WHERE id = ? AND extended_at IS NOT NULL",
                UUID.fromString(reportId))).isEqualTo(1);

        // Export includes the extension marker; feed still contains the report.
        MvcResult export = mockMvc.perform(get("/api/v1/me/export").header(AUTH, owner))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode exportedReport = readJson(export).get("lostPetReports").get(0);
        assertThat(exportedReport.get("id").asText()).isEqualTo(reportId);
        assertThat(exportedReport.get("extendedAt").isNull()).isFalse();
        MvcResult feedResult = mockMvc.perform(get("/api/v1/lost-pet-reports")
                        .header(AUTH, other)
                        .param("cityId", MOSCOW_CITY_ID))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode feedItem = findArrayItem(readJson(feedResult).get("items"), reportId);
        assertThat(feedItem).isNotNull();
        assertThat(feedItem.get("extendedAt").isNull()).isFalse();

        // Content report against the active lost-pet publication works (P0-2 integration).
        MvcResult complaint = postJson("/api/v1/reports", Map.of(
                "targetType", "LOST_PET_REPORT",
                "targetId", reportId,
                "reason", "INACCURATE",
                "comment", "Проверьте, пожалуйста, описание объявления"
        ), other);
        assertThat(complaint.getResponse().getStatus()).isEqualTo(201);
        assertThat(readJson(complaint).get("targetType").asText()).isEqualTo("LOST_PET_REPORT");

        // Expired or rejected reports return report_not_active instead of extending.
        jdbcTemplate.update(
                "UPDATE lost_pet_reports SET published_at = now() - interval '61 days', "
                        + "expires_at = now() - interval '1 day' WHERE id = ?::uuid",
                reportId);
        mockMvc.perform(post("/api/v1/lost-pet-reports/" + reportId + "/extend").header(AUTH, owner))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("report_not_active"));

        // A fresh active report can be closed after the dog is found; extension remains recorded.
        String closeId = createReport(owner, "LOST", null, "Лайка", "Потерялась собака Лайка, белая, с ошейником.", "Север", null, null);
        mockMvc.perform(post("/api/v1/moderation/lost-pet-reports/" + closeId + "/approve").header(AUTH, moderator))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/lost-pet-reports/" + closeId + "/extend").header(AUTH, owner))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/lost-pet-reports/" + closeId + "/close").header(AUTH, owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"))
                .andExpect(jsonPath("$.closedAt").isNotEmpty())
                .andExpect(jsonPath("$.extendedAt").isNotEmpty());
        mockMvc.perform(post("/api/v1/lost-pet-reports/" + closeId + "/extend").header(AUTH, owner))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("report_not_active"));
    }

    @Test
    void pendingReportPhotoIsScannedSanitizedModeratedReplacedDeletedAndExported() throws Exception {
        scanner.setMode(StubAntivirusScanner.Mode.CLEAN);
        String owner = registerAndOnboard("photo-owner");
        String other = registerAndOnboard("photo-other");
        String moderator = registerModerator("photo-moderator");
        String ownerId = jdbcTemplate.queryForObject(
                "SELECT id::text FROM app_users WHERE email LIKE 'p14-photo-owner-%'", String.class);
        String reportId = createReport(owner, "FOUND", null, "Найденный пёс",
                "Найден рыжий пёс в ошейнике, сидит у входа в парк.", "Парк у реки", 55.75, 37.62);

        // Anonymous/fresh users need auth; foreign users get 404; invalid files are rejected.
        mockMvc.perform(multipart(HttpMethod.PUT, "/api/v1/lost-pet-reports/" + reportId + "/photo")
                        .file(new MockMultipartFile("file", "found.jpg", "image/jpeg", jpegWithExif())))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(multipart(HttpMethod.PUT, "/api/v1/lost-pet-reports/" + reportId + "/photo")
                        .file(new MockMultipartFile("file", "found.jpg", "image/jpeg", jpegWithExif()))
                        .header(AUTH, other))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("lost_pet_report_not_found"));
        mockMvc.perform(multipart(HttpMethod.PUT, "/api/v1/lost-pet-reports/" + reportId + "/photo")
                        .file(new MockMultipartFile("file", "found.pdf", "application/pdf", "%PDF-1.4 test".getBytes(StandardCharsets.US_ASCII)))
                        .header(AUTH, owner))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("unsupported_file_type"));
        mockMvc.perform(multipart(HttpMethod.PUT, "/api/v1/lost-pet-reports/" + reportId + "/photo")
                        .file(new MockMultipartFile("file", "empty.jpg", "image/jpeg", new byte[0]))
                        .header(AUTH, owner))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("empty_file"));

        // Clean JPEG with EXIF/GPS secret is scanned, stripped and stored privately.
        scanner.setMode(StubAntivirusScanner.Mode.CLEAN);
        MvcResult uploaded = mockMvc.perform(multipart(HttpMethod.PUT, "/api/v1/lost-pet-reports/" + reportId + "/photo")
                        .file(new MockMultipartFile("file", "private-found-name.jpg", "image/jpeg", jpegWithExif()))
                        .header(AUTH, owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.photo.mimeType").value("image/jpeg"))
                .andExpect(jsonPath("$.photo.downloadUrl").isNotEmpty())
                .andReturn();
        String uploadedText = uploaded.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(uploadedText)
                .doesNotContain("storageKey", "storage_key", "private-found-name", "FOUND_SECRET_GPS");
        JsonNode uploadedJson = readJson(uploaded);
        String firstUrl = uploadedJson.get("photo").get("downloadUrl").asText();
        byte[] firstBytes = fetch(firstUrl);
        assertThat(firstBytes).startsWith((byte) 0xFF, (byte) 0xD8);
        assertThat(new String(firstBytes, StandardCharsets.ISO_8859_1)).doesNotContain("FOUND_SECRET_GPS");
        Map<String, Object> firstRow = jdbcTemplate.queryForMap(
                "SELECT report_id, owner_id, storage_key, mime_type, metadata_stripped, antivirus_checked_at "
                        + "FROM lost_pet_report_photos WHERE report_id = ?",
                UUID.fromString(reportId));
        String firstKey = (String) firstRow.get("storage_key");
        assertThat(firstRow.get("owner_id").toString()).isEqualTo(ownerId);
        assertThat(firstRow.get("mime_type")).isEqualTo("image/jpeg");
        assertThat(firstRow.get("metadata_stripped")).isEqualTo(true);
        assertThat(firstRow.get("antivirus_checked_at")).isNotNull();
        assertThat(firstKey).doesNotContain("private-found-name");
        assertThat(objectExists(firstKey)).isTrue();

        // Pending report is private but visible to its author; moderation queue shows a signed photo URL.
        mockMvc.perform(get("/api/v1/lost-pet-reports/" + reportId))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/lost-pet-reports/" + reportId).header(AUTH, other))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/lost-pet-reports/mine").header(AUTH, owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].photo.mimeType").value("image/jpeg"));
        MvcResult queue = mockMvc.perform(get("/api/v1/moderation/queue")
                        .param("type", "LOST_PET_REPORT")
                        .header(AUTH, moderator))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode queueItem = findItem(readJson(queue).get("items"), reportId);
        assertThat(queueItem).isNotNull();
        JsonNode moderationPhoto = queueItem.path("lostPet").path("photo");
        assertThat(moderationPhoto.get("mimeType").asText()).isEqualTo("image/jpeg");
        assertThat(moderationPhoto.get("downloadUrl").asText()).isNotBlank();
        assertThat(queue.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("storageKey", "storage_key", "photo-owner", "@example.com");
        assertThat(fetch(moderationPhoto.get("downloadUrl").asText()))
                .isEqualTo(firstBytes);

        // Replace with a PNG while pending: old object is deleted after commit, new key stored.
        byte[] png = pngBytes();
        MvcResult replaced = mockMvc.perform(multipart(HttpMethod.PUT, "/api/v1/lost-pet-reports/" + reportId + "/photo")
                        .file(new MockMultipartFile("file", "replacement.png", "image/png", png))
                        .header(AUTH, owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.photo.mimeType").value("image/png"))
                .andReturn();
        JsonNode replacedJson = readJson(replaced);
        assertThat(fetch(replacedJson.get("photo").get("downloadUrl").asText())).isEqualTo(png);
        String secondKey = jdbcTemplate.queryForObject(
                "SELECT storage_key FROM lost_pet_report_photos WHERE report_id = ?",
                String.class, UUID.fromString(reportId));
        assertThat(secondKey).isNotEqualTo(firstKey);
        assertThat(objectExists(firstKey)).isFalse();
        assertThat(objectExists(secondKey)).isTrue();

        // Moderation preamble: operator sees the photo and approves; public feed/detail expose signed URL.
        mockMvc.perform(post("/api/v1/moderation/lost-pet-reports/" + reportId + "/approve")
                        .header(AUTH, moderator))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/lost-pet-reports/" + reportId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.photo.mimeType").value("image/png"));
        JsonNode feedAfterApprove = readJson(mockMvc.perform(get("/api/v1/lost-pet-reports")
                        .param("cityId", MOSCOW_CITY_ID))
                .andExpect(status().isOk())
                .andReturn());
        JsonNode approvedFeedItem = findArrayItem(feedAfterApprove.get("items"), reportId);
        assertThat(approvedFeedItem).isNotNull();
        assertThat(approvedFeedItem.get("photo").get("mimeType").asText()).isEqualTo("image/png");

        // Photo is locked once published; neither replacement nor deletion is allowed.
        mockMvc.perform(multipart(HttpMethod.PUT, "/api/v1/lost-pet-reports/" + reportId + "/photo")
                        .file(new MockMultipartFile("file", "late.png", "image/png", png))
                        .header(AUTH, owner))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("report_photo_locked"));
        mockMvc.perform(delete("/api/v1/lost-pet-reports/" + reportId + "/photo").header(AUTH, owner))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("report_photo_locked"));
        mockMvc.perform(delete("/api/v1/lost-pet-reports/" + reportId + "/photo").header(AUTH, other))
                .andExpect(status().isNotFound());

        // Reports linked to a dog profile use the profile photo instead.
        String dogId = createDog(owner, "Шарик");
        String linkedId = createReport(owner, "LOST", dogId, null,
                "Потерялся Шарик, серый, убежал из двора.", "Двор", null, null);
        mockMvc.perform(multipart(HttpMethod.PUT, "/api/v1/lost-pet-reports/" + linkedId + "/photo")
                        .file(new MockMultipartFile("file", "linked.jpg", "image/jpeg", jpegWithExif()))
                        .header(AUTH, owner))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("report_photo_not_allowed"));
        JsonNode mineAfterLinked = readJson(mockMvc.perform(get("/api/v1/lost-pet-reports/mine").header(AUTH, owner))
                .andExpect(status().isOk())
                .andReturn());
        JsonNode linkedNode = findArrayItem(mineAfterLinked, linkedId);
        assertThat(linkedNode).isNotNull();
        assertThat(linkedNode.get("photo").isNull()).isTrue();
        assertThat(linkedNode.get("dog").get("name").asText()).isEqualTo("Шарик");
        assertThat(count("SELECT count(*) FROM lost_pet_report_photos WHERE report_id = ?",
                UUID.fromString(linkedId))).isZero();

        // A pending report photo can be deleted; the stored object is removed.
        String deletableId = createReport(owner, "FOUND", null, "Найденный пёс 2",
                "Найден пёс с голубым ошейником возле остановки.", "Остановка", null, null);
        MvcResult deletableUpload = mockMvc.perform(multipart(HttpMethod.PUT, "/api/v1/lost-pet-reports/" + deletableId + "/photo")
                        .file(new MockMultipartFile("file", "delete.png", "image/png", png))
                        .header(AUTH, owner))
                .andExpect(status().isOk())
                .andReturn();
        String deleteKey = jdbcTemplate.queryForObject(
                "SELECT storage_key FROM lost_pet_report_photos WHERE report_id = ?",
                String.class, UUID.fromString(deletableId));
        assertThat(readJson(deletableUpload).get("photo").isNull()).isFalse();
        mockMvc.perform(delete("/api/v1/lost-pet-reports/" + deletableId + "/photo").header(AUTH, owner))
                .andExpect(status().isNoContent());
        assertThat(count("SELECT count(*) FROM lost_pet_report_photos WHERE report_id = ?",
                UUID.fromString(deletableId))).isZero();
        assertThat(objectExists(deleteKey)).isFalse();
        mockMvc.perform(delete("/api/v1/lost-pet-reports/" + deletableId + "/photo").header(AUTH, owner))
                .andExpect(status().isNoContent());
        JsonNode mineAfterDelete = readJson(mockMvc.perform(get("/api/v1/lost-pet-reports/mine").header(AUTH, owner))
                .andExpect(status().isOk())
                .andReturn());
        JsonNode deletedPhotoNode = findArrayItem(mineAfterDelete, deletableId);
        assertThat(deletedPhotoNode).isNotNull();
        assertThat(deletedPhotoNode.get("photo").isNull()).isTrue();

        // Export includes signed photo links without storage keys; deletion removes metadata and objects.
        MvcResult export = mockMvc.perform(get("/api/v1/me/export").header(AUTH, owner))
                .andExpect(status().isOk())
                .andReturn();
        String exportText = export.getResponse().getContentAsString(StandardCharsets.UTF_8);
        JsonNode exportPhotos = readJson(export).get("lostPetReportPhotos");
        assertThat(exportPhotos.size()).isEqualTo(1);
        assertThat(exportPhotos.get(0).get("reportId").asText()).isEqualTo(reportId);
        assertThat(exportPhotos.get(0).get("mimeType").asText()).isEqualTo("image/png");
        assertThat(exportPhotos.get(0).get("downloadUrl").asText()).isNotBlank();
        assertThat(exportText).doesNotContain("storageKey", "storage_key", "lost_pet_report_photos", "private-found-name");
        assertThat(fetch(exportPhotos.get(0).get("downloadUrl").asText())).isEqualTo(png);

        mockMvc.perform(post("/api/v1/me/delete")
                        .header(AUTH, owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("password", "Sup3rSecret!", "confirmation", "УДАЛИТЬ"))))
                .andExpect(status().isNoContent());
        assertThat(count("SELECT count(*) FROM lost_pet_report_photos WHERE owner_id = ?",
                UUID.fromString(ownerId))).isZero();
        assertThat(objectExists(secondKey)).isFalse();
        assertThat(linkedId).isNotBlank();
    }

    @Test
    void infectedReportPhotoIsQuarantinedListedWithoutSecretsAndPurged() throws Exception {
        String owner = registerAndOnboard("quarantine-owner");
        String moderator = registerModerator("quarantine-moderator");
        String admin = registerAdmin("quarantine-admin");
        String reportId = createReport(owner, "FOUND", null, "Найденный пёс",
                "Найден пёс, похожий на овчарку, нуждается в помощи.", "Район вокзала", null, null);

        // Scanner outage fails closed and stores nothing.
        scanner.setMode(StubAntivirusScanner.Mode.UNAVAILABLE);
        mockMvc.perform(multipart(HttpMethod.PUT, "/api/v1/lost-pet-reports/" + reportId + "/photo")
                        .file(new MockMultipartFile("file", "outage.jpg", "image/jpeg", jpegWithExif()))
                        .header(AUTH, owner))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("file_scan_unavailable"));
        assertThat(count("SELECT count(*) FROM lost_pet_report_photos WHERE report_id = ?",
                UUID.fromString(reportId))).isZero();
        assertThat(count("SELECT count(*) FROM quarantined_files WHERE owner_id = "
                        + "(SELECT id FROM app_users WHERE email LIKE 'p14-quarantine-owner-%')")).isZero();

        // Infected upload is rejected, not stored as a photo, and placed in private quarantine.
        scanner.setMode(StubAntivirusScanner.Mode.INFECTED);
        MvcResult infected = mockMvc.perform(multipart(HttpMethod.PUT, "/api/v1/lost-pet-reports/" + reportId + "/photo")
                        .file(new MockMultipartFile("file", "infected-report.jpg", "image/jpeg", jpegWithExif()))
                        .header(AUTH, owner))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("file_infected"))
                .andReturn();
        assertThat(infected.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("infected-report.jpg", "quarantine/", "Eicar");
        assertThat(count("SELECT count(*) FROM lost_pet_report_photos WHERE report_id = ?",
                UUID.fromString(reportId))).isZero();
        Map<String, Object> quarantineRow = jdbcTemplate.queryForMap(
                "SELECT id, owner_id, dog_id, lost_pet_report_id, storage_key, mime_type, status, signature "
                        + "FROM quarantined_files WHERE lost_pet_report_id = ?",
                UUID.fromString(reportId));
        UUID quarantineId = (UUID) quarantineRow.get("id");
        String storageKey = (String) quarantineRow.get("storage_key");
        assertThat(quarantineRow.get("dog_id")).isNull();
        assertThat(quarantineRow.get("lost_pet_report_id").toString()).isEqualTo(reportId);
        assertThat(storageKey).startsWith("quarantine/");
        assertThat(quarantineRow.get("mime_type")).isEqualTo("image/jpeg");
        assertThat(quarantineRow.get("status")).isEqualTo("QUARANTINED");
        assertThat(quarantineRow.get("signature")).isEqualTo("Eicar-Test-Signature");
        assertThat(objectExists(storageKey)).isTrue();

        // Admin quarantine list shows metadata only; report target is identified without keys/URLs.
        MvcResult adminList = mockMvc.perform(get("/api/v1/admin/quarantine")
                        .param("status", "QUARANTINED")
                        .header(AUTH, admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].lostPetReportId").value(reportId))
                .andExpect(jsonPath("$.items[0].dogId").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.items[0].storageKey").doesNotExist())
                .andReturn();
        String adminText = adminList.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(adminText)
                .contains("Eicar-Test-Signature")
                .doesNotContain("storageKey", "quarantine/", "infected-report.jpg");
        mockMvc.perform(get("/api/v1/admin/quarantine").header(AUTH, owner))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/admin/quarantine/" + quarantineId + "/purge").header(AUTH, admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PURGED"))
                .andExpect(jsonPath("$.purgedAt").isNotEmpty());
        assertThat(objectExists(storageKey)).isFalse();
        assertThat(count("SELECT count(*) FROM quarantined_files WHERE id = ? AND status = 'PURGED'",
                quarantineId)).isEqualTo(1);

        // The report itself remains pending and can still be approved with a clean photo afterwards.
        scanner.setMode(StubAntivirusScanner.Mode.CLEAN);
        mockMvc.perform(multipart(HttpMethod.PUT, "/api/v1/lost-pet-reports/" + reportId + "/photo")
                        .file(new MockMultipartFile("file", "clean.png", "image/png", pngBytes()))
                        .header(AUTH, owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.photo.mimeType").value("image/png"));
        mockMvc.perform(post("/api/v1/moderation/lost-pet-reports/" + reportId + "/approve")
                        .header(AUTH, moderator))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/lost-pet-reports/" + reportId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.photo.mimeType").value("image/png"));
    }

    // --- helpers ---

    private record Account(String id, String email, String bearer) {
    }

    private Account registerAccount(String prefix) throws Exception {
        String email = "p14-" + prefix + "-" + seq.getAndIncrement() + "@example.com";
        String token = AuthTestSupport.registerVerified(mockMvc, objectMapper, jdbcTemplate, email);
        String id = jdbcTemplate.queryForObject(
                "SELECT id::text FROM app_users WHERE email = ?", String.class, email);
        return new Account(id, email, "Bearer " + token);
    }

    private String registerAndOnboard(String prefix) throws Exception {
        Account account = registerAccount(prefix);
        mockMvc.perform(patch("/api/v1/me/onboarding")
                        .header(AUTH, account.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("cityId", MOSCOW_CITY_ID, "locale", "ru"))))
                .andExpect(status().isOk());
        return account.bearer();
    }

    private String register(String prefix) throws Exception {
        return registerAccount(prefix).bearer();
    }

    private String registerModerator(String prefix) throws Exception {
        Account account = registerAccount(prefix);
        jdbcTemplate.update("UPDATE app_users SET role = 'MODERATOR' WHERE id = ?::uuid", account.id());
        return account.bearer();
    }

    private String registerAdmin(String prefix) throws Exception {
        Account account = registerAccount(prefix);
        jdbcTemplate.update("UPDATE app_users SET role = 'ADMIN' WHERE id = ?::uuid", account.id());
        return account.bearer();
    }

    private String createDog(String bearer, String name) throws Exception {
        MvcResult result = postJson("/api/v1/dogs", Map.of("name", name, "sex", "MALE"), bearer);
        assertThat(result.getResponse().getStatus()).isEqualTo(201);
        return readJson(result).get("id").asText();
    }

    private String createReport(
            String bearer,
            String type,
            String dogId,
            String petName,
            String description,
            String area,
            Double lat,
            Double lon
    ) throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("reportType", type);
        if (dogId != null) {
            body.put("dogId", dogId);
        }
        body.put("petName", petName);
        body.put("description", description);
        body.put("approximateArea", area);
        if (lat != null) {
            body.put("approxLat", lat);
        }
        if (lon != null) {
            body.put("approxLon", lon);
        }
        body.put("eventAt", java.time.Instant.now().minusSeconds(3600).toString());
        body.put("contact", "+7 913 000-00-01");
        MvcResult result = postJson("/api/v1/lost-pet-reports", body, bearer);
        assertThat(result.getResponse().getStatus()).isEqualTo(201);
        return readJson(result).get("id").asText();
    }

    private MvcResult postJson(String path, Object body, String bearer) throws Exception {
        return mockMvc.perform(post(path)
                        .header(AUTH, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body)))
                .andReturn();
    }

    private byte[] fetch(String url) throws Exception {
        HttpResponse<byte[]> response = http.send(
                HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(10)).GET().build(),
                HttpResponse.BodyHandlers.ofByteArray());
        assertThat(response.statusCode()).isEqualTo(200);
        return response.body();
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

    private JsonNode findItem(JsonNode items, String id) {
        for (JsonNode item : items) {
            if (id.equals(item.path("id").asText())) {
                return item;
            }
        }
        return null;
    }

    private JsonNode findArrayItem(JsonNode items, String id) {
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

    private static byte[] jpegWithExif() {
        byte[] app0 = segment(0xe0, new byte[]{
                'J', 'F', 'I', 'F', 0x00, 0x01, 0x01, 0x00, 0x00, 0x01, 0x00, 0x01, 0x00, 0x00
        });
        byte[] app1 = segment(0xe1, concat(
                "Exif\0\0".getBytes(StandardCharsets.ISO_8859_1),
                "FOUND_SECRET_GPS".getBytes(StandardCharsets.ISO_8859_1)
        ));
        return concat(
                new byte[]{(byte) 0xFF, (byte) 0xD8},
                app0,
                app1,
                new byte[]{(byte) 0xFF, (byte) 0xDA, 0x00, 0x08, 0x01, 0x01, 0x00, 0x00, 0x3F, 0x00},
                new byte[]{0x00, 0x11, 0x22, 0x33},
                new byte[]{(byte) 0xFF, (byte) 0xD9}
        );
    }

    private static byte[] pngBytes() {
        return Base64.getDecoder().decode(
                "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII="
        );
    }
}
