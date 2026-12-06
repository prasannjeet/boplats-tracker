package com.prasannjeet.vaxjobostader.service.translation;

import com.prasannjeet.vaxjobostader.jpa.DescriptionTranslation;
import com.prasannjeet.vaxjobostader.jpa.DescriptionTranslationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;

/**
 * Cache-first description translation: each distinct Swedish text is sent
 * to the model once, then served from {@code description_translation}.
 */
@Service
@RequiredArgsConstructor
public class DescriptionTranslationService {

    private final DescriptionTranslationRepository repository;
    private final ClaudeTranslator translator;

    public Optional<String> toEnglish(String swedish) {
        if (swedish == null || swedish.isBlank()) return Optional.empty();
        String key = sha256(swedish.strip());

        Optional<DescriptionTranslation> cached = repository.findById(key);
        if (cached.isPresent()) return Optional.of(cached.get().getTranslatedText());
        if (!translator.isEnabled()) return Optional.empty();

        return translator.translate(swedish.strip()).map(english -> {
            repository.save(new DescriptionTranslation(key, english, translator.model(), Instant.now()));
            return english;
        });
    }

    static String sha256(String text) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
