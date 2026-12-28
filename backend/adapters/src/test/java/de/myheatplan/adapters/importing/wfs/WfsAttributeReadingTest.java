package de.myheatplan.adapters.importing.wfs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import de.myheatplan.usecases.importing.SourceAnomaly;
import java.net.URI;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Reading of single source attributes, shared by the solar imports of Berlin and Hamburg (#159). */
class WfsAttributeReadingTest {

    private static final String AREA_KEY = "5001";
    private static final String ATTRIBUTE = "power";
    private static final String HOST = "solar.example.org";

    // --- any value ---

    @Test
    void given_a_value_the_parser_accepts_when_read_then_it_is_kept_without_anomaly() {
        WfsAttributeReading<Integer> reading =
                WfsAttributeReading.of(feature("abc"), ATTRIBUTE, value -> Optional.of(value.length()));

        assertThat(reading.value()).contains(3);
        assertThat(reading.anomaly()).isEmpty();
    }

    @Test
    void given_a_value_the_parser_rejects_when_read_then_it_is_reported_as_delivered() {
        WfsAttributeReading<Integer> reading =
                WfsAttributeReading.of(feature("abc"), ATTRIBUTE, value -> Optional.empty());

        assertThat(reading.value()).isEmpty();
        assertThat(reading.anomaly()).contains(new SourceAnomaly(AREA_KEY, ATTRIBUTE, "abc"));
    }

    @Test
    void given_an_absent_attribute_when_read_then_it_is_reported_as_missing() {
        WfsFeature withoutValues = new WfsFeature(AREA_KEY, Map.of(), Optional.empty());

        WfsAttributeReading<String> reading = WfsAttributeReading.of(withoutValues, ATTRIBUTE, Optional::of);

        assertThat(reading.value()).isEmpty();
        assertThat(reading.anomaly()).contains(new SourceAnomaly(AREA_KEY, ATTRIBUTE, SourceAnomaly.MISSING));
    }

    // --- decimals ---

    @ParameterizedTest(name = "\"{0}\"")
    @CsvSource({"0, 0.0", "0.0, 0.0", "12.5, 12.5", "10.91947368, 10.91947368", "999999999999999, 999999999999999"})
    void given_a_plain_decimal_when_read_then_it_is_kept_exactly(String delivered, double expected) {
        assertThat(WfsAttributeReading.ofDecimal(feature(delivered), ATTRIBUTE).value())
                .contains(expected);
    }

    @ParameterizedTest(name = "\"{0}\"")
    @ValueSource(strings = {"-1", "+1", "1,5", "1e1", ".5", "5.", " 1", "NaN", "Infinity", "abc", "1234567890123456"})
    void given_no_plain_decimal_when_read_then_it_is_reported(String malformed) {
        WfsAttributeReading<Double> reading = WfsAttributeReading.ofDecimal(feature(malformed), ATTRIBUTE);

        assertThat(reading.value()).isEmpty();
        assertThat(reading.anomaly()).contains(new SourceAnomaly(AREA_KEY, ATTRIBUTE, malformed));
    }

    @Test
    void given_a_condition_when_reading_decimals_then_only_an_accepted_one_is_kept() {
        WfsAttributeReading<Double> accepted =
                WfsAttributeReading.ofDecimal(feature("12.5"), ATTRIBUTE, value -> value > 0);
        WfsAttributeReading<Double> rejected =
                WfsAttributeReading.ofDecimal(feature("0.0"), ATTRIBUTE, value -> value > 0);

        assertThat(accepted.value()).contains(12.5);
        assertThat(accepted.anomaly()).isEmpty();
        assertThat(rejected.value()).isEmpty();
        assertThat(rejected.anomaly()).contains(new SourceAnomaly(AREA_KEY, ATTRIBUTE, "0.0"));
    }

    // --- links ---

    @Test
    void given_an_https_link_to_the_host_when_read_then_it_is_kept_with_encoded_spaces() {
        WfsAttributeReading<URI> reading =
                WfsAttributeReading.ofHttpsLink(feature("https://solar.example.org/app?g=1, 2"), ATTRIBUTE, HOST);

        assertThat(reading.value()).contains(URI.create("https://solar.example.org/app?g=1,%202"));
        assertThat(reading.anomaly()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "http://solar.example.org/app",
                "https://example.org/app",
                "https://solar.example.org.example.com/app",
                "https://user@solar.example.org/app",
                "https://solar.example.org:8443/app",
                "//solar.example.org/app",
                "https://solar.example.org/%zz",
                "no link"
            })
    void given_any_other_link_when_read_then_it_is_reported(String unusable) {
        WfsAttributeReading<URI> reading = WfsAttributeReading.ofHttpsLink(feature(unusable), ATTRIBUTE, HOST);

        assertThat(reading.value()).isEmpty();
        assertThat(reading.anomaly()).contains(new SourceAnomaly(AREA_KEY, ATTRIBUTE, unusable));
    }

    // --- constructor ---

    @Test
    void given_a_null_argument_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new WfsAttributeReading<>(null, Optional.empty()));
        assertThatNullPointerException().isThrownBy(() -> new WfsAttributeReading<>(Optional.of(1), null));
    }

    @Test
    void given_both_or_neither_of_value_and_anomaly_when_created_then_it_fails() {
        SourceAnomaly anomaly = new SourceAnomaly(AREA_KEY, ATTRIBUTE, "abc");

        assertThatIllegalArgumentException()
                .isThrownBy(() -> new WfsAttributeReading<>(Optional.of(1), Optional.of(anomaly)));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new WfsAttributeReading<>(Optional.empty(), Optional.empty()));
    }

    private static WfsFeature feature(String value) {
        return new WfsFeature(AREA_KEY, Map.of(ATTRIBUTE, value), Optional.empty());
    }
}
