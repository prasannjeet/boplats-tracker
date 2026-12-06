package com.prasannjeet.vaxjobostader.jpa;

import com.prasannjeet.vaxjobostader.testbeans.Config;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import org.springframework.data.domain.PageRequest;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Import(Config.class)
class HouseRepositoryTest {

    @Autowired HouseRepository repository;

    @AfterEach
    void cleanup() {
        repository.deleteAll();
    }

    @Test
    void findDueForDetail_onlyListedAndDue_neverFetchedFirst() {
        Instant now = Instant.now();
        House overdue = listed("overdue", now.minusSeconds(600));
        House never = listed("never", null);
        listed("later", now.plusSeconds(600));
        House unlisted = save("unlisted", null, daysFromToday(-1));
        unlisted.setDetailDueAt(now.minusSeconds(900));
        repository.save(unlisted);

        List<House> due = repository.findDueForDetail(now, PageRequest.of(0, 10));

        assertThat(due).extracting(House::getId).containsExactly(never.getId(), overdue.getId());
    }

    @Test
    void findDueForDetail_amongNeverFetched_oldestStoredDeadlineFirst() {
        House recent = listed("recent", null);
        recent.setApplicationDeadline(daysFromToday(-1));
        House stale = listed("stale", null);
        stale.setApplicationDeadline(daysFromToday(-200));
        House none = listed("none", null);
        repository.saveAll(List.of(recent, stale, none));

        List<House> due = repository.findDueForDetail(Instant.now(), PageRequest.of(0, 10));

        assertThat(due).extracting(House::getId).containsExactly("stale", "recent", "none");
    }

    private House listed(String id, Instant dueAt) {
        House h = save(id, null, null);
        h.setListed(true);
        h.setDetailDueAt(dueAt);
        return repository.save(h);
    }

    @Test
    void findInternalIdsNeedingGeocode_onlyActiveRowsWithAnyAddressAndNoCoordinates() {
        House full = save("full", null, null);
        full.setCompleteAddress("Framnäsvägen 21, 35239, Växjö, Sverige");
        House partsOnly = save("parts", null, null);
        partsOnly.setStreet("Toftasjövägen");
        partsOnly.setStreetNumber("64");
        House noAddress = save("none", null, null);
        House ended = save("ended", null, daysFromToday(-1));
        ended.setStreet("Anna Trolles Väg");
        House located = save("located", null, null);
        located.setCompleteAddress("Billavägen 5, Åryd");
        located.setLatitude(56.8);
        located.setLongitude(14.9);
        repository.saveAll(List.of(full, partsOnly, noAddress, ended, located));

        List<Long> ids = repository.findInternalIdsNeedingGeocode();

        assertThat(ids).containsExactlyInAnyOrder(full.getInternalId(), partsOnly.getInternalId());
    }

    private House save(String id, Date deadline, Date endDate) {
        House h = new House();
        h.setId(id);
        h.setAvailableFrom(daysFromToday(30));
        h.setApplicationDeadline(deadline);
        h.setEndDate(endDate);
        return repository.save(h);
    }

    private static Date daysFromToday(int days) {
        return Date.from(LocalDate.now().plusDays(days).atStartOfDay(ZoneId.systemDefault()).toInstant());
    }
}
