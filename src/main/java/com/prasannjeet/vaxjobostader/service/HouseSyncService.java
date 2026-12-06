package com.prasannjeet.vaxjobostader.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.prasannjeet.vaxjobostader.client.ListingUnavailableException;
import com.prasannjeet.vaxjobostader.client.VaxjobostaderClient;
import com.prasannjeet.vaxjobostader.client.dto.house.HouseDetail;
import com.prasannjeet.vaxjobostader.client.dto.house.HouseFiles;
import com.prasannjeet.vaxjobostader.client.dto.house.HouseListItem;
import com.prasannjeet.vaxjobostader.client.dto.house.HouseLocation;
import com.prasannjeet.vaxjobostader.client.dto.house.ObjectTypeMetadata;
import com.prasannjeet.vaxjobostader.config.AppConfig;
import com.prasannjeet.vaxjobostader.jpa.House;
import com.prasannjeet.vaxjobostader.jpa.HouseFloorplan;
import com.prasannjeet.vaxjobostader.jpa.HouseFloorplanRepository;
import com.prasannjeet.vaxjobostader.jpa.HouseImage;
import com.prasannjeet.vaxjobostader.jpa.HouseImageRepository;
import com.prasannjeet.vaxjobostader.jpa.HouseRepository;
import com.prasannjeet.vaxjobostader.jpa.ObjectType;
import com.prasannjeet.vaxjobostader.jpa.ObjectTypeRepository;
import com.prasannjeet.vaxjobostader.service.geocoding.AddressGeocodeService;
import com.prasannjeet.vaxjobostader.service.geocoding.GeocodeQuery;
import com.prasannjeet.vaxjobostader.service.translation.DescriptionTranslationService;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ScheduledFuture;
import java.util.stream.Collectors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

@Service
@RequiredArgsConstructor
@Slf4j
public class HouseSyncService {

    private final VaxjobostaderClient vaxjobostaderClient;
    private final HouseRepository houseRepository;
    private final HouseImageRepository houseImageRepository;
    private final HouseFloorplanRepository houseFloorplanRepository;
    private final AppConfig appConfig;
    private final TaskScheduler taskScheduler;
    private final ObjectMapper objectMapper;
    private final AddressGeocodeService addressGeocodeService;
    private final ObjectTypeRepository objectTypeRepository;
    private final DescriptionTranslationService descriptionTranslationService;

    // Self-reference through the Spring proxy so @Transactional applies when
    // the scheduled tick calls back into the service. A plain this.method()
    // would bypass the proxy and run without a transaction, which breaks
    // the @Modifying delete-by-external-id queries.
    @Autowired
    @Lazy
    private HouseSyncService self;

    private final AtomicReference<ScheduledFuture<?>> nextDetailRun = new AtomicReference<>();

    /** A snapshot this much smaller than the last one must repeat before it is trusted. */
    private static final double MAX_UNCONFIRMED_SHRINK = 0.25;
    /** Momentum renews or withdraws an ad at its deadline; look shortly after. */
    static final Duration DEADLINE_GRACE = Duration.ofMinutes(15);
    /** Still listed but the detail still shows the passed deadline: look again. */
    static final Duration STALE_DEADLINE_RECHECK = Duration.ofHours(1);
    /** Detail said NotAvailable while the list still shows the ad: look again. */
    static final Duration UNAVAILABLE_RECHECK = Duration.ofHours(2);
    static final Duration TRANSIENT_RETRY = Duration.ofMinutes(15);
    private static final Duration TYPE_METADATA_INTERVAL = Duration.ofHours(24);

    // Heartbeats for SyncStallMonitor. Start at boot so a sync that never succeeds still alerts.
    private volatile Instant lastCompleteSnapshotAt = Instant.now();
    private volatile Instant lastDetailTickAt = Instant.now();

    // Only touched on the single sync thread.
    private Long pickedForDetail;
    private Integer lastSnapshotSize;
    private boolean shrinkSeenOnce;
    private Instant lastTypeMetadataSync;

