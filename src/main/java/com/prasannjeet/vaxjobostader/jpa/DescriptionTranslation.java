package com.prasannjeet.vaxjobostader.jpa;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * English translation of a Swedish listing description, keyed by the SHA-256
 * of the source text. Re-listings and sibling listings share descriptions,
 * so each distinct text is sent to the model exactly once.
 */
@NoArgsConstructor
@AllArgsConstructor
@Getter
@Setter
@Entity
@Table(name = "description_translation")
public class DescriptionTranslation {

    @Id
    @Column(name = "source_sha256", nullable = false, length = 64)
    private String sourceSha256;

    @Column(name = "translated_text", nullable = false, columnDefinition = "TEXT")
    private String translatedText;

    @Column(name = "model", nullable = false, length = 100)
    private String model;

    @Column(name = "translated_at", nullable = false)
    private Instant translatedAt;
}
