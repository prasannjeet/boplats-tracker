package com.prasannjeet.vaxjobostader.controller;

import com.prasannjeet.vaxjobostader.config.AppConfig;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ConfigControllerTest {

    @Test
    void appendsCartoKeyOnlyWhenSet() {
        AppConfig config = new AppConfig();
        ConfigController controller = new ConfigController(config);
        String template = config.getMap().getTileUrl();

        assertThat(controller.config().mapTileUrl()).isEqualTo(template);

        config.getMap().setApiKey("cb1_abc");
        assertThat(controller.config().mapTileUrl()).isEqualTo(template + "?key=cb1_abc");
    }
}
