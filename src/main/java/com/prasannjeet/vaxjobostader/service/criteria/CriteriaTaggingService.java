package com.prasannjeet.vaxjobostader.service.criteria;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.prasannjeet.vaxjobostader.jpa.CriteriaTagging;
import com.prasannjeet.vaxjobostader.jpa.CriteriaTaggingRepository;
import com.prasannjeet.vaxjobostader.jpa.House;
import com.prasannjeet.vaxjobostader.jpa.HouseRepository;
import com.prasannjeet.vaxjobostader.service.translation.ClaudeTranslator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * Ticks {@link ListingCriterion}s per listed home with Claude, from the
 * listing's Vidingehem feature list, floor and description. Results are
 * cached by a hash of that input, so homes sharing a building description
 * and feature list cost one call, and a listing is re-tagged only when its
 * input changes. Parking has no description and is not tagged.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CriteriaTaggingService {

    static final String SYSTEM_PROMPT = buildSystemPrompt();

    private final HouseRepository houseRepository;
    private final CriteriaTaggingRepository cache;
    private final ClaudeTranslator claude;
    private final ObjectMapper objectMapper;

    /** Hourly, on the sync thread: picks up new listings and changed descriptions or features. */
    @Scheduled(initialDelay = 3, fixedDelay = 60, timeUnit = TimeUnit.MINUTES)
    public void tagListings() {
        if (!claude.isEnabled()) return;
        int tagged = 0;
        int calls = 0;
        for (House house : houseRepository.findAllByListedTrue()) {
            if ("parking".equals(house.getType())) continue;
            String input = taggingInput(house);
            String sha = sha256(input);
            if (sha.equals(house.getCriteriaInputSha256())) continue;

            Optional<String> json = cache.findById(sha).map(CriteriaTagging::getCriteriaJson);
            if (json.isEmpty()) {
                calls++;
                json = claude.ask(SYSTEM_PROMPT, input, 2000L).flatMap(this::parseKeys).map(this::toJson);
                json.ifPresent(j -> saveToCache(sha, j));
            }
            if (json.isEmpty()) continue; // retried next run
            houseRepository.updateCriteria(house.getInternalId(), json.get(), sha);
            tagged++;
        }
        if (tagged > 0) log.info("Tagged criteria for {} listing(s) with {} model call(s).", tagged, calls);
    }

    /** Everything the model sees, in a stable form: the hash of this decides re-tagging. */
    String taggingInput(House house) {
        StringBuilder sb = new StringBuilder();
        sb.append("Type: ").append(nullToEmpty(house.getType())).append('\n');
        sb.append("Floor: ").append(nullToEmpty(house.getFloorDisplayName())).append('\n');
        sb.append("Features: ").append(String.join("; ", features(house.getIncludedJson()))).append('\n');
        sb.append("Description: ").append(nullToEmpty(house.getDescription()).strip());
        return sb.toString();
    }

    /**
     * Keys from the model's last JSON array (a reply that corrects itself ends
     * with the final one), unknown keys dropped, in display order. Empty if unreadable.
     */
    Optional<List<String>> parseKeys(String reply) {
        int start = reply.lastIndexOf('[');
        int end = reply.lastIndexOf(']');
        if (start < 0 || end < start) {
            log.warn("Criteria reply has no JSON array: {}", abbreviate(reply));
            return Optional.empty();
        }
        try {
            Set<ListingCriterion> found = EnumSet.noneOf(ListingCriterion.class);
            for (JsonNode node : objectMapper.readTree(reply.substring(start, end + 1))) {
                ListingCriterion c = ListingCriterion.byKey(node.asText());
                if (c != null) found.add(c);
            }
            return Optional.of(found.stream().map(ListingCriterion::getKey).toList());
        } catch (Exception e) {
            log.warn("Criteria reply is not valid JSON: {}", abbreviate(reply));
            return Optional.empty();
        }
    }

    private List<String> features(String includedJson) {
        List<String> out = new ArrayList<>();
        if (includedJson == null || includedJson.isBlank()) return out;
        try {
            for (JsonNode item : objectMapper.readTree(includedJson)) {
                String name = item.path("displayName").asText("");
                if (!name.isBlank()) out.add(name);
            }
        } catch (Exception e) {
            log.debug("Unreadable included JSON: {}", e.getMessage());
        }
        out.sort(String::compareTo);
        return out;
    }

    private void saveToCache(String sha, String json) {
        CriteriaTagging row = new CriteriaTagging();
        row.setInputSha256(sha);
        row.setCriteriaJson(json);
        row.setModel(claude.model());
        row.setTaggedAt(Instant.now());
        cache.save(row);
    }

    private String toJson(List<String> keys) {
        try {
            return objectMapper.writeValueAsString(keys);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String buildSystemPrompt() {
        String criteria = java.util.Arrays.stream(ListingCriterion.values())
            .map(c -> "- " + c.getKey() + ": " + c.getDefinition())
            .collect(Collectors.joining("\n"));
        return """
            You tag Swedish rental listings from Vidingehem (Växjö) with criteria for a search filter.
            You get the listing type, floor, Vidingehem's feature list (Swedish) and the description (Swedish).
            The description often describes the whole building or area rather than this apartment: use it for
            building and area criteria, and for apartment criteria only when it says all apartments have the feature.
            The feature list is specific to this apartment. Include a key only when the input clearly supports it;
            leave it out when it is not mentioned. Do not guess.

            Criteria:
            """ + criteria + """


            Reply with only a JSON array of the matching keys and nothing else, for example ["balcony","lake"],
            or [] if none apply.""";
    }

    static String sha256(String text) {
        try {
            return HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }

    private static String abbreviate(String s) {
        return s.length() > 200 ? s.substring(0, 200) + "..." : s;
    }
}
