package com.prasannjeet.vaxjobostader.service.criteria;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;

/**
 * The filterable criteria Claude ticks per listing, from Vidingehem's feature
 * list and the description. Order here is display order. The definition is
 * what the model is told; the label is what the site shows.
 */
@JsonFormat(shape = JsonFormat.Shape.OBJECT)
public enum ListingCriterion {
    BALCONY("balcony", "Balcony", Group.APARTMENT,
        "The apartment has a balcony of any kind (including glazed or French balcony)."),
    PATIO_GARDEN("patio_garden", "Patio or garden", Group.APARTMENT,
        "The apartment has its own patio, terrace or garden, or is a ground-level apartment with its own outdoor space."),
    GLAZED_BALCONY("glazed_balcony", "Glazed balcony", Group.APARTMENT,
        "A glazed balcony or sunroom."),
    DISHWASHER("dishwasher", "Dishwasher", Group.APARTMENT,
        "A dishwasher in the apartment."),
    WASHING_MACHINE("washing_machine", "Own washing machine", Group.APARTMENT,
        "A washing machine inside the apartment (not a shared laundry room)."),
    ACCESSIBLE("accessible", "Lift or step-free", Group.APARTMENT,
        "A lift in the building, or the home is described as accessible, step-free or with increased accessibility."),
    FURNISHED("furnished", "Furnished", Group.APARTMENT,
        "Furnished, fully or partly (for example a furnished corridor room)."),
    INTERNET_INCLUDED("internet_included", "Internet included", Group.APARTMENT,
        "Internet or broadband is included in the rent."),
    ELECTRICITY_INCLUDED("electricity_included", "Electricity included", Group.APARTMENT,
        "Electricity is included in the rent."),
    PARKING("parking", "Parking available", Group.APARTMENT,
        "A parking space, garage or carport is included or available to rent."),

    NEW_BUILD("new_build", "New build, 2010 or later", Group.BUILDING,
        "The building was built or completed in 2010 or later."),
    RENOVATED("renovated", "Renovated", Group.BUILDING,
        "The building or the apartments have been renovated or rebuilt (for example fully renovated, new bathrooms)."),
    OPEN_PLAN("open_plan", "Open plan", Group.BUILDING,
        "Open-plan layout or an open kitchen joined to the living room."),
    SMOKE_FREE("smoke_free", "Smoke-free", Group.BUILDING,
        "A smoke-free building or area."),
    COURTYARD("courtyard", "Shared courtyard or garden", Group.BUILDING,
        "A shared courtyard or shared garden for residents."),
    COMMON_ROOM("common_room", "Common or guest room", Group.BUILDING,
        "A common room, community room, shared lounge or guest room that residents can use."),

    NATURE("nature", "Close to nature", Group.AREA,
        "Close to nature, forest, parks or large green areas."),
    LAKE("lake", "Near a lake or beach", Group.AREA,
        "Near a lake, beach or swimming spot."),
    CHILD_FRIENDLY("child_friendly", "Child-friendly", Group.AREA,
        "A child-friendly area: playgrounds, preschools or schools nearby."),
    CENTRAL("central", "Central, shops nearby", Group.AREA,
        "Central, or within walking distance of shops and daily services."),
    PUBLIC_TRANSPORT("public_transport", "Good public transport", Group.AREA,
        "Good bus or train connections are mentioned."),
    NEAR_CAMPUS("near_campus", "Near the university", Group.AREA,
        "On or near the Linnaeus University campus."),
    SPORTS("sports", "Sports and trails nearby", Group.AREA,
        "Sports facilities, an outdoor gym, running or walking trails, or golf nearby."),
    VIEW("view", "Great view", Group.AREA,
        "A great or wide view is mentioned (for example from a high-rise).");

    public enum Group { APARTMENT, BUILDING, AREA }

    private final String key;
    private final String label;
    private final Group group;
    private final String definition;

    ListingCriterion(String key, String label, Group group, String definition) {
        this.key = key;
        this.label = label;
        this.group = group;
        this.definition = definition;
    }

    public String getKey() { return key; }

    public String getLabel() { return label; }

    public String getGroup() { return group.name().toLowerCase(); }

    @JsonIgnore
    public String getDefinition() { return definition; }

    public static ListingCriterion byKey(String key) {
        for (ListingCriterion c : values()) {
            if (c.key.equals(key)) return c;
        }
        return null;
    }
}
