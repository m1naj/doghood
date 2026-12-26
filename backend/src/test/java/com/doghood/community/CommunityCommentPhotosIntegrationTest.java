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
@Import(CommunityCommentPhotosIntegrationTest.ScannerConfig.class)
class CommunityCommentPhotosIntegrationTest {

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
    void pendingCommentPhotosAreScannedModeratedDeletedAndExported() throws Exception {
        scanner.reset(StubAntivirusScanner.Mode.CLEAN);
        Account moderator = register("moderator");
        Account admin = register("admin");
        jdbcTemplate.update("UPDATE app_users SET role = 'MODERATOR' WHERE id = ?::uuid", moderator.id());
        jdbcTemplate.update("UPDATE app_users SET role = 'ADMIN' WHERE id = ?::uuid", admin.id());
        Account owner = registerAndOnboard("owner");
        Account other = registerAndOnboard("other");
        Account postAuthor = registerAndOnboard("post-author");
        Account trusted = registerAndOnboard("trusted");
        String postId = createPost(postAuthor, "Публикация для комментариев с фотографиями: гуляем в парке.");
        approvePost(postId, moderator);

        String commentId = createComment(owner, postId, "Комментарий с фотографиями к публикации о прогулке.")
                .get("id").asText();
        UUID commentUuid = UUID.fromString(commentId);
        byte[] jpegRaw = jpegWithSecrets("P210_SECRET_GPS");
        byte[] png = pngBytes();

        // Auth/ownership/validation rules.
        expectError(upload(null, commentId, "anon.jpg", "image/jpeg", jpegRaw), 401, "unauthenticated");
        expectError(upload(other, commentId, "other.jpg", "image/jpeg", jpegRaw), 404, "comment_not_found");
        expectError(upload(owner, UUID.randomUUID().toString(), "missing.jpg", "image/jpeg", jpegRaw),
                404, "comment_not_found");
        expectError(upload(owner, commentId, "doc.pdf", "application/pdf", "%PDF-1.4".getBytes(StandardCharsets.US_ASCII)),
                400, "unsupported_file_type");
        expectError(upload(owner, commentId, "empty.jpg", "image/jpeg", new byte[0]), 400, "empty_file");
        expectError(upload(owner, commentId, "broken.jpg", "image/jpeg",
                        new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00}),
                400, "invalid_file");
        assertThat(count("SELECT count(*) FROM community_comment_photos WHERE comment_id = ?", commentUuid)).isZero();

        // First clean JPEG with EXIF/GPS/comment/trailing secrets.
        MvcResult firstUpload = upload(owner, commentId, "private-comment-photo.jpg", "image/jpeg", jpegRaw);
        assertThat(firstUpload.getResponse().getStatus()).isEqualTo(201);
        String firstText = firstUpload.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(firstText)
                .doesNotContain("storageKey", "storage_key", "private-comment-photo", "P210_SECRET_GPS")
                .doesNotContain("P210_SECRET_COMMENT", "P210_SECRET_TRAILING");
        JsonNode photo1 = readJson(firstUpload);
        assertThat(photo1.get("mimeType").asText()).isEqualTo("image/jpeg");
        assertThat(photo1.get("downloadUrl").asText()).isNotBlank();
        Map<String, Object> row1 = jdbcTemplate.queryForMap(
                "SELECT owner_id, storage_key, metadata_stripped, antivirus_checked_at FROM community_comment_photos WHERE id = ?",
                UUID.fromString(photo1.get("id").asText()));
        assertThat(row1.get("owner_id").toString()).isEqualTo(owner.id());
        String key1 = (String) row1.get("storage_key");
        assertThat(key1).endsWith(".jpg").doesNotContain("private-comment-photo");
        assertThat(row1.get("metadata_stripped")).isEqualTo(true);
        assertThat(row1.get("antivirus_checked_at")).isNotNull();
        byte[] storedJpeg = fetch(photo1.get("downloadUrl").asText());
        assertThat(storedJpeg).hasSize((int) photo1.get("sizeBytes").asLong());
        assertThat(new String(storedJpeg, StandardCharsets.ISO_8859_1))
                .doesNotContain("Exif", "P210_SECRET_GPS", "P210_SECRET_COMMENT", "P210_SECRET_TRAILING");
        assertThat(objectExists(key1)).isTrue();

