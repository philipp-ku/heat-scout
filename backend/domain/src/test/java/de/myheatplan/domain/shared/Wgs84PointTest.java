package de.myheatplan.domain.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Point in WGS 84 (EPSG:4326, ADR-0005) in GeoJSON order, the location of a found address (#71): longitude in
 * [-180, 180], latitude in [-90, 90], both finite. No such type existed before #71; the lookup works on WKB.
 */
class Wgs84PointTest {

    @Test
    void given_a_point_in_Hamburg_when_created_then_longitude_and_latitude_are_kept() {
        Wgs84Point point = new Wgs84Point(9.99302, 53.55073);

        assertThat(point.longitude()).isEqualTo(9.99302);
        assertThat(point.latitude()).isEqualTo(53.55073);
    }

    @ParameterizedTest(name = "({0}, {1})")
    @CsvSource({"-180, -90", "180, 90", "-180, 90", "180, -90", "0, 0"})
    void given_boundary_values_of_the_ranges_when_created_then_they_are_accepted(double longitude, double latitude) {
        Wgs84Point point = new Wgs84Point(longitude, latitude);

        assertThat(point.longitude()).isEqualTo(longitude);
        assertThat(point.latitude()).isEqualTo(latitude);
    }

    @ParameterizedTest(name = "longitude {0}")
    @CsvSource({"180.0001", "-180.0001", "NaN", "Infinity", "-Infinity"})
    void given_a_longitude_outside_the_range_or_not_finite_when_created_then_it_is_rejected(double longitude) {
        assertThatIllegalArgumentException().isThrownBy(() -> new Wgs84Point(longitude, 52.5));
    }

    @ParameterizedTest(name = "latitude {0}")
    @CsvSource({"90.0001", "-90.0001", "NaN", "Infinity", "-Infinity"})
    void given_a_latitude_outside_the_range_or_not_finite_when_created_then_it_is_rejected(double latitude) {
        assertThatIllegalArgumentException().isThrownBy(() -> new Wgs84Point(13.4, latitude));
    }

    @Test
    void given_an_invalid_point_when_rejected_then_the_message_does_not_contain_the_values() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new Wgs84Point(13.47891, 92.43217))
                .satisfies(exception -> assertThat(exception.getMessage()).doesNotContain("13.4789", "92.4321"));
    }
}
