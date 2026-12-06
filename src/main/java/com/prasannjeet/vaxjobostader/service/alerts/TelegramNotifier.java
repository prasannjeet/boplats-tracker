package com.prasannjeet.vaxjobostader.service.alerts;

import com.prasannjeet.vaxjobostader.config.AppConfig;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/** Sends owner alerts through the shared Telegram bot. No-op without a token. */
@Component
@Slf4j
public class TelegramNotifier {

    private final AppConfig.Alerts config;
    private final HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    public TelegramNotifier(AppConfig appConfig) {
        this.config = appConfig.getAlerts();
    }

    public boolean isEnabled() {
        return notBlank(config.getTelegramBotToken()) && notBlank(config.getTelegramChatId());
    }

    /** True when Telegram accepted the message. */
    public boolean send(String text) {
        if (!isEnabled()) {
            log.warn("Telegram alerts not configured; would have sent: {}", text);
            return false;
        }
        String form = "chat_id=" + encode(config.getTelegramChatId()) + "&text=" + encode(text);
        HttpRequest request = HttpRequest.newBuilder(
                URI.create("https://api.telegram.org/bot" + config.getTelegramBotToken() + "/sendMessage"))
            .header("Content-Type", "application/x-www-form-urlencoded")
            .timeout(Duration.ofSeconds(15))
            .POST(HttpRequest.BodyPublishers.ofString(form))
            .build();
        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() / 100 == 2) return true;
            log.warn("Telegram alert rejected with HTTP {}", response.statusCode());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            log.warn("Telegram alert failed: {}", e.getMessage());
        }
        return false;
    }

    private static String encode(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }
}
