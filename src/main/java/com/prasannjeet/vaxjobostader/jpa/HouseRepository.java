package com.prasannjeet.vaxjobostader.jpa;

import com.prasannjeet.vaxjobostader.legacy.HomeSearchConfig;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Date;
import java.util.List;

public interface HouseRepository extends JpaRepository<House, Long> {

    List<House> findAllByEndDateIsNull();

    /** Listings the site shows: not ended, and not past their deadline. */
    @Query("""
        SELECT h FROM House h
        WHERE h.endDate IS NULL
        AND (h.applicationDeadline IS NULL OR h.applicationDeadline >= :startOfToday)
        """)
    List<House> findAllDisplayable(@Param("startOfToday") Date startOfToday);

    @Query("""
        SELECT h FROM House h
        WHERE h.id IN :externalIds
        """)
    List<House> findAllByExternalIds(@Param("externalIds") Collection<String> externalIds);

    long countByEndDateIsNull();

    /** Oldest detail refresh among active listings; null when none is active or none fetched yet. */
    @Query("SELECT MIN(h.lastDetailFetchedAt) FROM House h WHERE h.endDate IS NULL")
    Instant findOldestActiveDetailFetch();

    List<House> findAllByRentBetweenAndAreaBetweenAndRoomsBetweenAndEndDateIsNull(
        Double minRent, Double maxRent, Double minArea, Double maxArea, Integer minRooms, Integer maxRooms
    );

    @Query("""
        SELECT h FROM House h
        WHERE h.endDate IS NULL
        AND (h.lastDetailFetchedAt IS NULL OR h.lastDetailFetchedAt < :cutoff)
        ORDER BY h.lastDetailFetchedAt ASC NULLS FIRST
        """)
    List<House> findHousesNeedingDetailRefresh(@Param("cutoff") Instant cutoff, Pageable pageable);

    /**
     * Internal IDs of active houses with something to geocode (a complete
     * address, or at least a street) but no coordinates yet. Used by the
     * startup geocode backfill. Ended rows are skipped: they are not shown.
     */
    @Query("""
        SELECT h.internalId FROM House h
        WHERE h.endDate IS NULL
        AND ((h.completeAddress IS NOT NULL AND h.completeAddress <> '')
             OR (h.street IS NOT NULL AND h.street <> ''))
        AND (h.latitude IS NULL OR h.longitude IS NULL)
        """)
    List<Long> findInternalIdsNeedingGeocode();

    @Modifying
    @Query("""
        UPDATE House h
        SET h.endDate = :endDate
        WHERE h.endDate IS NULL
        AND h.applicationDeadline IS NOT NULL
        AND h.applicationDeadline < :now
        """)
    int markPastDeadlineEnded(@Param("endDate") LocalDate endDate, @Param("now") Date now);

    default List<House> findPreferredHomes(HomeSearchConfig config) {
        return findAllByRentBetweenAndAreaBetweenAndRoomsBetweenAndEndDateIsNull(
            (double) config.minRent(), (double) config.maxRent(),
            (double) config.minArea(), (double) config.maxArea(),
            config.minRooms(), config.maxRooms()
        );
    }
}
