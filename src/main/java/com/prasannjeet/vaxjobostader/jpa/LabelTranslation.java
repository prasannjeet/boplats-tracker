package com.prasannjeet.vaxjobostader.jpa;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;

import java.time.Instant;

/**
 * English for one Swedish label exactly as Momentum sends it (whitespace
 * included). Keyed by SHA-256 of the source: type descriptions are too long
 * for a text primary key.
 */
@Data
@Entity
@Table(name = "label_translation")
public class LabelTranslation {

    @Id
    @Column(name = "source_sha256", length = 64)
    private String sourceSha256;

    @Column(name = "source", nullable = false, columnDefinition = "TEXT")
    private String source;

    @Column(name = "english", nullable = false, columnDefinition = "TEXT")
    private String english;

    @Column(name = "model", length = 100)
    private String model;

    @Column(name = "translated_at")
    private Instant translatedAt;
}
