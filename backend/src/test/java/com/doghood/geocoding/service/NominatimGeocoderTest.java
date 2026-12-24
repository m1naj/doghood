package com.doghood.geocoding.service;

import com.doghood.geocoding.api.dto.GeocodeResultResponse;
import com.doghood.geocoding.api.exception.GeocodingUnavailableException;
import com.doghood.geocoding.config.GeocodingProperties;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class NominatimGeocoderTest {

    private static final String USER_AGENT = "DoghoodTest/1.0 (+https://test.example; contact: test@example.com)";

    private HttpServer server;
    private final AtomicInteger requests = new AtomicInteger();
    private final AtomicReference<String> lastQueryString = new AtomicReference<>();
    private final AtomicReference<String> lastUserAgent = new AtomicReference<>();
    private final AtomicReference<String> lastAcceptLanguage = new AtomicReference<>();
    private final AtomicReference<String> lastAccept = new AtomicReference<>();
    private final Map<String, StubResponse> responses = new ConcurrentHashMap<>();

    private final ObjectMapper mapper = JsonMapper.builder().build();

    record StubResponse(int status, String body, long delayMs) {
    }

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", this::handle);
        server.start();
    }

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    private void handle(HttpExchange exchange) throws IOException {
        requests.incrementAndGet();
        lastQueryString.set(exchange.getRequestURI().getRawQuery());
        lastUserAgent.set(exchange.getRequestHeaders().getFirst("User-Agent"));
        lastAcceptLanguage.set(exchange.getRequestHeaders().getFirst("Accept-Language"));
        lastAccept.set(exchange.getRequestHeaders().getFirst("Accept"));
        StubResponse response = responses.getOrDefault("default", new StubResponse(200, "[]", 0));
        if (response.delayMs() > 0) {
            try {
                Thread.sleep(response.delayMs());
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            }
        }
        byte[] bytes = response.body().getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(response.status(), bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    private String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    private GeocodingProperties props(Duration minInterval, Duration requestTimeout, int maxResults) {
        return new GeocodingProperties(
                true,
                baseUrl() + "/",
                USER_AGENT,
                Duration.ofSeconds(2),
                requestTimeout,
                minInterval,
                Duration.ofHours(1),
                maxResults,
                "ru",
                "ru"
        );
    }

    @Test
    void searchBuildsNominatimRequestMapsValidResultsAndCaches() {
        responses.put("default", new StubResponse(200, """
                [
                  {"display_name":"Новосибирск, Красный проспект, 1","lat":"55.0302","lon":"82.9204"},
                  {"display_name":"Broken","lat":"999","lon":"82.92"},
                  {"display_name":"","lat":"55.04","lon":"82.93"},
                  {"display_name":"Новосибирск, Красный проспект, 2","lat":55.04,"lon":82.93},
                  "ignored"
                ]
                """, 0));
        NominatimGeocoder geocoder = new NominatimGeocoder(
                props(Duration.ZERO, Duration.ofSeconds(2), 2), mapper);

        List<GeocodeResultResponse> results = geocoder.search("  Красный проспект 1  ", " Новосибирск ");

        assertThat(results).hasSize(2);
        assertThat(results.get(0).displayName()).isEqualTo("Новосибирск, Красный проспект, 1");
        assertThat(results.get(0).lat()).isEqualTo(55.0302);
        assertThat(results.get(0).lon()).isEqualTo(82.9204);
        assertThat(results.get(1).displayName()).isEqualTo("Новосибирск, Красный проспект, 2");
        assertThat(requests.get()).isEqualTo(1);

        Map<String, String> params = queryParams(lastQueryString.get());
        assertThat(params.get("format")).isEqualTo("jsonv2");
        assertThat(params.get("limit")).isEqualTo("2");
        assertThat(params.get("countrycodes")).isEqualTo("ru");
        assertThat(params.get("accept-language")).isEqualTo("ru");
        assertThat(params.get("q")).isEqualTo("Новосибирск, Красный проспект 1");
        assertThat(lastUserAgent.get()).isEqualTo(USER_AGENT);
        assertThat(lastAcceptLanguage.get()).isEqualTo("ru");
        assertThat(lastAccept.get()).isEqualTo("application/json");

        // Case/whitespace-normalized repeat is served from cache, without another upstream call.
        List<GeocodeResultResponse> cached = geocoder.search("красный проспект 1", "новосибирск");
        assertThat(cached).isEqualTo(results);
        assertThat(requests.get()).isEqualTo(1);

        // Another city is a different cache key and request; minInterval=0 keeps it fast.
        geocoder.search("Красный проспект 1", "Бердск");
        assertThat(requests.get()).isEqualTo(2);
        assertThat(queryParams(lastQueryString.get()).get("q")).isEqualTo("Бердск, Красный проспект 1");
    }

    @Test
    void searchWithoutCityDoesNotPrefixQuery() {
        responses.put("default", new StubResponse(200, "[{\"display_name\":\"Бердск\",\"lat\":\"54.75\",\"lon\":\"83.1\"}]", 0));
        NominatimGeocoder geocoder = new NominatimGeocoder(
                props(Duration.ZERO, Duration.ofSeconds(2), 5), mapper);

        assertThat(geocoder.search("Бердск", null)).hasSize(1);
        assertThat(queryParams(lastQueryString.get()).get("q")).isEqualTo("Бердск");
    }

    @Test
    void searchThrottlesUpstreamAndRejectsWhenSlotWaitIsTooLong() {
        responses.put("default", new StubResponse(200, "[{\"display_name\":\"A\",\"lat\":\"55\",\"lon\":\"82\"}]", 0));
        NominatimGeocoder throttled = new NominatimGeocoder(
                props(Duration.ofMillis(180), Duration.ofSeconds(2), 5), mapper);

        throttled.search("Первый адрес", "Новосибирск");
        long started = System.nanoTime();
        throttled.search("Второй адрес", "Новосибирск");
        long elapsedMs = Duration.ofNanos(System.nanoTime() - started).toMillis();
        assertThat(elapsedMs).isGreaterThanOrEqualTo(120);
        assertThat(requests.get()).isEqualTo(2);

        NominatimGeocoder busy = new NominatimGeocoder(
                props(Duration.ofSeconds(2), Duration.ofSeconds(2), 5), mapper);
        busy.search("Третий адрес", "Новосибирск");
        assertThatThrownBy(() -> busy.search("Четвёртый адрес", "Новосибирск"))
                .isInstanceOf(GeocodingUnavailableException.class);
        assertThat(requests.get()).isEqualTo(3);
    }

    @Test
    void upstreamErrorsMalformedResponsesTimeoutsAndDisabledModeFailClosed() {
        responses.put("default", new StubResponse(500, "{\"error\":\"busy\"}", 0));
        NominatimGeocoder geocoder = new NominatimGeocoder(
                props(Duration.ZERO, Duration.ofMillis(500), 5), mapper);
        assertThatThrownBy(() -> geocoder.search("Ошибка сервера", "Новосибирск"))
                .isInstanceOf(GeocodingUnavailableException.class);

        responses.put("default", new StubResponse(200, "not-json", 0));
        assertThatThrownBy(() -> geocoder.search("Плохой ответ", "Новосибирск"))
                .isInstanceOf(GeocodingUnavailableException.class);

        responses.put("default", new StubResponse(200, "{\"not\":\"an array\"}", 0));
        assertThatThrownBy(() -> geocoder.search("Не массив", "Новосибирск"))
                .isInstanceOf(GeocodingUnavailableException.class);

        responses.put("default", new StubResponse(200, "[]", 350));
        NominatimGeocoder slow = new NominatimGeocoder(
                props(Duration.ZERO, Duration.ofMillis(100), 5), mapper);
        assertThatThrownBy(() -> slow.search("Медленный ответ", "Новосибирск"))
                .isInstanceOf(GeocodingUnavailableException.class);

        GeocodingProperties disabled = new GeocodingProperties(
                false, baseUrl(), USER_AGENT, Duration.ofSeconds(2), Duration.ofSeconds(2),
                Duration.ZERO, Duration.ofHours(1), 5, "ru", "ru");
        int requestsBefore = requests.get();
        assertThatThrownBy(() -> new NominatimGeocoder(disabled, mapper).search("Выключено", "Новосибирск"))
                .isInstanceOf(GeocodingUnavailableException.class);
        assertThat(requests.get()).isEqualTo(requestsBefore);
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
                        java.net.URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8),
                        java.net.URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8)
                );
            }
        }
        return result;
    }
}