        // Second PNG and per-comment limit of 2.
        MvcResult secondUpload = upload(owner, commentId, "second-comment.png", "image/png", png);
        assertThat(secondUpload.getResponse().getStatus()).isEqualTo(201);
        JsonNode photo2 = readJson(secondUpload);
        assertThat(photo2.get("mimeType").asText()).isEqualTo("image/png");
        String key2 = jdbcTemplate.queryForObject(
                "SELECT storage_key FROM community_comment_photos WHERE id = ?", String.class,
                UUID.fromString(photo2.get("id").asText()));
        assertThat(fetch(photo2.get("downloadUrl").asText())).isEqualTo(png);
        expectError(upload(owner, commentId, "third.png", "image/png", png), 409, "comment_photo_limit_reached");
        assertThat(count("SELECT count(*) FROM community_comment_photos WHERE comment_id = ?", commentUuid)).isEqualTo(2);

        // Pending comment photos are private to author and moderation queue.
        assertThat(readJson(mockMvc.perform(get("/api/v1/community/posts/" + postId + "/comments"))
                .andExpect(status().isOk()).andReturn()).get("total").asLong()).isZero();
        JsonNode mine = readJson(mockMvc.perform(get("/api/v1/community/comments/mine").header(AUTH, owner.bearer()))
                .andExpect(status().isOk()).andReturn());
        JsonNode mineComment = findById(mine, commentId);
        assertThat(mineComment.get("photos").size()).isEqualTo(2);
        assertThat(mineComment.get("photos").get(0).get("mimeType").asText()).isEqualTo("image/jpeg");
        assertThat(mineComment.get("photos").get(1).get("mimeType").asText()).isEqualTo("image/png");

        MvcResult queueResult = mockMvc.perform(get("/api/v1/moderation/queue")
                        .param("type", "COMMUNITY_COMMENT")
                        .header(AUTH, moderator.bearer()))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode queueItem = findById(readJson(queueResult).get("items"), commentId);
        assertThat(queueItem.path("communityComment").path("photos").size()).isEqualTo(2);
        assertThat(queueItem.path("communityComment").path("photos").get(0).path("id").asText())
                .isEqualTo(photo1.get("id").asText());
        assertThat(queueItem.path("communityComment").path("photos").get(1).path("mimeType").asText())
                .isEqualTo("image/png");
        String queueText = queueResult.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(queueText)
                .doesNotContain("storageKey", "storage_key", owner.email(), "private-comment-photo")
                .doesNotContain("P210_SECRET_GPS");
        assertThat(fetch(queueItem.path("communityComment").path("photos").get(0).path("downloadUrl").asText()))
                .isEqualTo(storedJpeg);

