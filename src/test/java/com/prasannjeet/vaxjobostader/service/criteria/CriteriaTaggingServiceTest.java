package com.prasannjeet.vaxjobostader.service.criteria;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.prasannjeet.vaxjobostader.jpa.CriteriaTagging;
import com.prasannjeet.vaxjobostader.jpa.CriteriaTaggingRepository;
import com.prasannjeet.vaxjobostader.jpa.House;
import com.prasannjeet.vaxjobostader.jpa.HouseRepository;
import com.prasannjeet.vaxjobostader.service.translation.ClaudeTranslator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CriteriaTaggingServiceTest {

    @Mock HouseRepository houseRepository;
    @Mock CriteriaTaggingRepository cache;
    @Mock ClaudeTranslator claude;

    CriteriaTaggingService service;

    @BeforeEach
    void setup() {
        service = new CriteriaTaggingService(houseRepository, cache, claude, new ObjectMapper());
        lenient().when(claude.isEnabled()).thenReturn(true);
        lenient().when(claude.model()).thenReturn("claude-haiku-5-5");
    }

    @Test
    void parseKeys_takesTheLastArray_dropsUnknown_keepsDisplayOrder() {
        String reply = """
            ```json
            ["lake","balcony"]
            ```
            On reflection:
            ["lake","flying_car","balcony","lake"]""";

        assertThat(service.parseKeys(reply)).contains(List.of("balcony", "lake"));
        assertThat(service.parseKeys("[]")).contains(List.of());
        assertThat(service.parseKeys("no idea")).isEmpty();
        assertThat(service.parseKeys("[\"balcony\"")).isEmpty();
    }

    @Test
    void tagsEachDistinctInputOnceAndSharesTheCache() {
        House a = home(1L, "Hiss");
        House b = home(2L, "Hiss");
        House parking = home(3L, "");
        parking.setType("parking");
        when(houseRepository.findAllByListedTrue()).thenReturn(List.of(a, b, parking));
        String sha = CriteriaTaggingService.sha256(service.taggingInput(a));
        when(cache.findById(sha)).thenReturn(Optional.empty(), Optional.of(cached("[\"accessible\"]")));
        when(claude.ask(anyString(), anyString(), anyLong())).thenReturn(Optional.of("[\"accessible\"]"));

        service.tagListings();

        verify(claude, times(1)).ask(anyString(), anyString(), anyLong());
        verify(houseRepository).updateCriteria(1L, "[\"accessible\"]", sha);
        verify(houseRepository).updateCriteria(2L, "[\"accessible\"]", sha);
        verify(houseRepository, never()).updateCriteria(eq(3L), any(), any());
    }

    @Test
    void skipsListingsWhoseInputIsUnchanged_andRetriesFailedCalls() {
        House done = home(1L, "Hiss");
        done.setCriteriaInputSha256(CriteriaTaggingService.sha256(service.taggingInput(done)));
        House failing = home(2L, "Balkong");
        when(houseRepository.findAllByListedTrue()).thenReturn(List.of(done, failing));
        when(cache.findById(any())).thenReturn(Optional.empty());
        when(claude.ask(anyString(), anyString(), anyLong())).thenReturn(Optional.empty());

        service.tagListings();

        verify(claude, times(1)).ask(anyString(), anyString(), anyLong());
        verify(cache, never()).save(any());
        verify(houseRepository, never()).updateCriteria(any(), any(), any());
    }

    @Test
    void promptListsEveryCriterion() {
        for (ListingCriterion c : ListingCriterion.values()) {
            assertThat(CriteriaTaggingService.SYSTEM_PROMPT).contains("- " + c.getKey() + ": ");
        }
    }

    private static House home(Long internalId, String feature) {
        House h = new House();
        h.setInternalId(internalId);
        h.setType("residential");
        h.setDescription("Nära sjön.");
        h.setIncludedJson(feature.isEmpty() ? null : "[{\"displayName\":\"" + feature + "\"}]");
        return h;
    }

    private static CriteriaTagging cached(String json) {
        CriteriaTagging t = new CriteriaTagging();
        t.setCriteriaJson(json);
        return t;
    }
}
