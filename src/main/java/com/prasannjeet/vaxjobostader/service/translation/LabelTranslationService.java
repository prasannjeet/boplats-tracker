package com.prasannjeet.vaxjobostader.service.translation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.prasannjeet.vaxjobostader.jpa.HouseRepository;
import com.prasannjeet.vaxjobostader.jpa.LabelTranslation;
import com.prasannjeet.vaxjobostader.jpa.LabelTranslationRepository;
import com.prasannjeet.vaxjobostader.jpa.ObjectType;
import com.prasannjeet.vaxjobostader.jpa.ObjectTypeRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * English for the Swedish labels Vidingehem sends and the site shows: type
 * names and descriptions, parking types, floors and apartment features.
 * Each distinct label is translated once (cached by its exact text); the
 * database keeps the Swedish original and the SPA swaps in the English via
 * GET /api/labels. Place names, addresses and file names are not labels.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class LabelTranslationService {

    private final LabelTranslationRepository repository;
    private final HouseRepository houseRepository;
    private final ObjectTypeRepository objectTypeRepository;
    private final ClaudeTranslator translator;
    private final ObjectMapper objectMapper;

    /** Translates labels not seen before; hourly, so new values from Momentum follow on their own. */
    @Scheduled(initialDelay = 2, fixedDelay = 60, timeUnit = TimeUnit.MINUTES)
    public void translateNewLabels() {
        if (!translator.isEnabled()) return;

        Set<String> existing = repository.findAll().stream()
            .map(LabelTranslation::getSource).collect(Collectors.toSet());
        int added = 0;
        for (String label : collectLabels()) {
            if (existing.contains(label)) continue;
            var english = translator.translateLabel(label);
            if (english.isEmpty()) continue; // retried on the next run
            LabelTranslation row = new LabelTranslation();
            row.setSourceSha256(DescriptionTranslationService.sha256(label));
            row.setSource(label);
            row.setEnglish(english.get());
            row.setModel(translator.model());
            row.setTranslatedAt(Instant.now());
            repository.save(row);
            added++;
        }
        if (added > 0) log.info("Translated {} new label(s).", added);
    }

    /** Swedish label → English, for every label translated so far. */
    public Map<String, String> all() {
        return repository.findAll().stream()
            .collect(Collectors.toMap(LabelTranslation::getSource, LabelTranslation::getEnglish, (a, b) -> a));
    }

    Set<String> collectLabels() {
        Set<String> labels = new LinkedHashSet<>();
        for (ObjectType t : objectTypeRepository.findAll()) {
            labels.add(t.getDisplayName());
            labels.add(t.getDescription());
        }
        labels.addAll(houseRepository.findDistinctRentalObjectTypes());
        labels.addAll(houseRepository.findDistinctFloorDisplayNames());
        for (String json : houseRepository.findDistinctIncludedJson()) {
            try {
                for (JsonNode item : objectMapper.readTree(json)) {
                    labels.add(item.path("displayName").asText(null));
                }
            } catch (Exception e) {
                log.debug("Skipping unreadable included JSON: {}", e.getMessage());
            }
        }
        labels.removeIf(s -> s == null || s.isBlank());
        return labels;
    }
}
