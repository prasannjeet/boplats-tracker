package com.prasannjeet.vaxjobostader.service.geocoding;

import com.prasannjeet.vaxjobostader.jpa.AddressGeocode;
import com.prasannjeet.vaxjobostader.jpa.AddressGeocodeRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Cache-first geocoding lookup. Houses share addresses across re-listings,
 * so a single building is geocoded at most once. Enabled providers are
 * tried in {@code @Order} (Google, then Nominatim) until one finds it.
 * Persisted outcomes:
 *   SUCCESS   → coordinates stored; subsequent calls return them with no
 *               provider round-trip.
 *   NOT_FOUND → stored only when every provider answered "no match", so an
 *               unresolvable string isn't retried each cycle.
 *   FAILED    → NOT stored when any provider failed transiently and none
 *               found it; the next caller will retry.
 */
@Service
@Slf4j
public class AddressGeocodeService {

    private final AddressGeocodeRepository repository;
    private final List<GeocodingProvider> providers;

    public AddressGeocodeService(AddressGeocodeRepository repository, List<GeocodingProvider> providers) {
        this.repository = repository;
        this.providers = providers;
    }

    @Transactional
    public Optional<Coordinates> resolve(String address) {
        if (address == null) return Optional.empty();
        String key = address.trim();
        if (key.isEmpty()) return Optional.empty();

        Optional<AddressGeocode> cached = repository.findById(key);
        if (cached.isPresent()) {
            AddressGeocode hit = cached.get();
            return hit.getStatus() == AddressGeocode.Status.SUCCESS
                ? Optional.of(new Coordinates(hit.getLatitude(), hit.getLongitude()))
                : Optional.empty();
        }

        List<GeocodingProvider> enabled = providers.stream().filter(GeocodingProvider::isEnabled).toList();
        boolean anyFailed = false;
        for (GeocodingProvider provider : enabled) {
            GeocodeOutcome outcome = provider.geocode(key);
            switch (outcome.status()) {
                case FOUND -> {
                    Coordinates c = outcome.coordinates();
                    repository.save(new AddressGeocode(
                        key, c.latitude(), c.longitude(), AddressGeocode.Status.SUCCESS, provider.name(), Instant.now()));
                    log.info("Geocoded address '{}' via {} → ({}, {})", key, provider.name(), c.latitude(), c.longitude());
                    return Optional.of(c);
                }
                case FAILED -> anyFailed = true;
                case NOT_FOUND -> { /* try the next provider */ }
            }
        }

        if (anyFailed || enabled.isEmpty()) {
            // Intentionally not cached: the next sync should retry.
            return Optional.empty();
        }
        String names = enabled.stream().map(GeocodingProvider::name).collect(Collectors.joining(","));
        repository.save(new AddressGeocode(key, null, null, AddressGeocode.Status.NOT_FOUND, names, Instant.now()));
        log.info("Geocoded address '{}' → not found by {} (cached)", key, names);
        return Optional.empty();
    }
}
