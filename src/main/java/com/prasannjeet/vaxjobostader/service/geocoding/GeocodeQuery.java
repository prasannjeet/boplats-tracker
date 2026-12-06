package com.prasannjeet.vaxjobostader.service.geocoding;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.prasannjeet.vaxjobostader.jpa.House;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Builds the address string we geocode for a house. Momentum's
 * {@code completeAdress} is preferred; some listings (mostly parking) have
 * only street, number and an area path such as "Norr, Växjö", so the query
 * is assembled from those parts instead.
 */
public final class GeocodeQuery {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private GeocodeQuery() {}

    public static Optional<String> forHouse(House house) {
        if (notBlank(house.getCompleteAddress())) {
            return Optional.of(house.getCompleteAddress().trim());
        }
        if (!notBlank(house.getStreet())) {
            return Optional.empty();
        }

        List<String> parts = new ArrayList<>();
        String street = house.getStreet().trim();
        parts.add(notBlank(house.getStreetNumber()) ? street + " " + house.getStreetNumber().trim() : street);
        if (isRealPostcode(house.getPostcode())) {
            parts.add(house.getPostcode().trim());
        }
        String town = notBlank(house.getCity()) ? house.getCity().trim() : townFromAreaPath(house.getAreaPathJson());
        if (town != null) {
            parts.add(town);
        }
        parts.add("Sverige");
        return Optional.of(String.join(", ", parts));
    }

    /** Last segment of the deepest area, e.g. "Norr, Växjö" -> "Växjö". */
    static String townFromAreaPath(String areaPathJson) {
        if (!notBlank(areaPathJson)) return null;
        try {
            JsonNode path = MAPPER.readTree(areaPathJson);
            if (!path.isArray() || path.isEmpty()) return null;
            String name = path.get(path.size() - 1).path("displayName").asText("");
            int comma = name.lastIndexOf(',');
            String town = (comma >= 0 ? name.substring(comma + 1) : name).trim();
            return town.isEmpty() ? null : town;
        } catch (Exception e) {
            return null;
        }
    }

    /** Momentum uses "00000" as a placeholder postcode. */
    private static boolean isRealPostcode(String postcode) {
        return notBlank(postcode) && !postcode.trim().chars().allMatch(c -> c == '0');
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }
}
