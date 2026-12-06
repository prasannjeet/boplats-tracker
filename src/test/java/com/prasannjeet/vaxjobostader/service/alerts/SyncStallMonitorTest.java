package com.prasannjeet.vaxjobostader.service.alerts;

import com.prasannjeet.vaxjobostader.config.AppConfig;
import com.prasannjeet.vaxjobostader.service.HouseSyncService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SyncStallMonitorTest {

    private static final Instant NOW = Instant.parse("2026-12-06T12:00:00Z");
    private static final Instant FRESH = NOW.minus(Duration.ofMinutes(5));
    private static final Instant STALE = NOW.minus(Duration.ofHours(3));

    @Mock HouseSyncService sync;
    @Mock TelegramNotifier notifier;

    private SyncStallMonitor monitor() {
        return new SyncStallMonitor(sync, notifier, new AppConfig(), Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void alertsOncePerStallAndRearmsAfterRecovery() {
        SyncStallMonitor monitor = monitor();
        when(notifier.send(anyString())).thenReturn(true);
        when(sync.lastCompleteSnapshotAt()).thenReturn(STALE, STALE, FRESH, STALE);
        when(sync.lastDetailTickAt()).thenReturn(FRESH);

        monitor.check(); // stalled: alert
        monitor.check(); // still stalled: silent
        monitor.check(); // recovered
        monitor.check(); // stalled again: alert

        verify(notifier, times(2)).send(anyString());
    }

    @Test
    void namesEveryStalledPart() {
        when(notifier.send(anyString())).thenReturn(true);
        when(sync.lastCompleteSnapshotAt()).thenReturn(STALE);
        when(sync.lastDetailTickAt()).thenReturn(STALE);

        monitor().check();

        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        verify(notifier).send(text.capture());
        assertThat(text.getValue()).contains("no complete list snapshot for 180 min")
            .contains("detail worker has not run for 180 min");
    }

    @Test
    void silentWhenBothFresh() {
        when(sync.lastCompleteSnapshotAt()).thenReturn(FRESH);
        when(sync.lastDetailTickAt()).thenReturn(FRESH);

        monitor().check();

        verify(notifier, never()).send(anyString());
    }

    @Test
    void retriesOnNextCheckWhenSendFailed() {
        SyncStallMonitor monitor = monitor();
        when(sync.lastCompleteSnapshotAt()).thenReturn(STALE);
        when(sync.lastDetailTickAt()).thenReturn(FRESH);
        when(notifier.send(anyString())).thenReturn(false, true);

        monitor.check();
        monitor.check();
        monitor.check();

        verify(notifier, times(2)).send(anyString());
    }
}
