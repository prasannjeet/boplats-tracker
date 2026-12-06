package com.prasannjeet.vaxjobostader.service.geocoding;

import com.prasannjeet.vaxjobostader.jpa.House;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class GeocodeQueryTest {

    @Test
    void prefersCompleteAddress() {
        House h = new House();
        h.setCompleteAddress(" Ljungsåkravägen 33, 35594, Vederslöv, Sverige ");
        h.setStreet("ignored");

        assertThat(GeocodeQuery.forHouse(h)).contains("Ljungsåkravägen 33, 35594, Vederslöv, Sverige");
    }

    @Test
    void buildsFromPartsWithTownFromAreaPathWhenCityMissing() {
        House h = new House();
        h.setStreet("Framnäsvägen");
        h.setStreetNumber("21");
        h.setPostcode("00000");
        h.setAreaPathJson("[{\"id\":\"x\",\"displayName\":\"Norr, Växjö\"}]");

        assertThat(GeocodeQuery.forHouse(h)).contains("Framnäsvägen 21, Växjö, Sverige");
    }

    @Test
    void usesCityAndRealPostcodeWhenPresent() {
        House h = new House();
        h.setStreet("Anna Trolles Väg ");
        h.setStreetNumber("3");
        h.setPostcode("35239");
        h.setCity("Växjö");

        assertThat(GeocodeQuery.forHouse(h)).contains("Anna Trolles Väg 3, 35239, Växjö, Sverige");
    }

    @Test
    void emptyWhenNoAddressAtAll() {
        assertThat(GeocodeQuery.forHouse(new House())).isEmpty();
    }

    @Test
    void townFromAreaPath_handlesSingleNameAndGarbage() {
        assertThat(GeocodeQuery.townFromAreaPath("[{\"displayName\":\"Åryd\"}]")).isEqualTo("Åryd");
        assertThat(GeocodeQuery.townFromAreaPath("not json")).isNull();
        assertThat(GeocodeQuery.townFromAreaPath("[]")).isNull();
    }
}
