package com.prasannjeet.vaxjobostader.controller;

import com.prasannjeet.vaxjobostader.service.translation.LabelTranslationService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Swedish label → English, applied by the SPA wherever it shows Momentum's labels. */
@RestController
@RequestMapping("/api/labels")
@RequiredArgsConstructor
public class LabelController {

    private final LabelTranslationService labelTranslationService;

    @GetMapping
    public Map<String, String> labels() {
        return labelTranslationService.all();
    }
}