    /**
     * Takes a complete snapshot of Momentum's list and derives every row's
     * status from it: a row is open exactly when it is in the snapshot and its
     * latest detail fetch did not say NotAvailable ({@link #applyStatus}). The
     * stored deadline plays no part: Vidingehem extends deadlines on the same
     * listing, so any deadline-based rule hides open ads. An untrustworthy
     * snapshot (failed, empty, duplicated or suddenly much smaller) changes nothing.
     */
    @Scheduled(fixedDelayString = "${appconfig.listSyncIntervalMinutes:15}", timeUnit = TimeUnit.MINUTES)
    @Transactional
    public void syncHouseList() {
        List<HouseListItem> apiItems;
        try {
            apiItems = vaxjobostaderClient.getAllPropertiesList();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
        } catch (Exception e) {
            log.warn("List snapshot failed, statuses unchanged: {}", e.getMessage());
            return;
        }
        if (!isTrustworthy(apiItems)) return;

        Instant now = Instant.now();
        Date nowDate = Date.from(now);

        Set<String> apiIds = apiItems.stream().map(HouseListItem::id).collect(Collectors.toSet());
        Map<HouseKey, House> byKey = new HashMap<>();
        for (House h : houseRepository.findAllByExternalIds(apiIds)) {
            byKey.put(HouseKey.of(h.getId(), h.getAvailableFrom()), h);
        }

        Set<House> inSnapshot = Collections.newSetFromMap(new IdentityHashMap<>());
        Set<String> unkeyedIds = new HashSet<>();
        List<House> toSave = new ArrayList<>(apiItems.size());
        int inserted = 0;
        int reopened = 0;
        int ended = 0;

        for (HouseListItem item : apiItems) {
            Date availableFrom = item.availability() == null ? null : item.availability().availableFrom();
            if (availableFrom == null) {
                // Cannot be keyed; also keep its id's other rows as they are.
                log.warn("API item id={} has no availableFrom; skipping.", item.id());
                unkeyedIds.add(item.id());
                continue;
            }
            HouseKey key = HouseKey.of(item.id(), availableFrom);
            House house = byKey.get(key);
            boolean isNew = house == null;
            if (isNew) {
                house = new House();
                inserted++;
            }
            boolean descriptionChanged = applyListItem(house, item, availableFrom, isNew);
            if (isNew || !house.isListed() || descriptionChanged) {
                house.setDetailDueAt(null); // fetch now: new, back on the list, or edited
            }
            house.setListed(true);
            if (applyStatus(house, nowDate)) reopened++;
            inSnapshot.add(house);
            toSave.add(house);
        }

        for (House h : houseRepository.findAllByListedTrue()) {
            if (inSnapshot.contains(h) || unkeyedIds.contains(h.getId())) continue;
            h.setListed(false);
            if (applyStatus(h, nowDate)) ended++;
            toSave.add(h);
        }
        houseRepository.saveAll(toSave);

        lastSnapshotSize = apiItems.size();
        lastCompleteSnapshotAt = now;
        refreshTypeMetadataIfDue(apiItems, now);
        log.info("List snapshot: {} listed, {} new, {} reopened, {} ended.",
            apiItems.size(), inserted, reopened, ended);
    }

    private boolean isTrustworthy(List<HouseListItem> items) {
        if (items.isEmpty()) {
            log.warn("List snapshot is empty; treating it as an outage, statuses unchanged.");
            return false;
        }
        long distinctIds = items.stream().map(HouseListItem::id).filter(Objects::nonNull).distinct().count();
        if (distinctIds != items.size()) {
            log.warn("List snapshot has duplicate or missing ids ({} distinct of {}); statuses unchanged.",
                distinctIds, items.size());
            return false;
        }
        if (lastSnapshotSize == null) {
            // After a restart, compare with what the database last trusted.
            lastSnapshotSize = (int) houseRepository.countByListedTrue();
        }
        boolean shrank = lastSnapshotSize > 0 && items.size() < lastSnapshotSize * (1 - MAX_UNCONFIRMED_SHRINK);
        if (shrank && !shrinkSeenOnce) {
            shrinkSeenOnce = true;
            log.warn("List snapshot shrank from {} to {}; waiting for the next one to confirm.",
                lastSnapshotSize, items.size());
            return false;
        }
        shrinkSeenOnce = false;
        return true;
    }

    /**
     * The only writer of end_date. Open = in the latest complete snapshot and
     * not reported NotAvailable. Returns true when the status changed.
     */
    static boolean applyStatus(House house, Date now) {
        boolean open = house.isListed() && house.getUnavailableAt() == null;
        if (open == (house.getEndDate() == null)) return false;
        house.setEndDate(open ? null : now);
        return true;
    }