        // Moderator approval publishes comment + photos; regular author can no longer append but can delete.
        mockMvc.perform(post("/api/v1/moderation/community-comments/" + commentId + "/approve")
                        .header(AUTH, moderator.bearer()))
                .andExpect(status().isOk());
        assertError(upload(owner, commentId, "late.png", "image/png", png), 409, "comment_photo_not_allowed");
        MvcResult publicComments = mockMvc.perform(get("/api/v1/community/posts/" + postId + "/comments"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(commentId))
                .andExpect(jsonPath("$.items[0].author.username").isNotEmpty())
                .andExpect(jsonPath("$.items[0].photos.length()").value(2))
                .andReturn();
        String publicText = publicComments.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(publicText).doesNotContain("authorId", owner.email(), "storageKey", "private-comment-photo");
        assertThat(fetch(readJson(publicComments).get("items").get(0).get("photos").get(1).get("downloadUrl").asText()))
                .isEqualTo(png);

        assertError(deletePhoto(other, commentId, photo1.get("id").asText()), 404, "comment_not_found");
        assertError(deletePhoto(owner, commentId, UUID.randomUUID().toString()), 404, "comment_photo_not_found");
        mockMvc.perform(delete("/api/v1/community/comments/" + commentId + "/photos/" + photo1.get("id").asText())
                        .header(AUTH, owner.bearer()))
                .andExpect(status().isNoContent());
        assertThat(objectExists(key1)).isFalse();
        assertThat(count("SELECT count(*) FROM community_comment_photos WHERE comment_id = ?", commentUuid)).isEqualTo(1);
        assertError(deletePhoto(owner, commentId, photo1.get("id").asText()), 404, "comment_photo_not_found");

        // Export includes own comment photos as temporary signed links, without keys/filenames/secrets.
        MvcResult export = mockMvc.perform(get("/api/v1/me/export").header(AUTH, owner.bearer()))
                .andExpect(status().isOk())
                .andReturn();
        String exportText = export.getResponse().getContentAsString(StandardCharsets.UTF_8);
        JsonNode exportedPhotos = readJson(export).get("communityCommentPhotos");
        assertThat(exportedPhotos.size()).isEqualTo(1);
        assertThat(exportedPhotos.get(0).get("commentId").asText()).isEqualTo(commentId);
        assertThat(exportedPhotos.get(0).get("mimeType").asText()).isEqualTo("image/png");
        assertThat(exportedPhotos.get(0).get("metadataStripped").asBoolean()).isFalse();
        assertThat(fetch(exportedPhotos.get(0).get("downloadUrl").asText())).isEqualTo(png);
        assertThat(exportText)
                .doesNotContain("storageKey", "storage_key", "community_comment_photos")
                .doesNotContain("private-comment-photo", "P210_SECRET_GPS", "P210_SECRET_COMMENT");

        // Trusted auto-published comment photos: append while trusted, block after revoke, cleanup on delete.
        mockMvc.perform(patch("/api/v1/admin/users/" + trusted.id() + "/trust")
                        .header(AUTH, admin.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("trusted", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trustedPublisher").value(true));
        MvcResult trustedCreated = postJson("/api/v1/community/posts/" + postId + "/comments",
                Map.of("body", "Комментарий доверенного автора с фото."), trusted.bearer());
        assertThat(trustedCreated.getResponse().getStatus()).isEqualTo(201);
        JsonNode trustedComment = readJson(trustedCreated);
        String trustedCommentId = trustedComment.get("id").asText();
        assertThat(trustedComment.get("status").asText()).isEqualTo("PUBLISHED");
        assertThat(trustedComment.get("autoPublished").asBoolean()).isTrue();
        MvcResult trustedPhoto1 = upload(trusted, trustedCommentId, "trusted-1.png", "image/png", png);
        MvcResult trustedPhoto2 = upload(trusted, trustedCommentId, "trusted-2.jpg", "image/jpeg", jpegRaw);
        assertThat(trustedPhoto1.getResponse().getStatus()).isEqualTo(201);
        assertThat(trustedPhoto2.getResponse().getStatus()).isEqualTo(201);
        String trustedKey = jdbcTemplate.queryForObject(
                "SELECT storage_key FROM community_comment_photos WHERE id = ?", String.class,
                UUID.fromString(readJson(trustedPhoto1).get("id").asText()));
        mockMvc.perform(patch("/api/v1/admin/users/" + trusted.id() + "/trust")
                        .header(AUTH, admin.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("trusted", false))))
                .andExpect(status().isOk());
        assertError(upload(trusted, trustedCommentId, "late-trusted.png", "image/png", png),
                409, "comment_photo_not_allowed");
        mockMvc.perform(delete("/api/v1/community/comments/" + trustedCommentId + "/photos/"
                                + readJson(trustedPhoto1).get("id").asText())
                        .header(AUTH, trusted.bearer()))
                .andExpect(status().isNoContent());
        assertThat(objectExists(trustedKey)).isFalse();
        mockMvc.perform(delete("/api/v1/community/comments/" + trustedCommentId).header(AUTH, trusted.bearer()))
                .andExpect(status().isNoContent());
        assertThat(count("SELECT count(*) FROM community_comment_photos WHERE comment_id = ?",
                UUID.fromString(trustedCommentId))).isZero();

        // Rejected comments cannot receive photos; deleting the comment removes its photos and objects.
        String rejectedId = createComment(other, postId, "Комментарий для отклонения с фотографией.").get("id").asText();
        JsonNode rejectedPhoto = readJson(upload(other, rejectedId, "rejected.png", "image/png", png));
        String rejectedKey = jdbcTemplate.queryForObject(
                "SELECT storage_key FROM community_comment_photos WHERE id = ?", String.class,
                UUID.fromString(rejectedPhoto.get("id").asText()));
        mockMvc.perform(post("/api/v1/moderation/community-comments/" + rejectedId + "/reject")
                        .header(AUTH, moderator.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("reason", "SPAM", "comment", "Проверка профиля."))))
                .andExpect(status().isOk());
        assertError(upload(other, rejectedId, "late-rejected.png", "image/png", png),
                409, "comment_photo_not_allowed");
        mockMvc.perform(delete("/api/v1/community/comments/" + rejectedId).header(AUTH, other.bearer()))
                .andExpect(status().isNoContent());
        assertThat(objectExists(rejectedKey)).isFalse();
        assertThat(count("SELECT count(*) FROM community_comment_photos WHERE comment_id = ?",
                UUID.fromString(rejectedId))).isZero();

        // Deleting a post cascades comments + comment-photo rows and removes their objects.
        String post2 = createPost(postAuthor, "Вторая публикация для удаления с фото в комментарии.");
        approvePost(post2, moderator);
        String comment2 = createComment(other, post2, "Комментарий к удаляемой публикации с фото.").get("id").asText();
        JsonNode post2Photo = readJson(upload(other, comment2, "post2-comment.png", "image/png", png));
        String post2PhotoKey = jdbcTemplate.queryForObject(
                "SELECT storage_key FROM community_comment_photos WHERE id = ?", String.class,
                UUID.fromString(post2Photo.get("id").asText()));
        mockMvc.perform(delete("/api/v1/community/posts/" + post2).header(AUTH, postAuthor.bearer()))
                .andExpect(status().isNoContent());
        assertThat(count("SELECT count(*) FROM community_comment_photos WHERE comment_id = ?",
                UUID.fromString(comment2))).isZero();
        assertThat(objectExists(post2PhotoKey)).isFalse();

        // Erasing a commenter removes own comment photos, rows and remaining objects.
        String ownerPhotoKey = key2;
        mockMvc.perform(post("/api/v1/me/delete")
                        .header(AUTH, owner.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("password", PASSWORD, "confirmation", "УДАЛИТЬ"))))
                .andExpect(status().isNoContent());
        assertThat(count("SELECT count(*) FROM community_comments WHERE author_id = ?::uuid", owner.id())).isZero();
        assertThat(count("SELECT count(*) FROM community_comment_photos WHERE owner_id = ?::uuid", owner.id())).isZero();
        assertThat(objectExists(ownerPhotoKey)).isFalse();
        assertThat(count("SELECT count(*) FROM community_comments WHERE post_id = ?", UUID.fromString(postId))).isZero();
    }

