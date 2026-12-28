package de.myheatplan.adapters.shared.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * GeoJSON geometry of the lookup request (#72, NFR-001, NFR-002): Spring logs request bodies at DEBUG through
 * {@code toString}, so it must not show the coordinates.
 */
class GeoJsonGeometryTest {

    @Test
    void given_a_point_when_converted_to_a_string_then_the_coordinates_are_redacted() {
        GeoJsonGeometry geometry = new GeoJsonGeometry("Point", List.of(13.40123, 52.51234));

        assertThat(geometry.toString()).doesNotContain("13.4012", "52.5123", "40123", "51234");
    }

    @Test
    void given_a_point_when_reading_its_values_then_type_and_coordinates_are_kept() {
        GeoJsonGeometry geometry = new GeoJsonGeometry("Point", List.of(13.40123, 52.51234));

        assertThat(geometry.type()).isEqualTo("Point");
        assertThat(geometry.coordinates()).containsExactly(13.40123, 52.51234);
    }
}
