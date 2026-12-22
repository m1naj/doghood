package com.doghood.pets;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class DogProfilesIntegrationTest {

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
    void ownerManagesDogsAndAnotherOwnerCannotAccessThem() throws Exception {
        mockMvc.perform(get("/api/v1/dogs"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("unauthenticated"));

        String ownerToken = register("dog-owner@example.com");
        String strangerToken = register("dog-stranger@example.com");
        String ownerBearer = "Bearer " + ownerToken;
        String strangerBearer = "Bearer " + strangerToken;

        MvcResult created = mockMvc.perform(post("/api/v1/dogs")
                        .header("Authorization", ownerBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(dogJson("Рекс", "Метис", "2023-04-01", "MALE", "Спокойный на прогулке")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Рекс"))
                .andExpect(jsonPath("$.breed").value("Метис"))
                .andExpect(jsonPath("$.birthDate").value("2023-04-01"))
                .andExpect(jsonPath("$.sex").value("MALE"))
                .andExpect(jsonPath("$.notes").value("Спокойный на прогулке"))
                .andExpect(jsonPath("$.ownerId").doesNotExist())
                .andReturn();

        JsonNode dog = objectMapper.readTree(created.getResponse().getContentAsString());
        String dogId = dog.get("id").asText();

        mockMvc.perform(get("/api/v1/dogs").header("Authorization", ownerBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(dogId))
                .andExpect(jsonPath("$[0].name").value("Рекс"));

        mockMvc.perform(get("/api/v1/dogs").header("Authorization", strangerBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());

        mockMvc.perform(get("/api/v1/dogs/{id}", dogId).header("Authorization", strangerBearer))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("dog_not_found"));

        mockMvc.perform(put("/api/v1/dogs/{id}", dogId)
                        .header("Authorization", strangerBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(dogJson("Чужая правка", null, null, "FEMALE", null)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("dog_not_found"));

        mockMvc.perform(delete("/api/v1/dogs/{id}", dogId).header("Authorization", strangerBearer))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("dog_not_found"));

        mockMvc.perform(put("/api/v1/dogs/{id}", dogId)
                        .header("Authorization", ownerBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(dogJson("Рекс-младший", "Лабрадор", "2023-04-02", "MALE", "Любит мяч")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Рекс-младший"))
                .andExpect(jsonPath("$.breed").value("Лабрадор"))
                .andExpect(jsonPath("$.notes").value("Любит мяч"));

        mockMvc.perform(get("/api/v1/dogs/{id}", dogId).header("Authorization", ownerBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Рекс-младший"));

        mockMvc.perform(delete("/api/v1/dogs/{id}", dogId).header("Authorization", ownerBearer))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/dogs/{id}", dogId).header("Authorization", ownerBearer))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("dog_not_found"));

        mockMvc.perform(get("/api/v1/dogs").header("Authorization", ownerBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());

        mockMvc.perform(get("/api/v1/dogs/not-a-uuid").header("Authorization", ownerBearer))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"))
                .andExpect(jsonPath("$.message").value("Request parameter is invalid"))
                .andExpect(jsonPath("$.not-a-uuid").doesNotExist());

        mockMvc.perform(delete("/api/v1/dogs/not-a-uuid").header("Authorization", ownerBearer))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"));

        mockMvc.perform(put("/api/v1/dogs/not-a-uuid")
                        .header("Authorization", ownerBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(dogJson("Рекс", null, null, "UNKNOWN", null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"));

        assertThat(dogId).isNotBlank();
    }

    @Test
    void dogProfileValidationRejectsBadInputWithoutEchoingIt() throws Exception {
        String ownerToken = register("dog-validation@example.com");
        String bearer = "Bearer " + ownerToken;

        mockMvc.perform(post("/api/v1/dogs")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(dogJson("   ", "Метис", "2099-01-01", "NOT_A_SEX", "x".repeat(1001))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_error"))
                .andExpect(jsonPath("$.name").doesNotExist())
                .andExpect(jsonPath("$.sex").doesNotExist());
    }

    private String register(String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", "Sup3rSecret!"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        return body.get("token").asText();
    }

    private String dogJson(
            String name,
            String breed,
            String birthDate,
            String sex,
            String notes
    ) throws Exception {
        Map<String, Object> values = new HashMap<>();
        values.put("name", name);
        values.put("breed", breed);
        values.put("birthDate", birthDate);
        values.put("sex", sex);
        values.put("notes", notes);
        return objectMapper.writeValueAsString(values);
    }
}