    /** Copies list fields; returns true when the description changed (detail and translation are stale). */
    private boolean applyListItem(House house, HouseListItem item, Date availableFrom, boolean isNew) {
        boolean descriptionChanged = !isNew && !Objects.equals(house.getDescription(), item.description());
        if (descriptionChanged) house.setDescriptionEn(null);

        house.setId(item.id());
        house.setLocalId(item.localId());
        house.setDescription(item.description());
        house.setAvailableFrom(availableFrom);
        house.setType(item.type());
        house.setDisplayName(item.displayName());
        house.setQueueType(item.queueType());
        house.setRentalObjectType(item.rentalObjectType());
        if (house.getImageUrl() == null
                && item.thumbnail() != null
                && item.thumbnail().exists()
                && item.thumbnail().version() != null
                && item.thumbnail().version().startsWith("f-")) {
            house.setImageUrl(appConfig.getVbUrl() + "/" + item.id() + "/images/"
                + item.thumbnail().version().substring(2));
        }
        if (item.location() != null && item.location().area() != null) {
            house.setAreaName(item.location().area().displayName());
            if (isNew) house.setAddress(item.location().area().displayName());
        }
        // The list omits price for parking; never wipe the detail price with null.
        if (item.pricing() != null && item.pricing().price() != null) {
            house.setRent(item.pricing().price());
        }
        if (item.size() != null) {
            house.setArea(item.size().area());
            house.setRooms(parseRooms(item.size().shortRoomsDisplayName()));
        }
        return descriptionChanged;
    }

    private void refreshTypeMetadataIfDue(List<HouseListItem> items, Instant now) {
        if (lastTypeMetadataSync != null && lastTypeMetadataSync.isAfter(now.minus(TYPE_METADATA_INTERVAL))) return;
        lastTypeMetadataSync = now;
        syncTypeMetadata(items.stream().map(HouseListItem::type).filter(Objects::nonNull).collect(Collectors.toSet()));
    }

    public Instant lastCompleteSnapshotAt() {
        return lastCompleteSnapshotAt;
    }

    public Instant lastDetailTickAt() {
        return lastDetailTickAt;
    }

    @PostConstruct
    void scheduleFirstDetailRun() {
        scheduleNextDetailRun(Duration.ofSeconds(appConfig.getDetailFetchMinDelaySeconds()));
    }

    @PreDestroy
    void cancelDetailRun() {
        ScheduledFuture<?> f = nextDetailRun.getAndSet(null);
        if (f != null) f.cancel(false);
    }

    /**
     * Fetches at most one due detail, then reschedules itself: the minimum gap
     * after a fetch (a backlog drains one request at a time, never as a burst),
     * the idle delay when nothing is due (a DB poll, no upstream call).
     */
    void runDetailTick() {
        boolean fetched = false;
        pickedForDetail = null;
        try {
            fetched = self.syncOneHouseDetail();
            lastDetailTickAt = Instant.now(); // heartbeat only on success: repeated failures alert
        } catch (Exception e) {
            log.error("Detail tick failed for row {}", pickedForDetail, e);
            // The tick rolled back, so the row is still the most overdue: push it
            // back, or it would be picked first forever and starve the queue.
            if (pickedForDetail != null) {
                fetched = true;
                try {
                    houseRepository.deferDetail(pickedForDetail, Instant.now().plus(TRANSIENT_RETRY));
                } catch (Exception deferFailed) {
                    log.error("Could not defer row {}", pickedForDetail, deferFailed);
                }
            }
        } finally {
            scheduleNextDetailRun(Duration.ofSeconds(fetched
                ? appConfig.getDetailFetchMinDelaySeconds()
                : appConfig.getDetailFetchIdleDelaySeconds()));
        }
    }

