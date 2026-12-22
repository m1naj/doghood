package com.doghood.identity;

import tools.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class AuthAndOnboardingIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(
            DockerImageName.parse("postgis/postgis:16-3.4").asCompatibleSubstituteFor("postgres"))
            .withDatabaseName("doghood")
            .withUsername("doghood")
            .withPassword("doghood");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void registerOnboardAndLogoutWorkWithRealDatabase() throws Exception {
        mockMvc.perform(get("/api/v1/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("unauthenticated"));

        String token = register("owner-flow@example.com");
        String bearer = "Bearer " + token;

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", "owner-flow@example.com", "password", "wrong-password"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_credentials"));

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", "owner-flow@example.com", "password", "Sup3rSecret!"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("email_already_used"));

        MvcResult citiesResult = mockMvc.perform(get("/api/v1/cities").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[0].name").value("Москва"))
                .andExpect(jsonPath("$[0].region").value("Москва"))
                .andExpect(jsonPath("$[0].demo").value(false))
                .andExpect(jsonPath("$[1].name").value("Санкт-Петербург"))
                .andExpect(jsonPath("$[2].name").value("Новосибирск"))
                .andExpect(jsonPath("$[2].timeZone").value("Asia/Novosibirsk"))
                .andExpect(jsonPath("$[3].name").value("Красноярск"))
                .andExpect(jsonPath("$[3].timeZone").value("Asia/Krasnoyarsk"))
                .andReturn();
        String cityId = objectMapper.readTree(citiesResult.getResponse().getContentAsString())
                .get(0).get("id").asText();

        mockMvc.perform(patch("/api/v1/me/onboarding")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("cityId", cityId, "locale", "ru"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.city.id").value(cityId))
                .andExpect(jsonPath("$.city.name").value("Москва"))
                .andExpect(jsonPath("$.city.demo").value(false))
                .andExpect(jsonPath("$.city.region").value("Москва"))
                .andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.locale").value("ru"))
                .andExpect(jsonPath("$.onboardingCompleted").value(true));

        mockMvc.perform(get("/api/v1/me").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("owner-flow@example.com"))
                .andExpect(jsonPath("$.city.id").value(cityId));

        // Search across all cities of Russia, escaped wildcards and featured order.
        mockMvc.perform(get("/api/v1/cities").param("q", "Новосиб").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Новосибирск"))
                .andExpect(jsonPath("$[0].region").value("Новосибирская обл."));
        mockMvc.perform(get("/api/v1/cities").param("q", "Санкт").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Санкт-Петербург"));
        mockMvc.perform(get("/api/v1/cities").param("q", "Владивосток").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("Владивосток"))
                .andExpect(jsonPath("$[0].timeZone").value("Asia/Vladivostok"));
        mockMvc.perform(get("/api/v1/cities").param("q", "%%").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get("/api/v1/cities").param("limit", "2").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].name").value("Москва"))
                .andExpect(jsonPath("$[1].name").value("Санкт-Петербург"));

        // The owner can change city later; other fields stay as they were.
        MvcResult novosibirsk = mockMvc.perform(get("/api/v1/cities")
                        .param("q", "Новосиб")
                        .header("Authorization", bearer))
                .andExpect(status().isOk())
                .andReturn();
        String novosibirskId = objectMapper.readTree(novosibirsk.getResponse().getContentAsString())
                .get(0).get("id").asText();
        mockMvc.perform(patch("/api/v1/me/city")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("cityId", novosibirskId))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.city.id").value(novosibirskId))
                .andExpect(jsonPath("$.city.name").value("Новосибирск"))
                .andExpect(jsonPath("$.city.timeZone").value("Asia/Novosibirsk"))
                .andExpect(jsonPath("$.locale").value("ru"))
                .andExpect(jsonPath("$.onboardingCompleted").value(true));
        mockMvc.perform(get("/api/v1/me").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.city.name").value("Новосибирск"));

        mockMvc.perform(patch("/api/v1/me/city")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("cityId", "00000000-0000-4000-8000-000000000000"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("city_not_found"));
        mockMvc.perform(patch("/api/v1/me/city")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_error"));

        mockMvc.perform(get("/api/v1/cities").param("q", "Москва").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Москва"));
        for (String[] invalid : new String[][]{
                {"limit", "0"}, {"limit", "51"}, {"limit", "abc"},
                {"q", "а".repeat(81)}
        }) {
            mockMvc.perform(get("/api/v1/cities").param(invalid[0], invalid[1]).header("Authorization", bearer))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("invalid_filter"));
        }
        mockMvc.perform(get("/api/v1/cities"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("unauthenticated"));

        mockMvc.perform(post("/api/v1/auth/logout").header("Authorization", bearer))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/me").header("Authorization", bearer))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("unauthenticated"));

        mockMvc.perform(get("/api/v1/me").header("Authorization", "Bearer not-a-real-token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("unauthenticated"));
    }

    @Test
    void registrationValidatesInputAndDoesNotEchoIt() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", "not-an-email", "password", "short"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_error"))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.email").doesNotExist());
    }

    private String register(String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", email, "password", "Sup3rSecret!"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.profile.onboardingCompleted").value(false))
                .andExpect(jsonPath("$.profile.city").doesNotExist())
                .andReturn();

        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        return body.get("token").asText();
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }
}
