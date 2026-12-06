package com.prasannjeet.vaxjobostader.service.translation;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.prasannjeet.vaxjobostader.jpa.HouseRepository;
import com.prasannjeet.vaxjobostader.jpa.LabelTranslation;
import com.prasannjeet.vaxjobostader.jpa.LabelTranslationRepository;
import com.prasannjeet.vaxjobostader.jpa.ObjectType;
import com.prasannjeet.vaxjobostader.jpa.ObjectTypeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LabelTranslationServiceTest {

    @Mock LabelTranslationRepository repository;
    @Mock HouseRepository houseRepository;
    @Mock ObjectTypeRepository objectTypeRepository;
    @Mock ClaudeTranslator translator;

    LabelTranslationService service;

    @BeforeEach
    void setup() {
        service = new LabelTranslationService(repository, houseRepository, objectTypeRepository, translator, new ObjectMapper());
    }

    @Test
    void collectsTypesParkingTypesFloorsAndFeatures() {
        ObjectType type = new ObjectType();
        type.setDisplayName("Fordonsplats");
        type.setDescription("I många bostadsområden finns det möjlighet att hyra fordonsplats.");
        when(objectTypeRepository.findAll()).thenReturn(List.of(type));
        when(houseRepository.findDistinctRentalObjectTypes()).thenReturn(List.of("Garage varm", " "));
        when(houseRepository.findDistinctFloorDisplayNames()).thenReturn(List.of("Våning BV"));
        when(houseRepository.findDistinctIncludedJson()).thenReturn(List.of(
            "[{\"displayName\":\"Hiss\"},{\"displayName\":\"Balkong\"}]", "not json"));

        assertThat(service.collectLabels()).containsExactly(
            "Fordonsplats", "I många bostadsområden finns det möjlighet att hyra fordonsplats.",
            "Garage varm", "Våning BV", "Hiss", "Balkong");
    }

    @Test
    void translatesOnlyNewLabelsAndKeepsFailuresForTheNextRun() {
        when(translator.isEnabled()).thenReturn(true);
        when(translator.model()).thenReturn("claude-haiku-5-5");
        LabelTranslation known = new LabelTranslation();
        known.setSource("Hiss");
        known.setEnglish("Lift");
        when(repository.findAll()).thenReturn(List.of(known));
        when(objectTypeRepository.findAll()).thenReturn(List.of());
        when(houseRepository.findDistinctRentalObjectTypes()).thenReturn(List.of("Garage varm"));
        when(houseRepository.findDistinctFloorDisplayNames()).thenReturn(List.of("Våning BV"));
        when(houseRepository.findDistinctIncludedJson()).thenReturn(List.of("[{\"displayName\":\"Hiss\"}]"));
        when(translator.translateLabel("Garage varm")).thenReturn(Optional.of("Heated garage"));
        when(translator.translateLabel("Våning BV")).thenReturn(Optional.empty());

        service.translateNewLabels();

        verify(translator, never()).translateLabel("Hiss");
        ArgumentCaptor<LabelTranslation> saved = ArgumentCaptor.forClass(LabelTranslation.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getSource()).isEqualTo("Garage varm");
        assertThat(saved.getValue().getEnglish()).isEqualTo("Heated garage");
        assertThat(saved.getValue().getSourceSha256()).hasSize(64);
    }

    @Test
    void doesNothingWithoutAnApiKey() {
        when(translator.isEnabled()).thenReturn(false);

        service.translateNewLabels();

        verify(translator, never()).translateLabel(anyString());
    }
}