    /** Refreshes the most overdue listed row, if any; returns whether a request was made. */
    @Transactional
    public boolean syncOneHouseDetail() {
        Instant now = Instant.now();
        List<House> due = houseRepository.findDueForDetail(now, PageRequest.of(0, 1));
        if (due.isEmpty()) return false;

        House house = due.get(0);
        pickedForDetail = house.getInternalId();
        try {
            HouseDetail detail = vaxjobostaderClient.getPropertyDetail(house.getId());
            applyDetailToHouse(house, detail);
            translateDescriptionIfNeeded(house);
            house.setUnavailableAt(null);
            house.setLastDetailFetchedAt(now);
            house.setDetailDueAt(nextDetailDue(house.getApplicationDeadline(), now));
        } catch (ListingUnavailableException e) {
            if (house.getUnavailableAt() == null) house.setUnavailableAt(now);
            house.setDetailDueAt(now.plus(UNAVAILABLE_RECHECK));
            log.info("Listing {} unavailable upstream: {}", house.getId(), e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            house.setDetailDueAt(now.plus(TRANSIENT_RETRY));
        } catch (Exception e) {
            house.setDetailDueAt(now.plus(TRANSIENT_RETRY));
            log.warn("Detail fetch failed for {}, retrying in {} min: {}",
                house.getId(), TRANSIENT_RETRY.toMinutes(), e.getMessage());
        }
        applyStatus(house, Date.from(now));
        houseRepository.save(house);
        return true;
    }

    /**
     * Next detail fetch: just after the deadline (when Momentum renews or
     * withdraws the ad), but never later than the max age, which keeps
     * applicant counts and the queue cut-off fresh. A far-future deadline
     * (Momentum uses year 9999 for "none") falls back to the max age.
     */
    Instant nextDetailDue(Date deadline, Instant now) {
        Instant maxAge = now.plus(Duration.ofHours(appConfig.getDetailMaxAgeHours()));
        if (deadline == null) return maxAge;
        Instant afterDeadline = Instant.ofEpochMilli(deadline.getTime()).plus(DEADLINE_GRACE);
        if (!afterDeadline.isAfter(now)) return now.plus(STALE_DEADLINE_RECHECK);
        return afterDeadline.isBefore(maxAge) ? afterDeadline : maxAge;
    }

    private void scheduleNextDetailRun(Duration delay) {
        ScheduledFuture<?> scheduled = taskScheduler.schedule(this::runDetailTick, Instant.now().plus(delay));
        ScheduledFuture<?> previous = nextDetailRun.getAndSet(scheduled);
        if (previous != null) previous.cancel(false);
    }

    private void applyDetailToHouse(House house, HouseDetail detail) {
        if (detail.type() != null) house.setType(detail.type());
        if (detail.displayName() != null) house.setDisplayName(detail.displayName());
        if (detail.number() != null) house.setNumber(detail.number());

        HouseLocation location = detail.location();
        if (location != null) {
            if (location.area() != null) {
                house.setAreaName(location.area().displayName());
            }
            house.setFloorDisplayName(location.floorDisplayName());
            HouseLocation.HouseAddress addr = location.address();
            if (addr != null) {
                house.setStreet(addr.street());
                house.setStreetNumber(addr.streetnumber());
                house.setPostcode(addr.postcode());
                house.setCity(addr.city());
                house.setCountry(addr.country());
                house.setCompleteAddress(addr.completeAdress());
                if (addr.completeAdress() != null && !addr.completeAdress().isBlank()) {
                    house.setAddress(addr.completeAdress());
                }
            }
            house.setAreaPathJson(toJsonOrNull(location.areaPath()));
        }
        if (detail.application() != null) {
            house.setApplicationDeadline(detail.application().openTo());
        }
        // The list endpoint omits price for some types (all parking), so the
        // detail price is authoritative whenever it is present.
        if (detail.pricing() != null && detail.pricing().price() != null) {
            house.setRent(detail.pricing().price());
        }
        if (detail.files() != null) {
            List<HouseFiles.HouseImage> images = detail.files().locationImage() == null
                ? null
                : detail.files().locationImage().stream().filter(img -> hasFileId(img.address())).toList();
            replaceImages(house.getId(), images);
            replaceFloorplans(house.getId(), detail.files().floorplan());
            if (images != null && !images.isEmpty()) {
                house.setImageUrl(images.get(0).address());
            }
        }
        // Sticky: only overwrite when the API actually returns a value.
        // null means "no cut-off computed yet for this listing", not "reset to nothing".
        Double incoming = detail.queuePointsCurrentPositionX();
        if (incoming != null) {
            house.setQueuePoints(incoming);
        }

        if (detail.queueType() != null) house.setQueueType(detail.queueType());
        if (detail.rentalObjectType() != null) house.setRentalObjectType(detail.rentalObjectType());
        if (detail.nrApplications() != null) house.setNrApplications(detail.nrApplications());
        house.setIncludedJson(toJsonOrNull(detail.included()));

        geocodeIfChanged(house);
    }

    /** One model call per distinct description, shared via the translation cache. */
    private void translateDescriptionIfNeeded(House house) {
        if (house.getDescriptionEn() != null) return;
        descriptionTranslationService.toEnglish(house.getDescription()).ifPresent(house::setDescriptionEn);
    }

    /**
     * Resolves coordinates for the house's current address, but only when
     * the address is new or has changed. Re-listings of the same building
     * therefore make at most one provider call total (shared via the
     * AddressGeocodeService cache), and unchanged addresses make zero.
     */
    private void geocodeIfChanged(House house) {
        if (!appConfig.getGeocoding().isEnabled()) return;

        String current = GeocodeQuery.forHouse(house).orElse(null);
        if (current == null) return;

        boolean alreadyResolved = current.equals(house.getGeocodedAddress())
            && house.getLatitude() != null
            && house.getLongitude() != null;
        if (alreadyResolved) return;

        addressGeocodeService.resolve(current).ifPresent(coords -> {
            house.setLatitude(coords.latitude());
            house.setLongitude(coords.longitude());
            house.setGeocodedAddress(current);
            house.setGeocodedAt(Instant.now());
        });
    }

    /**
     * Momentum lists placeholder images whose address ends at ".../files/"
     * with no file id; those URLs never resolve, so they are dropped.
     */
    private static boolean hasFileId(String address) {
        return address != null && !address.isBlank() && !address.endsWith("/");
    }

    private void replaceImages(String houseExternalId, List<HouseFiles.HouseImage> apiImages) {
        if (apiImages == null) return;
        houseImageRepository.deleteByHouseExternalId(houseExternalId);
        if (apiImages.isEmpty()) return;
        List<HouseImage> rows = new ArrayList<>(apiImages.size());
        int order = 0;
        for (HouseFiles.HouseImage img : apiImages) {
            HouseImage row = new HouseImage();
            row.setHouseExternalId(houseExternalId);
            row.setDisplayName(img.displayName());
            row.setMimeType(img.mimeType());
            row.setAddress(img.address());
            row.setLinkedToType(img.linkedToType());
            row.setSortOrder(order++);
            rows.add(row);
        }
        houseImageRepository.saveAll(rows);
    }

    private void replaceFloorplans(String houseExternalId, List<HouseFiles.HouseFloorplan> apiFloorplans) {
        if (apiFloorplans == null) return;
        houseFloorplanRepository.deleteByHouseExternalId(houseExternalId);
        if (apiFloorplans.isEmpty()) return;
        List<HouseFloorplan> rows = new ArrayList<>(apiFloorplans.size());
        int order = 0;
        for (HouseFiles.HouseFloorplan fp : apiFloorplans) {
            HouseFloorplan row = new HouseFloorplan();
            row.setHouseExternalId(houseExternalId);
            row.setDisplayName(fp.displayName());
            row.setMimeType(fp.mimeType());
            row.setAddress(fp.address());
            row.setSortOrder(order++);
            rows.add(row);
        }
        houseFloorplanRepository.saveAll(rows);
    }

    private String toJsonOrNull(Object value) {
        if (value == null) return null;
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            log.warn("Failed to serialize {} to JSON: {}", value.getClass().getSimpleName(), e.getMessage());
            return null;
        }
    }

