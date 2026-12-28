package de.myheatplan.adapters.search.web;

import static org.assertj.core.api.Assertions.assertThat;

import de.myheatplan.adapters.shared.web.GeoJsonGeometry;
import de.myheatplan.domain.shared.Wgs84Point;
import de.myheatplan.domain.shared.address.Address;
import de.myheatplan.domain.shared.heatsupply.City;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * Maps an address and its location to the DTO that the address search and the nearest address share (#123 criterion
 * 1): formatted text, address parts and a GeoJSON {@code Point} with the longitude first.
 */
class FoundAddressMapperTest {

    private final FoundAddressMapper mapper = new FoundAddressMapper();

    @Test
    void given_a_Berlin_address_with_suffix_when_mapping_then_all_parts_the_formatted_text_and_the_point_are_set() {
        Address address = new Address(
                City.BERLIN, "0000000002", "Werderstraße", 20, Optional.of("A"), "13587", "Hakenfelde", "Spandau");

        assertThat(mapper.toFoundAddress(address, new Wgs84Point(13.21712, 52.55317)))
                .isEqualTo(new FoundAddressResponse(
                        "Werderstraße 20A, 13587 Berlin",
                        "Werderstraße",
                        20,
                        "A",
                        "13587",
                        "Hakenfelde",
                        City.BERLIN,
                        new GeoJsonGeometry("Point", List.of(13.21712, 52.55317))));
    }

    @Test
    void given_a_Hamburg_address_without_suffix_when_mapping_then_the_suffix_is_null() {
        Address address = new Address(
                City.HAMBURG,
                "02;1;01;102;0102;R0530;1",
                "Rathausmarkt",
                1,
                Optional.empty(),
                "20095",
                "Hamburg-Altstadt",
                "Hamburg-Mitte");

        assertThat(mapper.toFoundAddress(address, new Wgs84Point(9.99302, 53.55073)))
                .isEqualTo(new FoundAddressResponse(
                        "Rathausmarkt 1, 20095 Hamburg",
                        "Rathausmarkt",
                        1,
                        null,
                        "20095",
                        "Hamburg-Altstadt",
                        City.HAMBURG,
                        new GeoJsonGeometry("Point", List.of(9.99302, 53.55073))));
    }
}
