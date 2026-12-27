package com.doghood.lostpets;

import com.doghood.testsupport.AuthTestSupport;
import com.doghood.lostpets.repo.LostPetReportRepository;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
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
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class LostPetReportsIntegrationTest {

    private static final String AUTH = "Authorization";
    private static final String MOSCOW_CITY_ID = "11111111-1111-4111-8111-111111111111";
    private static final String UNKNOWN_ID = "00000000-0000-4000-8000-000000000000";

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
        registry.add("doghood.storage.bucket", () -> "doghood-test-private");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private LostPetReportRepository reportRepository;

    @Test
    @Order(1)
    void ownerCreatesLostReportWithCoarseZoneLinkedDogPhotoAndModeratorPublishesIt() throws Exception {
        String owner1 = registerAndOnboard("lost-owner1@example.com");
        String owner2 = registerAndOnboard("lost-owner2@example.com");
        String fresh = register("lost-fresh@example.com");
        String moderator = registerModerator("lost-moderator@example.com");

        String dogId = createDog(owner1, "Бим", "Метис", "MALE");
        String foreignDogId = createDog(owner2, "Чужой", "Лабрадор", "FEMALE");
        byte[] jpeg = {
                (byte) 0xFF, (byte) 0xD8,
                (byte) 0xFF, (byte) 0xE0, 0x00, 0x10,
                'J', 'F', 'I', 'F', 0x00, 0x01, 0x01, 0x00,
                0x00, 0x01, 0x00, 0x01, 0x00, 0x00,
                (byte) 0xFF, (byte) 0xDA, 0x00, 0x08,
                0x01, 0x01, 0x00, 0x00, 0x3F, 0x00,
                0x00, 0x11, 0x22, 0x33,
                (byte) 0xFF, (byte) 0xD9
        };
        mockMvc.perform(multipart(HttpMethod.PUT, "/api/v1/dogs/" + dogId + "/photo")
                        .file(new MockMultipartFile("file", "private-name.jpg", "image/jpeg", jpeg))
                        .header(AUTH, owner1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.photo.mimeType").value("image/jpeg"));
        String owner1Id = jdbcTemplate.queryForObject(
                "SELECT id::text FROM app_users WHERE email = ?", String.class, "lost-owner1@example.com");
        String moderatorId = jdbcTemplate.queryForObject(
                "SELECT id::text FROM app_users WHERE email = ?", String.class, "lost-moderator@example.com");

        // Anonymous access is rejected everywhere.
        Map<String, Object> validLost = reportBody(
                "LOST", dogId, "Другое имя", "  Потерялся у метро, очень ласковый, в красном ошейнике.  ",
                "  Район Сокол, у парка  ", 55.123456, 37.654321);
        mockMvc.perform(post("/api/v1/lost-pet-reports")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(validLost)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("unauthenticated"));
        mockMvc.perform(get("/api/v1/lost-pet-reports"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("city_required"));
        mockMvc.perform(get("/api/v1/lost-pet-reports/mine"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/lost-pet-reports/" + UNKNOWN_ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("lost_pet_report_not_found"));
        mockMvc.perform(post("/api/v1/lost-pet-reports/" + UNKNOWN_ID + "/close"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/moderation/queue"))
                .andExpect(status().isUnauthorized());

        // Reports require a completed profile city.
        mockMvc.perform(post("/api/v1/lost-pet-reports")
                        .header(AUTH, fresh)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(validLost)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("profile_city_required"));
        mockMvc.perform(get("/api/v1/lost-pet-reports").header(AUTH, fresh))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("profile_city_required"));

        // Validation and ownership of the linked dog.
        mockMvc.perform(post("/api/v1/lost-pet-reports")
                        .header(AUTH, owner1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(reportBody(
                                "FOUND", dogId, "Найден", "Найден пёс возле остановки, ищем хозяина.",
                                "Остановка у школы", null, null))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_error"));
        mockMvc.perform(post("/api/v1/lost-pet-reports")
                        .header(AUTH, owner1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(reportBody(
                                "OTHER", null, "Пёс", "Описание достаточной длины для проверки.",
                                "Район", null, null))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_error"));

        mockMvc.perform(post("/api/v1/lost-pet-reports")
                        .header(AUTH, owner1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(reportBody(
                                "LOST", foreignDogId, "Чужой", "Описание достаточной длины для проверки.",
                                "Район", null, null))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("dog_not_found"));
        mockMvc.perform(post("/api/v1/lost-pet-reports")
                        .header(AUTH, owner1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(reportBody(
                                "LOST", UNKNOWN_ID, "Пёс", "Описание достаточной длины для проверки.",
                                "Район", null, null))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("dog_not_found"));

        List<Map<String, Object>> invalidBodies = List.of(
                reportBody("LOST", null, "Пёс", "short", "Район", null, null),
                reportBody("LOST", null, "Пёс", "        ", "Район", null, null),
                reportBody("LOST", null, "Пёс", "Описание достаточной длины для проверки.", "x", null, null),
                reportBody("LOST", null, "Пёс", "Описание достаточной длины для проверки.", "Район", 55.7, null),
                reportBody("LOST", null, "Пёс", "Описание достаточной длины для проверки.", "Район", null, 37.7),
                reportBody("LOST", null, "Пёс", "Описание достаточной длины для проверки.", "Район", 91.0, 37.7),
                reportBody("LOST", null, "Пёс", "Описание достаточной длины для проверки.", "Район", 55.7, 181.0)
        );
        Map<String, Object> missingContact = reportBody(
                "LOST", null, "Пёс", "Описание достаточной длины для проверки.", "Район", null, null);
        missingContact.remove("contact");
        invalidBodies = new java.util.ArrayList<>(invalidBodies);
        invalidBodies.add(missingContact);
        Map<String, Object> futureEvent = reportBody(
                "LOST", null, "Пёс", "Описание достаточной длины для проверки.", "Район", null, null);
        futureEvent.put("eventAt", Instant.now().plus(1, ChronoUnit.DAYS).toString());
        invalidBodies.add(futureEvent);
        Map<String, Object> blankContact = reportBody(
                "LOST", null, "Пёс", "Описание достаточной длины для проверки.", "Район", null, null);
        blankContact.put("contact", "   ");
        invalidBodies.add(blankContact);
        Map<String, Object> controlContact = reportBody(
                "LOST", null, "Пёс", "Описание достаточной длины для проверки.", "Район", null, null);
        controlContact.put("contact", "+7 913\n000");
        invalidBodies.add(controlContact);
        for (Map<String, Object> invalid : invalidBodies) {
            mockMvc.perform(post("/api/v1/lost-pet-reports")
                            .header(AUTH, owner1)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(invalid)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("validation_error"));
        }
        for (String missingField : List.of("contact", "eventAt")) {
            Map<String, Object> missing = reportBody(
                    "LOST", null, "Пёс", "Описание достаточной длины для проверки.", "Район", null, null);
            missing.remove(missingField);
            mockMvc.perform(post("/api/v1/lost-pet-reports")
                            .header(AUTH, owner1)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(missing)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("validation_error"));
        }
        mockMvc.perform(post("/api/v1/lost-pet-reports")
                        .header(AUTH, owner1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_error"));
        mockMvc.perform(post("/api/v1/lost-pet-reports")
                        .header(AUTH, owner1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{not-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"));

        // Valid LOST report: linked dog copied server-side, coordinates rounded down to 2 decimals.
        MvcResult created = mockMvc.perform(post("/api/v1/lost-pet-reports")
                        .header(AUTH, owner1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(validLost)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reportType").value("LOST"))
                .andExpect(jsonPath("$.status").value("NEEDS_REVIEW"))
                .andExpect(jsonPath("$.petName").value("Бим"))
                .andExpect(jsonPath("$.description").value(
                        "Потерялся у метро, очень ласковый, в красном ошейнике."))
                .andExpect(jsonPath("$.approximateArea").value("Район Сокол, у парка"))
                .andExpect(jsonPath("$.approxLat").value(55.12))
                .andExpect(jsonPath("$.approxLon").value(37.65))
                .andExpect(jsonPath("$.eventAt").isNotEmpty())
                .andExpect(jsonPath("$.contact").value("+7 913 000-00-01"))
                .andExpect(jsonPath("$.cityId").value(MOSCOW_CITY_ID))
                .andExpect(jsonPath("$.cityName").value("Москва"))
                .andExpect(jsonPath("$.dog.name").value("Бим"))
                .andExpect(jsonPath("$.dog.breed").value("Метис"))
                .andExpect(jsonPath("$.dog.sex").value("MALE"))
                .andExpect(jsonPath("$.dog.photo.mimeType").value("image/jpeg"))
                .andExpect(jsonPath("$.dog.photo.downloadUrl").isNotEmpty())
                .andExpect(jsonPath("$.publishedAt").value(nullValue()))
                .andExpect(jsonPath("$.expiresAt").value(nullValue()))
                .andExpect(jsonPath("$.closedAt").value(nullValue()))
                .andExpect(jsonPath("$.moderatedAt").value(nullValue()))
                .andReturn();
        String createdText = created.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(createdText)
                .doesNotContain("55.123456", "37.654321", "owner1@example.com", "authorId", "storageKey", "notes");
        JsonNode createdJson = readJson(created);
        String report1Id = createdJson.get("id").asText();
        assertThat(reportRepository.findById(java.util.UUID.fromString(report1Id)).orElseThrow().getApproxLat())
                .isEqualTo(55.12);
        assertThat(reportRepository.findById(java.util.UUID.fromString(report1Id)).orElseThrow().getApproxLon())
                .isEqualTo(37.65);

        // Pending report is hidden from the feed and public detail, even for its author.
        mockMvc.perform(get("/api/v1/lost-pet-reports").header(AUTH, owner1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.items.length()").value(0));
        mockMvc.perform(get("/api/v1/lost-pet-reports/" + report1Id).header(AUTH, owner1))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("lost_pet_report_not_found"));
        mockMvc.perform(get("/api/v1/lost-pet-reports/" + report1Id).header(AUTH, owner2))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("lost_pet_report_not_found"));
        mockMvc.perform(get("/api/v1/lost-pet-reports/mine").header(AUTH, owner1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(report1Id))
                .andExpect(jsonPath("$[0].status").value("NEEDS_REVIEW"))
                .andExpect(jsonPath("$[0].eventAt").isNotEmpty())
                .andExpect(jsonPath("$[0].contact").value("+7 913 000-00-01"));
        mockMvc.perform(get("/api/v1/lost-pet-reports/mine").header(AUTH, owner2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(post("/api/v1/lost-pet-reports/" + report1Id + "/close").header(AUTH, owner1))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("report_not_active"));
        mockMvc.perform(post("/api/v1/lost-pet-reports/" + report1Id + "/close").header(AUTH, owner2))
                .andExpect(status().isNotFound());

        // Only moderators can see the queue and decide.
        mockMvc.perform(get("/api/v1/moderation/queue").header(AUTH, owner1))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/moderation/lost-pet-reports/" + report1Id + "/approve")
                        .header(AUTH, owner1))
                .andExpect(status().isForbidden());

        MvcResult queue = mockMvc.perform(get("/api/v1/moderation/queue")
                        .header(AUTH, moderator)
                        .param("type", "LOST_PET_REPORT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].type").value("LOST_PET_REPORT"))
                .andExpect(jsonPath("$.items[0].id").value(report1Id))
                .andExpect(jsonPath("$.items[0].place").value(nullValue()))
                .andExpect(jsonPath("$.items[0].review").value(nullValue()))
                .andExpect(jsonPath("$.items[0].lostPet.reportId").value(report1Id))
                .andExpect(jsonPath("$.items[0].lostPet.reportType").value("LOST"))
                .andExpect(jsonPath("$.items[0].lostPet.petName").value("Бим"))
                .andExpect(jsonPath("$.items[0].lostPet.description").value(
                        "Потерялся у метро, очень ласковый, в красном ошейнике."))
                .andExpect(jsonPath("$.items[0].lostPet.approximateArea").value("Район Сокол, у парка"))
                .andExpect(jsonPath("$.items[0].lostPet.approxLat").value(55.12))
                .andExpect(jsonPath("$.items[0].lostPet.approxLon").value(37.65))
                .andExpect(jsonPath("$.items[0].lostPet.cityName").value("Москва"))
                .andReturn();
        String queueText = queue.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(queueText).doesNotContain("lost-owner1@example.com", "authorId", "55.123456");
        mockMvc.perform(get("/api/v1/moderation/queue").header(AUTH, moderator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].type").value("LOST_PET_REPORT"));
        mockMvc.perform(get("/api/v1/moderation/queue")
                        .header(AUTH, moderator)
                        .param("type", "PLACE_REVIEW"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.items.length()").value(0));
        mockMvc.perform(get("/api/v1/moderation/queue")
                        .header(AUTH, moderator)
                        .param("type", "UNKNOWN"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_filter"));
        mockMvc.perform(get("/api/v1/moderation/queue")
                        .header(AUTH, moderator)
                        .param("limit", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_filter"));
        mockMvc.perform(get("/api/v1/moderation/queue")
                        .header(AUTH, moderator)
                        .param("offset", "10001"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_filter"));

        // Publish and verify status, dates, local feed and filters.
        MvcResult approved = mockMvc.perform(post("/api/v1/moderation/lost-pet-reports/" + report1Id + "/approve")
                        .header(AUTH, moderator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("LOST_PET_REPORT"))
                .andExpect(jsonPath("$.id").value(report1Id))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.decidedAt").isNotEmpty())
                .andReturn();
        Instant decidedAt = Instant.parse(readJson(approved).get("decidedAt").asText());
        mockMvc.perform(post("/api/v1/moderation/lost-pet-reports/" + report1Id + "/approve")
                        .header(AUTH, moderator))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("moderation_conflict"));
        mockMvc.perform(post("/api/v1/moderation/lost-pet-reports/" + report1Id + "/reject")
                        .header(AUTH, moderator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"SPAM\",\"comment\":\"Нарушение правил\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("moderation_conflict"));
        mockMvc.perform(post("/api/v1/moderation/lost-pet-reports/" + UNKNOWN_ID + "/approve")
                        .header(AUTH, moderator))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("lost_pet_report_not_found"));
        mockMvc.perform(post("/api/v1/moderation/lost-pet-reports/not-a-uuid/approve")
                        .header(AUTH, moderator))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"));

        MvcResult detail = mockMvc.perform(get("/api/v1/lost-pet-reports/" + report1Id)
                        .header(AUTH, owner2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.publishedAt").value(decidedAt.toString()))
                .andExpect(jsonPath("$.expiresAt").value(decidedAt.plus(30, ChronoUnit.DAYS).toString()))
                .andExpect(jsonPath("$.moderatedAt").value(decidedAt.toString()))
                .andExpect(jsonPath("$.approxLat").value(55.12))
                .andExpect(jsonPath("$.eventAt").isNotEmpty())
                .andExpect(jsonPath("$.contact").value("+7 913 000-00-01"))
                .andExpect(jsonPath("$.dog.name").value("Бим"))
                .andExpect(jsonPath("$.dog.photo.downloadUrl").isNotEmpty())
                .andReturn();
        String detailText = detail.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(detailText).doesNotContain("lost-owner1@example.com", "authorId", "55.123456", "notes");

        mockMvc.perform(get("/api/v1/lost-pet-reports").header(AUTH, owner2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.limit").value(20))
                .andExpect(jsonPath("$.offset").value(0))
                .andExpect(jsonPath("$.items[0].id").value(report1Id))
                .andExpect(jsonPath("$.items[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$.items[0].cityName").value("Москва"))
                .andExpect(jsonPath("$.items[0].eventAt").isNotEmpty())
                .andExpect(jsonPath("$.items[0].contact").value("+7 913 000-00-01"));
        mockMvc.perform(get("/api/v1/lost-pet-reports")
                        .header(AUTH, owner2)
                        .param("type", "lost"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1));
        mockMvc.perform(get("/api/v1/lost-pet-reports")
                        .header(AUTH, owner2)
                        .param("type", "FOUND"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.items.length()").value(0));
        mockMvc.perform(get("/api/v1/lost-pet-reports")
                        .header(AUTH, owner1)
                        .param("limit", "1")
                        .param("offset", "0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items.length()").value(1));
        mockMvc.perform(get("/api/v1/lost-pet-reports")
                        .header(AUTH, owner1)
                        .param("limit", "1")
                        .param("offset", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items.length()").value(0));
        mockMvc.perform(get("/api/v1/lost-pet-reports")
                        .header(AUTH, owner2)
                        .param("q", "Бим"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(report1Id));
        mockMvc.perform(get("/api/v1/lost-pet-reports")
                        .header(AUTH, owner2)
                        .param("q", "красном"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1));
        mockMvc.perform(get("/api/v1/lost-pet-reports")
                        .header(AUTH, owner2)
                        .param("q", "Сокол"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1));
        mockMvc.perform(get("/api/v1/lost-pet-reports")
                        .header(AUTH, owner2)
                        .param("q", "%%"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
        mockMvc.perform(get("/api/v1/lost-pet-reports")
                        .header(AUTH, owner2)
                        .param("q", "нет такого текста"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
        for (String badQuery : List.of("x", "я".repeat(81))) {
            mockMvc.perform(get("/api/v1/lost-pet-reports")
                            .header(AUTH, owner2)
                            .param("q", badQuery))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("invalid_filter"));
        }

        // Feed is local: another city does not see Moscow reports.
        String novosibirsk = registerAndOnboardTo("lost-novosib@example.com", "Новосиб");
        mockMvc.perform(get("/api/v1/lost-pet-reports").header(AUTH, novosibirsk))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.items.length()").value(0));

        TestState.owner1 = owner1;
        TestState.owner2 = owner2;
        TestState.moderator = moderator;
        TestState.moderatorId = moderatorId;
        TestState.dogId = dogId;
        TestState.report1Id = report1Id;
        TestState.owner1Id = owner1Id;
    }

    @Test
    @Order(2)
    void rejectsReviewClosesExpiresAndIsolatesForeignAuthorsAndDeletedDogs() throws Exception {
        String owner1 = TestState.owner1;
        String owner2 = TestState.owner2;
        String moderator = TestState.moderator;
        String report1Id = TestState.report1Id;

        // FOUND report without dog or coordinates can be rejected.
        MvcResult found = mockMvc.perform(post("/api/v1/lost-pet-reports")
                        .header(AUTH, owner1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(reportBody(
                                "FOUND", null, "  Рыжий пёс  ",
                                "Найден рыжий пёс в ошейнике возле детской площадки, ищем хозяина.",
                                "Двор у детской площадки", null, null))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reportType").value("FOUND"))
                .andExpect(jsonPath("$.petName").value("Рыжий пёс"))
                .andExpect(jsonPath("$.approxLat").value(nullValue()))
                .andExpect(jsonPath("$.approxLon").value(nullValue()))
                .andExpect(jsonPath("$.dog").value(nullValue()))
                .andReturn();
        String report2Id = readJson(found).get("id").asText();
        mockMvc.perform(post("/api/v1/moderation/lost-pet-reports/" + report2Id + "/reject")
                        .header(AUTH, moderator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"SPAM\",\"comment\":\"Нарушение правил\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));
        mockMvc.perform(post("/api/v1/moderation/lost-pet-reports/" + report2Id + "/approve")
                        .header(AUTH, moderator))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("moderation_conflict"));
        mockMvc.perform(post("/api/v1/moderation/lost-pet-reports/" + report2Id + "/reject")
                        .header(AUTH, moderator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"SPAM\",\"comment\":\"Нарушение правил\"}"))
                .andExpect(status().isConflict());
        mockMvc.perform(get("/api/v1/lost-pet-reports/" + report2Id).header(AUTH, owner1))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("lost_pet_report_not_found"));
        mockMvc.perform(get("/api/v1/lost-pet-reports/mine").header(AUTH, owner1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(report2Id))
                .andExpect(jsonPath("$[0].status").value("REJECTED"));
        mockMvc.perform(post("/api/v1/lost-pet-reports/" + report2Id + "/close").header(AUTH, owner1))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("report_not_active"));

        // Second active report -> pagination/filter, then close (author only).
        MvcResult third = mockMvc.perform(post("/api/v1/lost-pet-reports")
                        .header(AUTH, owner1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(reportBody(
                                "LOST", null, "Без профиля",
                                "Пропала собака без профиля, серая шерсть, боится громких звуков.",
                                "Район Северный", 55.7, 37.6))))
                .andExpect(status().isCreated())
                .andReturn();
        String report3Id = readJson(third).get("id").asText();
        mockMvc.perform(post("/api/v1/moderation/lost-pet-reports/" + report3Id + "/approve")
                        .header(AUTH, moderator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));
        mockMvc.perform(get("/api/v1/lost-pet-reports").header(AUTH, owner2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items[0].id").value(report3Id))
                .andExpect(jsonPath("$.items[1].id").value(report1Id));
        mockMvc.perform(get("/api/v1/lost-pet-reports")
                        .header(AUTH, owner2)
                        .param("limit", "1")
                        .param("offset", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(report1Id));
        mockMvc.perform(get("/api/v1/lost-pet-reports")
                        .header(AUTH, owner2)
                        .param("type", "LOST")
                        .param("limit", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(report3Id));
        mockMvc.perform(get("/api/v1/lost-pet-reports")
                        .header(AUTH, owner2)
                        .param("q", "Северный"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(report3Id));
        mockMvc.perform(get("/api/v1/lost-pet-reports")
                        .header(AUTH, owner2)
                        .param("type", "FOUND")
                        .param("q", "Северный"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
        mockMvc.perform(get("/api/v1/lost-pet-reports")
                        .header(AUTH, owner2)
                        .param("type", "LOST")
                        .param("q", "Бим"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(report1Id));

        mockMvc.perform(post("/api/v1/lost-pet-reports/" + report3Id + "/close").header(AUTH, owner2))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("lost_pet_report_not_found"));
        mockMvc.perform(post("/api/v1/lost-pet-reports/" + report3Id + "/close").header(AUTH, owner1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"))
                .andExpect(jsonPath("$.closedAt").isNotEmpty());
        mockMvc.perform(post("/api/v1/lost-pet-reports/" + report3Id + "/close").header(AUTH, owner1))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("report_not_active"));
        mockMvc.perform(get("/api/v1/lost-pet-reports").header(AUTH, owner2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(report1Id));
        mockMvc.perform(get("/api/v1/lost-pet-reports/" + report3Id).header(AUTH, owner2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"))
                .andExpect(jsonPath("$.closedAt").isNotEmpty())
                .andExpect(jsonPath("$.contact").value(nullValue()));
        mockMvc.perform(get("/api/v1/lost-pet-reports/mine").header(AUTH, owner1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + report3Id + "')].contact").value(hasItem("+7 913 000-00-01")));

        // Expiry hides the report from the active feed but keeps an explicit EXPIRED detail.
        MvcResult fourth = mockMvc.perform(post("/api/v1/lost-pet-reports")
                        .header(AUTH, owner1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(reportBody(
                                "LOST", null, "Пёс без фото",
                                "Пропал пёс без фотографии, чёрный с белым пятном на груди.",
                                "Район Южный", null, null))))
                .andExpect(status().isCreated())
                .andReturn();
        String report4Id = readJson(fourth).get("id").asText();
        mockMvc.perform(post("/api/v1/moderation/lost-pet-reports/" + report4Id + "/approve")
                        .header(AUTH, moderator))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/lost-pet-reports").header(AUTH, owner2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items[0].id").value(report4Id));
        jdbcTemplate.update(
                "UPDATE lost_pet_reports SET published_at = now() - interval '2 days', "
                        + "expires_at = now() - interval '1 hour' WHERE id = ?::uuid",
                report4Id);
        mockMvc.perform(get("/api/v1/lost-pet-reports").header(AUTH, owner2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(report1Id));
        mockMvc.perform(get("/api/v1/lost-pet-reports")
                        .header(AUTH, owner2)
                        .param("type", "LOST"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[*].id", not(hasItem(report4Id))));
        mockMvc.perform(get("/api/v1/lost-pet-reports/" + report4Id).header(AUTH, owner2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("EXPIRED"))
                .andExpect(jsonPath("$.publishedAt").isNotEmpty())
                .andExpect(jsonPath("$.expiresAt").isNotEmpty());
        mockMvc.perform(get("/api/v1/lost-pet-reports/mine").header(AUTH, owner1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[0].id").value(report4Id))
                .andExpect(jsonPath("$[0].status").value("EXPIRED"));
        mockMvc.perform(post("/api/v1/lost-pet-reports/" + report4Id + "/close").header(AUTH, owner1))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("report_not_active"));

        // Invalid pagination/filter parameters and malformed ids.
        for (String[] invalid : new String[][]{
                {"type", "UNKNOWN"}, {"limit", "0"}, {"limit", "51"}, {"limit", "abc"},
                {"offset", "-1"}, {"offset", "10001"}, {"offset", "abc"}
        }) {
            mockMvc.perform(get("/api/v1/lost-pet-reports")
                            .header(AUTH, owner1)
                            .param(invalid[0], invalid[1]))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("invalid_filter"));
        }
        mockMvc.perform(get("/api/v1/lost-pet-reports/not-a-uuid").header(AUTH, owner1))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"));
        mockMvc.perform(post("/api/v1/lost-pet-reports/not-a-uuid/close").header(AUTH, owner1))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"));
        mockMvc.perform(get("/api/v1/lost-pet-reports/" + UNKNOWN_ID).header(AUTH, owner1))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("lost_pet_report_not_found"));

        // Deleting the linked dog keeps the report alive with the stored name snapshot.
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .delete("/api/v1/dogs/" + TestState.dogId)
                        .header(AUTH, owner1))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/lost-pet-reports/" + report1Id).header(AUTH, owner2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.petName").value("Бим"))
                .andExpect(jsonPath("$.dog").value(nullValue()));

        // Audit trail: 4 decisions, failed repeats added nothing, no PII.
        List<Map<String, Object>> audit = jdbcTemplate.queryForList(
                "SELECT action, target_type, target_id::text AS target_id FROM moderation_actions "
                        + "WHERE moderator_id = ?::uuid ORDER BY created_at",
                TestState.moderatorId);
        assertThat(audit).hasSize(4);
        assertThat(audit).extracting(row -> row.get("action"))
                .containsExactlyInAnyOrder(
                        "LOST_PET_APPROVED", "LOST_PET_REJECTED", "LOST_PET_APPROVED", "LOST_PET_APPROVED");
        assertThat(audit).allSatisfy(row -> assertThat(row.get("target_type")).isEqualTo("LOST_PET_REPORT"));
        assertThat(audit).extracting(row -> row.get("target_id"))
                .containsExactlyInAnyOrder(report1Id, report2Id, report3Id, report4Id);
        assertThat(objectMapper.writeValueAsString(audit)).doesNotContain("lost-owner", "@example.com");
    }

    private static final class TestState {
        private static String owner1;
        private static String owner2;
        private static String moderator;
        private static String moderatorId;
        private static String owner1Id;
        private static String dogId;
        private static String report1Id;
    }

    private Map<String, Object> reportBody(
            String reportType,
            String dogId,
            String petName,
            String description,
            String area,
            Double approxLat,
            Double approxLon
    ) {
        Map<String, Object> body = new HashMap<>();
        body.put("reportType", reportType);
        if (dogId != null) {
            body.put("dogId", dogId);
        }
        body.put("petName", petName);
        body.put("description", description);
        body.put("approximateArea", area);
        if (approxLat != null) {
            body.put("approxLat", approxLat);
        }
        if (approxLon != null) {
            body.put("approxLon", approxLon);
        }
        body.put("eventAt", Instant.now().minus(1, ChronoUnit.HOURS).toString());
        body.put("contact", "+7 913 000-00-01");
        return body;
    }

    private String register(String email) throws Exception {
        return "Bearer " + AuthTestSupport.registerVerified(mockMvc, objectMapper, jdbcTemplate, email);
    }

    private String registerAndOnboard(String email) throws Exception {
        return registerAndOnboardTo(email, null);
    }

    private String registerAndOnboardTo(String email, String cityQuery) throws Exception {
        String bearer = register(email);
        String cityId;
        if (cityQuery == null) {
            cityId = MOSCOW_CITY_ID;
        } else {
            MvcResult cities = mockMvc.perform(get("/api/v1/cities")
                            .header(AUTH, bearer)
                            .param("q", cityQuery))
                    .andExpect(status().isOk())
                    .andReturn();
            cityId = readJson(cities).get(0).get("id").asText();
        }
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .patch("/api/v1/me/onboarding")
                        .header(AUTH, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("cityId", cityId, "locale", "ru"))))
                .andExpect(status().isOk());
        return bearer;
    }

    private String registerModerator(String email) throws Exception {
        String bearer = register(email);
        jdbcTemplate.update("UPDATE app_users SET role = 'MODERATOR' WHERE email = ?", email);
        return bearer;
    }

    private String createDog(String bearer, String name, String breed, String sex) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/dogs")
                        .header(AUTH, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", name, "breed", breed, "sex", sex))))
                .andExpect(status().isCreated())
                .andReturn();
        return readJson(result).get("id").asText();
    }

    private JsonNode readJson(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }
}
