package com.prasannjeet.vaxjobostader.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Data
@Configuration
@ConfigurationProperties("appconfig")
public class AppConfig {

    private String vbUrl;
    private String vbApiKey;
    // Full list snapshot: the only source of "open".
    private int listSyncIntervalMinutes = 15;
    // Detail refetch at the latest this long after the last one (applicant counts, cut-off).
    private int detailMaxAgeHours = 24;
    // Gap between detail requests, so a backlog never becomes a burst.
    private int detailFetchMinDelaySeconds = 15;
    // DB poll interval while no detail is due (no upstream call).
    private int detailFetchIdleDelaySeconds = 60;
    private String slackWebhookUrl;
    private String vxPrefixLink;

    private Geocoding geocoding = new Geocoding();
    private Translation translation = new Translation();
    private MapTiles map = new MapTiles();
    private Alerts alerts = new Alerts();

    @Data
    public static class Translation {
        // Empty key disables translation; the UI then shows the Swedish text.
        private String anthropicApiKey;
        private String model = "claude-haiku-5-5";
    }

    @Data
    public static class MapTiles {
        // Leaflet tile URL template served to the SPA via /api/config.
        private String tileUrl = "https://{s}.basemaps.cartocdn.com/light_all/{z}/{x}/{y}{r}.png";
        // Carto basemap key, appended as ?key=... when set.
        private String apiKey;
    }

    @Data
    public static class Alerts {
        // Telegram bot used for owner alerts; empty token disables alerts.
        private String telegramBotToken;
        private String telegramChatId;
        // Shown in the alert text, e.g. "staging".
        private String environment = "";
        // Alert when the list snapshot or the detail worker has not run for this long.
        private int syncStallMinutes = 60;
    }

    @Data
    public static class Geocoding {
        private boolean enabled = true;
        private String baseUrl = "https://nominatim.openstreetmap.org";
        // Nominatim usage policy: every client MUST send a meaningful
        // User-Agent (ideally with a contact). Keep this configurable.
        private String userAgent = "boplats-tracker/1.0";
        // Minimum gap between provider calls. Nominatim allows ~1 req/s;
        // 1100ms gives a small safety margin.
        private long rateLimitMs = 1100;

        private Google google = new Google();

        @Data
        public static class Google {
            // Empty key disables the provider; Nominatim then handles everything.
            private String apiKey;
            private String baseUrl = "https://maps.googleapis.com/maps/api/geocode/json";
        }
    }
}
