package com.doghood.health;

import com.doghood.testsupport.AuthTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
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

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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
class HealthRemindersIntegrationTest {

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

    private final HttpClient http = HttpClient.newHttpClient();

    @Test
    void ownerManagesHealthEventsWithPrivateAttachmentsAndCleanup() throws Exception {
        String ownerBearer = "Bearer " + register("health-owner@example.com");
        String strangerBearer = "Bearer " + register("health-stranger@example.com");
        String dogId = createDog(ownerBearer, "Рекс");
        String strangerDogId = createDog(strangerBearer, "Чужая");
        String eventsUrl = "/api/v1/dogs/" + dogId + "/health-events";
        String uploadsUrl = "/api/v1/dogs/" + dogId + "/attachments";

        mockMvc.perform(get(eventsUrl))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("unauthenticated"));

        mockMvc.perform(get(eventsUrl).header("Authorization", strangerBearer))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("dog_not_found"));

        mockMvc.perform(multipart(uploadsUrl).file(pngFile("photo.png"))
                        .header("Authorization", strangerBearer))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("dog_not_found"));

        mockMvc.perform(multipart(uploadsUrl)
                        .file(new MockMultipartFile("file", "fake.png", "image/png",
                                "not an image".getBytes(StandardCharsets.UTF_8)))
                        .header("Authorization", ownerBearer))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("unsupported_file_type"));

        mockMvc.perform(multipart(uploadsUrl)
                        .file(new MockMultipartFile("file", "empty.png", "image/png", new byte[0]))
                        .header("Authorization", ownerBearer))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("empty_file"));

        byte[] oversizedBytes = new byte[10 * 1024 * 1024 + 1];
        oversizedBytes[0] = (byte) 0x89;
        mockMvc.perform(multipart(uploadsUrl)
                        .file(new MockMultipartFile("file", "huge.png", "image/png", oversizedBytes))
                        .header("Authorization", ownerBearer))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.code").value("file_too_large"));

        byte[] png = pngBytes();
        MvcResult uploadResult = mockMvc.perform(multipart(uploadsUrl)
                        .file(new MockMultipartFile("file", "photo.png", "image/png", png))
                        .header("Authorization", ownerBearer))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.mimeType").value("image/png"))
                .andExpect(jsonPath("$.sizeBytes").value(png.length))
                .andExpect(jsonPath("$.downloadUrl").isNotEmpty())
                .andExpect(jsonPath("$.downloadUrlExpiresAt").isNotEmpty())
                .andExpect(jsonPath("$.storageKey").doesNotExist())
                .andReturn();
        JsonNode attachment = readJson(uploadResult);
        String attachmentId = attachment.get("id").asText();
        String downloadUrl = attachment.get("downloadUrl").asText();
        assertThat(downloadUrl).contains("X-Amz-Expires=300");

        HttpResponse<byte[]> downloaded = httpGet(downloadUrl);
        assertThat(downloaded.statusCode()).isEqualTo(200);
        assertThat(downloaded.body()).isEqualTo(png);

        mockMvc.perform(get("/api/v1/attachments/{id}/download-url", attachmentId)
                        .header("Authorization", strangerBearer))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("attachment_not_found"));

        mockMvc.perform(get("/api/v1/attachments/{id}/download-url", attachmentId)
                        .header("Authorization", ownerBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(attachmentId))
                .andExpect(jsonPath("$.downloadUrl").isNotEmpty());

        String strangerAttachmentId = uploadPdf(strangerBearer, strangerDogId);

        mockMvc.perform(post(eventsUrl)
                        .header("Authorization", ownerBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson("VACCINATION", LocalDate.now().toString(),
                                "Прививка", null, strangerAttachmentId)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("attachment_not_found"));

        mockMvc.perform(post(eventsUrl)
                        .header("Authorization", ownerBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson("WEIGHT", LocalDate.now().toString(),
                                null, null, null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_error"));

        mockMvc.perform(post(eventsUrl)
                        .header("Authorization", ownerBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson("NOTE", LocalDate.now().toString(),
                                "Заметка", "12.5", null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_error"));

        mockMvc.perform(post(eventsUrl)
                        .header("Authorization", ownerBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson("NOTE", LocalDate.now().plusDays(1).toString(),
                                "Будущее", null, null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_error"));

        mockMvc.perform(post(eventsUrl)
                        .header("Authorization", ownerBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson("ALIEN", LocalDate.now().toString(),
                                null, null, null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_error"));

        MvcResult createdResult = mockMvc.perform(post(eventsUrl)
                        .header("Authorization", ownerBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson("VACCINATION", LocalDate.now().toString(),
                                "  Прививка от бешенства  ", null, attachmentId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("VACCINATION"))
                .andExpect(jsonPath("$.notes").value("Прививка от бешенства"))
                .andExpect(jsonPath("$.weightKg").value(nullValue()))
                .andExpect(jsonPath("$.attachment.id").value(attachmentId))
                .andExpect(jsonPath("$.attachment.mimeType").value("image/png"))
                .andExpect(jsonPath("$.attachment.downloadUrl").isNotEmpty())
                .andExpect(jsonPath("$.createdBy").doesNotExist())
                .andExpect(jsonPath("$.ownerId").doesNotExist())
                .andReturn();
        String eventId = readJson(createdResult).get("id").asText();

        mockMvc.perform(get(eventsUrl).header("Authorization", ownerBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(eventId))
                .andExpect(jsonPath("$[0].attachment.id").value(attachmentId));

        mockMvc.perform(get(eventsUrl).header("Authorization", strangerBearer))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("dog_not_found"));

        mockMvc.perform(post(eventsUrl)
                        .header("Authorization", ownerBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson("NOTE", LocalDate.now().toString(),
                                "Повторное вложение", null, attachmentId)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("attachment_already_used"));

        mockMvc.perform(post(eventsUrl)
                        .header("Authorization", ownerBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson("WEIGHT", LocalDate.now().toString(),
                                null, "12.5", null)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("WEIGHT"))
                .andExpect(jsonPath("$.weightKg").value(12.5));

        mockMvc.perform(get(eventsUrl).header("Authorization", ownerBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        mockMvc.perform(delete(eventsUrl + "/{eventId}", eventId)
                        .header("Authorization", strangerBearer))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("dog_not_found"));

        mockMvc.perform(delete(eventsUrl + "/{eventId}", eventId)
                        .header("Authorization", ownerBearer))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/attachments/{id}/download-url", attachmentId)
                        .header("Authorization", ownerBearer))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("attachment_not_found"));
        assertThat(httpGet(downloadUrl).statusCode()).isEqualTo(404);

        mockMvc.perform(get(eventsUrl).header("Authorization", ownerBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        // Deleting a dog must also remove its private objects from storage.
        String secondAttachmentId = uploadPdf(ownerBearer, dogId);
        mockMvc.perform(post(eventsUrl)
                        .header("Authorization", ownerBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson("PROCEDURE", LocalDate.now().toString(),
                                "Осмотр", null, secondAttachmentId)))
                .andExpect(status().isCreated());
        MvcResult ownerDownload = mockMvc.perform(
                        get("/api/v1/attachments/{id}/download-url", secondAttachmentId)
                                .header("Authorization", ownerBearer))
                .andExpect(status().isOk())
                .andReturn();
        String secondUrl = readJson(ownerDownload).get("downloadUrl").asText();
        assertThat(httpGet(secondUrl).statusCode()).isEqualTo(200);

        mockMvc.perform(delete("/api/v1/dogs/{id}", dogId)
                        .header("Authorization", ownerBearer))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/attachments/{id}/download-url", secondAttachmentId)
                        .header("Authorization", ownerBearer))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("attachment_not_found"));
        assertThat(httpGet(secondUrl).statusCode()).isEqualTo(404);
    }

    @Test
    void remindersUseOwnerTimezoneRecurrenceAndHistory() throws Exception {
        String ownerBearer = "Bearer " + register("reminders-owner@example.com");
        onboard(ownerBearer);
        String strangerBearer = "Bearer " + register("reminders-stranger@example.com");
        onboard(strangerBearer);
        String dogId = createDog(ownerBearer, "Рекс");
        String strangerDogId = createDog(strangerBearer, "Чужая");

        mockMvc.perform(get("/api/v1/reminders"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("unauthenticated"));

        mockMvc.perform(post("/api/v1/reminders")
                        .header("Authorization", ownerBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reminderJson(dogId, "Прошлое", "2020-01-01T09:00", "NONE")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("reminder_in_past"));

        mockMvc.perform(post("/api/v1/reminders")
                        .header("Authorization", ownerBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reminderJson(dogId, "Каждый час", "2099-01-01T09:00", "HOURLY")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_error"));

        mockMvc.perform(post("/api/v1/reminders")
                        .header("Authorization", ownerBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reminderJson(dogId, "Кривая дата", "not-a-date", "NONE")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"));

        mockMvc.perform(post("/api/v1/reminders")
                        .header("Authorization", strangerBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reminderJson(dogId, "Чужая собака", "2099-01-01T09:00", "NONE")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("dog_not_found"));

        MvcResult monthlyResult = mockMvc.perform(post("/api/v1/reminders")
                        .header("Authorization", ownerBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reminderJson(dogId, "  Обработка от клещей  ",
                                "2099-01-31T09:00", "MONTHLY")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.dogId").value(dogId))
                .andExpect(jsonPath("$.dogName").value("Рекс"))
                .andExpect(jsonPath("$.title").value("Обработка от клещей"))
                .andExpect(jsonPath("$.dueAt").value("2099-01-31T06:00:00Z"))
                .andExpect(jsonPath("$.timeZone").value("Europe/Moscow"))
                .andExpect(jsonPath("$.recurrence").value("MONTHLY"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.history.length()").value(0))
                .andReturn();
        String monthlyId = readJson(monthlyResult).get("id").asText();

        MvcResult oneTimeResult = mockMvc.perform(post("/api/v1/reminders")
                        .header("Authorization", ownerBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reminderJson(dogId, "Запись к врачу",
                                "2099-05-01T10:30", null)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.dueAt").value("2099-05-01T07:30:00Z"))
                .andExpect(jsonPath("$.recurrence").value("NONE"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andReturn();
        String oneTimeId = readJson(oneTimeResult).get("id").asText();

        mockMvc.perform(get("/api/v1/reminders").header("Authorization", ownerBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(monthlyId))
                .andExpect(jsonPath("$[1].id").value(oneTimeId));

        mockMvc.perform(get("/api/v1/reminders").param("dogId", dogId)
                        .header("Authorization", ownerBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        mockMvc.perform(get("/api/v1/reminders").param("dogId", dogId)
                        .header("Authorization", strangerBearer))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("dog_not_found"));

        mockMvc.perform(get("/api/v1/reminders").header("Authorization", strangerBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(get("/api/v1/reminders").param("dogId", "not-a-uuid")
                        .header("Authorization", ownerBearer))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"));

        mockMvc.perform(post("/api/v1/reminders/{id}/complete", monthlyId)
                        .header("Authorization", strangerBearer))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("reminder_not_found"));

        mockMvc.perform(delete("/api/v1/reminders/{id}", monthlyId)
                        .header("Authorization", strangerBearer))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("reminder_not_found"));

        mockMvc.perform(post("/api/v1/reminders/{id}/complete", monthlyId)
                        .header("Authorization", ownerBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.dueAt").value("2099-02-28T06:00:00Z"))
                .andExpect(jsonPath("$.history.length()").value(1))
                .andExpect(jsonPath("$.history[0].dueAt").value("2099-01-31T06:00:00Z"))
                .andExpect(jsonPath("$.history[0].completedAt").isNotEmpty())
                .andExpect(jsonPath("$.history[0].nextDueAt").value("2099-02-28T06:00:00Z"));

        mockMvc.perform(post("/api/v1/reminders/{id}/complete", monthlyId)
                        .header("Authorization", ownerBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.dueAt").value("2099-03-28T06:00:00Z"))
                .andExpect(jsonPath("$.history.length()").value(2));

        mockMvc.perform(post("/api/v1/reminders/{id}/complete", oneTimeId)
                        .header("Authorization", ownerBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.dueAt").value("2099-05-01T07:30:00Z"))
                .andExpect(jsonPath("$.history.length()").value(1))
                .andExpect(jsonPath("$.history[0].dueAt").value("2099-05-01T07:30:00Z"))
                .andExpect(jsonPath("$.history[0].nextDueAt").value(nullValue()));

        mockMvc.perform(post("/api/v1/reminders/{id}/complete", oneTimeId)
                        .header("Authorization", ownerBearer))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("reminder_not_active"));

        mockMvc.perform(post("/api/v1/reminders/not-a-uuid/complete")
                        .header("Authorization", ownerBearer))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"));

        mockMvc.perform(delete("/api/v1/reminders/{id}", monthlyId)
                        .header("Authorization", ownerBearer))
                .andExpect(status().isNoContent());

        mockMvc.perform(delete("/api/v1/reminders/{id}", monthlyId)
                        .header("Authorization", ownerBearer))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("reminder_not_found"));

        mockMvc.perform(get("/api/v1/reminders").header("Authorization", ownerBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(oneTimeId))
                .andExpect(jsonPath("$[0].status").value("COMPLETED"));

        assertThat(strangerDogId).isNotBlank();
    }

    @Test
    void reminderCreationRequiresCompletedOwnerCityTimezone() throws Exception {
        String bearer = "Bearer " + register("reminders-no-city@example.com");
        String dogId = createDog(bearer, "Без города");

        mockMvc.perform(post("/api/v1/reminders")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reminderJson(dogId, "Прививка", "2099-01-01T09:00", "NONE")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("timezone_unavailable"));
    }

    @Test
    void dogProfilePhotoIsPrivateUntilOwnerPublishesCard() throws Exception {
        String ownerBearer = "Bearer " + register("photo-owner@example.com");
        String viewerBearer = "Bearer " + register("photo-viewer@example.com");
        onboard(ownerBearer);
        String dogId = createDog(ownerBearer, "Бим");
        String photoUrl = "/api/v1/dogs/" + dogId + "/photo";
        String publicUrl = "/api/v1/public/dogs/" + dogId;

        mockMvc.perform(get(publicUrl))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("dog_not_found"));

        mockMvc.perform(get(publicUrl).header("Authorization", viewerBearer))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("dog_not_found"));

        byte[] jpeg = jpegBytes();
        mockMvc.perform(multipart(HttpMethod.PUT, photoUrl)
                        .file(new MockMultipartFile("file", "avatar.jpg", "image/jpeg", jpeg))
                        .header("Authorization", viewerBearer))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("dog_not_found"));

        mockMvc.perform(multipart(HttpMethod.PUT, photoUrl)
                        .file(new MockMultipartFile("file", "avatar.pdf", "application/pdf",
                                "%PDF-1.4\n".getBytes(StandardCharsets.US_ASCII)))
                        .header("Authorization", ownerBearer))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("unsupported_file_type"));

        mockMvc.perform(multipart(HttpMethod.PUT, photoUrl)
                        .file(new MockMultipartFile("file", "avatar.jpg", "image/jpeg",
                                "still not an image".getBytes(StandardCharsets.UTF_8)))
                        .header("Authorization", ownerBearer))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("unsupported_file_type"));

        MvcResult firstUpload = mockMvc.perform(multipart(HttpMethod.PUT, photoUrl)
                        .file(new MockMultipartFile("file", "private-name.jpg", "image/jpeg", jpeg))
                        .header("Authorization", ownerBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.publicProfile").value(false))
                .andExpect(jsonPath("$.photo.mimeType").value("image/jpeg"))
                .andExpect(jsonPath("$.photo.sizeBytes").value(jpeg.length))
                .andExpect(jsonPath("$.photo.downloadUrl").isNotEmpty())
                .andExpect(jsonPath("$.photo.storageKey").doesNotExist())
                .andExpect(jsonPath("$.ownerId").doesNotExist())
                .andReturn();
        JsonNode firstDog = readJson(firstUpload);
        String firstPhotoId = firstDog.get("photo").get("id").asText();
        String firstPhotoUrl = firstDog.get("photo").get("downloadUrl").asText();
        assertThat(httpGet(firstPhotoUrl).body()).isEqualTo(jpeg);

        // A profile photo cannot be attached to a health event as a medical document.
        mockMvc.perform(post("/api/v1/dogs/" + dogId + "/health-events")
                        .header("Authorization", ownerBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson("NOTE", LocalDate.now().toString(),
                                "Попытка", null, firstPhotoId)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("attachment_not_found"));

        mockMvc.perform(patch("/api/v1/dogs/" + dogId + "/visibility")
                        .header("Authorization", viewerBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"publicProfile\":true}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("dog_not_found"));

        mockMvc.perform(patch("/api/v1/dogs/" + dogId + "/visibility")
                        .header("Authorization", ownerBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_error"));

        mockMvc.perform(patch("/api/v1/dogs/" + dogId + "/visibility")
                        .header("Authorization", ownerBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"publicProfile\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.publicProfile").value(true))
                .andExpect(jsonPath("$.photo.id").value(firstPhotoId));

        // The owner-only CRUD endpoint stays private to the owner.
        mockMvc.perform(get("/api/v1/dogs/" + dogId).header("Authorization", viewerBearer))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("dog_not_found"));

        MvcResult publicCardResult = mockMvc.perform(get(publicUrl).header("Authorization", viewerBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(dogId))
                .andExpect(jsonPath("$.name").value("Бим"))
                .andExpect(jsonPath("$.sex").value("UNKNOWN"))
                .andExpect(jsonPath("$.ageMonths").value(nullValue()))
                .andExpect(jsonPath("$.notes").doesNotExist())
                .andExpect(jsonPath("$.birthDate").doesNotExist())
                .andExpect(jsonPath("$.ownerId").doesNotExist())
                .andExpect(jsonPath("$.photo.id").value(firstPhotoId))
                .andReturn();
        String viewerPhotoUrl = readJson(publicCardResult).get("photo").get("downloadUrl").asText();
        assertThat(httpGet(viewerPhotoUrl).body()).isEqualTo(jpeg);

        // Replacing the photo removes the previous object from storage.
        byte[] png = pngBytes();
        MvcResult replacedResult = mockMvc.perform(multipart(HttpMethod.PUT, photoUrl)
                        .file(new MockMultipartFile("file", "new-photo.png", "image/png", png))
                        .header("Authorization", ownerBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.photo.mimeType").value("image/png"))
                .andExpect(jsonPath("$.photo.id").value(org.hamcrest.Matchers.not(firstPhotoId)))
                .andReturn();
        JsonNode replaced = readJson(replacedResult);
        String replacedPhotoId = replaced.get("photo").get("id").asText();
        String replacedPhotoUrl = replaced.get("photo").get("downloadUrl").asText();
        assertThat(httpGet(firstPhotoUrl).statusCode()).isEqualTo(404);
        assertThat(httpGet(viewerPhotoUrl).statusCode()).isEqualTo(404);
        assertThat(httpGet(replacedPhotoUrl).body()).isEqualTo(png);

        mockMvc.perform(get(publicUrl).header("Authorization", viewerBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.photo.id").value(replacedPhotoId));

        // Disabling the flag closes the public card immediately.
        mockMvc.perform(patch("/api/v1/dogs/" + dogId + "/visibility")
                        .header("Authorization", ownerBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"publicProfile\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.publicProfile").value(false));

        mockMvc.perform(get(publicUrl).header("Authorization", viewerBearer))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("dog_not_found"));

        // Removing the photo deletes both the reference and the stored object.
        mockMvc.perform(delete(photoUrl).header("Authorization", ownerBearer))
                .andExpect(status().isNoContent());
        assertThat(httpGet(replacedPhotoUrl).statusCode()).isEqualTo(404);

        mockMvc.perform(delete(photoUrl).header("Authorization", ownerBearer))
                .andExpect(status().isNoContent());

        mockMvc.perform(patch("/api/v1/dogs/" + dogId + "/visibility")
                        .header("Authorization", ownerBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"publicProfile\":true}"))
                .andExpect(status().isOk());

        mockMvc.perform(get(publicUrl).header("Authorization", viewerBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.photo").value(nullValue()));

        mockMvc.perform(get("/api/v1/dogs/" + dogId).header("Authorization", ownerBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.publicProfile").value(true))
                .andExpect(jsonPath("$.photo").value(nullValue()));

        // Deleting the dog removes the uploaded profile photo from storage too.
        MvcResult lastUpload = mockMvc.perform(multipart(HttpMethod.PUT, photoUrl)
                        .file(new MockMultipartFile("file", "last.jpg", "image/jpeg", jpeg))
                        .header("Authorization", ownerBearer))
                .andExpect(status().isOk())
                .andReturn();
        String lastPhotoUrl = readJson(lastUpload).get("photo").get("downloadUrl").asText();
        assertThat(httpGet(lastPhotoUrl).statusCode()).isEqualTo(200);

        mockMvc.perform(delete("/api/v1/dogs/" + dogId).header("Authorization", ownerBearer))
                .andExpect(status().isNoContent());

        mockMvc.perform(get(publicUrl).header("Authorization", viewerBearer))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("dog_not_found"));
        assertThat(httpGet(lastPhotoUrl).statusCode()).isEqualTo(404);

        mockMvc.perform(get("/api/v1/public/dogs/not-a-uuid").header("Authorization", viewerBearer))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"));
    }

    private String register(String email) throws Exception {
        return AuthTestSupport.registerVerified(mockMvc, objectMapper, jdbcTemplate, email);
    }

    private void onboard(String bearer) throws Exception {
        MvcResult cities = mockMvc.perform(get("/api/v1/cities").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andReturn();
        String cityId = readJson(cities).get(0).get("id").asText();

        mockMvc.perform(patch("/api/v1/me/onboarding")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "cityId", cityId,
                                "locale", "ru"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.onboardingCompleted").value(true));
    }

    private String createDog(String bearer, String name) throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("name", name);
        body.put("sex", "UNKNOWN");
        MvcResult result = mockMvc.perform(post("/api/v1/dogs")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andReturn();
        return readJson(result).get("id").asText();
    }

    private String uploadPdf(String bearer, String dogId) throws Exception {
        byte[] pdf = "%PDF-1.4\n% doghood test document\n".getBytes(StandardCharsets.US_ASCII);
        MvcResult result = mockMvc.perform(multipart("/api/v1/dogs/{id}/attachments", dogId)
                        .file(new MockMultipartFile("file", "document.pdf", "application/pdf", pdf))
                        .header("Authorization", bearer))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.mimeType").value("application/pdf"))
                .andReturn();
        return readJson(result).get("id").asText();
    }

    private MockMultipartFile pngFile(String name) {
        return new MockMultipartFile("file", name, "image/png", pngBytes());
    }

    private byte[] jpegBytes() {
        // Valid JPEG container: SOI, JFIF APP0, SOS, minimal scan data, EOI (no metadata).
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
        // Standard valid 1x1 PNG (IHDR, IDAT, IEND, no ancillary metadata chunks).
        return java.util.Base64.getDecoder().decode(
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

    private String eventJson(
            String type,
            String eventDate,
            String notes,
            String weightKg,
            String attachmentId
    ) throws Exception {
        Map<String, Object> values = new HashMap<>();
        values.put("type", type);
        values.put("eventDate", eventDate);
        values.put("notes", notes);
        values.put("weightKg", weightKg);
        values.put("attachmentId", attachmentId);
        return objectMapper.writeValueAsString(values);
    }

    private String reminderJson(
            String dogId,
            String title,
            String dueLocal,
            String recurrence
    ) throws Exception {
        Map<String, Object> values = new HashMap<>();
        values.put("dogId", dogId);
        values.put("title", title);
        values.put("dueLocal", dueLocal);
        values.put("recurrence", recurrence);
        return objectMapper.writeValueAsString(values);
    }

    private JsonNode readJson(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }
}
