package com.doghood.places;

import com.doghood.testsupport.AuthTestSupport;
import com.doghood.identity.repo.CityRepository;
import com.doghood.places.domain.AttributeSource;
import com.doghood.places.domain.Place;
import com.doghood.places.domain.PlaceAttribute;
import com.doghood.places.domain.PlaceAttributeKey;
import com.doghood.places.domain.PlaceCategory;
import com.doghood.places.domain.PlaceSource;
import com.doghood.places.domain.PlaceVerificationStatus;
import com.doghood.places.repo.PlaceAttributeRepository;
import com.doghood.places.repo.PlaceCategoryRepository;
import com.doghood.places.repo.PlaceRepository;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "doghood.places.demo-fixtures-enabled=true",
        "doghood.notifications.scheduling-enabled=false",
        "doghood.rate-limit.enabled=false"
})
@AutoConfigureMockMvc
@Testcontainers
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class PlacesIntegrationTest {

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
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlaceRepository placeRepository;

    @Autowired
    private PlaceAttributeRepository attributeRepository;

    @Autowired
    private PlaceCategoryRepository categoryRepository;

    @Autowired
    private CityRepository cityRepository;

    @Test
    @Order(1)
    void authenticatedUserSearchesNearbyPlacesWithPostgisFiltersAndPagination() throws Exception {
        mockMvc.perform(get("/api/v1/places/nearby")
                        .param("lat", DEMO_CENTER_LAT)
                        .param("lon", DEMO_CENTER_LON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray());
        mockMvc.perform(get("/api/v1/places/categories"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/places/d0000000-0000-4000-8000-000000000001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.demo").value(true));

        String bearer = register("places-viewer@example.com");

        mockMvc.perform(get("/api/v1/cities").header(AUTH, bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[0].name").value("Москва"))
                .andExpect(jsonPath("$[0].demo").value(false))
                .andExpect(jsonPath("$[0].centerLat").value(55.751244))
                .andExpect(jsonPath("$[0].centerLon").value(37.618423));

        mockMvc.perform(get("/api/v1/places/categories").header(AUTH, bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(9))
                .andExpect(jsonPath("$[0].slug").value("park"))
                .andExpect(jsonPath("$[0].name").value("Парки"))
                .andExpect(jsonPath("$[2].slug").value("cafe"))
                .andExpect(jsonPath("$[8].slug").value("boarding"));

        MvcResult allResult = mockMvc.perform(get("/api/v1/places/nearby")
                        .header(AUTH, bearer)
                        .param("lat", DEMO_CENTER_LAT)
                        .param("lon", DEMO_CENTER_LON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(5))
                .andExpect(jsonPath("$.limit").value(20))
                .andExpect(jsonPath("$.offset").value(0))
                .andExpect(jsonPath("$.items.length()").value(5))
                .andReturn();
        JsonNode allItems = readJson(allResult).get("items");

        List<String> expectedOrder = List.of("park", "dog_area", "cafe", "shop", "grooming");
        List<String> actualOrder = new ArrayList<>();
        int previousDistance = -1;
        for (JsonNode item : allItems) {
            actualOrder.add(item.get("category").get("slug").asText());
            int distance = item.get("distanceMeters").asInt();
            assertThat(distance).isGreaterThan(previousDistance);
            previousDistance = distance;
            assertThat(item.get("demo").asBoolean()).isTrue();
            assertThat(item.get("verificationStatus").asText()).isEqualTo("USER_SUBMITTED");
            assertThat(item.get("lastVerifiedAt").isNull()).isTrue();
            assertThat(item.get("address").asText()).startsWith("Демо-адрес:");
            assertThat(item.has("description")).isFalse();
            assertThat(item.has("phone")).isFalse();
            assertThat(item.has("visitingRules")).isFalse();
        }
        assertThat(actualOrder).containsExactlyElementsOf(expectedOrder);

        JsonNode park = allItems.get(0);
        assertThat(park.get("name").asText()).isEqualTo("Демо-парк «Зелёная аллея»");
        assertThat(park.get("distanceMeters").asInt()).isBetween(280, 420);
        assertThat(park.get("attributes")).hasSize(5);
        assertThat(park.get("attributes").get(0).get("key").asText()).isEqualTo("DOGS_ALLOWED");
        assertThat(park.get("attributes").get(0).get("value").asText()).isEqualTo("YES");
        assertThat(park.get("attributes").get(0).get("source").asText()).isEqualTo("DEMO_FIXTURE");
        assertThat(park.get("attributes").get(0).get("updatedAt").asText()).isNotBlank();
        String parkId = park.get("id").asText();

        // Category filter.
        mockMvc.perform(get("/api/v1/places/nearby")
                        .header(AUTH, bearer)
                        .param("lat", DEMO_CENTER_LAT)
                        .param("lon", DEMO_CENTER_LON)
                        .param("category", "cafe"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].name").value("Демо-кафе «Тёплая лапа»"))
                .andExpect(jsonPath("$.items[0].category.slug").value("cafe"));

        // Attribute filters use AND semantics and normalize case.
        mockMvc.perform(get("/api/v1/places/nearby")
                        .header(AUTH, bearer)
                        .param("lat", DEMO_CENTER_LAT)
                        .param("lon", DEMO_CENTER_LON)
                        .param("attribute", "dogs_allowed:yes")
                        .param("attribute", "water_bowl:yes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items[0].category.slug").value("park"))
                .andExpect(jsonPath("$.items[1].category.slug").value("dog_area"))
                .andExpect(jsonPath("$.items[2].category.slug").value("cafe"));

        mockMvc.perform(get("/api/v1/places/nearby")
                        .header(AUTH, bearer)
                        .param("lat", DEMO_CENTER_LAT)
                        .param("lon", DEMO_CENTER_LON)
                        .param("attribute", "TERRACE_ALLOWED:YES"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].category.slug").value("cafe"));

        // Name/address search with trigram-backed ILIKE and escaped wildcards.
        mockMvc.perform(get("/api/v1/places/nearby")
                        .header(AUTH, bearer)
                        .param("lat", DEMO_CENTER_LAT)
                        .param("lon", DEMO_CENTER_LON)
                        .param("q", "кафе"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].category.slug").value("cafe"));
        mockMvc.perform(get("/api/v1/places/nearby")
                        .header(AUTH, bearer)
                        .param("lat", DEMO_CENTER_LAT)
                        .param("lon", DEMO_CENTER_LON)
                        .param("q", "миска"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].category.slug").value("shop"));
        mockMvc.perform(get("/api/v1/places/nearby")
                        .header(AUTH, bearer)
                        .param("lat", DEMO_CENTER_LAT)
                        .param("lon", DEMO_CENTER_LON)
                        .param("q", "Демо%"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.items.length()").value(0));
        mockMvc.perform(get("/api/v1/places/nearby")
                        .header(AUTH, bearer)
                        .param("lat", DEMO_CENTER_LAT)
                        .param("lon", DEMO_CENTER_LON)
                        .param("q", "Демо-адрес"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(5));

        // Radius filter in meters.
        mockMvc.perform(get("/api/v1/places/nearby")
                        .header(AUTH, bearer)
                        .param("lat", DEMO_CENTER_LAT)
                        .param("lon", DEMO_CENTER_LON)
                        .param("radiusMeters", "1000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(4))
                .andExpect(jsonPath("$.items.length()").value(4))
                .andExpect(jsonPath("$.items[*].category.slug").value(not(hasItem("grooming"))));
        mockMvc.perform(get("/api/v1/places/nearby")
                        .header(AUTH, bearer)
                        .param("lat", DEMO_CENTER_LAT)
                        .param("lon", DEMO_CENTER_LON)
                        .param("radiusMeters", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.items.length()").value(0));

        // Only explicitly verified places; demo fixtures never claim verification.
        mockMvc.perform(get("/api/v1/places/nearby")
                        .header(AUTH, bearer)
                        .param("lat", DEMO_CENTER_LAT)
                        .param("lon", DEMO_CENTER_LON)
                        .param("onlyVerified", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.items.length()").value(0));

        // Pagination is stable and reports the total number of matches.
        MvcResult pageResult = mockMvc.perform(get("/api/v1/places/nearby")
                        .header(AUTH, bearer)
                        .param("lat", DEMO_CENTER_LAT)
                        .param("lon", DEMO_CENTER_LON)
                        .param("limit", "2")
                        .param("offset", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(5))
                .andExpect(jsonPath("$.limit").value(2))
                .andExpect(jsonPath("$.offset").value(1))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andReturn();
        JsonNode pageItems = readJson(pageResult).get("items");
        assertThat(pageItems.get(0).get("id").asText()).isEqualTo(allItems.get(1).get("id").asText());
        assertThat(pageItems.get(1).get("id").asText()).isEqualTo(allItems.get(2).get("id").asText());

        mockMvc.perform(get("/api/v1/places/nearby")
                        .header(AUTH, bearer)
                        .param("lat", DEMO_CENTER_LAT)
                        .param("lon", DEMO_CENTER_LON)
                        .param("offset", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(5))
                .andExpect(jsonPath("$.items.length()").value(0));

        // Detail of a demo place: honest unknown fields and demo source.
        mockMvc.perform(get("/api/v1/places/{id}", parkId).header(AUTH, bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(parkId))
                .andExpect(jsonPath("$.category.slug").value("park"))
                .andExpect(jsonPath("$.name").value("Демо-парк «Зелёная аллея»"))
                .andExpect(jsonPath("$.source").value("DEMO_FIXTURE"))
                .andExpect(jsonPath("$.verificationStatus").value("USER_SUBMITTED"))
                .andExpect(jsonPath("$.demo").value(true))
                .andExpect(jsonPath("$.lastVerifiedAt").value(nullValue()))
                .andExpect(jsonPath("$.phone").value(nullValue()))
                .andExpect(jsonPath("$.website").value(nullValue()))
                .andExpect(jsonPath("$.openingHours").value(nullValue()))
                .andExpect(jsonPath("$.description").value(not(containsString("null"))))
                .andExpect(jsonPath("$.visitingRules").isNotEmpty())
                .andExpect(jsonPath("$.attributes.length()").value(5))
                .andExpect(jsonPath("$.ownerId").doesNotExist());

        mockMvc.perform(get("/api/v1/places/not-a-uuid").header(AUTH, bearer))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"));
        mockMvc.perform(get("/api/v1/places/00000000-0000-4000-8000-000000000000").header(AUTH, bearer))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("place_not_found"));
    }

    @Test
    @Order(2)
    void hiddenStatusesAreIndistinguishableFromMissingPlacesAndVerificationNeedsADate() throws Exception {
        String bearer = register("places-status-viewer@example.com");
        PlaceCategory clinic = categoryRepository.findBySlug("clinic").orElseThrow();

        UUID verifiedId = UUID.fromString("e0000000-0000-4000-8000-000000000001");
        UUID submittedId = UUID.fromString("e0000000-0000-4000-8000-000000000002");
        UUID needsReviewId = UUID.fromString("e0000000-0000-4000-8000-000000000003");
        UUID rejectedId = UUID.fromString("e0000000-0000-4000-8000-000000000004");
        UUID businessId = UUID.fromString("e0000000-0000-4000-8000-000000000005");

        Instant now = Instant.parse("2026-12-20T09:00:00Z");
        Instant verifiedAt = Instant.parse("2026-12-01T10:00:00Z");
        Place verified = new Place(
                verifiedId, DEMO_CITY_ID, clinic.getId(),
                "Проверенное место", "ул. Проверенная, 1", 20.0010, 30.0,
                "Описание проверенной карточки", "Правила: только на поводке",
                null, null, null,
                PlaceSource.MODERATOR_IMPORT, PlaceVerificationStatus.MODERATOR_VERIFIED,
                null, null,
                false, verifiedAt, now, now
        );
        Place submitted = new Place(
                submittedId, DEMO_CITY_ID, clinic.getId(),
                "Место от пользователя", "ул. Пользовательская, 2", 20.0020, 30.0,
                null, null, null, null, null,
                PlaceSource.USER_SUGGESTION, PlaceVerificationStatus.USER_SUBMITTED,
                null, null,
                false, null, now, now
        );
        Place needsReview = new Place(
                needsReviewId, DEMO_CITY_ID, clinic.getId(),
                "Место на проверке", "ул. Проверяемая, 3", 20.0015, 30.0,
                null, null, null, null, null,
                PlaceSource.USER_SUGGESTION, PlaceVerificationStatus.NEEDS_REVIEW,
                null, null,
                false, null, now, now
        );
        Place rejected = new Place(
                rejectedId, DEMO_CITY_ID, clinic.getId(),
                "Отклонённое место", "ул. Отклонённая, 4", 20.0012, 30.0,
                null, null, null, null, null,
                PlaceSource.USER_SUGGESTION, PlaceVerificationStatus.REJECTED,
                null, null,
                false, null, now, now
        );
        Place business = new Place(
                businessId, DEMO_CITY_ID, clinic.getId(),
                "Место бизнеса", "ул. Бизнесовая, 5", 20.0018, 30.0,
                null, null, null, null, null,
                PlaceSource.BUSINESS_OWNER, PlaceVerificationStatus.BUSINESS_CLAIMED,
                null, null,
                false, null, now, now
        );
        placeRepository.saveAll(List.of(verified, submitted, needsReview, rejected, business));
        attributeRepository.saveAll(List.of(
                new PlaceAttribute(UUID.randomUUID(), verifiedId, PlaceAttributeKey.DOGS_ALLOWED,
                        "YES", AttributeSource.MODERATOR, now),
                new PlaceAttribute(UUID.randomUUID(), verifiedId, PlaceAttributeKey.WATER_BOWL,
                        "NO", AttributeSource.MODERATOR, now),
                new PlaceAttribute(UUID.randomUUID(), submittedId, PlaceAttributeKey.DOGS_ALLOWED,
                        "YES", AttributeSource.BUSINESS_OWNER, now)
        ));

        // Default public search: published statuses only, ordered by distance.
        mockMvc.perform(get("/api/v1/places/nearby")
                        .header(AUTH, bearer)
                        .param("lat", "20.0")
                        .param("lon", "30.0")
                        .param("radiusMeters", "2000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items.length()").value(3))
                .andExpect(jsonPath("$.items[0].id").value(verifiedId.toString()))
                .andExpect(jsonPath("$.items[0].verificationStatus").value("MODERATOR_VERIFIED"))
                .andExpect(jsonPath("$.items[0].lastVerifiedAt").value("2026-12-01T10:00:00Z"))
                .andExpect(jsonPath("$.items[0].demo").value(false))
                .andExpect(jsonPath("$.items[1].id").value(businessId.toString()))
                .andExpect(jsonPath("$.items[1].verificationStatus").value("BUSINESS_CLAIMED"))
                .andExpect(jsonPath("$.items[2].id").value(submittedId.toString()))
                .andExpect(jsonPath("$.items[2].verificationStatus").value("USER_SUBMITTED"))
                .andExpect(jsonPath("$.items[*].id").value(not(hasItem(needsReviewId.toString()))))
                .andExpect(jsonPath("$.items[*].id").value(not(hasItem(rejectedId.toString()))));

        mockMvc.perform(get("/api/v1/places/nearby")
                        .header(AUTH, bearer)
                        .param("lat", "20.0")
                        .param("lon", "30.0")
                        .param("onlyVerified", "true")
                        .param("category", "clinic"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(verifiedId.toString()));

        mockMvc.perform(get("/api/v1/places/nearby")
                        .header(AUTH, bearer)
                        .param("lat", "20.0")
                        .param("lon", "30.0")
                        .param("attribute", "WATER_BOWL:NO"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(verifiedId.toString()));

        // Detail of a verified card exposes the verification date and rules.
        mockMvc.perform(get("/api/v1/places/{id}", verifiedId).header(AUTH, bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationStatus").value("MODERATOR_VERIFIED"))
                .andExpect(jsonPath("$.source").value("MODERATOR_IMPORT"))
                .andExpect(jsonPath("$.lastVerifiedAt").value("2026-12-01T10:00:00Z"))
                .andExpect(jsonPath("$.demo").value(false))
                .andExpect(jsonPath("$.visitingRules").value("Правила: только на поводке"))
                .andExpect(jsonPath("$.description").value("Описание проверенной карточки"))
                .andExpect(jsonPath("$.attributes.length()").value(2))
                .andExpect(jsonPath("$.attributes[0].key").value("DOGS_ALLOWED"))
                .andExpect(jsonPath("$.attributes[0].source").value("MODERATOR"))
                .andExpect(jsonPath("$.attributes[1].key").value("WATER_BOWL"))
                .andExpect(jsonPath("$.attributes[1].value").value("NO"));

        // Published unverified statuses are readable; moderation states are 404.
        mockMvc.perform(get("/api/v1/places/{id}", submittedId).header(AUTH, bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationStatus").value("USER_SUBMITTED"))
                .andExpect(jsonPath("$.lastVerifiedAt").value(nullValue()));
        mockMvc.perform(get("/api/v1/places/{id}", businessId).header(AUTH, bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationStatus").value("BUSINESS_CLAIMED"));
        mockMvc.perform(get("/api/v1/places/{id}", needsReviewId).header(AUTH, bearer))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("place_not_found"));
        mockMvc.perform(get("/api/v1/places/{id}", rejectedId).header(AUTH, bearer))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("place_not_found"));

        // Invalid filters return one unified 400 without echoing rejected input.
        List<String[]> invalidQueryStrings = List.of(
                new String[]{},
                new String[]{"lat", "91", "lon", "30"},
                new String[]{"lat", "abc", "lon", "30"},
                new String[]{"lat", "NaN", "lon", "30"},
                new String[]{"lat", "20", "lon", "181"},
                new String[]{"lat", "20", "lon", "30", "radiusMeters", "50"},
                new String[]{"lat", "20", "lon", "30", "radiusMeters", "50001"},
                new String[]{"lat", "20", "lon", "30", "limit", "0"},
                new String[]{"lat", "20", "lon", "30", "limit", "51"},
                new String[]{"lat", "20", "lon", "30", "offset", "-1"},
                new String[]{"lat", "20", "lon", "30", "offset", "10001"},
                new String[]{"lat", "20", "lon", "30", "onlyVerified", "maybe"},
                new String[]{"lat", "20", "lon", "30", "category", "unknown_slug"},
                new String[]{"lat", "20", "lon", "30", "category", "bad!"},
                new String[]{"lat", "20", "lon", "30", "q", "a"},
                new String[]{"lat", "20", "lon", "30", "attribute", "DOGS_ALLOWED"},
                new String[]{"lat", "20", "lon", "30", "attribute", "DOGS_ALLOWED:MAYBE"},
                new String[]{"lat", "20", "lon", "30", "attribute", "UNKNOWN:YES"},
                new String[]{"lat", "20", "lon", "30", "attribute", "DOGS_ALLOWED:YES",
                        "attribute", "DOGS_ALLOWED:NO"}
        );
        for (String[] raw : invalidQueryStrings) {
            var request = get("/api/v1/places/nearby").header(AUTH, bearer);
            for (int index = 0; index < raw.length; index += 2) {
                request.param(raw[index], raw[index + 1]);
            }
            mockMvc.perform(request)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("invalid_filter"))
                    .andExpect(jsonPath("$.message").value("Place search filters are invalid"));
        }

        // A card cannot be verified without an actual verification date.
        assertThat(placeRepository.findById(verifiedId).orElseThrow().getLastVerifiedAt())
                .isEqualTo(verifiedAt);
        assertThat(cityRepository.findById(DEMO_CITY_ID).orElseThrow().getCenterLat())
                .isEqualTo(55.751244);
        assertThat(cityRepository.findById(DEMO_CITY_ID).orElseThrow().getCenterLon())
                .isEqualTo(37.618423);
    }

    private String register(String email) throws Exception {
        return "Bearer " + AuthTestSupport.registerVerified(mockMvc, objectMapper, jdbcTemplate, email);
    }

    private JsonNode readJson(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }
}
