package com.prasannjeet.vaxjobostader.jpa;

import com.prasannjeet.vaxjobostader.testbeans.Config;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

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
    void findAllDisplayable_excludesEndedRowsEvenWithoutDeadline() {
        House active = save("active", null, null);
        House openDeadline = save("open", daysFromToday(3), null);
        save("ended-no-deadline", null, daysFromToday(-60));
        save("ended-open-deadline", daysFromToday(3), daysFromToday(-1));
        save("active-expired", daysFromToday(-2), null);

        List<House> result = repository.findAllDisplayable(startOfToday());

        assertThat(result).extracting(House::getId)
            .containsExactlyInAnyOrder(active.getId(), openDeadline.getId());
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

    private static Date startOfToday() {
        return daysFromToday(0);
    }
}
