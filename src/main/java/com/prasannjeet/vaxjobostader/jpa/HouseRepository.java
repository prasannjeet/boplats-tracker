package com.prasannjeet.vaxjobostader.jpa;

import com.prasannjeet.vaxjobostader.legacy.HomeSearchConfig;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface HouseRepository extends JpaRepository<House, Long> {

    List<House> findAllByEndDateIsNull();

    List<House> findAllByListedTrue();

    long countByListedTrue();

    @Modifying
    @Transactional
    @Query("UPDATE House h SET h.criteriaJson = :json, h.criteriaInputSha256 = :sha WHERE h.internalId = :internalId")
    int updateCriteria(@Param("internalId") Long internalId, @Param("json") String json, @Param("sha") String sha);

    @Query("SELECT DISTINCT h.rentalObjectType FROM House h WHERE h.rentalObjectType IS NOT NULL")
    List<String> findDistinctRentalObjectTypes();

    @Query("SELECT DISTINCT h.floorDisplayName FROM House h WHERE h.floorDisplayName IS NOT NULL")
    List<String> findDistinctFloorDisplayNames();

    @Query("SELECT DISTINCT h.includedJson FROM House h WHERE h.includedJson IS NOT NULL")
    List<String> findDistinctIncludedJson();

    /** Pushes one row's next detail fetch back, outside the failed tick's transaction. */
    @Modifying
    @Transactional
    @Query("UPDATE House h SET h.detailDueAt = :dueAt WHERE h.internalId = :internalId")
    int deferDetail(@Param("internalId") Long internalId, @Param("dueAt") Instant dueAt);

    @Query("""
        SELECT h FROM House h
        WHERE h.id IN :externalIds
        """)
    List<House> findAllByExternalIds(@Param("externalIds") Collection<String> externalIds);


    List<House> findAllByRentBetweenAndAreaBetweenAndRoomsBetweenAndEndDateIsNull(
        Double minRent, Double maxRent, Double minArea, Double maxArea, Integer minRooms, Integer maxRooms
    );

    /**
     * Listed rows whose detail is due (null due = now), most overdue first;
     * among equally due rows, the oldest stored deadline first, since those
     * show a stale date until refreshed.
     */
    @Query("""
        SELECT h FROM House h
        WHERE h.listed = true
        AND (h.detailDueAt IS NULL OR h.detailDueAt <= :now)
        ORDER BY h.detailDueAt ASC NULLS FIRST, h.applicationDeadline ASC NULLS LAST
        """)
    List<House> findDueForDetail(@Param("now") Instant now, Pageable pageable);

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

    default List<House> findPreferredHomes(HomeSearchConfig config) {
        return findAllByRentBetweenAndAreaBetweenAndRoomsBetweenAndEndDateIsNull(
            (double) config.minRent(), (double) config.maxRent(),
            (double) config.minArea(), (double) config.maxArea(),
            config.minRooms(), config.maxRooms()
        );
    }
}
