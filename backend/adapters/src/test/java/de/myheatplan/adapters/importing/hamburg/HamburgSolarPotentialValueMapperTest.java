package de.myheatplan.adapters.importing.hamburg;

import static org.assertj.core.api.Assertions.assertThat;

import de.myheatplan.adapters.importing.wfs.BuildingCheckLayerCollector.FactReading;
import de.myheatplan.adapters.importing.wfs.WfsFeature;
import de.myheatplan.domain.shared.buildingcheck.SolarCapacity;
import de.myheatplan.domain.shared.buildingcheck.SolarNote;
import de.myheatplan.domain.shared.buildingcheck.SolarPotential;
import de.myheatplan.usecases.importing.SourceAnomaly;
import java.net.URI;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Maps the attributes of a Hamburg building to a solar potential (#159, US-306, DS-HH-06, R-041): the class decides
 * whether there is a value, an area that contradicts the power is left out with a note, and unusable values are
 * reported and not guessed. The data have no monument flag.
 */
class HamburgSolarPotentialValueMapperTest {

    private static final String BUILDING = "5001";
    private static final String SUITABILITY = "eignung";
    private static final String POWER = "power";
    private static final String AREA = "pvarea";
    private static final String LINK = "calcurl_pv";

    private static final String GOOD_LINK = HamburgSolarPotentialWfsFixtures.linkOf(BUILDING);
    private static final Optional<URI> GOOD_URI = Optional.of(URI.create(GOOD_LINK));
    private static final SolarCapacity CAPACITY = new SolarCapacity(12.5, Optional.of(80.0));
    private static final SolarCapacity CAPACITY_WITHOUT_AREA = new SolarCapacity(12.5, Optional.empty());

    private final HamburgSolarPotentialValueMapper mapper = new HamburgSolarPotentialValueMapper();

    // --- classes 1 to 3: suitable, criterion 2 ---

    /** Only the number of the class counts; the texts of the classes 1 and 3 are invented. */
    @ParameterizedTest
    @ValueSource(strings = {"Eignung 1 (Text)", HamburgSolarPotentialWfsFixtures.CLASS_2, "Eignung 3 (Text)"})
    void given_a_suitable_class_when_mapped_then_power_area_and_link_are_kept_without_monument_and_note(
            String suitability) {
        FactReading reading = mapper.toSolarPotential(buildingWith(SUITABILITY, suitability));

        assertThat(reading.fact()).isEqualTo(suitable(CAPACITY, GOOD_URI, Optional.empty()));
        assertThat(reading.anomalies()).isEmpty();
    }

    @Test
    void given_a_power_with_8_decimals_when_mapped_then_it_is_kept_exactly() {
        FactReading reading = mapper.toSolarPotential(buildingWith(POWER, "10.91947368"));

        assertThat(potential(reading).capacity()).contains(new SolarCapacity(10.91947368, Optional.of(80.0)));
        assertThat(reading.anomalies()).isEmpty();
    }

    @ParameterizedTest(name = "class {0}")
    @ValueSource(ints = {1, 2, 3})
    void given_a_suitable_class_with_a_power_of_0_when_mapped_then_there_is_no_capacity_and_the_power_is_reported(
            int suitabilityClass) {
        FactReading reading =
                mapper.toSolarPotential(buildingWith(Map.of(SUITABILITY, classText(suitabilityClass), POWER, "0.0")));

        assertThat(potential(reading).capacity()).isEmpty();
        assertThat(potential(reading).note()).isEmpty();
        assertThat(reading.anomalies()).containsExactly(anomaly(POWER, "0.0"));
    }

    // --- class 6: no suitable roof area, criterion 3 ---

    @ParameterizedTest(name = "area {0}")
    @ValueSource(strings = {"0.0", "9.5"})
    void given_class_6_when_mapped_then_it_is_a_power_of_0_with_the_delivered_area_and_no_anomaly(String area) {
        FactReading reading = mapper.toSolarPotential(classSix(area));

        SolarCapacity noSuitableRoof = new SolarCapacity(0.0, Optional.of(Double.valueOf(area)));
        assertThat(reading.fact()).isEqualTo(suitable(noSuitableRoof, Optional.empty(), Optional.empty()));
        assertThat(reading.fact().hasValue()).isTrue();
        assertThat(reading.anomalies()).isEmpty();
    }

    @Test
    void given_class_6_with_a_power_above_0_when_mapped_then_there_is_no_capacity_and_the_power_is_reported() {
        FactReading reading = mapper.toSolarPotential(
                buildingWith(Map.of(SUITABILITY, HamburgSolarPotentialWfsFixtures.CLASS_6, POWER, "12.5")));

        assertThat(potential(reading).capacity()).isEmpty();
        assertThat(potential(reading).note()).isEmpty();
        assertThat(reading.anomalies()).containsExactly(anomaly(POWER, "12.5"));
    }

    @Test
    void given_class_6_with_a_malformed_area_when_mapped_then_only_the_area_is_missing_and_reported() {
        FactReading reading = mapper.toSolarPotential(classSix("-1.0"));

        assertThat(reading.fact())
                .isEqualTo(suitable(new SolarCapacity(0.0, Optional.empty()), Optional.empty(), Optional.empty()));
        assertThat(reading.anomalies()).containsExactly(anomaly(AREA, "-1.0"));
    }

    // --- classes 0 and 8: no value and no anomaly, criterion 4 ---

    @ParameterizedTest
    @ValueSource(strings = {"Eignung 0 (Datenqualität unzureichend)", HamburgSolarPotentialWfsFixtures.CLASS_8})
    void given_class_0_or_8_when_mapped_then_nothing_is_given_and_nothing_is_reported(String suitability) {
        FactReading asDelivered =
                mapper.toSolarPotential(feature(Map.of(SUITABILITY, suitability, POWER, "0.0", AREA, "0.0")));
        FactReading withLink = mapper.toSolarPotential(
                feature(Map.of(SUITABILITY, suitability, POWER, "0.0", AREA, "0.0", LINK, GOOD_LINK)));

        assertThat(asDelivered.fact()).isEqualTo(withoutValues());
        assertThat(asDelivered.fact().hasValue()).isFalse();
        assertThat(asDelivered.anomalies()).isEmpty();
        assertThat(withLink.fact()).isEqualTo(withoutValues());
        assertThat(withLink.anomalies()).isEmpty();
    }

    // --- unknown class, criterion 6 ---

    @ParameterizedTest(name = "\"{0}\"")
    @ValueSource(
            strings = {
                "Eignung 4 (geeignet)",
                "Eignung 5 (geeignet)",
                "Eignung 7 (geeignet)",
                "Eignung 9 (geeignet)",
                "Eignung 10 (geeignet)",
                "Eignung 22 (geeignet)",
                "Eignung -2 (geeignet)",
                "Eignung (geeignet)",
                "geeignet",
                "2"
            })
    void given_an_unknown_class_when_mapped_then_there_is_no_capacity_and_the_class_is_reported(String unknown) {
        FactReading reading = mapper.toSolarPotential(buildingWith(SUITABILITY, unknown));

        assertThat(potential(reading).capacity()).isEmpty();
        assertThat(potential(reading).note()).isEmpty();
        assertThat(reading.anomalies()).containsExactly(anomaly(SUITABILITY, unknown));
    }

    @Test
    void given_a_missing_class_when_mapped_then_there_is_no_capacity_and_the_class_is_reported_as_missing() {
        FactReading reading = mapper.toSolarPotential(buildingWithout(SUITABILITY));

        assertThat(potential(reading).capacity()).isEmpty();
        assertThat(potential(reading).note()).isEmpty();
        assertThat(reading.anomalies()).containsExactly(anomaly(SUITABILITY, SourceAnomaly.MISSING));
    }

    // --- area that contradicts the power, criterion 5 ---

    @ParameterizedTest(name = "power {0}, area {1}")
    @CsvSource({"12.5, 0.0", "12.5, 0", "1.1, 0.25", "20.00000001, 80.0", "20.0, 79.99"})
    void given_an_area_of_0_or_above_a_quarter_kwp_per_m2_when_mapped_then_the_area_is_replaced_by_the_note(
            String power, String area) {
        FactReading reading = mapper.toSolarPotential(buildingWith(Map.of(POWER, power, AREA, area)));

        SolarCapacity powerOnly = new SolarCapacity(Double.parseDouble(power), Optional.empty());
        assertThat(reading.fact())
                .isEqualTo(suitable(powerOnly, GOOD_URI, Optional.of(SolarNote.AREA_CONTRADICTS_POWER)));
        assertThat(reading.anomalies()).containsExactly(anomaly(AREA, area));
    }

    @ParameterizedTest(name = "power {0}, area {1}")
    @CsvSource({"20.0, 80.0", "19.99999999, 80.0", "20.0, 80.01"})
    void given_at_most_a_quarter_kwp_per_m2_when_mapped_then_the_area_is_kept_without_note(String power, String area) {
        FactReading reading = mapper.toSolarPotential(buildingWith(Map.of(POWER, power, AREA, area)));

        SolarCapacity complete = new SolarCapacity(Double.parseDouble(power), Optional.of(Double.valueOf(area)));
        assertThat(reading.fact()).isEqualTo(suitable(complete, GOOD_URI, Optional.empty()));
        assertThat(reading.anomalies()).isEmpty();
    }

    // --- unusable numbers, criterion 6 ---

    @ParameterizedTest(name = "\"{0}\"")
    @ValueSource(strings = {"-0.1", "+80.0", "abc", "80,0", "8e1", "NaN", "Infinity"})
    void given_a_malformed_area_when_mapped_then_the_power_stays_and_the_area_is_reported_without_note(
            String malformed) {
        FactReading reading = mapper.toSolarPotential(buildingWith(AREA, malformed));

        assertThat(reading.fact()).isEqualTo(suitable(CAPACITY_WITHOUT_AREA, GOOD_URI, Optional.empty()));
        assertThat(reading.anomalies()).containsExactly(anomaly(AREA, malformed));
    }

    @Test
    void given_a_missing_area_when_mapped_then_the_power_stays_and_the_area_is_reported_without_note() {
        FactReading reading = mapper.toSolarPotential(buildingWithout(AREA));

        assertThat(reading.fact()).isEqualTo(suitable(CAPACITY_WITHOUT_AREA, GOOD_URI, Optional.empty()));
        assertThat(reading.anomalies()).containsExactly(anomaly(AREA, SourceAnomaly.MISSING));
    }

    @ParameterizedTest(name = "\"{0}\"")
    @ValueSource(strings = {"-0.4", "+12.5", "abc", "12,5", "1e1", "NaN", "Infinity"})
    void given_a_malformed_power_when_mapped_then_there_is_no_capacity_and_the_power_is_reported(String malformed) {
        FactReading reading = mapper.toSolarPotential(buildingWith(POWER, malformed));

        assertThat(potential(reading).capacity()).isEmpty();
        assertThat(potential(reading).note()).isEmpty();
        assertThat(reading.anomalies()).containsExactly(anomaly(POWER, malformed));
    }

    @Test
    void given_a_missing_power_when_mapped_then_there_is_no_capacity_and_the_power_is_reported_as_missing() {
        FactReading reading = mapper.toSolarPotential(buildingWithout(POWER));

        assertThat(potential(reading).capacity()).isEmpty();
        assertThat(potential(reading).note()).isEmpty();
        assertThat(reading.anomalies()).containsExactly(anomaly(POWER, SourceAnomaly.MISSING));
    }

    // --- link, criterion 6 ---

    @ParameterizedTest
    @ValueSource(
            strings = {
                "http://hamburg.o.geoplex.de/solar/app?building=5001",
                "https://example.org/solar/app?building=5001",
                "https://hamburg.o.geoplex.de.example.org/solar/app",
                "https://www.hamburg.o.geoplex.de/solar/app",
                "https://o.geoplex.de/solar/app",
                "https://hamburg.o.geoplex.de@example.org/solar/app",
                "https://user@hamburg.o.geoplex.de/solar/app",
                "https://hamburg.o.geoplex.de:8443/solar/app",
                "//hamburg.o.geoplex.de/solar/app",
                "javascript:alert(1)",
                "https://hamburg.o.geoplex.de/%zz",
                "no link"
            })
    void given_a_link_that_is_not_https_to_the_calculator_when_mapped_then_only_the_link_is_missing_and_reported(
            String unusable) {
        FactReading reading = mapper.toSolarPotential(buildingWith(LINK, unusable));

        assertThat(reading.fact()).isEqualTo(suitable(CAPACITY, Optional.empty(), Optional.empty()));
        assertThat(reading.anomalies()).containsExactly(anomaly(LINK, unusable));
    }

    @ParameterizedTest(name = "class {0}")
    @ValueSource(ints = {1, 2, 3})
    void given_a_suitable_class_without_a_link_when_mapped_then_the_capacity_stays_and_the_link_is_reported(
            int suitabilityClass) {
        Map<String, String> values = normalValues();
        values.put(SUITABILITY, classText(suitabilityClass));
        values.remove(LINK);

        FactReading reading = mapper.toSolarPotential(feature(values));

        assertThat(reading.fact()).isEqualTo(suitable(CAPACITY, Optional.empty(), Optional.empty()));
        assertThat(reading.anomalies()).containsExactly(anomaly(LINK, SourceAnomaly.MISSING));
    }

    // --- several unusable attributes ---

    @Test
    void given_a_contradicting_area_and_a_foreign_link_when_mapped_then_each_is_reported_once() {
        FactReading reading = mapper.toSolarPotential(buildingWith(Map.of(AREA, "0.0", LINK, "https://example.org/")));

        assertThat(reading.fact())
                .isEqualTo(suitable(
                        CAPACITY_WITHOUT_AREA, Optional.empty(), Optional.of(SolarNote.AREA_CONTRADICTS_POWER)));
        assertThat(reading.anomalies())
                .containsExactlyInAnyOrder(anomaly(AREA, "0.0"), anomaly(LINK, "https://example.org/"));
    }

    // --- test data ---

    private static SolarPotential suitable(SolarCapacity capacity, Optional<URI> link, Optional<SolarNote> note) {
        return new SolarPotential(Optional.of(capacity), Optional.empty(), link, note);
    }

    private static SolarPotential withoutValues() {
        return new SolarPotential(Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty());
    }

    private static SolarPotential potential(FactReading reading) {
        return (SolarPotential) reading.fact();
    }

    private static SourceAnomaly anomaly(String attribute, String value) {
        return new SourceAnomaly(BUILDING, attribute, value);
    }

    private static String classText(int suitabilityClass) {
        return "Eignung " + suitabilityClass + " (Text)";
    }

    /** A building of class 6 as the service delivers it: no power and no link. */
    private static WfsFeature classSix(String area) {
        return feature(Map.of(SUITABILITY, HamburgSolarPotentialWfsFixtures.CLASS_6, POWER, "0.0", AREA, area));
    }

    private static WfsFeature buildingWith(String attribute, String value) {
        return buildingWith(Map.of(attribute, value));
    }

    private static WfsFeature buildingWith(Map<String, String> changedValues) {
        Map<String, String> values = normalValues();
        values.putAll(changedValues);
        return feature(values);
    }

    private static WfsFeature buildingWithout(String attribute) {
        Map<String, String> values = normalValues();
        values.remove(attribute);
        return feature(values);
    }

    private static Map<String, String> normalValues() {
        return new HashMap<>(Map.of(
                SUITABILITY, HamburgSolarPotentialWfsFixtures.CLASS_2, POWER, "12.5", AREA, "80.0", LINK, GOOD_LINK));
    }

    private static WfsFeature feature(Map<String, String> values) {
        return new WfsFeature(BUILDING, values, Optional.empty());
    }
}
