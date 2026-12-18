package de.heatscout.adapters.importing.berlin;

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
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.geom.PrecisionModel;

class BerlinWfsFeatureTest {

    private static final String AREA_KEY = "0100990071000000";
    private static final Map<String, String> VALUES = Map.of(
            "wvg_2025", "Prüfgebiet - hohe Wärmenetzeignung",
            "wvg_2035", "Wärmenetzgebiet - Erschließungsperspektive zwischen 2030 und 2035");

    @Test
    void given_key_values_and_geometry_when_created_then_all_are_kept() {
        MultiPolygon geometry = triangle();

        BerlinWfsFeature feature = new BerlinWfsFeature(AREA_KEY, VALUES, Optional.of(geometry));

        assertThat(feature.areaKey()).isEqualTo(AREA_KEY);
        assertThat(feature.values()).isEqualTo(VALUES);
        assertThat(feature.geometry()).containsSame(geometry);
    }

    @Test
    void given_a_feature_without_geometry_when_created_then_the_geometry_is_empty() {
        BerlinWfsFeature feature = new BerlinWfsFeature(AREA_KEY, VALUES, Optional.empty());

        assertThat(feature.geometry()).isEmpty();
    }

    @Test
    void given_a_present_attribute_when_looking_up_its_value_then_it_is_returned() {
        BerlinWfsFeature feature = new BerlinWfsFeature(AREA_KEY, VALUES, Optional.empty());

        assertThat(feature.value("wvg_2025")).contains("Prüfgebiet - hohe Wärmenetzeignung");
    }

    @Test
    void given_an_absent_attribute_when_looking_up_its_value_then_it_is_empty() {
        BerlinWfsFeature feature = new BerlinWfsFeature(AREA_KEY, VALUES, Optional.empty());

        assertThat(feature.value("wvg_2045")).isEmpty();
    }

    @Test
    void given_a_null_area_key_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new BerlinWfsFeature(null, VALUES, Optional.empty()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\t"})
    void given_a_blank_area_key_when_created_then_it_fails(String blank) {
        assertThatIllegalArgumentException().isThrownBy(() -> new BerlinWfsFeature(blank, VALUES, Optional.empty()));
    }

    @Test
    void given_null_values_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new BerlinWfsFeature(AREA_KEY, null, Optional.empty()));
    }

    @Test
    void given_a_null_geometry_optional_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new BerlinWfsFeature(AREA_KEY, VALUES, null));
    }

    @Test
    void given_the_input_map_is_changed_after_creation_when_reading_values_then_the_change_is_not_visible() {
        Map<String, String> values = new HashMap<>(VALUES);
        BerlinWfsFeature feature = new BerlinWfsFeature(AREA_KEY, values, Optional.empty());

        values.put("wvg_2045", "Gebiet der dezentralen Versorgung");

        assertThat(feature.values()).isEqualTo(VALUES);
        assertThat(feature.value("wvg_2045")).isEmpty();
    }

    @Test
    void given_a_feature_when_modifying_its_values_then_it_fails() {
        BerlinWfsFeature feature = new BerlinWfsFeature(AREA_KEY, new HashMap<>(VALUES), Optional.empty());

        assertThatExceptionOfType(UnsupportedOperationException.class)
                .isThrownBy(() -> feature.values().put("wvg_2045", "Gebiet der dezentralen Versorgung"));
    }

    private static MultiPolygon triangle() {
        GeometryFactory factory = new GeometryFactory(new PrecisionModel(), 25833);
        Polygon polygon = factory.createPolygon(new Coordinate[] {
            new Coordinate(390000, 5821000),
            new Coordinate(390100, 5821000),
            new Coordinate(390100, 5821100),
            new Coordinate(390000, 5821000)
        });
        return factory.createMultiPolygon(new Polygon[] {polygon});
    }
}
