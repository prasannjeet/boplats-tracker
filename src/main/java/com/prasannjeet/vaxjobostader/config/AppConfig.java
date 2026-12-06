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
    private int listApiCacheDurationHours = 24;
    private int detailRefreshIntervalHours = 12;
    private int detailFetchMinDelaySeconds = 30;
    private int detailFetchMaxDelaySeconds = 1800;
    private int detailFetchIdleDelaySeconds = 1800;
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
        // Alert when an active listing's details are older than this.
        private int detailStallHours = 24;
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
