package de.myheatplan.adapters.importing.wfs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import de.myheatplan.usecases.importing.SourceAnomaly;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.PrecisionModel;

/**
 * Unit test of the address checks shared by the Berlin and Hamburg address sources (#70 design, extracted from
 * {@code BerlinAddressSource}): a missing required attribute or geometry is reported as {@link
 * SourceAnomaly#MISSING}, a house number that is not a positive number and a postcode without five digits as {@link
 * SourceAnomaly#INVALID}; an anomaly never contains the raw value (NFR-001).
 */
class WfsAddressChecksTest {

    private static final String KEY = "02;1;01;102;0102;R0530;1";
    private static final String STREET = "strassenname";
    private static final String HOUSE_NUMBER = "hausnummer";
    private static final String POSTCODE = "postleitzahl";
    private static final String DISTRICT = "ortsteilname";
    private static final String GEOMETRY_FIELD = "position";
    private static final List<String> REQUIRED = List.of(STREET, HOUSE_NUMBER, POSTCODE, DISTRICT);
    private static final Geometry POINT =
            new GeometryFactory(new PrecisionModel(), 25832).createPoint(new Coordinate(565764.174, 5933975.071));

    private final WfsAddressChecks checks = new WfsAddressChecks(REQUIRED, HOUSE_NUMBER, POSTCODE, GEOMETRY_FIELD);

    @Test
    void given_all_required_values_and_the_geometry_when_checked_then_there_is_no_anomaly() {
        assertThat(checks.anomaliesOf(feature(validValues(), true))).isEmpty();
    }

    @Test
    void given_an_unchecked_attribute_with_any_value_when_checked_then_there_is_no_anomaly() {
        Map<String, String> values = validValues();
        values.put("hausnummernzusatz", "a bahnhof");

        assertThat(checks.anomaliesOf(feature(values, true))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {STREET, HOUSE_NUMBER, POSTCODE, DISTRICT})
    void given_a_required_attribute_is_absent_when_checked_then_it_is_reported_as_missing(String attribute) {
        Map<String, String> values = validValues();
        values.remove(attribute);

        assertThat(checks.anomaliesOf(feature(values, true)))
                .containsExactly(new SourceAnomaly(KEY, attribute, SourceAnomaly.MISSING));
    }

    @Test
    void given_the_geometry_is_absent_when_checked_then_the_geometry_field_is_reported_as_missing() {
        assertThat(checks.anomaliesOf(feature(validValues(), false)))
                .containsExactly(new SourceAnomaly(KEY, GEOMETRY_FIELD, SourceAnomaly.MISSING));
    }

    @Test
    void given_two_required_attributes_and_the_geometry_are_absent_when_checked_then_all_three_are_missing() {
        Map<String, String> values = validValues();
        values.remove(STREET);
        values.remove(DISTRICT);

        assertThat(checks.anomaliesOf(feature(values, false)))
                .containsExactlyInAnyOrder(
                        new SourceAnomaly(KEY, STREET, SourceAnomaly.MISSING),
                        new SourceAnomaly(KEY, DISTRICT, SourceAnomaly.MISSING),
                        new SourceAnomaly(KEY, GEOMETRY_FIELD, SourceAnomaly.MISSING));
    }

    @Test
    void given_a_missing_value_and_an_invalid_postcode_when_checked_then_only_the_missing_value_is_reported() {
        Map<String, String> values = validValues();
        values.remove(STREET);
        values.put(POSTCODE, "2009");

        assertThat(checks.anomaliesOf(feature(values, true)))
                .containsExactly(new SourceAnomaly(KEY, STREET, SourceAnomaly.MISSING));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "12a", "9999999999"})
    void given_a_house_number_that_is_not_a_positive_number_when_checked_then_it_is_reported_as_invalid(
            String houseNumber) {
        Map<String, String> values = validValues();
        values.put(HOUSE_NUMBER, houseNumber);

        assertThat(checks.anomaliesOf(feature(values, true)))
                .containsExactly(new SourceAnomaly(KEY, HOUSE_NUMBER, SourceAnomaly.INVALID));
    }

