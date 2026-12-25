package com.doghood.owner;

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
@Import(AuthorProfilesIntegrationTest.ScannerConfig.class)
class AuthorProfilesIntegrationTest {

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
    void profileEditingAvatarFollowsComposedFeedAndErasure() throws Exception {
        scanner.reset(StubAntivirusScanner.Mode.CLEAN);
        Account moderator = register("moderator");
        Account admin = register("admin");
        jdbcTemplate.update("UPDATE app_users SET role = 'MODERATOR' WHERE id = ?::uuid", moderator.id());
        jdbcTemplate.update("UPDATE app_users SET role = 'ADMIN' WHERE id = ?::uuid", admin.id());

        Account author = registerAndOnboard("author", null);
        Account reader = registerAndOnboard("reader", null);
        Account other = registerAndOnboard("other", null);
        Account trusted = register("trusted-badge");
        jdbcTemplate.update("""
                UPDATE app_users
                SET trusted_publisher = true, trusted_source = 'MANUAL', trusted_at = now(), trusted_by = ?::uuid
                WHERE id = ?::uuid
                """, moderator.id(), trusted.id());

        // 1. Defaults and validation.
        JsonNode initial = getJson("/api/v1/me", author.bearer());
        String defaultUsername = initial.get("username").asText();
        assertThat(defaultUsername).matches("^user_[0-9a-f]{12}$");
        assertThat(initial.get("displayName").isNull()).isTrue();
        assertThat(initial.get("bio").isNull()).isTrue();
        assertThat(initial.get("avatar").isNull()).isTrue();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM owner_profiles WHERE username = ?", Integer.class, defaultUsername))
                .isEqualTo(1);

        for (String badUsername : List.of("ab", "-alice", "alice-", "alice..dog", "alice dog", "alice$dog", "алиса")) {
            assertError(patchResult("/api/v1/me/profile", Map.of("username", badUsername), author.bearer()),
                    400, "validation_error");
        }
        assertError(patchResult("/api/v1/me/profile",
                Map.of("username", "alice.dog", "displayName", "x".repeat(81)), author.bearer()),
                400, "validation_error");
        assertError(patchResult("/api/v1/me/profile",
                Map.of("username", "alice.dog", "bio", "x".repeat(301)), author.bearer()),
                400, "validation_error");
        assertError(patchResult("/api/v1/me/profile",
                Map.of("username", "alice.dog", "bio", "bad\u0000bio"), author.bearer()),
                400, "validation_error");
        assertError(patchResult("/api/v1/me/profile", Map.of(), author.bearer()), 400, "validation_error");

        MvcResult updatedResult = patchResult("/api/v1/me/profile", Map.of(
                "username", "Alice.Dog",
                "displayName", "  Алиса Тестовая  ",
                "bio", "  Гуляю с собаками в парке.\nЛюблю фото.  "
        ), author.bearer());
        assertThat(updatedResult.getResponse().getStatus()).isEqualTo(200);
        JsonNode updated = readJson(updatedResult);
        assertThat(updated.get("username").asText()).isEqualTo("alice.dog");
        assertThat(updated.get("displayName").asText()).isEqualTo("Алиса Тестовая");
        assertThat(updated.get("bio").asText()).isEqualTo("Гуляю с собаками в парке.\nЛюблю фото.");
        assertThat(updated.get("avatar").isNull()).isTrue();
        assertError(patchResult("/api/v1/me/profile", Map.of("username", "alice.dog"), other.bearer()),
                409, "username_taken");
        assertThat(patchResult("/api/v1/me/profile",
                Map.of("username", "alice.dog", "displayName", "Алиса", "bio", ""), author.bearer())
                .getResponse().getStatus()).isEqualTo(200);
        assertThat(getJson("/api/v1/me", author.bearer()).get("bio").isNull()).isTrue();

        MvcResult publicResult = mockMvc.perform(get("/api/v1/profiles/ALICE.DOG"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("alice.dog"))
                .andExpect(jsonPath("$.displayName").value("Алиса"))
                .andExpect(jsonPath("$.bio").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.trustedPublisher").value(false))
                .andExpect(jsonPath("$.avatar").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.postsCount").value(0))
                .andExpect(jsonPath("$.followersCount").value(0))
                .andExpect(jsonPath("$.followingCount").value(0))
                .andExpect(jsonPath("$.following").value(false))
                .andExpect(jsonPath("$.self").value(false))
                .andReturn();
        assertThat(publicResult.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain(author.email(), author.id(), MOSCOW_CITY_ID, "trustedSource", "phone", "\"role\"");
        profileError(mockMvc.perform(get("/api/v1/profiles/no-such-user")).andReturn());

        String trustedUsername = getJson("/api/v1/me", trusted.bearer()).get("username").asText();
        MvcResult trustedPublic = mockMvc.perform(get("/api/v1/profiles/" + trustedUsername))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trustedPublisher").value(true))
                .andExpect(jsonPath("$.self").value(false))
                .andReturn();
        assertThat(trustedPublic.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("MANUAL", "trustedSource", "trustedBy", trusted.email(), trusted.id());

        // 2. Avatar upload: validation, AV/EXIF stripping, replacement, quarantine, public URL.
        assertError(putAvatar(author, "doc.pdf", "application/pdf", "%PDF-1.4 test".getBytes(StandardCharsets.US_ASCII)),
                400, "unsupported_file_type");
        assertError(putAvatar(author, "empty.jpg", "image/jpeg", new byte[0]), 400, "empty_file");

        byte[] jpegRaw = jpegWithSecrets("AVATAR_SECRET_GPS");
        MvcResult firstAvatar = putAvatar(author, "private-avatar-name.jpg", "image/jpeg", jpegRaw);
        assertThat(firstAvatar.getResponse().getStatus()).isEqualTo(200);
        String firstAvatarText = firstAvatar.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(firstAvatarText)
                .doesNotContain("storageKey", "storage_key", "private-avatar-name", "AVATAR_SECRET_GPS")
                .doesNotContain("AVATAR_SECRET_COMMENT", "AVATAR_SECRET_TRAILING");
        JsonNode firstAvatarJson = readJson(firstAvatar).get("avatar");
        assertThat(firstAvatarJson.get("mimeType").asText()).isEqualTo("image/jpeg");
        String firstAvatarKey = sqlString("SELECT storage_key FROM profile_avatars WHERE user_id = ?::uuid", author.id());
        assertThat(firstAvatarKey).matches("^[0-9a-f-]{36}\\.jpg$").doesNotContain("private-avatar-name");
        assertThat(objectExists(firstAvatarKey)).isTrue();
        byte[] storedAvatarJpeg = fetch(firstAvatarJson.get("downloadUrl").asText());
        assertThat(storedAvatarJpeg).startsWith((byte) 0xFF, (byte) 0xD8);
        assertThat(new String(storedAvatarJpeg, StandardCharsets.ISO_8859_1))
                .doesNotContain("Exif", "AVATAR_SECRET_GPS", "AVATAR_SECRET_COMMENT", "AVATAR_SECRET_TRAILING");
        Map<String, Object> avatarRow = jdbcTemplate.queryForMap(
                "SELECT user_id, metadata_stripped, antivirus_checked_at, size_bytes FROM profile_avatars WHERE user_id = ?::uuid",
                author.id());
        assertThat(avatarRow.get("metadata_stripped")).isEqualTo(true);
        assertThat(avatarRow.get("antivirus_checked_at")).isNotNull();
        assertThat(((Number) avatarRow.get("size_bytes")).longValue()).isEqualTo(storedAvatarJpeg.length);

        byte[] png = pngBytes();
        MvcResult replacedAvatar = putAvatar(author, "second-avatar.png", "image/png", png);
        assertThat(replacedAvatar.getResponse().getStatus()).isEqualTo(200);
        JsonNode replacedJson = readJson(replacedAvatar).get("avatar");
        assertThat(replacedJson.get("mimeType").asText()).isEqualTo("image/png");
        String avatarKey = sqlString("SELECT storage_key FROM profile_avatars WHERE user_id = ?::uuid", author.id());
        assertThat(avatarKey).isNotEqualTo(firstAvatarKey).endsWith(".png");
        assertThat(objectExists(firstAvatarKey)).isFalse();
        assertThat(objectExists(avatarKey)).isTrue();
        assertThat(fetch(replacedJson.get("downloadUrl").asText())).isEqualTo(png);
        JsonNode publicWithAvatar = readJson(mockMvc.perform(get("/api/v1/profiles/alice.dog"))
                .andExpect(status().isOk())
                .andReturn());
        assertThat(fetch(publicWithAvatar.get("avatar").get("downloadUrl").asText())).isEqualTo(png);
        assertThat(publicWithAvatar.toString()).doesNotContain("storageKey", "second-avatar");

        scanner.reset(StubAntivirusScanner.Mode.INFECTED);
        MvcResult infectedAvatar = putAvatar(author, "infected-avatar.jpg", "image/jpeg",
                jpegWithSecrets("INFECTED_AVATAR_SECRET"));
        assertError(infectedAvatar, 422, "file_infected");
        assertThat(infectedAvatar.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("infected-avatar.jpg", "quarantine/", "Eicar", "INFECTED_AVATAR_SECRET");
        assertThat(sqlString("SELECT storage_key FROM profile_avatars WHERE user_id = ?::uuid", author.id()))
                .isEqualTo(avatarKey);
        Map<String, Object> quarantine = jdbcTemplate.queryForMap("""
                SELECT id, owner_id, storage_key, status, signature, dog_id, lost_pet_report_id,
                       community_post_id, avatar_user_id
                FROM quarantined_files WHERE avatar_user_id = ?::uuid
                """, author.id());
        UUID quarantineId = (UUID) quarantine.get("id");
        String quarantineKey = (String) quarantine.get("storage_key");
        assertThat(quarantine.get("owner_id").toString()).isEqualTo(author.id());
        assertThat(quarantine.get("avatar_user_id").toString()).isEqualTo(author.id());
        assertThat(quarantine.get("status")).isEqualTo("QUARANTINED");
        assertThat(quarantine.get("signature")).isEqualTo("Eicar-Test-Signature");
        assertThat(quarantine.get("dog_id")).isNull();
        assertThat(quarantine.get("lost_pet_report_id")).isNull();
        assertThat(quarantine.get("community_post_id")).isNull();
        assertThat(quarantineKey).startsWith("quarantine/");
        assertThat(objectExists(quarantineKey)).isTrue();
        MvcResult adminList = mockMvc.perform(get("/api/v1/admin/quarantine")
                        .param("status", "QUARANTINED")
                        .header(AUTH, admin.bearer()))
                .andExpect(status().isOk())
                .andReturn();
        String adminText = adminList.getResponse().getContentAsString(StandardCharsets.UTF_8);
        JsonNode adminItem = findById(readJson(adminList).get("items"), quarantineId.toString());
        assertThat(adminItem.get("avatarUserId").asText()).isEqualTo(author.id());
        assertThat(adminItem.get("dogId").isNull()).isTrue();
        assertThat(adminItem.get("lostPetReportId").isNull()).isTrue();
        assertThat(adminItem.get("communityPostId").isNull()).isTrue();
        assertThat(adminText).doesNotContain("storageKey", "storage_key", "quarantine/", "infected-avatar.jpg");
        assertError(mockMvc.perform(get("/api/v1/admin/quarantine").header(AUTH, author.bearer())).andReturn(),
                403, "forbidden");
        assertThat(mockMvc.perform(post("/api/v1/admin/quarantine/" + quarantineId + "/purge")
                        .header(AUTH, admin.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PURGED"))
                .andReturn().getResponse().getStatus()).isEqualTo(200);
        assertThat(objectExists(quarantineKey)).isFalse();
        scanner.reset(StubAntivirusScanner.Mode.CLEAN);
        assertThat(fetch(getJson("/api/v1/me", author.bearer()).get("avatar").get("downloadUrl").asText()))
                .isEqualTo(png);

        // 3. Feed accounts, follows and published posts.
        Account nskAuthor = registerAndOnboard("nsk", "Новосибирск");
        Account followedAuthor = registerAndOnboard("followed", null);
        Account oldCityAuthor = registerAndOnboard("old-city", null);
        Account newCityAuthor = registerAndOnboard("new-city", null);
        String authorUsername = "alice.dog";
        String readerUsername = usernameOf(reader);
        String nskUsername = usernameOf(nskAuthor);
        String followedUsername = usernameOf(followedAuthor);
        String oldCityUsername = usernameOf(oldCityAuthor);
        String newCityUsername = usernameOf(newCityAuthor);
        assertThat(List.of(readerUsername, nskUsername, followedUsername, oldCityUsername, newCityUsername))
                .doesNotHaveDuplicates();

        String authorPost = createAndApprove(author, "Пост автора для ленты и публичного профиля: гуляем в парке.", moderator);
        String otherUsername = usernameOf(other);
        MvcResult commentCreated = postJson("/api/v1/community/posts/" + authorPost + "/comments",
                Map.of("body", "Комментарий другого автора с публичным профилем."), other.bearer());
        assertThat(commentCreated.getResponse().getStatus()).isEqualTo(201);
        JsonNode commentJson = readJson(commentCreated);
        String commentId = commentJson.get("id").asText();
        assertThat(commentJson.get("author").get("username").asText()).isEqualTo(otherUsername);
        assertThat(commentJson.toString()).doesNotContain(other.email(), other.id(), "authorId");
        assertThat(mockMvc.perform(post("/api/v1/moderation/community-comments/" + commentId + "/approve")
                        .header(AUTH, moderator.bearer()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getStatus()).isEqualTo(200);
        MvcResult publicComments = mockMvc.perform(get("/api/v1/community/posts/" + authorPost + "/comments"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].author.username").value(otherUsername))
                .andExpect(jsonPath("$.items[0].author.trustedPublisher").value(false))
                .andReturn();
        assertThat(publicComments.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain(other.email(), other.id(), "authorId");
        String oldCityPost = createAndApprove(oldCityAuthor, "Старый городской пост: прогулка у реки и новые знакомства.", moderator);
        String newCityPost = createAndApprove(newCityAuthor, "Новый городской пост: ищем компанию для утренней прогулки.", moderator);
        String followedPost = createAndApprove(followedAuthor, "Пост автора из подписок: делимся маршрутом выходного дня.", moderator);
        String nskPost = createAndApprove(nskAuthor, "Пост из Новосибирска: зимние прогулки с собакой по снегу.", moderator);
        String readerOwnPost = createAndApprove(reader, "Собственный пост читателя: он остаётся в «Моих публикациях».", moderator);

        String pendingFollowedPost = createPost(followedAuthor, "Публикация на модерации не попадает в публичный профиль.");
        String rejectedFollowedPost = createPost(followedAuthor, "Отклонённая публикация не попадает в публичный профиль.");
        assertThat(mockMvc.perform(post("/api/v1/moderation/community-posts/" + rejectedFollowedPost + "/reject")
                        .header(AUTH, moderator.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("reason", "SPAM", "comment", "Проверка профиля."))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getStatus()).isEqualTo(200);

        // Follow/unfollow/idempotency/auth/self rules.
        MvcResult followAuthor = follow(reader, authorUsername, true);
        assertThat(followAuthor.getResponse().getStatus()).isEqualTo(200);
        JsonNode followAuthorJson = readJson(followAuthor);
        assertThat(followAuthorJson.get("following").asBoolean()).isTrue();
        assertThat(followAuthorJson.get("followersCount").asLong()).isEqualTo(1L);
        assertThat(followAuthorJson.get("followingCount").asLong()).isEqualTo(0L);
        JsonNode followAgain = readJson(follow(reader, authorUsername, true));
        assertThat(followAgain.get("following").asBoolean()).isTrue();
        assertThat(followAgain.get("followersCount").asLong()).isEqualTo(1L);
        assertThat(sqlInt("SELECT count(*) FROM author_follows WHERE follower_id = ?::uuid AND followee_id = ?::uuid",
                reader.id(), author.id())).isEqualTo(1);
        JsonNode followNsk = readJson(follow(reader, nskUsername, true));
        assertThat(followNsk.get("following").asBoolean()).isTrue();
        assertThat(followNsk.get("followersCount").asLong()).isEqualTo(1L);
        JsonNode followFollowed = readJson(follow(reader, followedUsername, true));
        assertThat(followFollowed.get("followersCount").asLong()).isEqualTo(1L);
        assertThat(readJson(follow(author, nskUsername, true)).get("following").asBoolean()).isTrue();

        assertError(follow(author, authorUsername, true), 400, "follow_self");
        assertError(follow(author, authorUsername, false), 400, "follow_self");
        assertError(mockMvc.perform(post("/api/v1/profiles/" + authorUsername + "/follow")).andReturn(),
                401, "unauthenticated");
        assertError(follow(reader, "missing.user", true), 404, "profile_not_found");
        assertError(follow(reader, "missing.user", false), 404, "profile_not_found");

        JsonNode readerFollowingAuthor = readJson(mockMvc.perform(get("/api/v1/profiles/" + authorUsername)
                        .header(AUTH, reader.bearer()))
                .andExpect(status().isOk())
                .andReturn());
        assertThat(readerFollowingAuthor.get("following").asBoolean()).isTrue();
        assertThat(readerFollowingAuthor.get("self").asBoolean()).isFalse();
        assertThat(readerFollowingAuthor.get("followersCount").asLong()).isEqualTo(1L);
        assertThat(readerFollowingAuthor.get("followingCount").asLong()).isEqualTo(1L);
        assertThat(readerFollowingAuthor.get("postsCount").asLong()).isEqualTo(1L);
        JsonNode selfProfile = readJson(mockMvc.perform(get("/api/v1/profiles/" + authorUsername)
                        .header(AUTH, author.bearer()))
                .andExpect(status().isOk())
                .andReturn());
        assertThat(selfProfile.get("self").asBoolean()).isTrue();
        assertThat(selfProfile.get("following").asBoolean()).isFalse();

        // Public profile grid contains only published posts, never pending/rejected ones.
        MvcResult profilePosts = mockMvc.perform(get("/api/v1/profiles/" + followedUsername + "/posts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(followedPost))
                .andExpect(jsonPath("$.items[0].author.username").value(followedUsername))
                .andExpect(jsonPath("$.items[0].feedSource").value(org.hamcrest.Matchers.nullValue()))
                .andReturn();
        String profilePostsText = profilePosts.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(profilePostsText)
                .doesNotContain(pendingFollowedPost, rejectedFollowedPost)
                .doesNotContain("authorId", followedAuthor.email(), followedAuthor.id(), "storageKey");
        assertThat(readJson(mockMvc.perform(get("/api/v1/profiles/" + followedUsername))
                        .andExpect(status().isOk())
                        .andReturn())
                .get("postsCount").asLong()).isEqualTo(1L);

        // Composed feed=for-you: following first (all cities), then city recommendations.
        JsonNode feed1 = getJson("/api/v1/community/posts?feed=for-you&limit=2&offset=0", reader.bearer());
        assertThat(feed1.get("total").asLong()).isEqualTo(5L);
        assertThat(feed1.get("limit").asInt()).isEqualTo(2);
        assertThat(feed1.get("offset").asInt()).isEqualTo(0);
        assertThat(itemIds(feed1)).containsExactly(nskPost, followedPost);
        assertThat(itemSources(feed1)).containsExactly("FOLLOWING", "FOLLOWING");
        assertThat(feed1.get("items").get(0).get("author").get("username").asText()).isEqualTo(nskUsername);
        assertThat(feed1.get("items").get(1).get("author").get("username").asText()).isEqualTo(followedUsername);
        assertThat(objectMapper.writeValueAsString(feed1))
                .doesNotContain("authorId", reader.email(), nskAuthor.email(), nskAuthor.id());

        JsonNode feed2 = getJson("/api/v1/community/posts?feed=for-you&limit=2&offset=2", reader.bearer());
        assertThat(itemIds(feed2)).containsExactly(authorPost, newCityPost);
        assertThat(itemSources(feed2)).containsExactly("FOLLOWING", "CITY_RECOMMENDED");
        assertThat(feed2.get("items").get(1).get("author").get("username").asText()).isEqualTo(newCityUsername);
        JsonNode feed3 = getJson("/api/v1/community/posts?feed=for-you&limit=2&offset=4", reader.bearer());
        assertThat(itemIds(feed3)).containsExactly(oldCityPost);
        assertThat(itemSources(feed3)).containsExactly("CITY_RECOMMENDED");
        JsonNode feedEmpty = getJson("/api/v1/community/posts?feed=for-you&limit=2&offset=5", reader.bearer());
        assertThat(feedEmpty.get("total").asLong()).isEqualTo(5L);
        assertThat(feedEmpty.get("items").size()).isZero();
        JsonNode feedMiddle = getJson("/api/v1/community/posts?feed=for-you&limit=1&offset=1", reader.bearer());
        assertThat(itemIds(feedMiddle)).containsExactly(followedPost);
        assertThat(itemSources(feedMiddle)).containsExactly("FOLLOWING");

        // Legacy default city feed for signed-in callers is unchanged and includes own posts.
        JsonNode legacyFeed = getJson("/api/v1/community/posts?limit=10", reader.bearer());
        assertThat(legacyFeed.get("total").asLong()).isEqualTo(5L);
        assertThat(legacyFeed.get("items").get(0).get("id").asText()).isEqualTo(readerOwnPost);
        assertThat(itemSources(legacyFeed)).containsOnly("CITY");
        assertThat(legacyFeed.get("items").get(0).get("author").get("username").asText()).isEqualTo(readerUsername);

        assertError(mockMvc.perform(get("/api/v1/community/posts").param("feed", "for-you")).andReturn(),
                401, "unauthenticated");
        assertError(mockMvc.perform(get("/api/v1/community/posts")
                        .param("feed", "unknown")
                        .header(AUTH, reader.bearer()))
                .andReturn(), 400, "invalid_filter");

        // 4. Blocking removes follows, hides profile and excludes the author from the feed.
        MvcResult blockResult = postJson("/api/v1/blocks",
                Map.of("targetType", "COMMUNITY_POST", "targetId", nskPost), reader.bearer());
        assertThat(blockResult.getResponse().getStatus()).isEqualTo(201);
        assertThat(sqlInt("SELECT count(*) FROM author_follows WHERE follower_id = ?::uuid AND followee_id = ?::uuid",
                reader.id(), nskAuthor.id())).isZero();
        assertThat(sqlInt("SELECT count(*) FROM author_follows WHERE follower_id = ?::uuid AND followee_id = ?::uuid",
                author.id(), nskAuthor.id())).isEqualTo(1);
        assertThat(sqlInt("SELECT count(*) FROM author_follows WHERE followee_id = ?::uuid", nskAuthor.id())).isEqualTo(1);
        assertError(mockMvc.perform(get("/api/v1/profiles/" + nskUsername).header(AUTH, reader.bearer())).andReturn(),
                404, "profile_not_found");
        assertError(mockMvc.perform(get("/api/v1/profiles/" + nskUsername + "/posts").header(AUTH, reader.bearer())).andReturn(),
                404, "profile_not_found");
        assertError(follow(reader, nskUsername, true), 404, "profile_not_found");
        assertError(follow(reader, nskUsername, false), 404, "profile_not_found");
        mockMvc.perform(get("/api/v1/profiles/" + nskUsername))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(nskUsername));
        mockMvc.perform(get("/api/v1/profiles/" + nskUsername + "/posts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1));

        JsonNode feedAfterBlock = getJson("/api/v1/community/posts?feed=for-you&limit=10", reader.bearer());
        assertThat(feedAfterBlock.get("total").asLong()).isEqualTo(4L);
        assertThat(itemIds(feedAfterBlock)).containsExactly(followedPost, authorPost, newCityPost, oldCityPost);
        assertThat(itemSources(feedAfterBlock)).containsExactly("FOLLOWING", "FOLLOWING", "CITY_RECOMMENDED", "CITY_RECOMMENDED");
        assertThat(objectMapper.writeValueAsString(feedAfterBlock)).doesNotContain(nskPost);

        JsonNode blocks = getJson("/api/v1/blocks", reader.bearer());
        String blockId = blocks.get(0).get("id").asText();
        assertThat(mockMvc.perform(delete("/api/v1/blocks/" + blockId).header(AUTH, reader.bearer()))
                .andExpect(status().isNoContent()).andReturn().getResponse().getStatus()).isEqualTo(204);
        JsonNode nskAfterUnblock = readJson(mockMvc.perform(get("/api/v1/profiles/" + nskUsername)
                        .header(AUTH, reader.bearer()))
                .andExpect(status().isOk())
                .andReturn());
        assertThat(nskAfterUnblock.get("following").asBoolean()).isFalse();

        // 5. Export includes public profile fields, avatar link and own following list.
        MvcResult export = mockMvc.perform(get("/api/v1/me/export").header(AUTH, author.bearer()))
                .andExpect(status().isOk())
                .andReturn();
        String exportText = export.getResponse().getContentAsString(StandardCharsets.UTF_8);
        JsonNode exportJson = readJson(export);
        assertThat(exportJson.path("account").path("username").asText()).isEqualTo("alice.dog");
        assertThat(exportJson.path("account").path("displayName").asText()).isEqualTo("Алиса");
        assertThat(exportJson.path("account").path("bio").isNull()).isTrue();
        assertThat(exportJson.path("account").path("avatar").path("mimeType").asText()).isEqualTo("image/png");
        assertThat(fetch(exportJson.path("account").path("avatar").path("downloadUrl").asText())).isEqualTo(png);
        assertThat(exportJson.path("authorFollowing").size()).isEqualTo(1);
        assertThat(exportJson.path("authorFollowing").get(0).path("username").asText()).isEqualTo(nskUsername);
        assertThat(exportJson.path("communityPosts").size()).isEqualTo(1);
        assertThat(exportText)
                .doesNotContain("storageKey", "storage_key", "profile_avatars", "private-avatar-name", "second-avatar")
                .doesNotContain(nskAuthor.email(), nskAuthor.id(), "AVATAR_SECRET_GPS");

        // 6. Own avatar deletion is idempotent and removes the private object.
        JsonNode afterDeleteAvatar = readJson(mockMvc.perform(delete("/api/v1/me/profile/avatar")
                        .header(AUTH, author.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.avatar").value(org.hamcrest.Matchers.nullValue()))
                .andReturn());
        assertThat(afterDeleteAvatar.get("username").asText()).isEqualTo("alice.dog");
        assertThat(objectExists(avatarKey)).isFalse();
        assertThat(mockMvc.perform(delete("/api/v1/me/profile/avatar").header(AUTH, author.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.avatar").value(org.hamcrest.Matchers.nullValue()))
                .andReturn().getResponse().getStatus()).isEqualTo(200);
        assertThat(readJson(mockMvc.perform(get("/api/v1/profiles/alice.dog"))
                        .andExpect(status().isOk())
                        .andReturn()).get("avatar").isNull()).isTrue();

        // 7. Erasing an account removes its avatar, quarantine objects, follows and posts.
        MvcResult followedAvatar = putAvatar(followedAuthor, "followed-avatar.png", "image/png", png);
        assertThat(followedAvatar.getResponse().getStatus()).isEqualTo(200);
        String followedAvatarKey = sqlString(
                "SELECT storage_key FROM profile_avatars WHERE user_id = ?::uuid", followedAuthor.id());
        assertThat(objectExists(followedAvatarKey)).isTrue();
        scanner.reset(StubAntivirusScanner.Mode.INFECTED);
        assertError(putAvatar(followedAuthor, "followed-infected.jpg", "image/jpeg",
                jpegWithSecrets("ERASED_AVATAR_SECRET")), 422, "file_infected");
        Map<String, Object> followedQuarantine = jdbcTemplate.queryForMap(
                "SELECT id, storage_key FROM quarantined_files WHERE avatar_user_id = ?::uuid", followedAuthor.id());
        String followedQuarantineKey = (String) followedQuarantine.get("storage_key");
        assertThat(objectExists(followedQuarantineKey)).isTrue();
        scanner.reset(StubAntivirusScanner.Mode.CLEAN);
        assertThat(mockMvc.perform(post("/api/v1/me/delete")
                        .header(AUTH, followedAuthor.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("password", PASSWORD, "confirmation", "УДАЛИТЬ"))))
                .andExpect(status().isNoContent())
                .andReturn().getResponse().getStatus()).isEqualTo(204);
        profileError(mockMvc.perform(get("/api/v1/profiles/" + followedUsername)).andReturn());
        assertThat(sqlInt("SELECT count(*) FROM profile_avatars WHERE user_id = ?::uuid", followedAuthor.id())).isZero();
        assertThat(sqlInt("SELECT count(*) FROM quarantined_files WHERE avatar_user_id = ?::uuid", followedAuthor.id())).isZero();
        assertThat(sqlInt("SELECT count(*) FROM author_follows WHERE follower_id = ?::uuid OR followee_id = ?::uuid",
                followedAuthor.id(), followedAuthor.id())).isZero();
        assertThat(sqlInt("SELECT count(*) FROM community_posts WHERE author_id = ?::uuid", followedAuthor.id())).isZero();
        assertThat(objectExists(followedAvatarKey)).isFalse();
        assertThat(objectExists(followedQuarantineKey)).isFalse();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT deleted_at IS NOT NULL FROM app_users WHERE id = ?::uuid", Boolean.class, followedAuthor.id()))
                .isTrue();
        assertThat(readJson(mockMvc.perform(get("/api/v1/community/posts?feed=for-you&limit=10")
                        .header(AUTH, reader.bearer()))
                .andExpect(status().isOk())
                .andReturn()).get("total").asLong()).isEqualTo(3L);
    }

    private void profileError(MvcResult result) throws Exception {
        assertThat(result.getResponse().getStatus()).isEqualTo(404);
        assertThat(readJson(result).get("code").asText()).isEqualTo("profile_not_found");
    }

    private JsonNode getJson(String path, String bearer) throws Exception {
        return readJson(mockMvc.perform(get(path).header(AUTH, bearer))
                .andExpect(status().isOk())
                .andReturn());
    }

    private MvcResult postJson(String path, Object body, String bearer) throws Exception {
        return mockMvc.perform(post(path)
                        .header(AUTH, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body)))
                .andReturn();
    }

    private MvcResult patchResult(String path, Object body, String bearer) throws Exception {
        return mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch(path)
                        .header(AUTH, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body)))
                .andReturn();
    }

    private MvcResult follow(Account account, String username, boolean follow) throws Exception {
        var builder = follow ? post("/api/v1/profiles/" + username + "/follow")
                : delete("/api/v1/profiles/" + username + "/follow");
        return mockMvc.perform(builder.header(AUTH, account.bearer())).andReturn();
    }

    private MvcResult putAvatar(Account account, String filename, String mime, byte[] bytes) throws Exception {
        return mockMvc.perform(multipart(HttpMethod.PUT, "/api/v1/me/profile/avatar")
                        .file(new MockMultipartFile("file", filename, mime, bytes))
                        .header(AUTH, account.bearer()))
                .andReturn();
    }

    private String createPost(Account author, String body) throws Exception {
        MvcResult result = postJson("/api/v1/community/posts", Map.of("body", body), author.bearer());
        assertThat(result.getResponse().getStatus()).isEqualTo(201);
        JsonNode json = readJson(result);
        assertThat(json.get("status").asText()).isEqualTo("NEEDS_REVIEW");
        return json.get("id").asText();
    }

    private String createAndApprove(Account author, String body, Account moderator) throws Exception {
        String id = createPost(author, body);
        assertThat(mockMvc.perform(post("/api/v1/moderation/community-posts/" + id + "/approve")
                        .header(AUTH, moderator.bearer()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getStatus()).isEqualTo(200);
        return id;
    }

    private List<String> itemIds(JsonNode page) {
        List<String> ids = new java.util.ArrayList<>();
        for (JsonNode item : page.get("items")) {
            ids.add(item.get("id").asText());
        }
        return ids;
    }

    private List<String> itemSources(JsonNode page) {
        List<String> sources = new java.util.ArrayList<>();
        for (JsonNode item : page.get("items")) {
            sources.add(item.get("feedSource").asText());
        }
        return sources;
    }

    private JsonNode findById(JsonNode items, String id) {
        for (JsonNode item : items) {
            if (id.equals(item.path("id").asText())) {
                return item;
            }
        }
        throw new AssertionError("Item not found: " + id);
    }

    private void assertError(MvcResult result, int status, String code) throws Exception {
        assertThat(result.getResponse().getStatus()).isEqualTo(status);
        assertThat(readJson(result).get("code").asText()).isEqualTo(code);
    }

    private record Account(String id, String email, String bearer) {
    }

    private Account register(String prefix) throws Exception {
        String email = "p29-" + prefix + "-" + seq.getAndIncrement() + "@example.com";
        String token = AuthTestSupport.registerVerified(mockMvc, objectMapper, jdbcTemplate, email);
        String id = jdbcTemplate.queryForObject(
                "SELECT id::text FROM app_users WHERE email = ?", String.class, email);
        return new Account(id, email, "Bearer " + token);
    }

    private Account registerAndOnboard(String prefix, String cityQuery) throws Exception {
        Account account = register(prefix);
        String cityId = MOSCOW_CITY_ID;
        if (cityQuery != null) {
            MvcResult cities = mockMvc.perform(get("/api/v1/cities")
                            .header(AUTH, account.bearer())
                            .param("q", cityQuery))
                    .andExpect(status().isOk())
                    .andReturn();
            cityId = readJson(cities).get(0).get("id").asText();
        }
        mockMvc.perform(patch("/api/v1/me/onboarding")
                        .header(AUTH, account.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("cityId", cityId, "locale", "ru"))))
                .andExpect(status().isOk());
        return account;
    }

    private String usernameOf(Account account) throws Exception {
        return getJson("/api/v1/me", account.bearer()).get("username").asText();
    }

    private String sqlString(String query, Object... args) {
        return jdbcTemplate.queryForObject(query, String.class, args);
    }

    private long sqlInt(String query, Object... args) {
        Long value = jdbcTemplate.queryForObject(query, Long.class, args);
        return value == null ? 0 : value;
    }

    private JsonNode readJson(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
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
        byte[] comment = segment(0xFE, "AVATAR_SECRET_COMMENT".getBytes(StandardCharsets.ISO_8859_1));
        return concat(
                new byte[]{(byte) 0xFF, (byte) 0xD8},
                app0,
                app1,
                comment,
                new byte[]{(byte) 0xFF, (byte) 0xDA, 0x00, 0x08, 0x01, 0x01, 0x00, 0x00, 0x3F, 0x00},
                new byte[]{0x00, 0x11, 0x22, 0x33},
                new byte[]{(byte) 0xFF, (byte) 0xD9},
                "AVATAR_SECRET_TRAILING".getBytes(StandardCharsets.ISO_8859_1)
        );
    }
}
