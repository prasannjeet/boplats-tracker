package com.prasannjeet.vaxjobostader.service.alerts;

import com.prasannjeet.vaxjobostader.config.AppConfig;
import com.prasannjeet.vaxjobostader.service.HouseSyncService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Alerts the owner when the sync stops: no complete list snapshot, or the
 * detail worker not ticking (in Jul-Sep 2026 it silently stopped for weeks).
 * Runs on its own scheduler thread, so a sync stuck on the shared thread
 * cannot silence it. One message per stall; re-arms on recovery.
 */
@Component
@Slf4j
public class SyncStallMonitor {

    private final HouseSyncService sync;
    private final TelegramNotifier notifier;
    private final AppConfig.Alerts config;
    private final Clock clock;
    private boolean alerted;

    @Autowired
    public SyncStallMonitor(HouseSyncService sync, TelegramNotifier notifier, AppConfig appConfig) {
        this(sync, notifier, appConfig, Clock.systemUTC());
    }

    SyncStallMonitor(HouseSyncService sync, TelegramNotifier notifier, AppConfig appConfig, Clock clock) {
        this.sync = sync;
        this.notifier = notifier;
        this.config = appConfig.getAlerts();
        this.clock = clock;
    }

    @Scheduled(initialDelay = 10, fixedDelay = 10, timeUnit = TimeUnit.MINUTES, scheduler = "alertScheduler")
    public synchronized void check() {
        Duration limit = Duration.ofMinutes(config.getSyncStallMinutes());
        Instant now = clock.instant();
        List<String> problems = new ArrayList<>();
        Duration listAge = Duration.between(sync.lastCompleteSnapshotAt(), now);
        if (listAge.compareTo(limit) > 0) {
            problems.add("no complete list snapshot for " + listAge.toMinutes() + " min");
        }
        Duration tickAge = Duration.between(sync.lastDetailTickAt(), now);
        if (tickAge.compareTo(limit) > 0) {
            problems.add("the detail worker has not run for " + tickAge.toMinutes() + " min");
        }

        if (problems.isEmpty()) {
            if (alerted) log.info("Sync recovered.");
            alerted = false;
            return;
        }
        if (alerted) return;

        String env = config.getEnvironment() == null || config.getEnvironment().isBlank()
            ? "" : " (" + config.getEnvironment() + ")";
        String text = "Boplats tracker" + env + ": " + String.join("; ", problems)
            + " (limit " + limit.toMinutes() + " min). Listings may be out of date; check the app logs.";
        log.warn(text);
        alerted = notifier.send(text);
    }
}
