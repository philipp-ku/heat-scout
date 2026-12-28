package de.myheatplan.adapters.importing.berlin;

import static org.assertj.core.api.Assertions.assertThat;

import de.myheatplan.adapters.importing.wfs.BuildingCheckLayerCollector.FactReading;
import de.myheatplan.adapters.importing.wfs.WfsFeature;
import de.myheatplan.domain.shared.buildingcheck.SolarCapacity;
import de.myheatplan.domain.shared.buildingcheck.SolarPotential;
import de.myheatplan.usecases.importing.SourceAnomaly;
import java.net.URI;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Maps the German attributes of the Berlin solar layer (#146, US-306, R-039): a value that is missing or unusable is
 * reported and never guessed.
 */
class BerlinSolarPotentialValueMapperTest {

    private static final String BUILDING = "1";
    private static final String AREA = "geeignete_flaeche";
    private static final String MODULES = "anzahl_standardmodule";
    private static final String POWER = "potenzielle_leistung";
    private static final String MONUMENT = "ist_denkmal";
    private static final String LINK = "solarrechner_link";
    private static final String GOOD_LINK =
            "https://solarrechner.berlin.de/solarrechner?g=52.50461641553436, 13.611919809608327";
    private static final URI GOOD_URI =
            URI.create("https://solarrechner.berlin.de/solarrechner?g=52.50461641553436,%2013.611919809608327");
    private static final SolarCapacity CAPACITY = new SolarCapacity(40.0, Optional.of(252.0));

    private final BerlinSolarPotentialValueMapper mapper = new BerlinSolarPotentialValueMapper();

    // --- usable values ---

    @Test
    void given_a_normal_building_when_mapped_then_all_attributes_become_a_solar_potential_without_anomalies() {
        FactReading reading = mapper.toSolarPotential(building());

        assertThat(reading.fact())
                .isEqualTo(new SolarPotential(
                        Optional.of(CAPACITY), Optional.of(false), Optional.of(GOOD_URI), Optional.empty()));
        assertThat(reading.anomalies()).isEmpty();
    }

    @Test
    void given_a_monument_when_mapped_then_the_flag_is_true() {
        FactReading reading = mapper.toSolarPotential(buildingWith(MONUMENT, "true"));

        assertThat(potential(reading).monument()).contains(true);
        assertThat(reading.anomalies()).isEmpty();
    }

    /** #146 criterion 2: 0 modules is a value, with and without an area above 0. */
    @ParameterizedTest(name = "area {0}")
    @ValueSource(strings = {"0.0", "6.0"})
    void given_0_modules_when_mapped_then_the_capacity_is_0_modules_and_there_is_no_anomaly(String area) {
        FactReading reading = mapper.toSolarPotential(buildingWith(Map.of(AREA, area, MODULES, "0", POWER, "0.0")));

        assertThat(potential(reading).capacity())
                .contains(new SolarCapacity(0.0, Optional.of(Double.parseDouble(area))));
        assertThat(reading.anomalies()).isEmpty();
    }

    // --- unusable numbers, #146 criterion 3 ---

    /** The real case of 164 buildings. */
    @Test
    void given_minus_1_module_and_a_negative_power_when_mapped_then_there_is_no_capacity_but_two_anomalies() {
        FactReading reading = mapper.toSolarPotential(buildingWith(Map.of(AREA, "2.8", MODULES, "-1", POWER, "-0.4")));

        assertThat(reading.fact())
                .isEqualTo(new SolarPotential(
                        Optional.empty(), Optional.of(false), Optional.of(GOOD_URI), Optional.empty()));
        assertThat(reading.anomalies()).containsExactly(anomaly(MODULES, "-1"), anomaly(POWER, "-0.4"));
    }

    @ParameterizedTest(name = "{0} = {1}")
    @CsvSource({
        "geeignete_flaeche, -0.1",
        "geeignete_flaeche, abc",
        "geeignete_flaeche, '252,0'",
        "geeignete_flaeche, NaN",
        "geeignete_flaeche, Infinity",
        "anzahl_standardmodule, -1",
        "anzahl_standardmodule, abc",
        "anzahl_standardmodule, 12.5",
        "anzahl_standardmodule, 99999999999",
        "potenzielle_leistung, -0.4",
        "potenzielle_leistung, abc",
        "potenzielle_leistung, NaN",
        "potenzielle_leistung, -Infinity"
    })
    void given_one_unusable_number_when_mapped_then_the_capacity_is_empty_and_only_this_field_is_reported(
            String attribute, String unusable) {
        FactReading reading = mapper.toSolarPotential(buildingWith(attribute, unusable));

        assertThat(reading.fact())
                .isEqualTo(new SolarPotential(
                        Optional.empty(), Optional.of(false), Optional.of(GOOD_URI), Optional.empty()));
        assertThat(reading.anomalies()).containsExactly(anomaly(attribute, unusable));
    }

    @ParameterizedTest
    @ValueSource(strings = {AREA, MODULES, POWER})
    void given_a_missing_number_when_mapped_then_the_capacity_is_empty_and_the_field_is_reported_as_missing(
            String attribute) {
        FactReading reading = mapper.toSolarPotential(buildingWithout(attribute));

        assertThat(reading.fact())
                .isEqualTo(new SolarPotential(
                        Optional.empty(), Optional.of(false), Optional.of(GOOD_URI), Optional.empty()));
        assertThat(reading.anomalies()).containsExactly(anomaly(attribute, SourceAnomaly.MISSING));
    }

    // --- monument ---

    @ParameterizedTest(name = "\"{0}\"")
    @ValueSource(strings = {"TRUE", "True", "ja", "1", "0"})
    void given_a_flag_other_than_true_or_false_when_mapped_then_it_is_empty_and_reported(String unusable) {
        FactReading reading = mapper.toSolarPotential(buildingWith(MONUMENT, unusable));

        assertThat(reading.fact())
                .isEqualTo(new SolarPotential(
                        Optional.of(CAPACITY), Optional.empty(), Optional.of(GOOD_URI), Optional.empty()));
        assertThat(reading.anomalies()).containsExactly(anomaly(MONUMENT, unusable));
    }

    @Test
    void given_a_missing_flag_when_mapped_then_it_is_empty_and_reported_as_missing() {
        FactReading reading = mapper.toSolarPotential(buildingWithout(MONUMENT));

        assertThat(potential(reading).monument()).isEmpty();
        assertThat(reading.anomalies()).containsExactly(anomaly(MONUMENT, SourceAnomaly.MISSING));
    }

    // --- link ---

    @Test
    void given_a_link_without_a_space_when_mapped_then_it_is_kept_unchanged() {
        String link = "https://solarrechner.berlin.de/solarrechner?g=52.5,13.6";

        FactReading reading = mapper.toSolarPotential(buildingWith(LINK, link));

        assertThat(potential(reading).calculatorUrl()).contains(URI.create(link));
        assertThat(reading.anomalies()).isEmpty();
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
            strings = {
                "http://solarrechner.berlin.de/solarrechner?g=52.5, 13.6",
                "https://example.org/solarrechner?g=52.5, 13.6",
                "https://solarrechner.berlin.de.example.org/solarrechner",
                "https://www.solarrechner.berlin.de/solarrechner",
                "https://solarrechner.berlin.de@example.org/solarrechner",
                "https://user@solarrechner.berlin.de/solarrechner",
                "https://solarrechner.berlin.de:8443/solarrechner",
                "//solarrechner.berlin.de/solarrechner",
                "javascript:alert(1)",
                "https://solarrechner.berlin.de/%zz",
                "no link"
            })
    void given_a_link_that_is_not_https_to_the_calculator_when_mapped_then_it_is_empty_and_reported(String unusable) {
        FactReading reading = mapper.toSolarPotential(buildingWith(LINK, unusable));

        assertThat(reading.fact())
                .isEqualTo(new SolarPotential(
                        Optional.of(CAPACITY), Optional.of(false), Optional.empty(), Optional.empty()));
        assertThat(reading.anomalies()).containsExactly(anomaly(LINK, unusable));
    }

    @Test
    void given_a_missing_link_when_mapped_then_it_is_empty_and_reported_as_missing() {
        FactReading reading = mapper.toSolarPotential(buildingWithout(LINK));

        assertThat(potential(reading).calculatorUrl()).isEmpty();
        assertThat(reading.anomalies()).containsExactly(anomaly(LINK, SourceAnomaly.MISSING));
    }

    // --- everything unusable ---

    @Test
    void given_a_building_without_any_attribute_when_mapped_then_everything_is_empty_and_every_field_is_reported() {
        FactReading reading = mapper.toSolarPotential(feature(Map.of()));

        assertThat(reading.fact())
                .isEqualTo(new SolarPotential(Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty()));
        assertThat(reading.anomalies())
                .containsExactlyElementsOf(List.of(AREA, MODULES, POWER, MONUMENT, LINK).stream()
                        .map(attribute -> anomaly(attribute, SourceAnomaly.MISSING))
                        .toList());
    }

    // --- test data ---

    private static SolarPotential potential(FactReading reading) {
        return (SolarPotential) reading.fact();
    }

    private static SourceAnomaly anomaly(String attribute, String value) {
        return new SourceAnomaly(BUILDING, attribute, value);
    }

    private static WfsFeature building() {
        return buildingWith(Map.of());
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
        return new HashMap<>(Map.of(AREA, "252.0", MODULES, "100", POWER, "40.0", MONUMENT, "false", LINK, GOOD_LINK));
    }

    private static WfsFeature feature(Map<String, String> values) {
        return new WfsFeature(BUILDING, values, Optional.empty());
    }
}
