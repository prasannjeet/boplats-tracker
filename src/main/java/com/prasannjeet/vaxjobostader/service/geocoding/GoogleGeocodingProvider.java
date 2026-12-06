package com.prasannjeet.vaxjobostader.service.geocoding;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.prasannjeet.vaxjobostader.config.AppConfig;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * Google Geocoding API. Tried first when a key is configured: it resolves
 * the messy Momentum strings ("garage", number ranges, "väg A 22 A") that
 * Nominatim cannot. Volume is tiny because results are cached per address.
 */
@Component
@Order(1)
@Slf4j
public class GoogleGeocodingProvider implements GeocodingProvider {

    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final AppConfig.Geocoding.Google config;

    public GoogleGeocodingProvider(ObjectMapper objectMapper, AppConfig appConfig) {
        this.objectMapper = objectMapper;
        this.config = appConfig.getGeocoding().getGoogle();
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    }

    @Override
    public String name() {
        return "google";
    }

    @Override
    public boolean isEnabled() {
        return config.getApiKey() != null && !config.getApiKey().isBlank();
    }

    @Override
    public GeocodeOutcome geocode(String address) {
        if (address == null || address.isBlank()) return GeocodeOutcome.notFound();

        String url = config.getBaseUrl()
            + "?region=se&address=" + URLEncoder.encode(address, StandardCharsets.UTF_8)
            + "&key=" + URLEncoder.encode(config.getApiKey(), StandardCharsets.UTF_8);
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
            .header("Accept", "application/json")
            .timeout(Duration.ofSeconds(15))
            .GET()
            .build();

        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() / 100 != 2) {
                log.warn("Google geocoding returned HTTP {} for '{}'", response.statusCode(), address);
                return GeocodeOutcome.failed();
            }
            JsonNode root = objectMapper.readTree(response.body());
            String status = root.path("status").asText();
            switch (status) {
                case "OK" -> {
                    JsonNode geometry = root.path("results").path(0).path("geometry");
                    JsonNode location = geometry.path("location");
                    if (!location.has("lat") || !location.has("lng")) return GeocodeOutcome.notFound();
                    // APPROXIMATE is a town or postcode guess: a pin there would mislead,
                    // so let the next provider try. Street-level matches are kept.
                    if ("APPROXIMATE".equals(geometry.path("location_type").asText())) {
                        return GeocodeOutcome.notFound();
                    }
                    return GeocodeOutcome.found(location.get("lat").asDouble(), location.get("lng").asDouble());
                }
                case "ZERO_RESULTS" -> {
                    return GeocodeOutcome.notFound();
                }
                default -> {
                    // REQUEST_DENIED, OVER_QUERY_LIMIT, ...: a key or quota problem, not the address.
                    log.warn("Google geocoding status {} for '{}': {}", status, address,
                        root.path("error_message").asText(""));
                    return GeocodeOutcome.failed();
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return GeocodeOutcome.failed();
        } catch (Exception e) {
            log.warn("Google geocoding failed for '{}': {}", address, e.getMessage());
            return GeocodeOutcome.failed();
        }
    }
}
