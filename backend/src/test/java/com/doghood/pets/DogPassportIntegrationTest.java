package com.doghood.pets;

import com.doghood.testsupport.AuthTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
class DogPassportIntegrationTest {

    private static final String AUTH = "Authorization";
    private static final String MOSCOW_CITY_ID = "11111111-1111-4111-8111-111111111111";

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

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void ownerControlsPublicFieldsAndDirectorySearchDoesNotLeakHiddenBreedOrSex() throws Exception {
        String owner = registerOnboard("passport-owner@example.com");
        String stranger = registerOnboard("passport-stranger@example.com");
        String dogId = createDog(owner, "Бим", "Метис", "MALE");
        String otherDogId = createDog(owner, "Рекс", "Лабрадор", "MALE");

        // Public profile is opt-in; defaults preserve the old card shape.
        mockMvc.perform(patch("/api/v1/dogs/" + dogId + "/visibility")
                        .header(AUTH, owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("publicProfile", true))))
                .andExpect(status().isOk());

        // Extended fields and toggles can be saved by the owner only.
        Map<String, Object> passport = new HashMap<>();
        passport.put("coatColor", "  рыжий с белым  ");
        passport.put("distinctiveFeatures", "  белое пятно на груди  ");
        passport.put("microchip", "  643000000000001  ");
        passport.put("publicContact", "  @bim_owner  ");
        passport.put("showBreed", false);
        passport.put("showSex", false);
        passport.put("showAge", true);
        passport.put("showPhoto", true);
        passport.put("showColor", true);
        passport.put("showFeatures", true);
        passport.put("showContact", true);
        mockMvc.perform(patch("/api/v1/dogs/" + dogId + "/passport")
                        .header(AUTH, owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(passport)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.coatColor").value("рыжий с белым"))
                .andExpect(jsonPath("$.distinctiveFeatures").value("белое пятно на груди"))
                .andExpect(jsonPath("$.microchip").value("643000000000001"))
                .andExpect(jsonPath("$.publicContact").value("@bim_owner"))
                .andExpect(jsonPath("$.showBreed").value(false))
                .andExpect(jsonPath("$.showSex").value(false))
                .andExpect(jsonPath("$.showColor").value(true))
                .andExpect(jsonPath("$.showContact").value(true));

        mockMvc.perform(patch("/api/v1/dogs/" + dogId + "/passport")
                        .header(AUTH, stranger)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("showBreed", true))))
                .andExpect(status().isNotFound());

        // Showing a contact without a contact value is rejected.
        mockMvc.perform(patch("/api/v1/dogs/" + otherDogId + "/passport")
                        .header(AUTH, owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("showContact", true))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_error"));

        // Public card exposes only allowed fields; microchip/notes/birth date never appear.
        MvcResult card = mockMvc.perform(get("/api/v1/public/dogs/" + dogId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Бим"))
                .andExpect(jsonPath("$.breed").value((Object) null))
                .andExpect(jsonPath("$.sex").value((Object) null))
                .andExpect(jsonPath("$.ageMonths").isNumber())
                .andExpect(jsonPath("$.coatColor").value("рыжий с белым"))
                .andExpect(jsonPath("$.distinctiveFeatures").value("белое пятно на груди"))
                .andExpect(jsonPath("$.contact").value("@bim_owner"))
                .andReturn();
        assertThat(card.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("643000000000001", "notes", "birthDate", "owner@example.com");

        // Hidden sex/breed do not match public filters, but the name still matches.
        mockMvc.perform(get("/api/v1/public/dogs")
                        .param("cityId", MOSCOW_CITY_ID)
                        .param("q", "Бим"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(dogId));
        mockMvc.perform(get("/api/v1/public/dogs")
                        .param("cityId", MOSCOW_CITY_ID)
                        .param("sex", "FEMALE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));

        // With a hidden breed, searching "Метис" must return 0, not leak the breed.
        mockMvc.perform(get("/api/v1/public/dogs")
                        .param("cityId", MOSCOW_CITY_ID)
                        .param("q", "Метис"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));

        // Partial PATCH preserves other fields (contact/color stay saved).
        mockMvc.perform(patch("/api/v1/dogs/" + dogId + "/passport")
                        .header(AUTH, owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("showSex", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.coatColor").value("рыжий с белым"))
                .andExpect(jsonPath("$.publicContact").value("@bim_owner"))
                .andExpect(jsonPath("$.showContact").value(true));

        // An explicit blank clears a field; clearing a shown contact is rejected.
        mockMvc.perform(patch("/api/v1/dogs/" + dogId + "/passport")
                        .header(AUTH, owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("publicContact", " "))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(patch("/api/v1/dogs/" + dogId + "/passport")
                        .header(AUTH, owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("publicContact", "", "showContact", false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.publicContact").value((Object) null))
                .andExpect(jsonPath("$.showContact").value(false))
                .andExpect(jsonPath("$.coatColor").value("рыжий с белым"));

        // If sex is shown again, sex filtering works for the public dog.
        mockMvc.perform(patch("/api/v1/dogs/" + dogId + "/passport")
                        .header(AUTH, owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("showSex", true))))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/public/dogs")
                        .param("cityId", MOSCOW_CITY_ID)
                        .param("sex", "MALE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1));
        mockMvc.perform(get("/api/v1/public/dogs")
                        .param("cityId", MOSCOW_CITY_ID)
                        .param("q", "Метис"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
    }

    private String registerOnboard(String email) throws Exception {
        String token = AuthTestSupport.registerVerified(mockMvc, objectMapper, jdbcTemplate, email);
        mockMvc.perform(patch("/api/v1/me/onboarding")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("cityId", MOSCOW_CITY_ID, "locale", "ru"))))
                .andExpect(status().isOk());
        return "Bearer " + token;
    }

    private String createDog(String bearer, String name, String breed, String sex) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/dogs")
                        .header(AUTH, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "name", name,
                                "breed", breed,
                                "sex", sex,
                                "birthDate", "2020-01-01"))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .get("id").asText();
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }
}