    @Test
    void infectedCommentPhotoIsQuarantinedListedPurgedAndCleanedWithCommentOrErasure() throws Exception {
        scanner.reset(StubAntivirusScanner.Mode.CLEAN);
        Account owner = registerAndOnboard("q-owner");
        Account other = registerAndOnboard("q-other");
        Account postAuthor = registerAndOnboard("q-post-author");
        Account moderator = register("q-moderator");
        Account admin = register("q-admin");
        jdbcTemplate.update("UPDATE app_users SET role = 'MODERATOR' WHERE id = ?::uuid", moderator.id());
        jdbcTemplate.update("UPDATE app_users SET role = 'ADMIN' WHERE id = ?::uuid", admin.id());
        String postId = createPost(postAuthor, "Публикация для карантина фото в комментариях.");
        approvePost(postId, moderator);
        String commentId = createComment(owner, postId, "Комментарий для карантина заражённого фото.")
                .get("id").asText();

        scanner.reset(StubAntivirusScanner.Mode.INFECTED);
        MvcResult infected = upload(owner, commentId, "infected-comment.jpg", "image/jpeg",
                jpegWithSecrets("P210_INFECT_SECRET"));
        expectError(infected, 422, "file_infected");
        assertThat(infected.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("infected-comment.jpg", "quarantine/", "Eicar", "P210_INFECT_SECRET");
        assertThat(count("SELECT count(*) FROM community_comment_photos WHERE comment_id = ?",
                UUID.fromString(commentId))).isZero();

        Map<String, Object> qRow = jdbcTemplate.queryForMap("""
                SELECT id, owner_id, community_comment_id, storage_key, mime_type, status, signature,
                       dog_id, lost_pet_report_id, community_post_id, avatar_user_id
                FROM quarantined_files WHERE community_comment_id = ?::uuid
                """, commentId);
        UUID quarantineId = (UUID) qRow.get("id");
        String quarantineKey = (String) qRow.get("storage_key");
        String cleanKey = null;
        assertThat(qRow.get("owner_id").toString()).isEqualTo(owner.id());
        assertThat(qRow.get("mime_type")).isEqualTo("image/jpeg");
        assertThat(qRow.get("status")).isEqualTo("QUARANTINED");
        assertThat(qRow.get("signature")).isEqualTo("Eicar-Test-Signature");
        assertThat(quarantineKey).startsWith("quarantine/");
        assertThat(qRow.get("dog_id")).isNull();
        assertThat(qRow.get("lost_pet_report_id")).isNull();
        assertThat(qRow.get("community_post_id")).isNull();
        assertThat(qRow.get("avatar_user_id")).isNull();
        assertThat(objectExists(quarantineKey)).isTrue();

        MvcResult adminList = mockMvc.perform(get("/api/v1/admin/quarantine")
                        .param("status", "QUARANTINED")
                        .header(AUTH, admin.bearer()))
                .andExpect(status().isOk())
                .andReturn();
        String adminText = adminList.getResponse().getContentAsString(StandardCharsets.UTF_8);
        JsonNode adminItem = findById(readJson(adminList).get("items"), quarantineId.toString());
        assertThat(adminItem.get("communityCommentId").asText()).isEqualTo(commentId);
        assertThat(adminItem.get("communityPostId").isNull()).isTrue();
        assertThat(adminItem.get("avatarUserId").isNull()).isTrue();
        assertThat(adminItem.get("dogId").isNull()).isTrue();
        assertThat(adminItem.get("lostPetReportId").isNull()).isTrue();
        assertThat(adminText).doesNotContain("storageKey", "storage_key", "quarantine/", "infected-comment.jpg");
        expectError(mockMvc.perform(get("/api/v1/admin/quarantine").header(AUTH, owner.bearer())).andReturn(),
                403, "forbidden");
        mockMvc.perform(post("/api/v1/admin/quarantine/" + quarantineId + "/purge")
                        .header(AUTH, admin.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PURGED"));
        assertThat(objectExists(quarantineKey)).isFalse();

        // Clean photo after purge still works; next infected upload is cleaned together on comment delete.
        scanner.reset(StubAntivirusScanner.Mode.CLEAN);
        JsonNode cleanPhoto = readJson(upload(owner, commentId, "clean-comment.png", "image/png", pngBytes()));
        cleanKey = jdbcTemplate.queryForObject(
                "SELECT storage_key FROM community_comment_photos WHERE id = ?", String.class,
                UUID.fromString(cleanPhoto.get("id").asText()));
        assertThat(objectExists(cleanKey)).isTrue();
        scanner.reset(StubAntivirusScanner.Mode.INFECTED);
        MvcResult secondInfected = upload(owner, commentId, "infected-comment-2.png", "image/png",
                pngBytes());
        expectError(secondInfected, 422, "file_infected");
        Map<String, Object> qRow2 = jdbcTemplate.queryForMap(
                "SELECT id, storage_key FROM quarantined_files WHERE community_comment_id = ?::uuid AND status = 'QUARANTINED'",
                commentId);
        UUID qId2 = (UUID) qRow2.get("id");
        String qKey2 = (String) qRow2.get("storage_key");
        assertThat(objectExists(qKey2)).isTrue();
        mockMvc.perform(delete("/api/v1/community/comments/" + commentId).header(AUTH, owner.bearer()))
                .andExpect(status().isNoContent());
        assertThat(count("SELECT count(*) FROM community_comment_photos WHERE comment_id = ?",
                UUID.fromString(commentId))).isZero();
        assertThat(count("SELECT count(*) FROM quarantined_files WHERE id = ?", qId2)).isZero();
        assertThat(objectExists(cleanKey)).isFalse();
        assertThat(objectExists(qKey2)).isFalse();

        // Account erasure captures comment-photo and quarantine objects even for comments on an erased post.
        String otherCommentId = createComment(other, postId, "Комментарий второго автора с фото и карантином.")
                .get("id").asText();
        scanner.reset(StubAntivirusScanner.Mode.CLEAN);
        String otherPhotoKey = jdbcTemplate.queryForObject(
                "SELECT storage_key FROM community_comment_photos WHERE id = ?", String.class,
                UUID.fromString(readJson(upload(other, otherCommentId, "other-clean.png", "image/png", pngBytes()))
                        .get("id").asText()));
        scanner.reset(StubAntivirusScanner.Mode.INFECTED);
        expectError(upload(other, otherCommentId, "other-infected.png", "image/png", pngBytes()),
                422, "file_infected");
        String otherQuarantineKey = jdbcTemplate.queryForObject(
                "SELECT storage_key FROM quarantined_files WHERE community_comment_id = ?::uuid AND status = 'QUARANTINED'",
                String.class, UUID.fromString(otherCommentId));
        assertThat(objectExists(otherPhotoKey)).isTrue();
        assertThat(objectExists(otherQuarantineKey)).isTrue();
        mockMvc.perform(post("/api/v1/me/delete")
                        .header(AUTH, other.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("password", PASSWORD, "confirmation", "УДАЛИТЬ"))))
                .andExpect(status().isNoContent());
        assertThat(count("SELECT count(*) FROM community_comment_photos WHERE owner_id = ?::uuid", other.id())).isZero();
        assertThat(count("SELECT count(*) FROM quarantined_files WHERE community_comment_id = ?::uuid",
                UUID.fromString(otherCommentId))).isZero();
        assertThat(objectExists(otherPhotoKey)).isFalse();
        assertThat(objectExists(otherQuarantineKey)).isFalse();
    }

    private record Account(String id, String email, String bearer) {
    }

    private Account register(String prefix) throws Exception {
        String email = "p210-" + prefix + "-" + seq.getAndIncrement() + "@example.com";
        String token = AuthTestSupport.registerVerified(mockMvc, objectMapper, jdbcTemplate, email);
        String id = jdbcTemplate.queryForObject(
                "SELECT id::text FROM app_users WHERE email = ?", String.class, email);
        return new Account(id, email, "Bearer " + token);
    }

    private Account registerAndOnboard(String prefix) throws Exception {
        Account account = register(prefix);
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
        return readJson(result).get("id").asText();
    }

    private void approvePost(String postId, Account moderator) throws Exception {
        mockMvc.perform(post("/api/v1/moderation/community-posts/" + postId + "/approve")
                        .header(AUTH, moderator.bearer()))
                .andExpect(status().isOk());
    }

    private JsonNode createComment(Account author, String postId, String body) throws Exception {
        MvcResult result = postJson("/api/v1/community/posts/" + postId + "/comments",
                Map.of("body", body), author.bearer());
        assertThat(result.getResponse().getStatus()).isEqualTo(201);
        return readJson(result);
    }

    private MvcResult upload(Account author, String commentId, String filename, String mime, byte[] bytes)
            throws Exception {
        var builder = multipart(HttpMethod.POST, "/api/v1/community/comments/" + commentId + "/photos")
                .file(new MockMultipartFile("file", filename, mime, bytes));
        if (author != null) {
            builder.header(AUTH, author.bearer());
        }
        return mockMvc.perform(builder).andReturn();
    }

    private MvcResult deletePhoto(Account author, String commentId, String photoId) throws Exception {
        return mockMvc.perform(delete("/api/v1/community/comments/" + commentId + "/photos/" + photoId)
                        .header(AUTH, author.bearer()))
                .andReturn();
    }

    private MvcResult postJson(String path, Object body, String bearer) throws Exception {
        return mockMvc.perform(post(path)
                        .header(AUTH, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body)))
                .andReturn();
    }

    private void expectError(MvcResult result, int status, String code) throws Exception {
        assertThat(result.getResponse().getStatus()).isEqualTo(status);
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

    private long count(String query, Object... args) {
        Long value = jdbcTemplate.queryForObject(query, Long.class, args);
        return value == null ? 0 : value;
    }

    private byte[] pngBytes() {
        return Base64.getDecoder().decode(PNG_BASE64);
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
                lastFailure = new IllegalStateException("Presigned GET returned " + response.statusCode());
            } catch (Exception exception) {
                lastFailure = exception;
            }
            Thread.sleep(150L * attempt);
        }
        throw lastFailure == null ? new IllegalStateException("Presigned GET failed") : lastFailure;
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
        byte[] comment = segment(0xFE, "P210_SECRET_COMMENT".getBytes(StandardCharsets.ISO_8859_1));
        return concat(
                new byte[]{(byte) 0xFF, (byte) 0xD8},
                app0,
                app1,
                comment,
                new byte[]{(byte) 0xFF, (byte) 0xDA, 0x00, 0x08, 0x01, 0x01, 0x00, 0x00, 0x3F, 0x00},
                new byte[]{0x00, 0x11, 0x22, 0x33},
                new byte[]{(byte) 0xFF, (byte) 0xD9},
                "P210_SECRET_TRAILING".getBytes(StandardCharsets.ISO_8859_1)
        );
    }
}
