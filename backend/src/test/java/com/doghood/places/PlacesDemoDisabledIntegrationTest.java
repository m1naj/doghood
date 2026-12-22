package com.doghood.places;

import com.doghood.places.domain.Place;
import com.doghood.places.domain.PlaceCategory;
import com.doghood.places.domain.PlaceSource;
import com.doghood.places.domain.PlaceVerificationStatus;
import com.doghood.places.repo.PlaceCategoryRepository;
import com.doghood.places.repo.PlaceRepository;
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
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "doghood.places.demo-fixtures-enabled=false")
@AutoConfigureMockMvc
@Testcontainers
class PlacesDemoDisabledIntegrationTest {

    private static final String AUTH = "Authorization";
    private static final String DEMO_CENTER_LAT = "55.751244";
    private static final String DEMO_CENTER_LON = "37.618423";
    private static final UUID DEMO_CITY_ID = UUID.fromString("11111111-1111-4111-8111-111111111111");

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
    private PlaceRepository placeRepository;

    @Autowired
    private PlaceCategoryRepository categoryRepository;

    @Test
    void disabledDemoFixturesAreNotSeededAndExistingDemoRowsAreHidden() throws Exception {
        String bearer = register("places-demo-disabled@example.com");

        // Categories are real taxonomy and stay available, but no demo places were seeded.
        mockMvc.perform(get("/api/v1/places/categories").header(AUTH, bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(9));
        mockMvc.perform(get("/api/v1/places/nearby")
                        .header(AUTH, bearer)
                        .param("lat", DEMO_CENTER_LAT)
                        .param("lon", DEMO_CENTER_LON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.items.length()").value(0));

        // Even if a demo row is present, it must stay hidden when fixtures are off.
        PlaceCategory park = categoryRepository.findBySlug("park").orElseThrow();
        Instant now = Instant.parse("2026-12-20T09:00:00Z");
        UUID hiddenDemoId = UUID.fromString("d0000000-0000-4000-8000-0000000000ff");
        placeRepository.save(new Place(
                hiddenDemoId, DEMO_CITY_ID, park.getId(),
                "Скрытая демо-карточка", "Демо-адрес: скрытый", 55.751244, 37.618423,
                null, null, null, null, null,
                PlaceSource.DEMO_FIXTURE, PlaceVerificationStatus.USER_SUBMITTED,
                true, null, now, now
        ));

        mockMvc.perform(get("/api/v1/places/nearby")
                        .header(AUTH, bearer)
                        .param("lat", DEMO_CENTER_LAT)
                        .param("lon", DEMO_CENTER_LON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
        mockMvc.perform(get("/api/v1/places/{id}", hiddenDemoId).header(AUTH, bearer))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("place_not_found"));

        // A non-demo published card at the same point remains visible.
        UUID visibleId = UUID.fromString("e1000000-0000-4000-8000-000000000001");
        placeRepository.save(new Place(
                visibleId, DEMO_CITY_ID, park.getId(),
                "Не-демо карточка", "ул. Тестовая, 1", 55.751244, 37.618423,
                null, null, null, null, null,
                PlaceSource.USER_SUGGESTION, PlaceVerificationStatus.USER_SUBMITTED,
                false, null, now, now
        ));
        mockMvc.perform(get("/api/v1/places/nearby")
                        .header(AUTH, bearer)
                        .param("lat", DEMO_CENTER_LAT)
                        .param("lon", DEMO_CENTER_LON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(visibleId.toString()))
                .andExpect(jsonPath("$.items[0].demo").value(false))
                .andExpect(jsonPath("$.items[0].distanceMeters").value(0))
                .andExpect(jsonPath("$.items[0].lastVerifiedAt").value(nullValue()));
        mockMvc.perform(get("/api/v1/places/{id}", visibleId).header(AUTH, bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationStatus").value("USER_SUBMITTED"))
                .andExpect(jsonPath("$.source").value("USER_SUGGESTION"))
                .andExpect(jsonPath("$.demo").value(false));
    }

    private String register(String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"Sup3rSecret!\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        return "Bearer " + objectMapper
                .readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .get("token").asText();
    }
}
