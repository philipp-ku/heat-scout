package de.myheatplan.adapters.shared.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import de.myheatplan.usecases.shared.LookupLocation;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.io.ParseException;
import org.locationtech.jts.io.WKBReader;

/**
 * Maps the GeoJSON location of the request to the geometry-neutral lookup location (#72 criterion 6, decision 5):
 * only a {@code Point} with exactly two finite numbers in the WGS 84 ranges is accepted for now; anything else is
 * rejected with a message that does not contain the values (NFR-001, NFR-002).
 */
class LookupLocationMapperTest {

    private final LookupLocationMapper mapper = new LookupLocationMapper();

    @ParameterizedTest(name = "[{0}, {1}]")
    @CsvSource({"13.40123, 52.51234", "180.0, 90.0", "-180.0, -90.0", "9.99619, 53.55074"})
    void given_a_point_in_the_wgs84_ranges_when_mapping_then_the_wkb_decodes_to_the_same_coordinates(
            double longitude, double latitude) throws ParseException {
        LookupLocation location = mapper.toLookupLocation(new GeoJsonGeometry("Point", List.of(longitude, latitude)));

        Geometry decoded = new WKBReader().read(location.wkb());
        assertThat(decoded).isInstanceOf(Point.class);
        assertThat(decoded.getCoordinate().getX()).isEqualTo(longitude);
        assertThat(decoded.getCoordinate().getY()).isEqualTo(latitude);
    }

    static Stream<Arguments> invalidLocations() {
        return Stream.of(
                Arguments.of("no location", null),
                Arguments.of("Polygon", new GeoJsonGeometry("Polygon", List.of(13.40123, 52.51234))),
                Arguments.of("no type", new GeoJsonGeometry(null, List.of(13.40123, 52.51234))),
                Arguments.of("no coordinates", new GeoJsonGeometry("Point", null)),
                Arguments.of("one coordinate", new GeoJsonGeometry("Point", List.of(13.40123))),
                Arguments.of("three coordinates", new GeoJsonGeometry("Point", List.of(13.40123, 52.51234, 34.5))),
                Arguments.of("null coordinate", new GeoJsonGeometry("Point", Arrays.asList(13.40123, null))),
                Arguments.of("NaN longitude", new GeoJsonGeometry("Point", List.of(Double.NaN, 52.51234))),
                Arguments.of("NaN latitude", new GeoJsonGeometry("Point", List.of(13.40123, Double.NaN))),
                Arguments.of(
                        "infinite longitude",
                        new GeoJsonGeometry("Point", List.of(Double.POSITIVE_INFINITY, 52.51234))),
                Arguments.of("longitude 180.0001", new GeoJsonGeometry("Point", List.of(180.0001, 52.51234))),
                Arguments.of("longitude -180.0001", new GeoJsonGeometry("Point", List.of(-180.0001, 52.51234))),
                Arguments.of("latitude 90.0001", new GeoJsonGeometry("Point", List.of(13.40123, 90.0001))),
                Arguments.of("latitude -90.0001", new GeoJsonGeometry("Point", List.of(13.40123, -90.0001))));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidLocations")
    void given_an_invalid_location_when_mapping_then_it_is_rejected_without_the_values_in_the_message(
            String description, GeoJsonGeometry location) {
        assertThatExceptionOfType(InvalidLocationException.class)
                .isThrownBy(() -> mapper.toLookupLocation(location))
                .satisfies(exception ->
                        assertThat(exception.getMessage()).isNotBlank().doesNotContain(valuesOf(location)));
    }

    private static String[] valuesOf(GeoJsonGeometry location) {
        if (location == null || location.coordinates() == null) {
            return new String[] {"13.4012", "52.5123"};
        }
        return location.coordinates().stream()
                .filter(Objects::nonNull)
                .filter(value -> Double.isFinite(value))
                .map(String::valueOf)
                .toArray(String[]::new);
    }
}
