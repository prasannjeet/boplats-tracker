package com.prasannjeet.vaxjobostader.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CriteriaControllerTest {

    @Test
    void servesKeyLabelAndGroupInDisplayOrder() throws Exception {
        String json = new ObjectMapper().writeValueAsString(new CriteriaController().criteria());

        assertThat(json).startsWith("[{\"key\":\"balcony\",\"label\":\"Balcony\",\"group\":\"apartment\"},");
        assertThat(json).contains("{\"key\":\"view\",\"label\":\"Great view\",\"group\":\"area\"}]");
        assertThat(json).doesNotContain("definition");
    }
}