    @ParameterizedTest
    @ValueSource(strings = {"1", "664", "999999999"})
    void given_a_positive_house_number_when_checked_then_there_is_no_anomaly(String houseNumber) {
        Map<String, String> values = validValues();
        values.put(HOUSE_NUMBER, houseNumber);

        assertThat(checks.anomaliesOf(feature(values, true))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"2235", "223590", "2235a"})
    void given_a_postcode_without_five_digits_when_checked_then_it_is_reported_as_invalid(String postcode) {
        Map<String, String> values = validValues();
        values.put(POSTCODE, postcode);

        assertThat(checks.anomaliesOf(feature(values, true)))
                .containsExactly(new SourceAnomaly(KEY, POSTCODE, SourceAnomaly.INVALID));
    }

    @Test
    void given_an_invalid_house_number_and_postcode_when_checked_then_both_are_reported_as_invalid() {
        Map<String, String> values = validValues();
        values.put(HOUSE_NUMBER, "12a");
        values.put(POSTCODE, "2235");

        assertThat(checks.anomaliesOf(feature(values, true)))
                .containsExactlyInAnyOrder(
                        new SourceAnomaly(KEY, HOUSE_NUMBER, SourceAnomaly.INVALID),
                        new SourceAnomaly(KEY, POSTCODE, SourceAnomaly.INVALID));
    }

    @Test
    void given_invalid_values_when_reported_then_no_anomaly_contains_a_raw_value_or_the_street() {
        Map<String, String> values = validValues();
        values.put(HOUSE_NUMBER, "12a");
        values.put(POSTCODE, "2235a");

        List<SourceAnomaly> anomalies = checks.anomaliesOf(feature(values, true));

        assertThat(anomalies)
                .hasSize(2)
                .allSatisfy(anomaly -> assertThat(anomaly.toString())
                        .doesNotContain("12a")
                        .doesNotContain("2235a")
                        .doesNotContain("Rathausmarkt")
                        .doesNotContain("Hamburg-Altstadt"));
    }

    // --- constructor ---

    @Test
    void given_required_attributes_without_the_house_number_attribute_when_created_then_it_fails() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new WfsAddressChecks(
                        List.of(STREET, POSTCODE, DISTRICT), HOUSE_NUMBER, POSTCODE, GEOMETRY_FIELD));
    }

    @Test
    void given_required_attributes_without_the_postcode_attribute_when_created_then_it_fails() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new WfsAddressChecks(
                        List.of(STREET, HOUSE_NUMBER, DISTRICT), HOUSE_NUMBER, POSTCODE, GEOMETRY_FIELD));
    }

    @Test
    void given_null_arguments_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new WfsAddressChecks(null, HOUSE_NUMBER, POSTCODE, GEOMETRY_FIELD));
        assertThatNullPointerException()
                .isThrownBy(() -> new WfsAddressChecks(REQUIRED, null, POSTCODE, GEOMETRY_FIELD));
        assertThatNullPointerException()
                .isThrownBy(() -> new WfsAddressChecks(REQUIRED, HOUSE_NUMBER, null, GEOMETRY_FIELD));
        assertThatNullPointerException().isThrownBy(() -> new WfsAddressChecks(REQUIRED, HOUSE_NUMBER, POSTCODE, null));
    }

    // --- helpers ---

    private static Map<String, String> validValues() {
        Map<String, String> values = new HashMap<>();
        values.put(STREET, "Rathausmarkt");
        values.put(HOUSE_NUMBER, "1");
        values.put(POSTCODE, "20095");
        values.put(DISTRICT, "Hamburg-Altstadt,OT 0102");
        return values;
    }

    private static WfsFeature feature(Map<String, String> values, boolean withGeometry) {
        return new WfsFeature(KEY, values, withGeometry ? Optional.of(POINT) : Optional.empty());
    }
}
