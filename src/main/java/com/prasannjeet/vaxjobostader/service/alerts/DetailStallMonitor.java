package com.prasannjeet.vaxjobostader.service.alerts;

import com.prasannjeet.vaxjobostader.config.AppConfig;
import com.prasannjeet.vaxjobostader.jpa.HouseRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * Alerts the owner when the detail sync stops refreshing listings. In
 * Jul-Sep 2026 it silently stopped for weeks and hundreds of listings came
 * and went with no details. One message per stall; re-arms on recovery.
 */
@Component
@Slf4j
public class DetailStallMonitor {

    private final HouseRepository houseRepository;
    private final TelegramNotifier notifier;
    private final AppConfig.Alerts config;
    private final Clock clock;
    private boolean alerted;

    @Autowired
    public DetailStallMonitor(HouseRepository houseRepository, TelegramNotifier notifier, AppConfig appConfig) {
        this(houseRepository, notifier, appConfig, Clock.systemUTC());
    }

    DetailStallMonitor(HouseRepository houseRepository, TelegramNotifier notifier, AppConfig appConfig, Clock clock) {
        this.houseRepository = houseRepository;
        this.notifier = notifier;
        this.config = appConfig.getAlerts();
        this.clock = clock;
    }

    @Scheduled(initialDelay = 1, fixedDelay = 1, timeUnit = java.util.concurrent.TimeUnit.HOURS, scheduler = "alertScheduler")
    public synchronized void check() {
        Instant oldest = houseRepository.findOldestActiveDetailFetch();
        Duration limit = Duration.ofHours(config.getDetailStallHours());
        boolean stalled = oldest != null && oldest.isBefore(clock.instant().minus(limit));

        if (!stalled) {
            if (alerted) log.info("Detail sync recovered.");
            alerted = false;
            return;
        }
        if (alerted) return;

        long hours = Duration.between(oldest, clock.instant()).toHours();
        String env = config.getEnvironment() == null || config.getEnvironment().isBlank()
            ? "" : " (" + config.getEnvironment() + ")";
        String text = "Boplats tracker" + env + ": an active listing has had no detail refresh for "
            + hours + " h (limit " + limit.toHours() + " h). The detail sync may be stuck; check the app logs.";
        log.warn(text);
        alerted = notifier.send(text);
    }
}
