package com.doghood.gallery;

import com.doghood.testsupport.AuthTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "doghood.notifications.scheduling-enabled=false",
        "doghood.files.antivirus.mode=disabled",
        "doghood.rate-limit.enabled=false"
})
@AutoConfigureMockMvc
@Testcontainers
class DogGalleryIntegrationTest {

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

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void galleryUploadsImagesSortsByDateEnforcesRolesDeletesAndExports() throws Exception {
        String ownerEmail = "gallery-owner@example.com";
        String memberEmail = "gallery-member@example.com";
        String adminEmail = "gallery-admin@example.com";
        String outsiderEmail = "gallery-outsider@example.com";
        String owner = register(ownerEmail);
        String member = register(memberEmail);
        String admin = register(adminEmail);
        String outsider = register(outsiderEmail);
        String ownerId = userId(ownerEmail);
        addHouseholdMember(ownerId, userId(memberEmail), "MEMBER");
        addHouseholdMember(ownerId, userId(adminEmail), "FAMILY_ADMIN");
        String dogId = createDog(owner, "Бим");
        String galleryUrl = "/api/v1/dogs/" + dogId + "/gallery";

        // Owner uploads an older photo; caption is trimmed and a signed URL returned.
        MvcResult first = mockMvc.perform(multipart(galleryUrl)
                        .file(new MockMultipartFile("file", "walk.jpg", "image/jpeg", jpegBytes()))
                        .param("caption", "  На прогулке  ")
                        .param("capturedOn", "2026-05-01")
                        .header(AUTH, owner))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.caption").value("На прогулке"))
                .andExpect(jsonPath("$.capturedOn").value("2026-05-01"))
                .andExpect(jsonPath("$.mimeType").value("image/jpeg"))
                .andExpect(jsonPath("$.downloadUrl").isString())
                .andExpect(jsonPath("$.downloadUrlExpiresAt").isString())
                .andReturn();
        JsonNode firstJson = readJson(first);
        String firstId = firstJson.get("id").asText();
        String firstAttachmentId = firstJson.get("attachmentId").asText();
        assertThat(firstJson.has("storageKey")).isFalse();

        // FAMILY_ADMIN uploads a newer photo without a caption/date defaults to today.
        MvcResult second = mockMvc.perform(multipart(galleryUrl)
                        .file(new MockMultipartFile("file", "park.png", "image/png", pngBytes()))
                        .param("capturedOn", "2026-06-10")
                        .header(AUTH, admin))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.caption").value((Object) null))
                .andExpect(jsonPath("$.capturedOn").value("2026-06-10"))
                .andExpect(jsonPath("$.mimeType").value("image/png"))
                .andReturn();
        String secondId = readJson(second).get("id").asText();

        // All household roles read in reverse chronological order.
        mockMvc.perform(get(galleryUrl).header(AUTH, member))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(secondId))
                .andExpect(jsonPath("$[0].capturedOn").value("2026-06-10"))
                .andExpect(jsonPath("$[1].id").value(firstId))
                .andExpect(jsonPath("$[1].caption").value("На прогулке"));

        // MEMBER cannot upload/delete; outsiders cannot see the dog at all.
        mockMvc.perform(multipart(galleryUrl)
                        .file(new MockMultipartFile("file", "member.jpg", "image/jpeg", jpegBytes()))
                        .header(AUTH, member))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete(galleryUrl + "/" + firstId).header(AUTH, member))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(galleryUrl).header(AUTH, outsider))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("dog_not_found"));
        mockMvc.perform(multipart(galleryUrl)
                        .file(new MockMultipartFile("file", "outsider.jpg", "image/jpeg", jpegBytes()))
                        .header(AUTH, outsider))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("dog_not_found"));

        // PDFs, empty files and overlong captions are rejected; nothing is stored.
        mockMvc.perform(multipart(galleryUrl)
                        .file(new MockMultipartFile("file", "doc.pdf", "application/pdf", pdfBytes()))
                        .header(AUTH, owner))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("unsupported_file_type"));
        mockMvc.perform(multipart(galleryUrl)
                        .file(new MockMultipartFile("file", "empty.jpg", "image/jpeg", new byte[0]))
                        .header(AUTH, owner))
                .andExpect(status().isBadRequest());
        mockMvc.perform(multipart(galleryUrl)
                        .file(new MockMultipartFile("file", "long.jpg", "image/jpeg", jpegBytes()))
                        .param("caption", "x".repeat(301))
                        .header(AUTH, owner))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_error"));
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM dog_gallery_photos WHERE dog_id = ?::uuid",
                Integer.class, dogId)).isEqualTo(2);

        // Account export includes gallery metadata (and the attachment row).
        MvcResult exported = mockMvc.perform(get("/api/v1/me/export").header(AUTH, owner))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode export = readJson(exported);
        assertThat(export.get("galleryPhotos").size()).isEqualTo(2);
        assertThat(export.get("galleryPhotos").get(0).get("caption").asText()).isEqualTo("На прогулке");
        assertThat(export.toString()).doesNotContain("storageKey");

        // FAMILY_ADMIN deletes; the attachment row is removed as well; repeat is 404.
        mockMvc.perform(delete(galleryUrl + "/" + firstId).header(AUTH, admin))
                .andExpect(status().isNoContent());
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM attachments WHERE id = ?::uuid",
                Integer.class, firstAttachmentId)).isZero();
        mockMvc.perform(delete(galleryUrl + "/" + firstId).header(AUTH, owner))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("gallery_photo_not_found"));
        mockMvc.perform(get(galleryUrl).header(AUTH, owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(secondId));

        // The gallery is private: a dog without an opt-in public card stays hidden.
        mockMvc.perform(get("/api/v1/public/dogs/" + dogId))
                .andExpect(status().isNotFound());
    }

    private void addHouseholdMember(String ownerId, String memberId, String role) {
        jdbcTemplate.update(
                "INSERT INTO household_members (id, owner_id, member_user_id, role, created_at, updated_at) "
                        + "VALUES (?, ?::uuid, ?::uuid, ?, now(), now())",
                UUID.randomUUID(), ownerId, memberId, role);
    }

    private String register(String email) throws Exception {
        return "Bearer " + AuthTestSupport.registerVerified(mockMvc, objectMapper, jdbcTemplate, email);
    }

    private String createDog(String bearer, String name) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/dogs")
                        .header(AUTH, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", name, "sex", "MALE"))))
                .andExpect(status().isCreated())
                .andReturn();
        return readJson(result).get("id").asText();
    }

    private String userId(String email) {
        return jdbcTemplate.queryForObject(
                "SELECT id::text FROM app_users WHERE email = ?", String.class, email);
    }

    private JsonNode readJson(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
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

    private byte[] pdfBytes() {
        return "%PDF-1.4\n1 0 obj\n<<>>\nendobj\ntrailer\n<<>>\n%%EOF\n".getBytes(StandardCharsets.US_ASCII);
    }
}
