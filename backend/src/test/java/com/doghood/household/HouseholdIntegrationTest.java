package com.doghood.household;

import com.doghood.testsupport.AuthTestSupport;
import org.junit.jupiter.api.Test;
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
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "doghood.notifications.scheduling-enabled=false",
        "doghood.files.antivirus.mode=disabled",
        "doghood.rate-limit.enabled=false",
        "doghood.household.invite-ttl=PT168H",
        "doghood.household.invite-url-base=http://localhost:3000/family"
})
@AutoConfigureMockMvc
@Testcontainers
class HouseholdIntegrationTest {

    private static final String AUTH = "Authorization";
    private static final String PASSWORD = "Sup3rSecret!";
    private static final Pattern INVITE_LINK =
            Pattern.compile("/family\\?invite=([A-Za-z0-9_-]+)");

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

    private final AtomicInteger seq = new AtomicInteger(1);

    record Account(String id, String email, String token) {
        String bearer() {
            return "Bearer " + token;
        }
    }

    @Test
    void ownerInvitesMemberWhoCanReadSharedDogButCannotEditOrManageAccess() throws Exception {
        Account owner = registerVerified("member-owner");
        Account member = registerVerified("member-user");
        Account outsider = registerVerified("member-outsider");
        onboard(owner);
        String dogId = createDog(owner, "Рекс");
        MvcResult eventResult = createHealthEvent(owner, dogId, "Заметка владельца");
        String eventId = readJson(eventResult).get("id").asText();
        String reminderId = createReminder(owner, dogId, "Обработка от клещей");

        MvcResult invited = invite(owner, member.email(), "MEMBER");
        assertThat(invited.getResponse().getStatus()).isEqualTo(201);
        JsonNode invitation = readJson(invited);
        assertThat(invitation.get("email").asText()).isEqualTo(member.email());
        assertThat(invitation.get("role").asText()).isEqualTo("MEMBER");
        assertThat(invitation.get("status").asText()).isEqualTo("PENDING");
        String invitationId = invitation.get("id").asText();
        assertThat(invited.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("invite=")
                .doesNotContain("tokenHash");

        String inviteToken = inviteToken(member.email());
        assertThat(inviteToken).hasSize(43);
        String outboxBody = outboxBody(member.email());
        assertThat(outboxBody)
                .contains("http://localhost:3000/family?invite=" + inviteToken)
                .contains(owner.email())
                .contains("Участник")
                .contains("7 дн.");
        assertThat(count("SELECT count(*) FROM household_invitations WHERE id = ? AND token_hash <> ?",
                UUID.fromString(invitationId), inviteToken)).isEqualTo(1);

        // Pending duplicates and self-invites conflict; invalid input is validated.
        MvcResult duplicateInvite = invite(owner, member.email(), "FAMILY_ADMIN");
        assertThat(duplicateInvite.getResponse().getStatus()).isEqualTo(409);
        assertThat(readJson(duplicateInvite).get("code").asText()).isEqualTo("household_conflict");
        assertThat(invite(owner, owner.email(), "MEMBER").getResponse().getStatus()).isEqualTo(409);
        assertThat(invite(owner, "not-an-email", "MEMBER").getResponse().getStatus()).isEqualTo(400);
        MvcResult invalidRole = postJson("/api/v1/household/invitations",
                Map.of("email", "valid-" + seq.getAndIncrement() + "@example.com", "role", "OWNER"),
                owner.bearer());
        assertThat(invalidRole.getResponse().getStatus()).isEqualTo(400);

        // Only the invited email can preview/accept.
        mockMvc.perform(get("/api/v1/household/invitations/{token}", inviteToken)
                        .header(AUTH, outsider.bearer()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("invitation_email_mismatch"));
        assertThat(postJson("/api/v1/household/invitations/" + inviteToken + "/accept", null, outsider.bearer())
                .getResponse().getStatus()).isEqualTo(403);

        MvcResult preview = mockMvc.perform(get("/api/v1/household/invitations/{token}", inviteToken)
                        .header(AUTH, member.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ownerEmail").value(owner.email()))
                .andExpect(jsonPath("$.role").value("MEMBER"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn();
        Instant expiresAt = Instant.parse(readJson(preview).get("expiresAt").asText());
        assertThat(Duration.between(Instant.now(), expiresAt)).isBetween(Duration.ofDays(6), Duration.ofDays(8));

        MvcResult accepted = postJson("/api/v1/household/invitations/" + inviteToken + "/accept",
                null, member.bearer());
        assertThat(accepted.getResponse().getStatus()).isEqualTo(200);
        JsonNode joined = readJson(accepted);
        assertThat(joined.get("ownerId").asText()).isEqualTo(owner.id());
        assertThat(joined.get("ownerEmail").asText()).isEqualTo(owner.email());
        assertThat(joined.get("role").asText()).isEqualTo("MEMBER");
        assertThat(joined.has("joinedAt")).isTrue();
        assertThat(postJson("/api/v1/household/invitations/" + inviteToken + "/accept", null, member.bearer())
                .getResponse().getStatus()).isEqualTo(409);
        assertThat(readJson(mockMvc.perform(get("/api/v1/household").header(AUTH, owner.bearer()))
                .andExpect(status().isOk()).andReturn()).get("members").size()).isEqualTo(1);

        // Overviews reflect membership and share only the intended data.
        JsonNode ownerOverview = readJson(mockMvc.perform(get("/api/v1/household")
                .header(AUTH, owner.bearer())).andExpect(status().isOk()).andReturn());
        assertThat(ownerOverview.get("members").get(0).get("userId").asText()).isEqualTo(member.id());
        assertThat(ownerOverview.get("members").get(0).get("email").asText()).isEqualTo(member.email());
        assertThat(ownerOverview.get("members").get(0).get("role").asText()).isEqualTo("MEMBER");
        assertThat(ownerOverview.get("invitations").get(0).get("status").asText()).isEqualTo("ACCEPTED");
        assertThat(ownerOverview.get("sharedWithMe").size()).isZero();

        JsonNode memberOverview = readJson(mockMvc.perform(get("/api/v1/household")
                .header(AUTH, member.bearer())).andExpect(status().isOk()).andReturn());
        assertThat(memberOverview.get("members").size()).isZero();
        assertThat(memberOverview.get("sharedWithMe").get(0).get("ownerId").asText()).isEqualTo(owner.id());
        assertThat(memberOverview.get("sharedWithMe").get(0).get("ownerEmail").asText()).isEqualTo(owner.email());
        assertThat(memberOverview.get("sharedWithMe").get(0).get("role").asText()).isEqualTo("MEMBER");

        // Shared dog appears in the member's list with the MEMBER role; outsider sees nothing.
        JsonNode memberDogs = readJson(mockMvc.perform(get("/api/v1/dogs").header(AUTH, member.bearer()))
                .andExpect(status().isOk()).andReturn());
        assertThat(memberDogs.size()).isEqualTo(1);
        assertThat(memberDogs.get(0).get("id").asText()).isEqualTo(dogId);
        assertThat(memberDogs.get(0).get("accessRole").asText()).isEqualTo("MEMBER");
        assertThat(memberDogs.get(0).get("notes").asText()).isEqualTo("Заметки владельца");
        JsonNode ownerDogs = readJson(mockMvc.perform(get("/api/v1/dogs").header(AUTH, owner.bearer()))
                .andExpect(status().isOk()).andReturn());
        assertThat(ownerDogs.get(0).get("accessRole").asText()).isEqualTo("OWNER");
        JsonNode outsiderDogs = readJson(mockMvc.perform(get("/api/v1/dogs").header(AUTH, outsider.bearer()))
                .andExpect(status().isOk()).andReturn());
        assertThat(outsiderDogs.size()).isZero();
        mockMvc.perform(get("/api/v1/dogs/{id}", dogId).header(AUTH, outsider.bearer()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("dog_not_found"));

        // MEMBER can read the profile, health journal and reminders.
        mockMvc.perform(get("/api/v1/dogs/{id}", dogId).header(AUTH, member.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessRole").value("MEMBER"))
                .andExpect(jsonPath("$.notes").value("Заметки владельца"));
        mockMvc.perform(get("/api/v1/dogs/{id}/health-events", dogId).header(AUTH, member.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
        mockMvc.perform(get("/api/v1/reminders").param("dogId", dogId).header(AUTH, member.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
        assertThat(count("SELECT count(*) FROM health_events WHERE id = ?", UUID.fromString(eventId))).isEqualTo(1);

        // MEMBER cannot edit the dog, upload files, write health events, create/delete reminders or manage access.
        assertForbidden(putJson("/api/v1/dogs/" + dogId,
                Map.of("name", "Новое имя", "sex", "MALE"), member.bearer()));
        assertForbidden(patchJson("/api/v1/dogs/" + dogId + "/visibility",
                Map.of("publicProfile", true), member.bearer()));
        assertForbidden(deleteRequest("/api/v1/dogs/" + dogId, member.bearer()));
        MvcResult memberPhoto = mockMvc.perform(multipart(HttpMethod.PUT, "/api/v1/dogs/{id}/photo", dogId)
                        .file(new MockMultipartFile("file", "avatar.jpg", "image/jpeg", jpegBytes()))
                        .header(AUTH, member.bearer()))
                .andReturn();
        assertThat(memberPhoto.getResponse().getStatus()).isEqualTo(403);
        assertForbidden(postJson("/api/v1/dogs/" + dogId + "/health-events",
                Map.of("type", "NOTE", "eventDate", LocalDate.now().toString(), "notes", "Нельзя"),
                member.bearer()));
        assertForbidden(deleteRequest("/api/v1/dogs/" + dogId + "/health-events/" + eventId, member.bearer()));
        assertForbidden(postJson("/api/v1/reminders", Map.of(
                "dogId", dogId, "title", "Нельзя", "dueLocal", "2099-01-31T09:00", "recurrence", "NONE"),
                member.bearer()));
        assertForbidden(deleteRequest("/api/v1/reminders/" + reminderId, member.bearer()));
        assertThat(patchJson("/api/v1/household/members/" + member.id(),
                Map.of("role", "FAMILY_ADMIN"), member.bearer()).getResponse().getStatus()).isEqualTo(404);

        // MEMBER may complete a family reminder.
        MvcResult completed = postJson("/api/v1/reminders/" + reminderId + "/complete", null, member.bearer());
        assertThat(completed.getResponse().getStatus()).isEqualTo(200);
        assertThat(readJson(completed).get("status").asText()).isEqualTo("COMPLETED");

        // Outsiders cannot read or complete anything belonging to the shared dog.
        mockMvc.perform(get("/api/v1/dogs/{id}", dogId).header(AUTH, outsider.bearer()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/dogs/{id}/health-events", dogId).header(AUTH, outsider.bearer()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/reminders").param("dogId", dogId).header(AUTH, outsider.bearer()))
                .andExpect(status().isNotFound());
        assertThat(postJson("/api/v1/reminders/" + reminderId + "/complete", null, outsider.bearer())
                .getResponse().getStatus()).isEqualTo(404);
        assertThat(readJson(postJson("/api/v1/reminders/" + reminderId + "/complete", null, outsider.bearer()))
                .get("code").asText()).isEqualTo("reminder_not_found");
    }

    @Test
    void familyAdminCanCareForSharedDogWithPhotoAndHealthButNotChangeVisibilityOrDelete() throws Exception {
        Account owner = registerVerified("admin-owner");
        Account admin = registerVerified("admin-user");
        Account outsider = registerVerified("admin-outsider");
        onboard(owner);
        onboard(admin);
        String dogId = createDog(owner, "Бим");

        MvcResult invited = invite(owner, admin.email(), "FAMILY_ADMIN");
        assertThat(invited.getResponse().getStatus()).isEqualTo(201);
        String inviteToken = inviteToken(admin.email());
        MvcResult accepted = postJson("/api/v1/household/invitations/" + inviteToken + "/accept",
                null, admin.bearer());
        assertThat(accepted.getResponse().getStatus()).isEqualTo(200);
        assertThat(readJson(accepted).get("role").asText()).isEqualTo("FAMILY_ADMIN");

        JsonNode adminDog = readJson(mockMvc.perform(get("/api/v1/dogs/{id}", dogId).header(AUTH, admin.bearer()))
                .andExpect(status().isOk()).andReturn());
        assertThat(adminDog.get("accessRole").asText()).isEqualTo("FAMILY_ADMIN");

        // FAMILY_ADMIN edits the profile and uploads a photo (visible to the owner too).
        mockMvc.perform(put("/api/v1/dogs/{id}", dogId)
                        .header(AUTH, admin.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "Бим Обновлённый", "breed", "Метис", "sex", "MALE"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Бим Обновлённый"))
                .andExpect(jsonPath("$.accessRole").value("FAMILY_ADMIN"));
        MvcResult uploaded = mockMvc.perform(multipart(HttpMethod.PUT, "/api/v1/dogs/{id}/photo", dogId)
                        .file(new MockMultipartFile("file", "avatar.jpg", "image/jpeg", jpegBytes()))
                        .header(AUTH, admin.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.photo.mimeType").value("image/jpeg"))
                .andReturn();
        String photoId = readJson(uploaded).get("photo").get("id").asText();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT owner_id::text FROM attachments WHERE id = ?", String.class, UUID.fromString(photoId)))
                .isEqualTo(owner.id());
        JsonNode ownerDog = readJson(mockMvc.perform(get("/api/v1/dogs/{id}", dogId).header(AUTH, owner.bearer()))
                .andExpect(status().isOk()).andReturn());
        assertThat(ownerDog.get("photo").get("id").asText()).isEqualTo(photoId);
        assertThat(ownerDog.get("photo").get("downloadUrl").asText()).startsWith("http");

        // FAMILY_ADMIN creates health events/reminders and completes/deletes reminders.
        String eventId = readJson(createHealthEvent(admin, dogId, "Осмотр семейного администратора"))
                .get("id").asText();
        mockMvc.perform(get("/api/v1/dogs/{id}/health-events", dogId).header(AUTH, owner.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].notes").value("Осмотр семейного администратора"))
                .andExpect(jsonPath("$[0].id").value(eventId));
        String reminderId = createReminder(admin, dogId, "Кормление вечером");
        MvcResult completed = postJson("/api/v1/reminders/" + reminderId + "/complete", null, owner.bearer());
        assertThat(completed.getResponse().getStatus()).isEqualTo(200);
        assertThat(deleteRequest("/api/v1/reminders/" + reminderId, admin.bearer()).getResponse().getStatus())
                .isEqualTo(204);

        // FAMILY_ADMIN cannot change public visibility, delete the dog or manage the household.
        assertForbidden(patchJson("/api/v1/dogs/" + dogId + "/visibility",
                Map.of("publicProfile", true), admin.bearer()));
        assertForbidden(deleteRequest("/api/v1/dogs/" + dogId, admin.bearer()));
        assertThat(patchJson("/api/v1/household/members/" + admin.id(),
                Map.of("role", "MEMBER"), admin.bearer()).getResponse().getStatus()).isEqualTo(404);
        assertThat(deleteRequest("/api/v1/household/members/" + admin.id(), admin.bearer())
                .getResponse().getStatus()).isEqualTo(404);
        assertThat(deleteRequest("/api/v1/household/members/" + owner.id(), admin.bearer())
                .getResponse().getStatus()).isEqualTo(404);

        // Owner may demote/promote; after demotion to MEMBER editing is forbidden and reads still work.
        MvcResult demoted = patchJson("/api/v1/household/members/" + admin.id(),
                Map.of("role", "MEMBER"), owner.bearer());
        assertThat(demoted.getResponse().getStatus()).isEqualTo(200);
        assertThat(readJson(demoted).get("role").asText()).isEqualTo("MEMBER");
        assertForbidden(putJson("/api/v1/dogs/" + dogId,
                Map.of("name", "Нельзя", "sex", "MALE"), admin.bearer()));
        mockMvc.perform(get("/api/v1/dogs/{id}/health-events", dogId).header(AUTH, admin.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
        mockMvc.perform(get("/api/v1/attachments/{id}/download-url", photoId).header(AUTH, admin.bearer()))
                .andExpect(status().isNotFound());
        MvcResult healthAttachment = mockMvc.perform(multipart("/api/v1/dogs/{id}/attachments", dogId)
                        .file(new MockMultipartFile("file", "note.png", "image/png", pngBytes()))
                        .header(AUTH, owner.bearer()))
                .andExpect(status().isCreated())
                .andReturn();
        String attachmentId = readJson(healthAttachment).get("id").asText();
        mockMvc.perform(get("/api/v1/attachments/{id}/download-url", attachmentId).header(AUTH, admin.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.downloadUrl").exists());
        assertThat(readJson(mockMvc.perform(get("/api/v1/attachments/{id}/download-url", attachmentId)
                        .header(AUTH, outsider.bearer()))
                .andReturn()).get("code").asText()).isEqualTo("attachment_not_found");
        mockMvc.perform(get("/api/v1/attachments/{id}/download-url", attachmentId).header(AUTH, outsider.bearer()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("attachment_not_found"));

        MvcResult promoted = patchJson("/api/v1/household/members/" + admin.id(),
                Map.of("role", "FAMILY_ADMIN"), owner.bearer());
        assertThat(promoted.getResponse().getStatus()).isEqualTo(200);
        assertThat(readJson(promoted).get("role").asText()).isEqualTo("FAMILY_ADMIN");
        assertThat(putJson("/api/v1/dogs/" + dogId,
                Map.of("name", "Снова можно", "sex", "MALE"), admin.bearer()).getResponse().getStatus())
                .isEqualTo(200);
    }

    @Test
    void declineRevokeExpireAndRemoveMemberAreOwnerControlled() throws Exception {
        Account owner = registerVerified("invite-owner");
        Account invitee = registerVerified("invite-user");
        Account outsider = registerVerified("invite-outsider");
        String dogId = createDog(owner, "Лайка");

        // Decline.
        assertThat(invite(owner, invitee.email(), "MEMBER").getResponse().getStatus()).isEqualTo(201);
        String declineToken = inviteToken(invitee.email());
        assertThat(postJson("/api/v1/household/invitations/" + declineToken + "/decline", null, invitee.bearer())
                .getResponse().getStatus()).isEqualTo(204);
        assertThat(latestInvitationStatus(owner.id(), invitee.email())).isEqualTo("DECLINED");
        assertThat(postJson("/api/v1/household/invitations/" + declineToken + "/accept", null, invitee.bearer())
                .getResponse().getStatus()).isEqualTo(409);
        assertThat(readJson(mockMvc.perform(get("/api/v1/household/invitations/{token}", declineToken)
                        .header(AUTH, invitee.bearer())).andReturn()).get("code").asText())
                .isEqualTo("invitation_conflict");

        // Revoke: only owner can revoke own pending invitation.
        MvcResult second = invite(owner, invitee.email(), "FAMILY_ADMIN");
        assertThat(second.getResponse().getStatus()).isEqualTo(201);
        String invitationId = readJson(second).get("id").asText();
        String revokeToken = inviteToken(invitee.email());
        assertThat(deleteRequest("/api/v1/household/invitations/" + invitationId, outsider.bearer())
                .getResponse().getStatus()).isEqualTo(404);
        assertThat(deleteRequest("/api/v1/household/invitations/" + invitationId, owner.bearer())
                .getResponse().getStatus()).isEqualTo(204);
        assertThat(latestInvitationStatus(owner.id(), invitee.email())).isEqualTo("REVOKED");
        assertThat(postJson("/api/v1/household/invitations/" + revokeToken + "/accept", null, invitee.bearer())
                .getResponse().getStatus()).isEqualTo(409);
        assertThat(deleteRequest("/api/v1/household/invitations/" + invitationId, owner.bearer())
                .getResponse().getStatus()).isEqualTo(409);

        // Accept, then owner removes the member: access is revoked immediately.
        assertThat(invite(owner, invitee.email(), "MEMBER").getResponse().getStatus()).isEqualTo(201);
        String acceptToken = inviteToken(invitee.email());
        assertThat(postJson("/api/v1/household/invitations/" + acceptToken + "/accept", null, invitee.bearer())
                .getResponse().getStatus()).isEqualTo(200);
        mockMvc.perform(get("/api/v1/dogs/{id}", dogId).header(AUTH, invitee.bearer()))
                .andExpect(status().isOk());
        assertThat(deleteRequest("/api/v1/household/members/" + invitee.id(), owner.bearer())
                .getResponse().getStatus()).isEqualTo(204);
        mockMvc.perform(get("/api/v1/dogs/{id}", dogId).header(AUTH, invitee.bearer()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("dog_not_found"));
        assertThat(deleteRequest("/api/v1/household/members/" + invitee.id(), owner.bearer())
                .getResponse().getStatus()).isEqualTo(404);

        // Expiration: preview/accept fail, the list reports EXPIRED, and a new invite is allowed.
        MvcResult expiredInvite = invite(owner, invitee.email(), "MEMBER");
        assertThat(expiredInvite.getResponse().getStatus()).isEqualTo(201);
        String expiredInvitationId = readJson(expiredInvite).get("id").asText();
        String expiredToken = inviteToken(invitee.email());
        jdbcTemplate.update(
                "UPDATE household_invitations SET expires_at = now() - interval '1 minute' WHERE id = ?",
                UUID.fromString(expiredInvitationId));
        MvcResult expiredPreview = mockMvc.perform(get("/api/v1/household/invitations/{token}", expiredToken)
                        .header(AUTH, invitee.bearer()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("invitation_expired"))
                .andReturn();
        assertThat(expiredPreview.getResponse().getStatus()).isEqualTo(409);
        assertThat(postJson("/api/v1/household/invitations/" + expiredToken + "/accept", null, invitee.bearer())
                .getResponse().getStatus()).isEqualTo(409);
        JsonNode ownerOverview = readJson(mockMvc.perform(get("/api/v1/household").header(AUTH, owner.bearer()))
                .andExpect(status().isOk()).andReturn());
        JsonNode expiredEntry = null;
        for (JsonNode item : ownerOverview.get("invitations")) {
            if (expiredInvitationId.equals(item.get("id").asText())) {
                expiredEntry = item;
            }
        }
        assertThat(expiredEntry).isNotNull();
        assertThat(expiredEntry.get("status").asText()).isEqualTo("EXPIRED");

        MvcResult reInvite = invite(owner, invitee.email(), "MEMBER");
        assertThat(reInvite.getResponse().getStatus()).isEqualTo(201);
        String newToken = inviteToken(invitee.email());
        assertThat(postJson("/api/v1/household/invitations/" + newToken + "/accept", null, invitee.bearer())
                .getResponse().getStatus()).isEqualTo(200);
        assertThat(latestInvitationStatus(owner.id(), invitee.email())).isEqualTo("ACCEPTED");
    }

    @Test
    void accountDeletionRemovesMembershipAndInvitationsWithoutBreakingSharedDogData() throws Exception {
        Account owner = registerVerified("delete-owner");
        Account member = registerVerified("delete-member");
        onboard(owner);
        String dogId = createDog(owner, "Тимка");
        assertThat(invite(owner, member.email(), "FAMILY_ADMIN").getResponse().getStatus()).isEqualTo(201);
        String token = inviteToken(member.email());
        assertThat(postJson("/api/v1/household/invitations/" + token + "/accept", null, member.bearer())
                .getResponse().getStatus()).isEqualTo(200);
        String eventId = readJson(createHealthEvent(member, dogId, "Запись семейного администратора"))
                .get("id").asText();

        // Member deletion: membership/invites disappear, shared dog/health row stay with the owner.
        assertThat(postJson("/api/v1/me/delete",
                Map.of("password", PASSWORD, "confirmation", "УДАЛИТЬ"), member.bearer())
                .getResponse().getStatus()).isEqualTo(204);
        assertThat(count("SELECT count(*) FROM household_members WHERE member_user_id = ?", UUID.fromString(member.id())))
                .isZero();
        assertThat(count("SELECT count(*) FROM household_invitations WHERE invitee_email = lower(?)", member.email()))
                .isZero();
        assertThat(count("SELECT count(*) FROM dogs WHERE id = ?", UUID.fromString(dogId))).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM health_events WHERE id = ? AND created_by = ?",
                UUID.fromString(eventId), UUID.fromString(member.id()))).isEqualTo(1);
        JsonNode ownerOverview = readJson(mockMvc.perform(get("/api/v1/household").header(AUTH, owner.bearer()))
                .andExpect(status().isOk()).andReturn());
        assertThat(ownerOverview.get("members").size()).isZero();
        mockMvc.perform(get("/api/v1/dogs/{id}", dogId).header(AUTH, owner.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessRole").value("OWNER"));

        // Owner deletion: the shared dog and all household links are erased; member loses access.
        Account owner2 = registerVerified("delete-owner2");
        Account member2 = registerVerified("delete-member2");
        String dog2 = createDog(owner2, "Соня");
        assertThat(invite(owner2, member2.email(), "MEMBER").getResponse().getStatus()).isEqualTo(201);
        String token2 = inviteToken(member2.email());
        assertThat(postJson("/api/v1/household/invitations/" + token2 + "/accept", null, member2.bearer())
                .getResponse().getStatus()).isEqualTo(200);
        assertThat(postJson("/api/v1/me/delete",
                Map.of("password", PASSWORD, "confirmation", "УДАЛИТЬ"), owner2.bearer())
                .getResponse().getStatus()).isEqualTo(204);
        assertThat(count("SELECT count(*) FROM household_members WHERE owner_id = ? OR member_user_id = ?",
                UUID.fromString(owner2.id()), UUID.fromString(owner2.id()))).isZero();
        assertThat(count("SELECT count(*) FROM household_invitations WHERE owner_id = ?", UUID.fromString(owner2.id())))
                .isZero();
        assertThat(count("SELECT count(*) FROM dogs WHERE id = ?", UUID.fromString(dog2))).isZero();
        mockMvc.perform(get("/api/v1/dogs/{id}", dog2).header(AUTH, member2.bearer()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("dog_not_found"));
        JsonNode memberOverview = readJson(mockMvc.perform(get("/api/v1/household").header(AUTH, member2.bearer()))
                .andExpect(status().isOk()).andReturn());
        assertThat(memberOverview.get("sharedWithMe").size()).isZero();
    }

    // --- helpers ---

    private Account registerVerified(String prefix) throws Exception {
        String email = "p12-" + prefix + "-" + seq.getAndIncrement() + "@example.com";
        String token = AuthTestSupport.registerVerified(mockMvc, objectMapper, jdbcTemplate, email);
        String id = jdbcTemplate.queryForObject(
                "SELECT id::text FROM app_users WHERE email = ?", String.class, email);
        return new Account(id, email, token);
    }

    private void onboard(Account account) throws Exception {
        String cityId = jdbcTemplate.queryForObject(
                "SELECT id::text FROM cities ORDER BY featured_order ASC NULLS LAST, name ASC, id ASC LIMIT 1",
                String.class);
        MvcResult result = mockMvc.perform(patch("/api/v1/me/onboarding")
                        .header(AUTH, account.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("cityId", cityId, "locale", "ru"))))
                .andReturn();
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
    }

    private String createDog(Account owner, String name) throws Exception {
        MvcResult result = postJson("/api/v1/dogs",
                Map.of("name", name, "sex", "MALE", "notes", "Заметки владельца"), owner.bearer());
        assertThat(result.getResponse().getStatus()).isEqualTo(201);
        return readJson(result).get("id").asText();
    }

    private MvcResult createHealthEvent(Account caller, String dogId, String notes) throws Exception {
        MvcResult result = postJson("/api/v1/dogs/" + dogId + "/health-events",
                Map.of("type", "NOTE", "eventDate", LocalDate.now().toString(), "notes", notes),
                caller.bearer());
        assertThat(result.getResponse().getStatus()).isEqualTo(201);
        return result;
    }

    private String createReminder(Account caller, String dogId, String title) throws Exception {
        MvcResult result = postJson("/api/v1/reminders", Map.of(
                "dogId", dogId,
                "title", title,
                "dueLocal", "2099-01-31T09:00",
                "recurrence", "NONE"
        ), caller.bearer());
        assertThat(result.getResponse().getStatus()).isEqualTo(201);
        return readJson(result).get("id").asText();
    }

    private MvcResult invite(Account owner, String email, String role) throws Exception {
        return postJson("/api/v1/household/invitations",
                Map.of("email", email, "role", role), owner.bearer());
    }

    private String inviteToken(String inviteeEmail) {
        String body = outboxBody(inviteeEmail);
        Matcher matcher = INVITE_LINK.matcher(body);
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }

    private String outboxBody(String recipientEmail) {
        return jdbcTemplate.queryForObject(
                "SELECT body_text FROM email_outbox WHERE recipient_email = ? "
                        + "AND subject = 'Приглашение в семейный доступ Doghood' "
                        + "ORDER BY created_at DESC, id DESC LIMIT 1",
                String.class,
                recipientEmail
        );
    }

    private String latestInvitationStatus(String ownerId, String email) {
        return jdbcTemplate.queryForObject(
                "SELECT status FROM household_invitations WHERE owner_id = ? AND invitee_email = ? "
                        + "ORDER BY created_at DESC, id DESC LIMIT 1",
                String.class, UUID.fromString(ownerId), email
        );
    }

    private void assertForbidden(MvcResult result) throws Exception {
        assertThat(result.getResponse().getStatus()).isEqualTo(403);
        assertThat(readJson(result).get("code").asText()).isEqualTo("forbidden");
    }

    private MvcResult postJson(String path, Object body, String bearer) throws Exception {
        var builder = post(path);
        if (body != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(json(body));
        }
        return mockMvc.perform(builder.header(AUTH, bearer)).andReturn();
    }

    private MvcResult putJson(String path, Object body, String bearer) throws Exception {
        return mockMvc.perform(put(path)
                        .header(AUTH, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body)))
                .andReturn();
    }

    private MvcResult patchJson(String path, Object body, String bearer) throws Exception {
        return mockMvc.perform(patch(path)
                        .header(AUTH, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body)))
                .andReturn();
    }

    private MvcResult deleteRequest(String path, String bearer) throws Exception {
        return mockMvc.perform(delete(path).header(AUTH, bearer)).andReturn();
    }

    private long count(String sql, Object... args) {
        Long value = jdbcTemplate.queryForObject(sql, Long.class, args);
        return value == null ? 0L : value;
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
        return java.util.Base64.getDecoder().decode(
                "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII="
        );
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    private JsonNode readJson(MvcResult result) throws Exception {
        return objectMapper.readTree(
                result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }
}
