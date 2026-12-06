package com.prasannjeet.vaxjobostader.controller;

import com.prasannjeet.vaxjobostader.config.AppConfig;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * Runtime settings for the SPA. Served by the backend (not baked in at build
 * time) so one image works in every environment and keys live in env vars.
 */
@RestController
@RequiredArgsConstructor
public class ConfigController {

    private final AppConfig appConfig;

    public record ClientConfig(String mapTileUrl) {}

    @GetMapping("/api/config")
    public ClientConfig config() {
        AppConfig.MapTiles map = appConfig.getMap();
        String key = map.getApiKey();
        String url = key == null || key.isBlank()
            ? map.getTileUrl()
            : map.getTileUrl() + "?key=" + URLEncoder.encode(key, StandardCharsets.UTF_8);
        return new ClientConfig(url);
    }
}
