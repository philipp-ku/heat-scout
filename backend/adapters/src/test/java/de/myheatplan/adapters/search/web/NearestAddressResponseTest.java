package de.myheatplan.adapters.search.web;

import static org.assertj.core.api.Assertions.assertThat;

import de.myheatplan.adapters.shared.web.GeoJsonGeometry;
import de.myheatplan.domain.shared.heatsupply.City;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Response of the nearest address (#123 criterion 6, NFR-001, NFR-002): Spring logs response bodies at DEBUG through
 * {@code toString}, so it must show neither the address nor its location.
 */
class NearestAddressResponseTest {

    @Test
    void given_a_found_address_when_converted_to_a_string_then_address_and_location_are_redacted() {
        NearestAddressResponse response = new NearestAddressResponse(
                NearestAddressResultKind.FOUND,
                new FoundAddressResponse(
                        "Quendelstieg 173K, 12355 Berlin",
                        "Quendelstieg",
                        173,
                        "K",
                        "12355",
                        "Rudow",
                        City.BERLIN,
                        new GeoJsonGeometry("Point", List.of(13.47891, 52.43217))));

        assertThat(response.toString())
                .doesNotContainIgnoringCase("quendel")
                .doesNotContainIgnoringCase("rudow")
                .doesNotContain("173", "12355", "13.4789", "52.4321");
    }
}
