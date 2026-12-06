package com.prasannjeet.vaxjobostader.controller;

import com.prasannjeet.vaxjobostader.service.criteria.ListingCriterion;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** The filterable criteria in display order: key, label and group (apartment, building, area). */
@RestController
@RequestMapping("/api/criteria")
public class CriteriaController {

    @GetMapping
    public List<ListingCriterion> criteria() {
        return List.of(ListingCriterion.values());
    }
}
