package com.prasannjeet.vaxjobostader.service.alerts;

import com.prasannjeet.vaxjobostader.config.AppConfig;
import com.prasannjeet.vaxjobostader.jpa.HouseRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DetailStallMonitorTest {

    private static final Instant NOW = Instant.parse("2026-12-06T12:00:00Z");

    @Mock HouseRepository repository;
    @Mock TelegramNotifier notifier;

    private DetailStallMonitor monitor() {
        return new DetailStallMonitor(repository, notifier, new AppConfig(), Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void alertsOncePerStallAndRearmsAfterRecovery() {
        DetailStallMonitor monitor = monitor();
        when(notifier.send(anyString())).thenReturn(true);
        Instant stale = NOW.minus(Duration.ofHours(30));
        Instant fresh = NOW.minus(Duration.ofHours(2));
        when(repository.findOldestActiveDetailFetch()).thenReturn(stale, stale, fresh, stale);

        monitor.check(); // stalled: alert
        monitor.check(); // still stalled: silent
        monitor.check(); // recovered
        monitor.check(); // stalled again: alert

        verify(notifier, times(2)).send(anyString());
    }

    @Test
    void silentWhenFreshOrNothingActive() {
        DetailStallMonitor monitor = monitor();
        when(repository.findOldestActiveDetailFetch()).thenReturn(NOW.minus(Duration.ofHours(3)), (Instant) null);

        monitor.check();
        monitor.check();

        verify(notifier, never()).send(anyString());
    }

    @Test
    void retriesOnNextCheckWhenSendFailed() {
        DetailStallMonitor monitor = monitor();
        when(repository.findOldestActiveDetailFetch()).thenReturn(NOW.minus(Duration.ofHours(30)));
        when(notifier.send(anyString())).thenReturn(false, true);

        monitor.check();
        monitor.check();
        monitor.check();

        verify(notifier, times(2)).send(anyString());
    }
}
