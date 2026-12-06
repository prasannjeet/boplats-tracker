package com.prasannjeet.vaxjobostader.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.prasannjeet.vaxjobostader.client.ListingUnavailableException;
import com.prasannjeet.vaxjobostader.client.VaxjobostaderClient;
import com.prasannjeet.vaxjobostader.client.dto.house.HouseFiles;
import com.prasannjeet.vaxjobostader.client.dto.house.HouseApplication;
import com.prasannjeet.vaxjobostader.client.dto.house.HouseAvailability;
import com.prasannjeet.vaxjobostader.client.dto.house.HouseDetail;
import com.prasannjeet.vaxjobostader.client.dto.house.HouseIncluded;
import com.prasannjeet.vaxjobostader.client.dto.house.HouseListItem;
import com.prasannjeet.vaxjobostader.client.dto.house.HousePricing;
import com.prasannjeet.vaxjobostader.client.dto.house.HouseSize;
import com.prasannjeet.vaxjobostader.client.dto.house.HouseThumbnail;
import com.prasannjeet.vaxjobostader.client.dto.house.ObjectTypeMetadata;
import com.prasannjeet.vaxjobostader.config.AppConfig;
import com.prasannjeet.vaxjobostader.jpa.House;
import com.prasannjeet.vaxjobostader.jpa.HouseFloorplanRepository;
import com.prasannjeet.vaxjobostader.jpa.HouseImageRepository;
import com.prasannjeet.vaxjobostader.jpa.HouseRepository;
import com.prasannjeet.vaxjobostader.jpa.ObjectType;
import com.prasannjeet.vaxjobostader.jpa.ObjectTypeRepository;
import com.prasannjeet.vaxjobostader.service.geocoding.AddressGeocodeService;
import com.prasannjeet.vaxjobostader.service.translation.DescriptionTranslationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.lang.reflect.Method;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HouseSyncServiceTest {

    @Mock VaxjobostaderClient client;
    @Mock HouseRepository repository;
    @Mock HouseImageRepository imageRepository;
    @Mock HouseFloorplanRepository floorplanRepository;
    @Mock TaskScheduler taskScheduler;
    @Mock AddressGeocodeService addressGeocodeService;
    @Mock ObjectTypeRepository objectTypeRepository;
    @Mock DescriptionTranslationService translationService;

    AppConfig appConfig;

    @InjectMocks HouseSyncService service;

    @BeforeEach
    void setup() throws Exception {
        appConfig = new AppConfig();
        service = new HouseSyncService(
            client, repository, imageRepository, floorplanRepository,
            appConfig, taskScheduler, new ObjectMapper(), addressGeocodeService,
            objectTypeRepository, translationService
        );
        ReflectionTestUtils.setField(service, "self", service);
        // syncHouseList() fetches type metadata once a day; null skips saving.
        lenient().when(client.getTypeMetadata(any())).thenReturn(null);
        lenient().when(repository.findAllByListedTrue()).thenReturn(List.of());
        lenient().when(repository.findAllByExternalIds(any())).thenReturn(List.of());
    }

    // -------- Detail worker --------

    @Test
    void detailTick_nothingDue_makesNoRequestAndPollsAtIdleDelay() {
        when(repository.findDueForDetail(any(), any())).thenReturn(List.of());

        service.runDetailTick();

        verifyNoInteractions(client);
        assertNextTickIn(Duration.ofSeconds(60));
    }

    @Test
    void detailTick_afterAFetch_waitsTheMinimumGap() throws Exception {
        House h = listedHouse("A", date(2027, 3, 1));
        when(repository.findDueForDetail(any(), any())).thenReturn(List.of(h));
        when(client.getPropertyDetail("A")).thenReturn(detailWith(null, null));

        service.runDetailTick();

        assertNextTickIn(Duration.ofSeconds(15));
    }

    @Test
    void detailTick_rowThatFailsToSave_isDeferredSoTheQueueMovesOn() throws Exception {
        House h = listedHouse("bad", date(2027, 3, 1));
        h.setInternalId(7L);
        when(repository.findDueForDetail(any(), any())).thenReturn(List.of(h));
        when(client.getPropertyDetail("bad")).thenReturn(detailWith(null, null));
        when(repository.save(h)).thenThrow(new RuntimeException("Data too long for column 'number'"));

        service.runDetailTick();

        verify(repository).deferDetail(org.mockito.ArgumentMatchers.eq(7L), any());
    }

    @Test
    void detailTick_success_reopensAndSchedulesJustAfterDeadline() throws Exception {
        House h = listedHouse("A", date(2027, 3, 1));
        h.setUnavailableAt(Instant.now().minus(Duration.ofHours(3)));
        h.setEndDate(new Date());
        Date deadline = Date.from(Instant.now().plus(Duration.ofHours(5)));
        when(repository.findDueForDetail(any(), any())).thenReturn(List.of(h));
        when(client.getPropertyDetail("A")).thenReturn(detailWithDeadline(deadline));

        assertThat(service.syncOneHouseDetail()).isTrue();

        assertThat(h.getUnavailableAt()).isNull();
        assertThat(h.getEndDate()).isNull();
        assertThat(h.getLastDetailFetchedAt()).isNotNull();
        assertThat(h.getDetailDueAt()).isEqualTo(deadline.toInstant().plus(Duration.ofMinutes(15)));
    }

    @Test
    void detailTick_unavailable_endsListedRowAndRechecksLater() throws Exception {
        House h = listedHouse("gone", date(2027, 3, 1));
        when(repository.findDueForDetail(any(), any())).thenReturn(List.of(h));
        when(client.getPropertyDetail("gone")).thenThrow(new ListingUnavailableException("gone", 400));

        service.syncOneHouseDetail();

        assertThat(h.getEndDate()).isNotNull();
        assertThat(h.getUnavailableAt()).isNotNull();
        assertThat(h.getDetailDueAt()).isAfter(Instant.now().plus(Duration.ofMinutes(110)));
        verify(repository).save(h);
    }

    @Test
    void detailTick_transientFailureKeepsListingOpenAndRetries() throws Exception {
        House h = listedHouse("flaky", date(2027, 3, 1));
        when(repository.findDueForDetail(any(), any())).thenReturn(List.of(h));
        when(client.getPropertyDetail("flaky")).thenThrow(new IOException("HTTP connect timed out"));

        service.syncOneHouseDetail();

        assertThat(h.getEndDate()).isNull();
        assertThat(h.getDetailDueAt()).isBetween(
            Instant.now().plus(Duration.ofMinutes(14)), Instant.now().plus(Duration.ofMinutes(16)));
    }

    @Test
    void nextDetailDue_isDeadlinePlusGraceCappedByMaxAge() {
        Instant now = Instant.parse("2026-12-06T12:00:00Z");
        Date inTwoHours = Date.from(now.plus(Duration.ofHours(2)));
        Date inThreeDays = Date.from(now.plus(Duration.ofDays(3)));
        Date year9999 = Date.from(Instant.parse("9999-12-31T00:00:00Z"));
        Date passed = Date.from(now.minus(Duration.ofHours(5)));

        assertThat(service.nextDetailDue(inTwoHours, now)).isEqualTo(now.plus(Duration.ofMinutes(135)));
        assertThat(service.nextDetailDue(inThreeDays, now)).isEqualTo(now.plus(Duration.ofHours(24)));
        assertThat(service.nextDetailDue(year9999, now)).isEqualTo(now.plus(Duration.ofHours(24)));
        assertThat(service.nextDetailDue(null, now)).isEqualTo(now.plus(Duration.ofHours(24)));
        // Still listed, deadline not renewed yet: look again in an hour, not in a loop.
        assertThat(service.nextDetailDue(passed, now)).isEqualTo(now.plus(Duration.ofHours(1)));
    }

    // -------- Detail tick: translation --------

    @Test
    void detailTick_translatesDescriptionOnce() throws Exception {
        House h = house("t", date(2027, 3, 1));
        h.setDescription("Ljus trea med balkong.");
        when(repository.findDueForDetail(any(), any())).thenReturn(List.of(h));
        when(client.getPropertyDetail("t")).thenReturn(detailWith(null, null));
        when(translationService.toEnglish("Ljus trea med balkong.")).thenReturn(Optional.of("Bright three-room flat with balcony."));

        service.syncOneHouseDetail();
        assertThat(h.getDescriptionEn()).isEqualTo("Bright three-room flat with balcony.");

        service.syncOneHouseDetail();
        verify(translationService, times(1)).toEnglish(any());
    }

    @Test
    void listSync_descriptionChange_clearsTranslationAndMakesDetailDue() throws Exception {
        Date af = date(2027, 3, 1);
        House existing = listedHouse("x", af);
        existing.setDescription("gammal text");
        existing.setDescriptionEn("old text");
        existing.setDetailDueAt(Instant.now().plus(Duration.ofHours(10)));
        when(client.getAllPropertiesList()).thenReturn(List.of(listItem("x", af)));
        when(repository.findAllByExternalIds(any())).thenReturn(List.of(existing));
        when(repository.findAllByListedTrue()).thenReturn(List.of(existing));

        service.syncHouseList();

        assertThat(existing.getDescriptionEn()).isNull();
        assertThat(existing.getDetailDueAt()).isNull();
    }

    @Test
    void listSync_unchangedListedRow_keepsItsDetailSchedule() throws Exception {
        Date af = date(2027, 3, 1);
        House existing = listedHouse("x", af);
        existing.setDescription("desc");
        Instant due = Instant.now().plus(Duration.ofHours(10));
        existing.setDetailDueAt(due);
        when(client.getAllPropertiesList()).thenReturn(List.of(listItem("x", af)));
        when(repository.findAllByExternalIds(any())).thenReturn(List.of(existing));
        when(repository.findAllByListedTrue()).thenReturn(List.of(existing));

        service.syncHouseList();

        assertThat(existing.getDetailDueAt()).isEqualTo(due);
    }

    // -------- Detail apply: price and images --------

    @Test
    void detailApply_setsRentFromPricing() throws Exception {
        House h = new House();
        invokeApplyDetail(h, detailWith(new HousePricing(240.06), null));

        assertThat(h.getRent()).isEqualTo(240.06);
    }

    @Test
    void detailApply_keepsExistingRentWhenDetailHasNoPrice() throws Exception {
        House h = new House();
        h.setRent(5000.0);
        invokeApplyDetail(h, detailWith(null, null));

        assertThat(h.getRent()).isEqualTo(5000.0);
    }

    @Test
    void detailApply_skipsImagePlaceholdersWithoutFileId() throws Exception {
        String base = "https://example.com/objects/abc";
        HouseFiles files = new HouseFiles(List.of(
            new HouseFiles.HouseImage("Bild A", null, base + "/files/", "building"),
            new HouseFiles.HouseImage("Bild B", "image/jpeg", base + "/images/566031", "building")
        ), List.of());
        House h = new House();
        h.setId("abc");

        invokeApplyDetail(h, detailWith(null, files));

        assertThat(h.getImageUrl()).isEqualTo(base + "/images/566031");
        ArgumentCaptor<List<com.prasannjeet.vaxjobostader.jpa.HouseImage>> saved = listCaptor();
        verify(imageRepository).saveAll(saved.capture());
        assertThat(saved.getValue()).extracting(com.prasannjeet.vaxjobostader.jpa.HouseImage::getAddress)
            .containsExactly(base + "/images/566031");
    }

    // -------- Sticky queue points --------

    @Test
    void queuePoints_writtenWhenIncomingNonNull() throws Exception {
        House h = new House();
        HouseDetail detail = detailWithQueuePoints(42.0);

        invokeApplyDetail(h, detail);

        assertThat(h.getQueuePoints()).isEqualTo(42.0);
    }

    @Test
    void queuePoints_preservedWhenIncomingNull() throws Exception {
        House h = new House();
        h.setQueuePoints(42.0);
        HouseDetail detail = detailWithQueuePoints(null);

        invokeApplyDetail(h, detail);

        assertThat(h.getQueuePoints()).isEqualTo(42.0);
    }

    @Test
    void queuePoints_overwrittenByNewerNonNull() throws Exception {
        House h = new House();
        h.setQueuePoints(10.0);
        HouseDetail detail = detailWithQueuePoints(99.0);

        invokeApplyDetail(h, detail);

        assertThat(h.getQueuePoints()).isEqualTo(99.0);
    }

    @Test
    void queuePoints_remainsNullWhenNeverSet() throws Exception {
        House h = new House();
        HouseDetail detail = detailWithQueuePoints(null);

        invokeApplyDetail(h, detail);

        assertThat(h.getQueuePoints()).isNull();
    }

    // -------- Composite-key reconcile --------

    @Test
    void reconcile_insertsNewListingOpenAndDueNow() throws Exception {
        Date avail = date(2026, 6, 1);
        when(client.getAllPropertiesList()).thenReturn(List.of(listItem("A", avail)));

        service.syncHouseList();

        House inserted = savedHouse("A");
        assertThat(inserted.getAvailableFrom()).isEqualTo(avail);
        assertThat(inserted.isListed()).isTrue();
        assertThat(inserted.getEndDate()).isNull();
        assertThat(inserted.getDetailDueAt()).isNull();
    }

    @Test
    void reconcile_updatesExistingListedRow() throws Exception {
        Date avail = date(2026, 6, 1);
        House existing = listedHouse("A", avail);
        existing.setRent(100.0);
        when(client.getAllPropertiesList()).thenReturn(List.of(listItem("A", avail, 250.0)));
        when(repository.findAllByExternalIds(any())).thenReturn(List.of(existing));
        when(repository.findAllByListedTrue()).thenReturn(List.of(existing));

        service.syncHouseList();

        assertThat(existing.getRent()).isEqualTo(250.0);
        assertThat(existing.getEndDate()).isNull();
    }

    @Test
    void reconcile_reopensRowBackOnTheListAndFetchesItsDetail() throws Exception {
        Date avail = date(2026, 6, 1);
        House existing = house("A", avail);
        existing.setEndDate(date(2026, 6, 2));
        existing.setDetailDueAt(Instant.now().plus(Duration.ofHours(10)));
        when(client.getAllPropertiesList()).thenReturn(List.of(listItem("A", avail, 250.0)));
        when(repository.findAllByExternalIds(any())).thenReturn(List.of(existing));

        service.syncHouseList();

        assertThat(existing.getEndDate()).isNull();
        assertThat(existing.isListed()).isTrue();
        assertThat(existing.getDetailDueAt()).isNull();
    }

    @Test
    void reconcile_reopensListedRowWhoseStoredDeadlinePassed() throws Exception {
        // Vidingehem extends deadlines on the same listing; a stale stored
        // deadline must never keep a listed row ended (790 rows hidden, Dec 2026).
        Date avail = date(2026, 6, 1);
        House existing = house("A", avail);
        existing.setApplicationDeadline(new Date(System.currentTimeMillis() - TimeUnit.DAYS.toMillis(30)));
        existing.setEndDate(new Date(System.currentTimeMillis() - TimeUnit.DAYS.toMillis(29)));
        when(client.getAllPropertiesList()).thenReturn(List.of(listItem("A", avail, 250.0)));
        when(repository.findAllByExternalIds(any())).thenReturn(List.of(existing));

        service.syncHouseList();

        assertThat(existing.getEndDate()).isNull();
    }

    @Test
    void reconcile_keepsRowEndedWhileDetailSaysUnavailable() throws Exception {
        Date avail = date(2026, 6, 1);
        House existing = listedHouse("A", avail);
        existing.setUnavailableAt(Instant.now().minus(Duration.ofMinutes(30)));
        Date endedAt = date(2026, 12, 6);
        existing.setEndDate(endedAt);
        when(client.getAllPropertiesList()).thenReturn(List.of(listItem("A", avail)));
        when(repository.findAllByExternalIds(any())).thenReturn(List.of(existing));
        when(repository.findAllByListedTrue()).thenReturn(List.of(existing));

        service.syncHouseList();

        assertThat(existing.getEndDate()).isEqualTo(endedAt);
    }

    @Test
    void reconcile_endsListedRowsMissingFromSnapshot() throws Exception {
        Date avail = date(2026, 6, 1);
        House gone = listedHouse("GONE", avail);
        when(client.getAllPropertiesList()).thenReturn(List.of(listItem("OTHER", avail)));
        when(repository.findAllByListedTrue()).thenReturn(List.of(gone));

        service.syncHouseList();

        assertThat(gone.isListed()).isFalse();
        assertThat(gone.getEndDate()).isNotNull();
    }

    @Test
    void reconcile_sameIdDifferentAvailableFromIsNewRow() throws Exception {
        Date oldAvail = date(2024, 1, 1);
        Date newAvail = date(2026, 6, 1);
        House existingActive = listedHouse("A", oldAvail);
        when(client.getAllPropertiesList()).thenReturn(List.of(listItem("A", newAvail)));
        when(repository.findAllByExternalIds(any())).thenReturn(List.of(existingActive));
        when(repository.findAllByListedTrue()).thenReturn(List.of(existingActive));

        service.syncHouseList();

        assertThat(existingActive.getEndDate()).isNotNull();
        House inserted = savedHouse("A", h -> h != existingActive);
        assertThat(inserted.getAvailableFrom()).isEqualTo(newAvail);
    }

    @Test
    void reconcile_itemWithoutAvailableFromLeavesItsIdsRowsAlone() throws Exception {
        House sameId = listedHouse("BAD", date(2026, 6, 1));
        when(client.getAllPropertiesList()).thenReturn(List.of(listItem("BAD", null)));
        when(repository.findAllByListedTrue()).thenReturn(List.of(sameId));

        service.syncHouseList();

        assertThat(sameId.getEndDate()).isNull();
        assertThat(sameId.isListed()).isTrue();
    }

    // -------- Untrustworthy snapshots change nothing --------

    @Test
    void snapshot_failedFetchChangesNothing() throws Exception {
        when(client.getAllPropertiesList()).thenThrow(new IOException("Incomplete list: got 25 of 50 items"));

        service.syncHouseList();

        verify(repository, never()).findAllByListedTrue();
        verify(repository, never()).saveAll(anyList());
    }

    @Test
    void snapshot_emptyChangesNothing() throws Exception {
        when(client.getAllPropertiesList()).thenReturn(List.of());

        service.syncHouseList();

        verify(repository, never()).saveAll(anyList());
    }

    @Test
    void snapshot_duplicateIdsChangeNothing() throws Exception {
        Date avail = date(2026, 6, 1);
        when(client.getAllPropertiesList()).thenReturn(List.of(listItem("A", avail), listItem("A", avail)));

        service.syncHouseList();

        verify(repository, never()).saveAll(anyList());
    }

    @Test
    void snapshot_suddenShrinkMustRepeatBeforeRowsEnd() throws Exception {
        Date avail = date(2026, 6, 1);
        House x = listedHouse("X", avail);
        when(repository.findAllByListedTrue()).thenReturn(List.of(x));
        when(repository.findAllByExternalIds(any())).thenReturn(List.of(x));
        List<HouseListItem> full = List.of(listItem("X", avail), listItem("B", avail), listItem("C", avail), listItem("D", avail));
        List<HouseListItem> shrunk = List.of(listItem("B", avail));
        when(client.getAllPropertiesList()).thenReturn(full, shrunk, shrunk);

        service.syncHouseList();
        service.syncHouseList();
        assertThat(x.getEndDate()).as("first shrunk snapshot is not trusted").isNull();

        service.syncHouseList();
        assertThat(x.getEndDate()).as("confirmed by the next one").isNotNull();
    }

    @Test
    void listSync_keepsDetailRentWhenListHasNoPrice() throws Exception {
        Date avail = date(2026, 6, 1);
        House parking = listedHouse("P1", avail);
        parking.setRent(240.06);
        when(client.getAllPropertiesList()).thenReturn(
            List.of(listItemWithRentalObjectType("P1", avail, "parking", "Parkeringsplats")));
        when(repository.findAllByExternalIds(any())).thenReturn(List.of(parking));
        when(repository.findAllByListedTrue()).thenReturn(List.of(parking));

        service.syncHouseList();

        assertThat(parking.getRent()).isEqualTo(240.06);
    }

    // -------- New fields from list item --------

    @Test
    void listSync_setsQueueTypeFromListItem() throws Exception {
        Date avail = date(2026, 6, 1);
        when(client.getAllPropertiesList()).thenReturn(List.of(listItemWithQueueType("A", avail, "student")));
        when(repository.findAllByExternalIds(any())).thenReturn(List.of());

        service.syncHouseList();

        ArgumentCaptor<List<House>> saved = listCaptor();
        verify(repository, atLeastOnce()).saveAll(saved.capture());
        House inserted = saved.getAllValues().stream()
            .flatMap(List::stream).filter(h -> "A".equals(h.getId())).findFirst().orElseThrow();
        assertThat(inserted.getQueueType()).isEqualTo("student");
    }

    @Test
    void listSync_setsRentalObjectTypeForParkingItem() throws Exception {
        Date avail = date(2026, 6, 1);
        when(client.getAllPropertiesList()).thenReturn(
            List.of(listItemWithRentalObjectType("P1", avail, "parking", "Parkeringsplats"))
        );
        when(repository.findAllByExternalIds(any())).thenReturn(List.of());

        service.syncHouseList();

        ArgumentCaptor<List<House>> saved = listCaptor();
        verify(repository, atLeastOnce()).saveAll(saved.capture());
        House inserted = saved.getAllValues().stream()
            .flatMap(List::stream).filter(h -> "P1".equals(h.getId())).findFirst().orElseThrow();
        assertThat(inserted.getRentalObjectType()).isEqualTo("Parkeringsplats");
    }

    @Test
    void listSync_populatesThumbnailImageUrlWhenNotSet() throws Exception {
        Date avail = date(2026, 6, 1);
        appConfig.setVbUrl("https://example.com/api");
        when(client.getAllPropertiesList()).thenReturn(
            List.of(listItemWithThumbnail("T1", avail, "f-565812"))
        );
        when(repository.findAllByExternalIds(any())).thenReturn(List.of());

        service.syncHouseList();

        ArgumentCaptor<List<House>> saved = listCaptor();
        verify(repository, atLeastOnce()).saveAll(saved.capture());
        House inserted = saved.getAllValues().stream()
            .flatMap(List::stream).filter(h -> "T1".equals(h.getId())).findFirst().orElseThrow();
        assertThat(inserted.getImageUrl()).isEqualTo("https://example.com/api/T1/images/565812");
    }

    @Test
    void listSync_doesNotOverwriteExistingImageUrl() throws Exception {
        Date avail = date(2026, 6, 1);
        House existing = house("E1", avail);
        existing.setImageUrl("https://existing-url.com/image.jpg");
        when(client.getAllPropertiesList()).thenReturn(
            List.of(listItemWithThumbnail("E1", avail, "f-999999"))
        );
        when(repository.findAllByListedTrue()).thenReturn(List.of(existing));
        when(repository.findAllByExternalIds(any())).thenReturn(List.of(existing));

        service.syncHouseList();

        assertThat(existing.getImageUrl()).isEqualTo("https://existing-url.com/image.jpg");
    }

    @Test
    void listSync_syncsTypeMetadataForUniqueTypes() throws Exception {
        Date avail = date(2026, 6, 1);
        when(client.getAllPropertiesList()).thenReturn(List.of(listItem("A", avail)));
        when(repository.findAllByExternalIds(any())).thenReturn(List.of());
        ObjectTypeMetadata meta = new ObjectTypeMetadata(
            "Bostad", "Standard apartments", null, null, null,
            null, null, null, null, 169
        );
        when(client.getTypeMetadata("residential")).thenReturn(meta);
        when(objectTypeRepository.findById("residential")).thenReturn(Optional.empty());

        service.syncHouseList();
        service.syncHouseList(); // a second snapshot the same day does not refetch types

        verify(client, times(1)).getTypeMetadata("residential");
        ArgumentCaptor<List<ObjectType>> savedTypes = ArgumentCaptor.forClass(List.class);
        verify(objectTypeRepository).saveAll(savedTypes.capture());
        assertThat(savedTypes.getValue()).hasSize(1);
        ObjectType saved = savedTypes.getValue().get(0);
        assertThat(saved.getTypeId()).isEqualTo("residential");
        assertThat(saved.getDisplayName()).isEqualTo("Bostad");
        assertThat(saved.getNumberOfMarketObjects()).isEqualTo(169);
    }

    // -------- New fields from detail --------

    @Test
    void detailApply_setsQueueType() throws Exception {
        House h = new House();
        HouseDetail detail = detailWithNewFields("residential", "Parkeringsplats", 5, List.of());

        invokeApplyDetail(h, detail);

        assertThat(h.getQueueType()).isEqualTo("residential");
    }

    @Test
    void detailApply_setsRentalObjectType() throws Exception {
        House h = new House();
        HouseDetail detail = detailWithNewFields("parking", "Centralgarage", 0, List.of());

        invokeApplyDetail(h, detail);

        assertThat(h.getRentalObjectType()).isEqualTo("Centralgarage");
    }

    @Test
    void detailApply_setsNrApplications() throws Exception {
        House h = new House();
        HouseDetail detail = detailWithNewFields("residential", null, 42, List.of());

        invokeApplyDetail(h, detail);

        assertThat(h.getNrApplications()).isEqualTo(42);
    }

    @Test
    void detailApply_setsIncludedJsonFromList() throws Exception {
        House h = new House();
        HouseDetail detail = detailWithNewFields("residential", null, 0,
            List.of(new HouseIncluded("Balkong"), new HouseIncluded("Hiss")));

        invokeApplyDetail(h, detail);

        assertThat(h.getIncludedJson()).isNotBlank();
        assertThat(h.getIncludedJson()).contains("Balkong").contains("Hiss");
    }

    @Test
    void detailApply_setsIncludedJsonNullWhenListNull() throws Exception {
        House h = new House();
        h.setIncludedJson("[{\"displayName\":\"Balkong\"}]");
        HouseDetail detail = detailWithNewFields("residential", null, 0, null);

        invokeApplyDetail(h, detail);

        // null included list results in null JSON (the field is fully replaced, not sticky)
        assertThat(h.getIncludedJson()).isNull();
    }

    // -------- Helpers --------

    private static HouseListItem listItem(String id, Date availableFrom) {
        return listItem(id, availableFrom, 0.0);
    }

    private static HouseListItem listItem(String id, Date availableFrom, double price) {
        return new HouseListItem(
            id,
            "local-" + id,
            "display",
            "desc",
            "residential",
            "residential",
            null,
            new HousePricing(price),
            null,
            availableFrom == null ? null : new HouseAvailability(availableFrom),
            new HouseSize("1 rok", "1", 30.0),
            null
        );
    }

    private static House house(String id, Date availableFrom) {
        House h = new House();
        h.setId(id);
        h.setAvailableFrom(availableFrom);
        return h;
    }

    private static House listedHouse(String id, Date availableFrom) {
        House h = house(id, availableFrom);
        h.setListed(true);
        return h;
    }

    private House savedHouse(String id) {
        return savedHouse(id, h -> true);
    }

    private House savedHouse(String id, java.util.function.Predicate<House> filter) {
        ArgumentCaptor<List<House>> saved = listCaptor();
        verify(repository, atLeastOnce()).saveAll(saved.capture());
        return saved.getAllValues().stream().flatMap(List::stream)
            .filter(h -> id.equals(h.getId())).filter(filter).findFirst().orElseThrow();
    }

    private void assertNextTickIn(Duration expected) {
        ArgumentCaptor<Instant> at = ArgumentCaptor.forClass(Instant.class);
        verify(taskScheduler).schedule(any(Runnable.class), at.capture());
        assertThat(Duration.between(Instant.now(), at.getValue()))
            .isBetween(expected.minusSeconds(2), expected);
    }

    private static HouseDetail detailWithDeadline(Date openTo) {
        return new HouseDetail(
            null, null, null, null, null,
            null, null, null,
            null, null, null, new HouseApplication(openTo), null, null,
            null,
            null
        );
    }

    private static HouseDetail detailWithQueuePoints(Double qp) {
        return new HouseDetail(
            null, null, null, null, null,
            null, null, null,
            null, null, null, null, null, null,
            qp,
            null
        );
    }

    private static HouseDetail detailWith(HousePricing pricing, HouseFiles files) {
        return new HouseDetail(
            null, null, null, null, null,
            null, null, null,
            pricing, null, null, null, null, files,
            null,
            null
        );
    }

    private static Date date(int y, int m, int d) {
        return Date.from(LocalDate.of(y, m, d).atStartOfDay(ZoneId.systemDefault()).toInstant());
    }

    private static <T> ArgumentCaptor<List<T>> listCaptor() {
        @SuppressWarnings({"unchecked", "rawtypes"})
        ArgumentCaptor<List<T>> c = (ArgumentCaptor) ArgumentCaptor.forClass(List.class);
        return c;
    }

    private void invokeApplyDetail(House h, HouseDetail d) throws Exception {
        Method m = HouseSyncService.class.getDeclaredMethod("applyDetailToHouse", House.class, HouseDetail.class);
        m.setAccessible(true);
        m.invoke(service, h, d);
    }

    private static HouseListItem listItemWithQueueType(String id, Date availableFrom, String queueType) {
        return new HouseListItem(
            id, "local-" + id, "display", "desc",
            queueType, queueType, null,
            new HousePricing(0.0), null,
            availableFrom == null ? null : new HouseAvailability(availableFrom),
            new HouseSize("1 rok", "1", 30.0),
            null
        );
    }

    private static HouseListItem listItemWithRentalObjectType(String id, Date availableFrom,
                                                               String queueType, String rentalObjectType) {
        return new HouseListItem(
            id, "local-" + id, "display", "desc",
            queueType, queueType, rentalObjectType,
            null, null,
            availableFrom == null ? null : new HouseAvailability(availableFrom),
            null,
            null
        );
    }

    private static HouseListItem listItemWithThumbnail(String id, Date availableFrom, String version) {
        return new HouseListItem(
            id, "local-" + id, "display", "desc",
            "residential", "residential", null,
            new HousePricing(0.0), null,
            availableFrom == null ? null : new HouseAvailability(availableFrom),
            new HouseSize("1 rok", "1", 30.0),
            new HouseThumbnail(true, "Bild", version)
        );
    }

    private static HouseDetail detailWithNewFields(String queueType, String rentalObjectType,
                                                    Integer nrApplications, List<HouseIncluded> included) {
        return new HouseDetail(
            null, null, null, null, null,
            queueType, rentalObjectType, nrApplications,
            null, null, null, null, null, null,
            null,
            included
        );
    }
}
