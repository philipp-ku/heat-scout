package de.myheatplan.adapters.search.web;

import static org.assertj.core.api.Assertions.assertThat;

import de.myheatplan.adapters.shared.web.GeoJsonGeometry;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Body of the nearest address request (#123 criterion 6, NFR-001, NFR-002): Spring logs request bodies at DEBUG
 * through {@code toString}, so it must not show the coordinates.
 */
class NearestAddressRequestTest {

    private static final GeoJsonGeometry LOCATION = new GeoJsonGeometry("Point", List.of(13.47891, 52.43217));

    @Test
    void given_a_location_when_converted_to_a_string_then_the_coordinates_are_redacted() {
        assertThat(new NearestAddressRequest(LOCATION).toString()).doesNotContain("13.4789", "52.4321");
    }

    @Test
    void given_a_location_when_reading_it_then_it_is_kept() {
        assertThat(new NearestAddressRequest(LOCATION).location()).isEqualTo(LOCATION);
    }
}
