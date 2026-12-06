package com.prasannjeet.vaxjobostader.service.translation;

import com.prasannjeet.vaxjobostader.jpa.DescriptionTranslation;
import com.prasannjeet.vaxjobostader.jpa.DescriptionTranslationRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DescriptionTranslationServiceTest {

    @Mock DescriptionTranslationRepository repository;
    @Mock ClaudeTranslator translator;
    @InjectMocks DescriptionTranslationService service;

    private final String key = DescriptionTranslationService.sha256("Ljus trea.");

    @Test
    void cacheHitNeverCallsTheModel() {
        when(repository.findById(key)).thenReturn(Optional.of(
            new DescriptionTranslation(key, "Bright three-room flat.", "m", Instant.now())));

        assertThat(service.toEnglish("  Ljus trea.\n")).contains("Bright three-room flat.");
        verify(translator, never()).translate(any());
    }

    @Test
    void missTranslatesOnceAndStores() {
        when(repository.findById(key)).thenReturn(Optional.empty());
        when(translator.isEnabled()).thenReturn(true);
        when(translator.model()).thenReturn("claude-haiku-5-5");
        when(translator.translate("Ljus trea.")).thenReturn(Optional.of("Bright three-room flat."));

        assertThat(service.toEnglish("Ljus trea.")).contains("Bright three-room flat.");
        verify(repository).save(any(DescriptionTranslation.class));
    }

    @Test
    void failedTranslationIsNotStored() {
        when(repository.findById(key)).thenReturn(Optional.empty());
        when(translator.isEnabled()).thenReturn(true);
        when(translator.translate("Ljus trea.")).thenReturn(Optional.empty());

        assertThat(service.toEnglish("Ljus trea.")).isEmpty();
        verify(repository, never()).save(any());
    }

    @Test
    void blankDescriptionIsIgnored() {
        assertThat(service.toEnglish("  ")).isEmpty();
        verify(repository, never()).findById(any());
    }
}
