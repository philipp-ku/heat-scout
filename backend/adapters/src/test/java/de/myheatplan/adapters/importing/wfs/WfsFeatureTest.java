package de.myheatplan.adapters.importing.wfs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.MultiPolygon;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.geom.PrecisionModel;

class WfsFeatureTest {

    private static final String AREA_KEY = "BG11124";
    private static final Map<String, String> VALUES = Map.of(
            "empfehlung", "Wärmenetzausbau ab 2030",
            "betreiber_vorschlag", "Hamburger Energiewerke GmbH");

    @Test
    void given_key_values_and_geometry_when_created_then_all_are_kept() {
        MultiPolygon geometry = triangle();

        WfsFeature feature = new WfsFeature(AREA_KEY, VALUES, Optional.of(geometry));

        assertThat(feature.areaKey()).isEqualTo(AREA_KEY);
        assertThat(feature.values()).isEqualTo(VALUES);
        assertThat(feature.geometry()).containsSame(geometry);
    }

    @Test
    void given_a_point_geometry_when_created_then_it_is_kept() {
        Point point =
                new GeometryFactory(new PrecisionModel(), 25833).createPoint(new Coordinate(391993.918, 5819903.527));

        WfsFeature feature = new WfsFeature("0000144008", Map.of("strnam", "Rathausstraße"), Optional.of(point));

        assertThat(feature.geometry()).containsSame(point);
    }

    @Test
    void given_a_feature_without_geometry_when_created_then_the_geometry_is_empty() {
        WfsFeature feature = new WfsFeature(AREA_KEY, VALUES, Optional.empty());

        assertThat(feature.geometry()).isEmpty();
    }

    @Test
    void given_a_present_attribute_when_looking_up_its_value_then_it_is_returned() {
        WfsFeature feature = new WfsFeature(AREA_KEY, VALUES, Optional.empty());

        assertThat(feature.value("empfehlung")).contains("Wärmenetzausbau ab 2030");
    }

    @Test
    void given_an_absent_attribute_when_looking_up_its_value_then_it_is_empty() {
        WfsFeature feature = new WfsFeature(AREA_KEY, VALUES, Optional.empty());

        assertThat(feature.value("kommentar")).isEmpty();
    }

    @Test
    void given_a_null_area_key_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new WfsFeature(null, VALUES, Optional.empty()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\t"})
    void given_a_blank_area_key_when_created_then_it_fails(String blank) {
        assertThatIllegalArgumentException().isThrownBy(() -> new WfsFeature(blank, VALUES, Optional.empty()));
    }

    @Test
    void given_null_values_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new WfsFeature(AREA_KEY, null, Optional.empty()));
    }

    @Test
    void given_a_null_geometry_optional_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new WfsFeature(AREA_KEY, VALUES, null));
    }

    @Test
    void given_the_input_map_is_changed_after_creation_when_reading_values_then_the_change_is_not_visible() {
        Map<String, String> values = new HashMap<>(VALUES);
        WfsFeature feature = new WfsFeature(AREA_KEY, values, Optional.empty());

        values.put("kommentar", "added later");

        assertThat(feature.values()).isEqualTo(VALUES);
        assertThat(feature.value("kommentar")).isEmpty();
    }

    @Test
    void given_a_feature_when_modifying_its_values_then_it_fails() {
        WfsFeature feature = new WfsFeature(AREA_KEY, new HashMap<>(VALUES), Optional.empty());

        assertThatExceptionOfType(UnsupportedOperationException.class)
                .isThrownBy(() -> feature.values().put("kommentar", "added later"));
    }

    private static MultiPolygon triangle() {
        GeometryFactory factory = new GeometryFactory(new PrecisionModel(), 25832);
        Polygon polygon = factory.createPolygon(new Coordinate[] {
            new Coordinate(576287.766, 5944400.103),
            new Coordinate(576258.364, 5944395.617),
            new Coordinate(576251.872, 5944438.227),
            new Coordinate(576287.766, 5944400.103)
        });
        return factory.createMultiPolygon(new Polygon[] {polygon});
    }
}
