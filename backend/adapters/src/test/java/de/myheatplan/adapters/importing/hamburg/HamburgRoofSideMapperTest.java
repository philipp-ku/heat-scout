package de.myheatplan.adapters.importing.hamburg;

import static org.assertj.core.api.Assertions.assertThat;

import de.myheatplan.adapters.importing.hamburg.HamburgRoofSideMapper.RoofSideReading;
import de.myheatplan.adapters.importing.wfs.WfsFeature;
import de.myheatplan.domain.shared.buildingcheck.RoofSide;
import de.myheatplan.usecases.importing.SourceAnomaly;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Maps the attributes of a Hamburg roof side to a {@link RoofSide} (#192, US-308, DS-HH-06, ADR-0017): only suitable
 * sides count, the yield depends on the mounting frame, a flat side has no direction, and an unusable value is reported
 * and not guessed.
 */
class HamburgRoofSideMapperTest {

    private static final String BUILDING = "5001";
    private static final String SUITABILITY = "eignung";
    private static final String POWER = "power";
    private static final String SLOPE = "slope";
    private static final String DIRECTION = "aspect";
    private static final String FRAME = "aufstd";
    private static final String YIELD = "ertkwp_k";
    private static final String YIELD_WITH_FRAME = "ertkwp_ka";
    private static final RoofSide SOUTH_SIDE = new RoofSide(5.5, 900.0, 35.0, Optional.of(180.0));

    private final HamburgRoofSideMapper mapper = new HamburgRoofSideMapper();

    // --- classes, criterion 2 ---

    /** Only the number of the class counts; the texts of the classes 1 and 3 are invented. */
    @ParameterizedTest
    @ValueSource(strings = {"Eignung 1 (Text)", HamburgSolarPotentialWfsFixtures.CLASS_2, "Eignung 3 (Text)"})
    void given_a_suitable_class_when_mapped_then_power_yield_slope_and_direction_are_kept(String suitability) {
        assertSide(mapper.toRoofSide(sideWith(SUITABILITY, suitability)), SOUTH_SIDE);
    }

    @Test
    void given_values_with_decimals_when_mapped_then_they_are_kept_exactly() {
        RoofSideReading reading = mapper.toRoofSide(
                sideWith(Map.of(POWER, "10.91947368", YIELD, "893.25", SLOPE, "41.75", DIRECTION, "268.125")));

        assertSide(reading, new RoofSide(10.91947368, 893.25, 41.75, Optional.of(268.125)));
    }

    /** The other values are unusable as well, but nobody needs them. */
    @ParameterizedTest
    @ValueSource(
            strings = {
                "Eignung 0 (Text)",
                HamburgSolarPotentialWfsFixtures.CLASS_6,
                HamburgSolarPotentialWfsFixtures.CLASS_8
            })
    void given_a_class_that_is_not_suitable_when_mapped_then_there_is_neither_side_nor_anomaly(String suitability) {
        WfsFeature feature = new WfsFeature(BUILDING, Map.of(SUITABILITY, suitability, POWER, "?"), Optional.empty());

        RoofSideReading reading = mapper.toRoofSide(feature);

        assertThat(reading.side()).isEmpty();
        assertThat(reading.anomalies()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Eignung 4 (Text)", "Eignung 9 (Text)", "Eignung 12 (Text)", "Eignung", "2"})
    void given_an_unknown_class_when_mapped_then_only_the_class_is_reported(String suitability) {
        assertUnusable(mapper.toRoofSide(sideWith(SUITABILITY, suitability)), anomaly(SUITABILITY, suitability));
    }

    @Test
    void given_no_class_when_mapped_then_it_is_reported_as_missing() {
        assertUnusable(mapper.toRoofSide(sideWithout(SUITABILITY)), missing(SUITABILITY));
    }

    // --- mounting frame, criterion 3 ---

    @Test
    void given_a_recommended_mounting_frame_when_mapped_then_the_yield_with_a_frame_is_used() {
        RoofSideReading reading = mapper.toRoofSide(sideWith(FRAME, "1"));

        assertSide(reading, new RoofSide(5.5, 950.0, 35.0, Optional.of(180.0)));
    }

    /** The yield that does not apply is not read. */
    @ParameterizedTest(name = "frame {0}: {1} is unusable, the yield is {2}")
    @CsvSource({"0, ertkwp_ka, 900.0", "1, ertkwp_k, 950.0"})
    void given_an_unusable_or_missing_yield_that_does_not_apply_when_mapped_then_it_is_ignored(
            String frame, String unusedYield, double expectedYield) {
        RoofSide expected = new RoofSide(5.5, expectedYield, 35.0, Optional.of(180.0));
        WfsFeature unusable = sideWith(Map.of(FRAME, frame, unusedYield, "?"));
        WfsFeature missing = without(unusable, unusedYield);

        assertSide(mapper.toRoofSide(unusable), expected);
        assertSide(mapper.toRoofSide(missing), expected);
    }

    // --- flat sides, criterion 4 ---

    @ParameterizedTest
    @ValueSource(strings = {"0.0", "9.99"})
    void given_a_slope_below_10_degrees_when_mapped_then_the_side_is_flat_and_has_no_direction(String slope) {
        RoofSide flat = new RoofSide(5.5, 900.0, Double.parseDouble(slope), Optional.empty());

        assertSide(mapper.toRoofSide(sideWith(SLOPE, slope)), flat);
    }

    @Test
    void given_a_flat_side_with_an_unusable_or_missing_direction_when_mapped_then_the_direction_is_ignored() {
        RoofSide flat = new RoofSide(5.5, 900.0, 2.0, Optional.empty());

        assertSide(mapper.toRoofSide(sideWith(Map.of(SLOPE, "2.0", DIRECTION, "?"))), flat);
        assertSide(mapper.toRoofSide(without(sideWith(SLOPE, "2.0"), DIRECTION)), flat);
    }

    @ParameterizedTest
    @ValueSource(strings = {"10.0", "90.0"})
    void given_a_slope_from_10_to_90_degrees_when_mapped_then_the_side_has_its_direction(String slope) {
        RoofSide pitched = new RoofSide(5.5, 900.0, Double.parseDouble(slope), Optional.of(180.0));

        assertSide(mapper.toRoofSide(sideWith(SLOPE, slope)), pitched);
    }

    // --- direction ---

    @ParameterizedTest(name = "{0} is stored as {1}")
    @CsvSource({"0.0, 0.0", "359.99, 359.99", "360, 0.0", "360.0, 0.0"})
    void given_a_direction_of_the_circle_when_mapped_then_it_is_kept_and_360_becomes_0(
            String delivered, double expected) {
        RoofSide side = new RoofSide(5.5, 900.0, 35.0, Optional.of(expected));

        assertSide(mapper.toRoofSide(sideWith(DIRECTION, delivered)), side);
    }

    // --- unusable values, criterion 5 ---

    @ParameterizedTest(name = "{0} = {1}")
    @CsvSource({
        "power, 0.0",
        "power, -5.5",
        "power, '5,5'",
        "power, NaN",
        "power, Infinity",
        "slope, -0.1",
        "slope, 90.1",
        "slope, steep",
        "slope, NaN",
        "aspect, -0.1",
        "aspect, 360.1",
        "aspect, south",
        "aspect, NaN",
        "aufstd, 2",
        "aufstd, -1",
        "aufstd, true",
        "ertkwp_k, 0.0",
        "ertkwp_k, -900.0",
        "ertkwp_k, '900,0'",
        "ertkwp_k, Infinity"
    })
    void given_a_malformed_or_implausible_value_when_mapped_then_there_is_no_side_and_the_value_is_reported(
            String attribute, String value) {
        assertUnusable(mapper.toRoofSide(sideWith(attribute, value)), anomaly(attribute, value));
    }

    @ParameterizedTest
    @ValueSource(strings = {POWER, SLOPE, DIRECTION, FRAME, YIELD})
    void given_a_missing_value_when_mapped_then_there_is_no_side_and_it_is_reported(String attribute) {
        assertUnusable(mapper.toRoofSide(sideWithout(attribute)), missing(attribute));
    }

    @Test
    void given_a_mounting_frame_and_no_usable_yield_for_it_when_mapped_then_this_yield_is_reported() {
        WfsFeature framed = sideWith(Map.of(FRAME, "1", YIELD_WITH_FRAME, "0.0"));

        assertUnusable(mapper.toRoofSide(framed), anomaly(YIELD_WITH_FRAME, "0.0"));
        assertUnusable(mapper.toRoofSide(without(framed, YIELD_WITH_FRAME)), missing(YIELD_WITH_FRAME));
    }

    @Test
    void given_several_unusable_values_when_mapped_then_each_is_reported_in_a_fixed_order() {
        assertUnusable(
                mapper.toRoofSide(sideWith(Map.of(YIELD, "0.0", DIRECTION, "400.0", POWER, "0.0"))),
                anomaly(POWER, "0.0"),
                anomaly(DIRECTION, "400.0"),
                anomaly(YIELD, "0.0"));
        assertUnusable(
                mapper.toRoofSide(sideWith(Map.of(FRAME, "2", SLOPE, "91.0", POWER, "0.0"))),
                anomaly(POWER, "0.0"),
                anomaly(SLOPE, "91.0"),
                anomaly(FRAME, "2"));
        assertUnusable(
                mapper.toRoofSide(sideWith(Map.of(FRAME, "2", DIRECTION, "400.0"))),
                anomaly(DIRECTION, "400.0"),
                anomaly(FRAME, "2"));
    }

    // --- helpers ---

    private static void assertSide(RoofSideReading reading, RoofSide expected) {
        assertThat(reading.side()).contains(expected);
        assertThat(reading.anomalies()).isEmpty();
    }

    private static void assertUnusable(RoofSideReading reading, SourceAnomaly... expected) {
        assertThat(reading.side()).isEmpty();
        assertThat(reading.anomalies()).containsExactly(expected);
    }

    private static SourceAnomaly anomaly(String attribute, String value) {
        return new SourceAnomaly(BUILDING, attribute, value);
    }

    private static SourceAnomaly missing(String attribute) {
        return anomaly(attribute, SourceAnomaly.MISSING);
    }

    private static WfsFeature sideWith(String attribute, String value) {
        return sideWith(Map.of(attribute, value));
    }

    /** The {@link #SOUTH_SIDE} without a mounting frame, with the given values instead of its own. */
    private static WfsFeature sideWith(Map<String, String> changedValues) {
        Map<String, String> values = new HashMap<>(Map.of(
                SUITABILITY, HamburgSolarPotentialWfsFixtures.CLASS_2,
                POWER, "5.5",
                SLOPE, "35.0",
                DIRECTION, "180.0",
                FRAME, "0",
                YIELD, "900.0",
                YIELD_WITH_FRAME, "950.0"));
        values.putAll(changedValues);
        return new WfsFeature(BUILDING, values, Optional.empty());
    }

    private static WfsFeature sideWithout(String attribute) {
        return without(sideWith(Map.of()), attribute);
    }

    private static WfsFeature without(WfsFeature side, String attribute) {
        Map<String, String> values = new HashMap<>(side.values());
        values.remove(attribute);
        return new WfsFeature(side.areaKey(), values, side.geometry());
    }
}