    private Integer parseRooms(String shortRoomsDisplayName) {
        if (shortRoomsDisplayName == null || shortRoomsDisplayName.isBlank()) return null;
        String digits = shortRoomsDisplayName.replaceAll("[^0-9]", "");
        if (digits.isEmpty()) return null;
        try {
            return Integer.parseInt(digits);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private void syncTypeMetadata(Set<String> typeIds) {
        List<ObjectType> toSave = new ArrayList<>();
        for (String typeId : typeIds) {
            try {
                ObjectTypeMetadata meta = vaxjobostaderClient.getTypeMetadata(typeId);
                if (meta == null) continue;
                ObjectType entity = objectTypeRepository.findById(typeId)
                    .orElseGet(() -> {
                        ObjectType o = new ObjectType();
                        o.setTypeId(typeId);
                        return o;
                    });
                entity.setDisplayName(meta.displayName());
                entity.setDescription(meta.description());
                entity.setMinPrice(meta.minPrice());
                entity.setMaxPrice(meta.maxPrice());
                entity.setMinRooms(meta.minNumberOfRooms());
                entity.setMaxRooms(meta.maxNumberOfRooms());
                entity.setMinSize(meta.minSize());
                entity.setMaxSize(meta.maxSize());
                entity.setNumberOfMarketObjects(meta.numberOfMarketObjects());
                entity.setLastSyncedAt(Instant.now());
                toSave.add(entity);
            } catch (Exception e) {
                log.warn("Failed to sync metadata for type {}: {}", typeId, e.getMessage());
            }
        }
        if (!toSave.isEmpty()) {
            objectTypeRepository.saveAll(toSave);
        }
    }

    /**
     * Date-truncated key. The DB column is DATE, so loaded values have time=00:00,
     * but API values can carry a time component. Comparing via LocalDate avoids
     * spurious "new instance" matches when the same calendar day has different
     * times on the two sides.
     */
    private record HouseKey(String id, LocalDate availableFrom) {
        static HouseKey of(String id, Date date) {
            LocalDate ld;
            if (date == null) {
                ld = null;
            } else if (date instanceof java.sql.Date sqlDate) {
                // java.sql.Date.toInstant() throws UnsupportedOperationException by spec.
                ld = sqlDate.toLocalDate();
            } else {
                ld = date.toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
            }
            return new HouseKey(id, ld);
        }
    }
}
