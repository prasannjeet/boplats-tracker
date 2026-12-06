package com.prasannjeet.vaxjobostader.service.translation;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.errors.AnthropicIoException;
import com.anthropic.errors.AnthropicServiceException;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.OutputConfig;
import com.anthropic.models.messages.StopReason;
import com.anthropic.models.messages.TextBlock;
import com.prasannjeet.vaxjobostader.config.AppConfig;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Translates Swedish text from Vidingehem to English with Claude: listing
 * descriptions, and the short labels the site shows (types, features, floors).
 * Disabled (returns empty) when no API key is configured.
 */
@Component
@Slf4j
public class ClaudeTranslator {

    private static final String SYSTEM_PROMPT = """
        You translate Swedish rental-housing listing descriptions into natural, clear English.
        Reply with the English translation only, with no preamble or notes.
        Keep paragraph breaks, numbers, prices, dates, street names, place names and other proper nouns as written.""";

    private static final String LABEL_PROMPT = """
        You translate short Swedish texts from a Swedish rental-housing website into concise, natural English for its UI:
        property categories and their descriptions, parking types, floors and apartment features.
        Reply with the English text only, with no quotes, preamble or notes. Keep the same length and style
        (a label stays a short label). Keep place names, street names and other proper nouns as written.
        Glossary: BV = bottenvåning (ground floor); KV = källarvåning (basement); sut = suterrängvåning (lower ground floor);
        Pälsdjursfri = no furry pets;
        mån. = months; motorvärmaruttag / mv-uttag = engine heater socket; P-plats = parking space;
        Bostad (as a category) = Apartments; Fordonsplats = vehicle space; Poängfritt = no queue points needed; i mån av tillgång = subject to availability;
        Presumtionshyra = presumptive rent (new-build rent).""";

    private final AnthropicClient client;
    private final String model;

    public ClaudeTranslator(AppConfig appConfig) {
        AppConfig.Translation config = appConfig.getTranslation();
        this.model = config.getModel();
        String key = config.getAnthropicApiKey();
        this.client = key == null || key.isBlank() ? null : AnthropicOkHttpClient.builder().apiKey(key).timeout(Duration.ofSeconds(60)).build();
    }

    public boolean isEnabled() {
        return client != null;
    }

    public String model() {
        return model;
    }

    /** A listing description. Empty on any failure; the caller retries on a later detail refresh. */
    public Optional<String> translate(String swedish) {
        return complete(SYSTEM_PROMPT, swedish, 8000L);
    }

    /** A short UI label or category text. Empty on any failure; retried on the next label run. */
    public Optional<String> translateLabel(String swedish) {
        return complete(LABEL_PROMPT, swedish, 1000L);
    }

    /** Any other single-turn task (e.g. criteria tagging). Empty on any failure. */
    public Optional<String> ask(String system, String input, long maxTokens) {
        return complete(system, input, maxTokens);
    }

    private Optional<String> complete(String system, String swedish, long maxTokens) {
        if (client == null || swedish == null || swedish.isBlank()) return Optional.empty();

        MessageCreateParams params = MessageCreateParams.builder()
            .model(model)
            .maxTokens(maxTokens)
            .system(system)
            .outputConfig(OutputConfig.builder().effort(OutputConfig.Effort.LOW).build())
            .addUserMessage(swedish)
            .build();
        try {
            Message response = client.messages().create(params);
            StopReason stop = response.stopReason().orElse(null);
            if (!StopReason.END_TURN.equals(stop)) {
                log.warn("Translation stopped with {}; not storing it", stop);
                return Optional.empty();
            }
            String text = response.content().stream()
                .flatMap(block -> block.text().stream())
                .map(TextBlock::text)
                .collect(Collectors.joining())
                .strip();
            return text.isEmpty() ? Optional.empty() : Optional.of(text);
        } catch (AnthropicServiceException e) {
            log.warn("Translation request failed ({}): {}", e.statusCode(), e.getMessage());
        } catch (AnthropicIoException e) {
            log.warn("Translation request failed (network): {}", e.getMessage());
        }
        return Optional.empty();
    }

    @PreDestroy
    void close() {
        if (client != null) client.close();
    }
}
