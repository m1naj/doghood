package com.doghood.owner;

import com.doghood.filesecurity.antivirus.AntivirusScanner;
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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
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
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest(properties = {
        "doghood.notifications.scheduling-enabled=false",
        "doghood.rate-limit.enabled=false",
        "doghood.places.demo-fixtures-enabled=false"
})
@AutoConfigureMockMvc
@Testcontainers
@Import(AuthorLinksIntegrationTest.ScannerConfig.class)
class AuthorLinksIntegrationTest {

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
        AntivirusScanner stubAntivirusScanner() {
            return content -> AntivirusScanner.ScanResult.clean();
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final AtomicInteger seq = new AtomicInteger(1);

    @Test
    void publicAuthorSummariesLinkReviewsCommentsLostPetsAndDogCardsAndStayAnonymousInModeration() throws Exception {
        Account reviewer = registerAndOnboard("reviewer");
        Account commenter = registerAndOnboard("commenter");
        Account lostAuthor = registerAndOnboard("lost-author");
        Account dogOwner = registerAndOnboard("dog-owner");
        Account viewer = registerAndOnboard("viewer");
        Account moderator = registerAndOnboard("moderator");
        Account admin = register("admin");
        jdbcTemplate.update("UPDATE app_users SET role = 'MODERATOR' WHERE id = ?::uuid", moderator.id());
        jdbcTemplate.update("UPDATE app_users SET role = 'ADMIN' WHERE id = ?::uuid", admin.id());

        updateProfile(reviewer, "alice.reviews", "Алиса Отзывная");
        updateProfile(commenter, "bob.comments", "Борис Комментатор");
        updateProfile(lostAuthor, "carol.lost", "Кэрол Потеряшкина");
        updateProfile(dogOwner, "dave.dogs", "Дмитрий Собачник");
        MvcResult trustResult = patchJson("/api/v1/admin/users/" + commenter.id() + "/trust",
                Map.of("trusted", true), admin);
        assertThat(trustResult.getResponse().getStatus()).isEqualTo(200);

        // 1. Published place review: author summary on create/mine/public list, no identity leaks.
        String placeId = createPublishedPlace(reviewer, moderator, "Парк для проверки авторских ссылок");
        MvcResult reviewCreate = postJson("/api/v1/places/" + placeId + "/reviews",
                Map.of("rating", 5, "text", "Отличная площадка для прогулок с собакой, есть ограждение."),
                reviewer);
        assertThat(reviewCreate.getResponse().getStatus()).isEqualTo(201);
        JsonNode createdReview = readJson(reviewCreate);
        String reviewId = createdReview.get("id").asText();
        assertAuthor(createdReview.get("author"), "alice.reviews", "Алиса Отзывная", false);

        // Pending review moderation queue remains anonymous.
        MvcResult reviewQueue = mockMvc.perform(get("/api/v1/moderation/queue")
                        .param("type", "PLACE_REVIEW")
                        .header(AUTH, moderator.bearer()))
                .andReturn();
        assertThat(reviewQueue.getResponse().getStatus()).isEqualTo(200);
        JsonNode reviewQueueItem = findById(readJson(reviewQueue).get("items"), reviewId);
        assertThat(reviewQueueItem.get("review").has("author")).isFalse();
        assertThat(reviewQueue.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("alice.reviews", "Алиса Отзывная", reviewer.email(), reviewer.id());

        assertThat(postJson("/api/v1/moderation/reviews/" + reviewId + "/approve", null, moderator)
                .getResponse().getStatus()).isEqualTo(200);
        MvcResult publicReviews = mockMvc.perform(get("/api/v1/places/" + placeId + "/reviews"))
                .andReturn();
        assertThat(publicReviews.getResponse().getStatus()).isEqualTo(200);
        JsonNode publicReview = findById(readJson(publicReviews).get("items"), reviewId);
        assertAuthor(publicReview.get("author"), "alice.reviews", "Алиса Отзывная", false);
        assertNoPrivateAuthorFields(publicReviews, reviewer, commenter);
        assertThat(readJson(mockMvc.perform(get("/api/v1/places/" + placeId + "/reviews/me")
                        .header(AUTH, reviewer.bearer()))
                .andReturn()).get("author").get("username").asText()).isEqualTo("alice.reviews");

        // 2. Trusted place comment auto-publishes with author + trusted badge; own list and public list.
        MvcResult commentCreate = postJson("/api/v1/places/" + placeId + "/comments",
                Map.of("body", "Подтверждаю: утром здесь мало людей и много собак."), commenter);
        assertThat(commentCreate.getResponse().getStatus()).isEqualTo(201);
        JsonNode createdComment = readJson(commentCreate);
        String commentId = createdComment.get("id").asText();
        assertThat(createdComment.get("moderationStatus").asText()).isEqualTo("PUBLISHED");
        assertAuthor(createdComment.get("author"), "bob.comments", "Борис Комментатор", true);
        JsonNode publicComments = readJson(mockMvc.perform(
                get("/api/v1/places/" + placeId + "/comments")).andReturn());
        JsonNode publicComment = findById(publicComments.get("items"), commentId);
        assertAuthor(publicComment.get("author"), "bob.comments", "Борис Комментатор", true);
        JsonNode ownComments = readJson(mockMvc.perform(get("/api/v1/places/" + placeId + "/comments/mine")
                        .header(AUTH, commenter.bearer()))
                .andReturn());
        assertAuthor(ownComments.get(0).get("author"), "bob.comments", "Борис Комментатор", true);
        assertThat(mockMvc.perform(get("/api/v1/places/" + placeId + "/comments"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain(commenter.email(), commenter.id(), "authorId", "storageKey");

        // 3. Published lost-pet report: guest feed/detail and own list; moderation queue remains anonymous.
        MvcResult lostCreate = postJson("/api/v1/lost-pet-reports", Map.of(
                "reportType", "LOST",
                "petName", "Лина",
                "description", "Пропала рыжая собака в ошейнике, очень ласковая, отзывается на кличку.",
                "approximateArea", "Парк у дома, центральный вход"
        ), lostAuthor);
        assertThat(lostCreate.getResponse().getStatus()).isEqualTo(201);
        JsonNode createdLost = readJson(lostCreate);
        String lostId = createdLost.get("id").asText();
        assertAuthor(createdLost.get("author"), "carol.lost", "Кэрол Потеряшкина", false);

        MvcResult lostQueue = mockMvc.perform(get("/api/v1/moderation/queue")
                        .param("type", "LOST_PET_REPORT")
                        .header(AUTH, moderator.bearer()))
                .andReturn();
        assertThat(lostQueue.getResponse().getStatus()).isEqualTo(200);
        JsonNode lostQueueItem = findById(readJson(lostQueue).get("items"), lostId);
        assertThat(lostQueueItem.get("lostPet").has("author")).isFalse();
        assertThat(lostQueue.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("carol.lost", "Кэрол Потеряшкина", lostAuthor.email(), lostAuthor.id());

        assertThat(postJson("/api/v1/moderation/lost-pet-reports/" + lostId + "/approve", null, moderator)
                .getResponse().getStatus()).isEqualTo(200);
        MvcResult lostFeed = mockMvc.perform(get("/api/v1/lost-pet-reports")
                        .param("cityId", MOSCOW_CITY_ID))
                .andReturn();
        assertThat(lostFeed.getResponse().getStatus()).isEqualTo(200);
        JsonNode feedReport = findById(readJson(lostFeed).get("items"), lostId);
        assertAuthor(feedReport.get("author"), "carol.lost", "Кэрол Потеряшкина", false);
        MvcResult lostDetail = mockMvc.perform(get("/api/v1/lost-pet-reports/" + lostId)).andReturn();
        assertThat(lostDetail.getResponse().getStatus()).isEqualTo(200);
        assertAuthor(readJson(lostDetail).get("author"), "carol.lost", "Кэрол Потеряшкина", false);
        JsonNode lostMine = readJson(mockMvc.perform(get("/api/v1/lost-pet-reports/mine")
                        .header(AUTH, lostAuthor.bearer()))
                .andReturn());
        assertAuthor(findById(lostMine, lostId).get("author"), "carol.lost", "Кэрол Потеряшкина", false);
        assertNoPrivateAuthorFields(lostFeed, lostAuthor, lostAuthor);
        assertThat(lostDetail.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain(lostAuthor.email(), lostAuthor.id(), "authorId", "storageKey");

        // 4. Opt-in public dog card: author summary on direct card and city directory.
        MvcResult dogCreate = postJson("/api/v1/dogs", Map.of("name", "Рекс", "sex", "MALE"), dogOwner);
        assertThat(dogCreate.getResponse().getStatus()).isEqualTo(201);
        String dogId = readJson(dogCreate).get("id").asText();
        assertThat(patchJson("/api/v1/dogs/" + dogId + "/visibility",
                Map.of("publicProfile", true), dogOwner).getResponse().getStatus()).isEqualTo(200);
        MvcResult dogCard = mockMvc.perform(get("/api/v1/public/dogs/" + dogId)).andReturn();
        assertThat(dogCard.getResponse().getStatus()).isEqualTo(200);
        assertAuthor(readJson(dogCard).get("author"), "dave.dogs", "Дмитрий Собачник", false);
        MvcResult dogDirectory = mockMvc.perform(get("/api/v1/public/dogs")
                        .param("cityId", MOSCOW_CITY_ID))
                .andReturn();
        assertThat(dogDirectory.getResponse().getStatus()).isEqualTo(200);
        JsonNode directoryDog = findById(readJson(dogDirectory).get("items"), dogId);
        assertAuthor(directoryDog.get("author"), "dave.dogs", "Дмитрий Собачник", false);
        assertThat(dogCard.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain(dogOwner.email(), dogOwner.id(), "ownerId", "authorId", "storageKey");
        assertThat(dogDirectory.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain(dogOwner.email(), dogOwner.id(), "ownerId", "authorId", "storageKey");

        // 5. User-level block hides comment for the blocker; guests still see the author link.
        MvcResult blockComment = postJson("/api/v1/blocks",
                Map.of("targetType", "PLACE_COMMENT", "targetId", commentId), viewer);
        assertThat(blockComment.getResponse().getStatus()).isEqualTo(201);
        JsonNode viewerComments = readJson(mockMvc.perform(get("/api/v1/places/" + placeId + "/comments")
                        .header(AUTH, viewer.bearer()))
                .andReturn());
        assertThat(viewerComments.get("total").asInt()).isZero();
        JsonNode guestComments = readJson(mockMvc.perform(get("/api/v1/places/" + placeId + "/comments"))
                .andReturn());
        assertThat(guestComments.get("total").asInt()).isEqualTo(1);
        assertAuthor(guestComments.get("items").get(0).get("author"), "bob.comments", "Борис Комментатор", true);

        // 6. Admin-disabled author: published review stays visible but author summary is omitted (fallback).
        MvcResult adminBlock = postJson("/api/v1/admin/users/" + reviewer.id() + "/block",
                Map.of("reason", "Проверка скрытия публичного профиля автора"), admin);
        assertThat(adminBlock.getResponse().getStatus()).isEqualTo(200);
        MvcResult reviewsAfterBlock = mockMvc.perform(get("/api/v1/places/" + placeId + "/reviews"))
                .andReturn();
        assertThat(reviewsAfterBlock.getResponse().getStatus()).isEqualTo(200);
        JsonNode hiddenAuthorReview = findById(readJson(reviewsAfterBlock).get("items"), reviewId);
        assertThat(hiddenAuthorReview.has("author")).isTrue();
        assertThat(hiddenAuthorReview.get("author").isNull()).isTrue();
        assertThat(reviewsAfterBlock.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("alice.reviews", "Алиса Отзывная", reviewer.email());

        // 7. Author erasure removes the link/author summary from own content.
        assertThat(postJson("/api/v1/me/delete",
                Map.of("password", PASSWORD, "confirmation", "УДАЛИТЬ"), lostAuthor)
                .getResponse().getStatus()).isEqualTo(204);
        assertThat(mockMvc.perform(get("/api/v1/lost-pet-reports/" + lostId)).andReturn()
                .getResponse().getStatus()).isEqualTo(404);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM lost_pet_reports WHERE id = ?::uuid", Long.class, UUID.fromString(lostId)))
                .isZero();
    }

    private void assertAuthor(JsonNode author, String username, String displayName, boolean trusted) {
        assertThat(author).isNotNull();
        assertThat(author.isObject()).isTrue();
        assertThat(author.get("username").asText()).isEqualTo(username);
        assertThat(author.get("displayName").asText()).isEqualTo(displayName);
        assertThat(author.get("trustedPublisher").asBoolean()).isEqualTo(trusted);
        assertThat(author.get("avatarUrl").isNull()).isTrue();
        assertThat(author.has("id")).isFalse();
        assertThat(author.has("email")).isFalse();
        assertThat(author.has("userId")).isFalse();
    }

    private void assertNoPrivateAuthorFields(MvcResult result, Account first, Account second) throws Exception {
        String text = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(text).doesNotContain(
                first.email(), second.email(), first.id(), second.id(),
                "authorId", "userId", "ownerId", "storageKey", "storage_key");
    }

    private void updateProfile(Account account, String username, String displayName) throws Exception {
        MvcResult result = patchJson("/api/v1/me/profile",
                Map.of("username", username, "displayName", displayName), account);
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        JsonNode body = readJson(result);
        assertThat(body.get("username").asText()).isEqualTo(username);
        assertThat(body.get("displayName").asText()).isEqualTo(displayName);
    }

    private String createPublishedPlace(Account author, Account moderator, String name) throws Exception {
        MvcResult suggestion = postJson("/api/v1/places/suggestions", Map.of(
                "name", name,
                "categorySlug", "park",
                "address", "ул. Авторская, 1",
                "lat", 55.751,
                "lon", 37.618,
                "description", "Синтетическое место для проверки публичных авторских ссылок."
        ), author);
        assertThat(suggestion.getResponse().getStatus()).isEqualTo(201);
        JsonNode body = readJson(suggestion);
        MvcResult approved = postJson(
                "/api/v1/moderation/place-suggestions/" + body.get("id").asText() + "/approve",
                null, moderator);
        assertThat(approved.getResponse().getStatus()).isEqualTo(200);
        return body.get("placeId").asText();
    }

    private Account register(String prefix) throws Exception {
        String email = "p211-" + prefix + "-" + seq.getAndIncrement() + "@example.com";
        String token = AuthTestSupport.registerVerified(mockMvc, objectMapper, jdbcTemplate, email);
        String id = jdbcTemplate.queryForObject(
                "SELECT id::text FROM app_users WHERE email = ?", String.class, email);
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

    private MvcResult postJson(String path, Object body, Account account) throws Exception {
        var request = post(path).header(AUTH, account.bearer());
        if (body != null) {
            request = request.contentType(MediaType.APPLICATION_JSON).content(json(body));
        }
        return mockMvc.perform(request).andReturn();
    }

    private MvcResult patchJson(String path, Object body, Account account) throws Exception {
        return mockMvc.perform(patch(path)
                        .header(AUTH, account.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body)))
                .andReturn();
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    private JsonNode readJson(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private JsonNode findById(JsonNode items, String id) {
        for (JsonNode item : items) {
            if (id.equals(item.path("id").asText())) {
                return item;
            }
        }
        throw new AssertionError("Item not found: " + id);
    }

    private record Account(String id, String email, String bearer) {
    }
}
