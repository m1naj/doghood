package com.doghood.geocoding.service;

import com.doghood.geocoding.api.dto.GeocodeResultResponse;
import com.doghood.geocoding.api.exception.GeocodingUnavailableException;
import com.doghood.geocoding.config.GeocodingProperties;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * Nominatim-compatible proxy with a global 1 request/second-style throttle,
 * in-memory result cache and no autocomplete. Queries and responses are never
 * logged; only the configured User-Agent identifies the application upstream.
 */
@Service
public class NominatimGeocoder {

    private static final int MAX_CACHE_ENTRIES = 1000;
    private static final long MAX_THROTTLE_WAIT_MILLIS = 1500L;

    private final GeocodingProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final String baseUrl;
    private final ConcurrentHashMap<String, CacheEntry> cache = new ConcurrentHashMap<>();
    private final Object throttleLock = new Object();
    private long nextAllowedNanos = 0L;

    public NominatimGeocoder(GeocodingProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        String trimmed = properties.baseUrl().trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        this.baseUrl = trimmed;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(properties.connectTimeout())
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    public List<GeocodeResultResponse> search(String query, String cityName) {
        if (!properties.enabled()) {
            throw new GeocodingUnavailableException();
        }
        String normalizedQuery = query.trim();
        String normalizedCity = cityName == null ? "" : cityName.trim();
        String cacheKey = normalizedCity.toLowerCase(Locale.ROOT) + "|"
                + normalizedQuery.toLowerCase(Locale.ROOT);
        Instant now = Instant.now();
        CacheEntry cached = cache.get(cacheKey);
        if (cached != null) {
            if (cached.expiresAt().isAfter(now)) {
                return cached.results();
            }
            cache.remove(cacheKey, cached);
        }

        reserveUpstreamSlot();
        String upstreamQuery = normalizedCity.isEmpty()
                ? normalizedQuery
                : normalizedCity + ", " + normalizedQuery;
        URI uri = buildUri(upstreamQuery);
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(properties.requestTimeout())
                .header("User-Agent", properties.userAgent())
                .header("Accept", "application/json")
                .header("Accept-Language", properties.acceptLanguage())
                .GET()
                .build();

        HttpResponse<String> response;
        try {
            response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new GeocodingUnavailableException();
        } catch (Exception exception) {
            throw new GeocodingUnavailableException();
        }
        if (response.statusCode() != 200) {
            throw new GeocodingUnavailableException();
        }
        List<GeocodeResultResponse> results = parseResults(response.body());
        putCache(cacheKey, results);
        return results;
    }

    private void reserveUpstreamSlot() {
        long minIntervalNanos = properties.minInterval().toNanos();
        if (minIntervalNanos <= 0) {
            return;
        }
        synchronized (throttleLock) {
            long waitNanos = nextAllowedNanos - System.nanoTime();
            if (waitNanos > 0) {
                long waitMillis = TimeUnit.NANOSECONDS.toMillis(waitNanos);
                if (waitMillis > MAX_THROTTLE_WAIT_MILLIS) {
                    throw new GeocodingUnavailableException();
                }
                try {
                    TimeUnit.NANOSECONDS.sleep(waitNanos);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new GeocodingUnavailableException();
                }
            }
            nextAllowedNanos = System.nanoTime() + minIntervalNanos;
        }
    }

    private URI buildUri(String query) {
        String endpoint = baseUrl + "/search"
                + "?format=jsonv2"
                + "&limit=" + properties.maxResults()
                + "&countrycodes=" + encode(properties.countryCodes())
                + "&accept-language=" + encode(properties.acceptLanguage())
                + "&q=" + encode(query);
        try {
            return URI.create(endpoint);
        } catch (IllegalArgumentException exception) {
            throw new GeocodingUnavailableException();
        }
    }

    private List<GeocodeResultResponse> parseResults(String body) {
        try {
            JsonNode root = objectMapper.readTree(body);
            if (root == null || !root.isArray()) {
                throw new GeocodingUnavailableException();
            }
            List<GeocodeResultResponse> results = new ArrayList<>();
            for (JsonNode item : root) {
                if (results.size() >= properties.maxResults()) {
                    break;
                }
                if (item == null || !item.isObject()) {
                    continue;
                }
                String displayName = item.path("display_name").asText("").trim();
                String latRaw = item.path("lat").asText("");
                String lonRaw = item.path("lon").asText("");
                if (displayName.isEmpty() || latRaw.isBlank() || lonRaw.isBlank()) {
                    continue;
                }
                double lat;
                double lon;
                try {
                    lat = Double.parseDouble(latRaw.trim());
                    lon = Double.parseDouble(lonRaw.trim());
                } catch (NumberFormatException exception) {
                    continue;
                }
                if (!Double.isFinite(lat) || !Double.isFinite(lon)
                        || lat < -90.0 || lat > 90.0
                        || lon < -180.0 || lon > 180.0) {
                    continue;
                }
                results.add(new GeocodeResultResponse(displayName, lat, lon));
            }
            return List.copyOf(results);
        } catch (GeocodingUnavailableException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new GeocodingUnavailableException();
        }
    }

    private void putCache(String key, List<GeocodeResultResponse> results) {
        cache.put(key, new CacheEntry(results, Instant.now().plus(properties.cacheTtl())));
        if (cache.size() > MAX_CACHE_ENTRIES) {
            Instant now = Instant.now();
            cache.entrySet().removeIf(entry -> !entry.getValue().expiresAt().isAfter(now));
            if (cache.size() > MAX_CACHE_ENTRIES * 2) {
                cache.clear();
            }
        }
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private record CacheEntry(List<GeocodeResultResponse> results, Instant expiresAt) {
    }
}
