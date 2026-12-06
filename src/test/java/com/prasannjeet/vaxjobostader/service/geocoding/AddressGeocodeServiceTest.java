package com.prasannjeet.vaxjobostader.service.geocoding;

import com.prasannjeet.vaxjobostader.jpa.AddressGeocode;
import com.prasannjeet.vaxjobostader.jpa.AddressGeocodeRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AddressGeocodeServiceTest {

    @Mock AddressGeocodeRepository repository;
    @Mock GeocodingProvider google;
    @Mock GeocodingProvider nominatim;

    private AddressGeocodeService service() {
        lenient().when(google.name()).thenReturn("google");
        lenient().when(nominatim.name()).thenReturn("nominatim");
        lenient().when(google.isEnabled()).thenReturn(true);
        lenient().when(nominatim.isEnabled()).thenReturn(true);
        when(repository.findById("addr")).thenReturn(Optional.empty());
        return new AddressGeocodeService(repository, List.of(google, nominatim));
    }

    @Test
    void firstProviderHit_isCachedAndLaterProvidersAreNotCalled() {
        AddressGeocodeService service = service();
        when(google.geocode("addr")).thenReturn(GeocodeOutcome.found(56.8, 14.8));

        assertThat(service.resolve("addr")).contains(new Coordinates(56.8, 14.8));
        verify(nominatim, never()).geocode(any());
        assertThat(saved().getStatus()).isEqualTo(AddressGeocode.Status.SUCCESS);
    }

    @Test
    void fallsBackToNextProviderOnNotFound() {
        AddressGeocodeService service = service();
        when(google.geocode("addr")).thenReturn(GeocodeOutcome.notFound());
        when(nominatim.geocode("addr")).thenReturn(GeocodeOutcome.found(1, 2));

        assertThat(service.resolve("addr")).contains(new Coordinates(1, 2));
    }

    @Test
    void notFoundIsCachedOnlyWhenEveryProviderSaysNotFound() {
        AddressGeocodeService service = service();
        when(google.geocode("addr")).thenReturn(GeocodeOutcome.notFound());
        when(nominatim.geocode("addr")).thenReturn(GeocodeOutcome.notFound());

        assertThat(service.resolve("addr")).isEmpty();
        assertThat(saved().getStatus()).isEqualTo(AddressGeocode.Status.NOT_FOUND);
    }

    @Test
    void transientFailureIsNotCached() {
        AddressGeocodeService service = service();
        when(google.geocode("addr")).thenReturn(GeocodeOutcome.failed());
        when(nominatim.geocode("addr")).thenReturn(GeocodeOutcome.notFound());

        assertThat(service.resolve("addr")).isEmpty();
        verify(repository, never()).save(any());
    }

    @Test
    void disabledProviderIsSkipped() {
        AddressGeocodeService service = service();
        when(google.isEnabled()).thenReturn(false);
        when(nominatim.geocode("addr")).thenReturn(GeocodeOutcome.found(1, 2));

        assertThat(service.resolve("addr")).contains(new Coordinates(1, 2));
        verify(google, never()).geocode(any());
    }

    private AddressGeocode saved() {
        ArgumentCaptor<AddressGeocode> captor = ArgumentCaptor.forClass(AddressGeocode.class);
        verify(repository).save(captor.capture());
        return captor.getValue();
    }
}
