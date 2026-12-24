package com.doghood.geocoding;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "doghood.notifications.scheduling-enabled=false",
        "doghood.rate-limit.enabled=false",
        "doghood.geocoding.enabled=true",
        "doghood.geocoding.country-codes=ru",
        "doghood.geocoding.accept-language=ru"
})
@AutoConfigureMockMvc
@Testcontainers
class GeocodingIntegrationTest {

    private static final String USER_AGENT = "DoghoodIntegrationTest/1.0 (+https://test.example)";
    private static final AtomicInteger REQUESTS = new AtomicInteger();
    private static final AtomicReference<String> LAST_QUERY = new AtomicReference<>();
    private static final AtomicReference<String> LAST_UA = new AtomicReference<>();
    private static final AtomicReference<String> LAST_ACCEPT_LANGUAGE = new AtomicReference<>();

    private static final HttpServer STUB = startStub();

    static HttpServer startStub() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", GeocodingIntegrationTest::handleStub);
            server.start();
            return server;
        } catch (IOException exception) {
            throw new IllegalStateException("Could not start geocoder stub", exception);
        }
    }

    private static void handleStub(HttpExchange exchange) throws IOException {
        REQUESTS.incrementAndGet();
        String rawQuery = exchange.getRequestURI().getRawQuery();
        LAST_QUERY.set(rawQuery);
        LAST_UA.set(exchange.getRequestHeaders().getFirst("User-Agent"));
        LAST_ACCEPT_LANGUAGE.set(exchange.getRequestHeaders().getFirst("Accept-Language"));
        String q = queryParams(rawQuery).getOrDefault("q", "");
        int status = 200;
        String body;
        if (q.contains("upstream_fail")) {
            status = 500;
            body = "{\"error\":\"temporary\"}";
        } else if (q.contains("malformed_query")) {
            body = "not-json";
        } else if (q.contains("empty_query")) {
            body = "[]";
        } else {
            body = """
                    [
                      {"display_name":"%s, Красный проспект, 1","lat":"55.0302","lon":"82.9204"},
                      {"display_name":"%s, Красный проспект, 2","lat":"55.0310","lon":"82.9210"}
                    ]
                    """.formatted(q.replace("\"", ""), q.replace("\"", ""));
        }
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    private static Map<String, String> queryParams(String rawQuery) {
        Map<String, String> result = new ConcurrentHashMap<>();
        if (rawQuery == null || rawQuery.isBlank()) {
            return result;
        }
        for (String pair : rawQuery.split("&")) {
            int idx = pair.indexOf('=');
            if (idx > 0) {
                result.put(
                        URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8),
                        URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8)
                );
            }
        }
        return result;
    }

    @DynamicPropertySource
    static void geocoderProperties(DynamicPropertyRegistry registry) {
        registry.add("doghood.geocoding.base-url",
                () -> "http://127.0.0.1:" + STUB.getAddress().getPort());
        registry.add("doghood.geocoding.user-agent", () -> USER_AGENT);
        registry.add("doghood.geocoding.min-interval", () -> "PT0S");
        registry.add("doghood.geocoding.request-timeout", () -> "PT1S");
        registry.add("doghood.geocoding.connect-timeout", () -> "PT1S");
        registry.add("doghood.geocoding.cache-ttl", () -> "PT5M");
    }

    @AfterAll
    static void stopStub() {
        STUB.stop(0);
    }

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
    void anonymousSearchAddsCitySendsProviderHeadersAndCachesResults() throws Exception {
        String cityId = jdbcTemplate.queryForObject(
                "SELECT id::text FROM cities WHERE name = ? LIMIT 1", String.class, "Новосибирск");
        String query = "Уникальный адрес " + UUID.randomUUID();
        int requestsBefore = REQUESTS.get();

        MvcResult first = mockMvc.perform(get("/api/v1/geo/search")
                        .param("q", query)
                        .param("cityId", cityId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results.length()").value(2))
                .andExpect(jsonPath("$.results[0].displayName").value(
                        "Новосибирск, " + query + ", Красный проспект, 1"))
                .andExpect(jsonPath("$.results[0].lat").value(55.0302))
                .andExpect(jsonPath("$.results[0].lon").value(82.9204))
                .andReturn();
        assertThat(REQUESTS.get()).isEqualTo(requestsBefore + 1);
        Map<String, String> params = queryParams(LAST_QUERY.get());
        assertThat(params.get("q")).isEqualTo("Новосибирск, " + query);
        assertThat(params.get("format")).isEqualTo("jsonv2");
        assertThat(params.get("limit")).isEqualTo("5");
        assertThat(params.get("countrycodes")).isEqualTo("ru");
        assertThat(params.get("accept-language")).isEqualTo("ru");
        assertThat(LAST_UA.get()).isEqualTo(USER_AGENT);
        assertThat(LAST_ACCEPT_LANGUAGE.get()).isEqualTo("ru");
        assertThat(first.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain(USER_AGENT);

        // Same normalized query/city is served from cache.
        mockMvc.perform(get("/api/v1/geo/search")
                        .param("q", "  " + query.toLowerCase() + "  ")
                        .param("cityId", cityId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results.length()").value(2));
        assertThat(REQUESTS.get()).isEqualTo(requestsBefore + 1);

        // Without cityId the free-form query is sent as-is.
        String noCityQuery = "Бердск " + UUID.randomUUID();
        mockMvc.perform(get("/api/v1/geo/search").param("q", noCityQuery))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results.length()").value(2));
        assertThat(REQUESTS.get()).isEqualTo(requestsBefore + 2);
        assertThat(queryParams(LAST_QUERY.get()).get("q")).isEqualTo(noCityQuery);
    }

    @Test
    void invalidQueriesAndCitiesReturn400WithoutCallingUpstream() throws Exception {
        int requestsBefore = REQUESTS.get();
        String cityId = jdbcTemplate.queryForObject(
                "SELECT id::text FROM cities WHERE name = ? LIMIT 1", String.class, "Новосибирск");
        String longQuery = "а".repeat(161);
        String unknownCity = UUID.randomUUID().toString();

        MvcResult[] results = {
                mockMvc.perform(get("/api/v1/geo/search")).andReturn(),
                mockMvc.perform(get("/api/v1/geo/search").param("q", "ab")).andReturn(),
                mockMvc.perform(get("/api/v1/geo/search").param("q", "   ")).andReturn(),
                mockMvc.perform(get("/api/v1/geo/search").param("q", longQuery)).andReturn(),
                mockMvc.perform(get("/api/v1/geo/search").param("q", "Красный\nпроспект")).andReturn(),
                mockMvc.perform(get("/api/v1/geo/search")
                        .param("q", "Красный проспект")
                        .param("cityId", "not-a-uuid")).andReturn(),
                mockMvc.perform(get("/api/v1/geo/search")
                        .param("q", "Красный проспект")
                        .param("cityId", unknownCity)).andReturn(),
                mockMvc.perform(get("/api/v1/geo/search").param("cityId", cityId)).andReturn()
        };
        for (MvcResult result : results) {
            assertThat(result.getResponse().getStatus()).isEqualTo(400);
            JsonNode body = objectMapper.readTree(
                    result.getResponse().getContentAsString(StandardCharsets.UTF_8));
            assertThat(body.get("code").asText()).isEqualTo("invalid_filter");
            assertThat(result.getResponse().getContentAsString(StandardCharsets.UTF_8))
                    .doesNotContain(longQuery)
                    .doesNotContain("Красный");
        }
        assertThat(REQUESTS.get()).isEqualTo(requestsBefore);
    }

    @Test
    void upstreamFailuresReturn503AndWritesStayProtected() throws Exception {
        String cityId = jdbcTemplate.queryForObject(
                "SELECT id::text FROM cities WHERE name = ? LIMIT 1", String.class, "Новосибирск");
        String failing = "upstream_fail " + UUID.randomUUID();

        MvcResult failed = mockMvc.perform(get("/api/v1/geo/search")
                        .param("q", failing)
                        .param("cityId", cityId))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("geocoding_unavailable"))
                .andReturn();
        assertThat(failed.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain(failing)
                .doesNotContain("temporary");

        mockMvc.perform(get("/api/v1/geo/search")
                        .param("q", "malformed_query " + UUID.randomUUID())
                        .param("cityId", cityId))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("geocoding_unavailable"));

        mockMvc.perform(get("/api/v1/geo/search")
                        .param("q", "empty_query " + UUID.randomUUID())
                        .param("cityId", cityId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results.length()").value(0));

        mockMvc.perform(post("/api/v1/geo/search")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("unauthenticated"));
        mockMvc.perform(get("/api/v1/me"))
                .andExpect(status().isUnauthorized());
    }
}
