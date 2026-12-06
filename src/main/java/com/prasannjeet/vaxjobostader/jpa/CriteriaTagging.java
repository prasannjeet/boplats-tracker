package com.prasannjeet.vaxjobostader.jpa;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;

import java.time.Instant;

/** Criteria keys Claude ticked for one tagging input (features + description), keyed by its SHA-256. */
@Data
@Entity
@Table(name = "criteria_tagging")
public class CriteriaTagging {

    @Id
    @Column(name = "input_sha256", length = 64)
    private String inputSha256;

    @Column(name = "criteria_json", nullable = false, columnDefinition = "TEXT")
    private String criteriaJson;

    @Column(name = "model", length = 100)
    private String model;

    @Column(name = "tagged_at")
    private Instant taggedAt;
}
