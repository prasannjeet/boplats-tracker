package com.prasannjeet.vaxjobostader.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.prasannjeet.vaxjobostader.client.dto.house.HouseDetail;
import com.prasannjeet.vaxjobostader.client.dto.house.HouseListItem;
import com.prasannjeet.vaxjobostader.client.dto.house.HouseListResponse;
import com.prasannjeet.vaxjobostader.client.dto.house.ObjectTypeMetadata;
import com.prasannjeet.vaxjobostader.config.AppConfig;
import com.prasannjeet.vaxjobostader.util.StaticUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

@Service
@Slf4j
public class VaxjobostaderClient {

    private static final int PAGE_SIZE = 2000;
    // Paging guard: far above Vidingehem's ~1,000 listings.
    private static final int MAX_ITEMS = 20_000;
    private static final long PAGE_FETCH_DELAY_MS = 1000;

    private final ObjectMapper mapper;
    private final URI hostUri;
    private final String apiKey;
    private final HttpClient httpClient;
    private final long pageFetchDelayMs;

    @Autowired
    public VaxjobostaderClient(AppConfig config) {
        this.mapper = StaticUtils.getMapper();
        this.hostUri = URI.create(config.getVbUrl());
        this.apiKey = config.getVbApiKey();
        this.httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_2)
                .connectTimeout(Duration.ofSeconds(10))
                .build();
        this.pageFetchDelayMs = PAGE_FETCH_DELAY_MS;
        log.info("VaxjobostaderClient initialized with URI: {}", this.hostUri);
    }

    /** Package-private constructor for unit tests — allows injecting a mock HttpClient with zero inter-page delay. */
    VaxjobostaderClient(URI hostUri, String apiKey, HttpClient httpClient, ObjectMapper mapper) {
        this.hostUri = hostUri;
        this.apiKey = apiKey;
        this.httpClient = httpClient;
        this.mapper = mapper;
        this.pageFetchDelayMs = 0;
    }

    private HttpRequest.Builder getBaseRequestBuilder(URI uri) {
        return HttpRequest.newBuilder()
                .uri(uri)
                // A server that accepts but never answers must not hang the single sync thread.
                .timeout(Duration.ofSeconds(30))
                .header("X-Api-Key", this.apiKey)
                .header("Accept", "application/json, text/plain, */*");
    }

    /**
     * Fetches the full list (every type). One request holds all of it today
     * (~1,000 items, ~600 KB); paging only kicks in past PAGE_SIZE. The result
     * is complete or an exception: count must be present and match, since a
     * partial list would end every listing it misses.
     */
    public List<HouseListItem> getAllPropertiesList() throws IOException, InterruptedException {
        List<HouseListItem> all = new ArrayList<>();
        Integer total = null;
        int offset = 0;

        do {
            URI pageUri = URI.create(hostUri + "?limit=" + PAGE_SIZE + "&offset=" + offset);
            HttpRequest request = getBaseRequestBuilder(pageUri).GET().build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new IOException("List fetch at offset=" + offset + " returned HTTP " + response.statusCode());
            }
            HouseListResponse page = mapper.readValue(response.body(), HouseListResponse.class);
            if (page.count() == null) {
                throw new IOException("List response at offset=" + offset + " has no count");
            }
            if (total == null) total = page.count();
            List<HouseListItem> items = page.items() != null ? page.items() : List.of();
            if (items.isEmpty()) break;
            all.addAll(items);
            offset += items.size(); // by what came back, in case the server caps the page size
            if (offset < total) Thread.sleep(pageFetchDelayMs);
        } while (offset < total && offset < MAX_ITEMS);

        if (all.size() != total) {
            throw new IOException("Incomplete list: got " + all.size() + " of " + total + " items");
        }
        log.info("Fetched {} items from list API.", all.size());
        return all;
    }

    /** Returns null when the API returns a non-200 status (e.g. unknown type ID). */
    public ObjectTypeMetadata getTypeMetadata(String typeId) throws IOException, InterruptedException {
        URI metaUri = URI.create(hostUri + "/types/" + typeId);
        HttpRequest request = getBaseRequestBuilder(metaUri).GET().build();
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            log.warn("Type metadata not found for typeId={}. Status: {}", typeId, response.statusCode());
            return null;
        }
        return mapper.readValue(response.body(), ObjectTypeMetadata.class);
    }

    public HouseDetail getPropertyDetail(String id) throws IOException, InterruptedException {
        URI detailUri = URI.create(hostUri + "/" + id);
        HttpRequest request = getBaseRequestBuilder(detailUri).GET().build();
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        int status = response.statusCode();
        if (status == 200) {
            return mapper.readValue(response.body(), HouseDetail.class);
        }
        if (status == 404 || (status == 400 && isNotAvailable(response.body()))) {
            throw new ListingUnavailableException(id, status);
        }
        throw new IOException("Detail fetch for " + id + " returned HTTP " + status);
    }

    /** Momentum's withdrawn-ad answer: {@code {"error":{"subcode":"NotAvailable", ...}}}. */
    private boolean isNotAvailable(String body) {
        if (body == null || body.isBlank()) return false;
        try {
            return "NotAvailable".equals(mapper.readTree(body).path("error").path("subcode").asText());
        } catch (IOException e) {
            return false;
        }
    }
}
