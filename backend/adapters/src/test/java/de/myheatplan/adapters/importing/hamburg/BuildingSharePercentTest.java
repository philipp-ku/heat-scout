package de.myheatplan.adapters.importing.hamburg;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** The shares of buildings in the Hamburg heat planning layers are integers from 0 to 100 (#102, #110). */
class BuildingSharePercentTest {

    @ParameterizedTest(name = "\"{0}\" is {1}")
    @CsvSource({"0, 0", "1, 1", "57, 57", "99, 99", "100, 100", "007, 7"})
    void given_an_integer_from_0_to_100_when_parsed_then_it_is_the_share(String sourceValue, int expected) {
        assertThat(BuildingSharePercent.parse(sourceValue)).hasValue(expected);
    }

    @ParameterizedTest(name = "\"{0}\"")
    @ValueSource(
            strings = {"101", "999", "-1", "+5", "12,5", "57.0", "0057", "99999999999", "abc", "57 %", " 57", "", "  "})
    void given_a_text_that_is_no_integer_from_0_to_100_when_parsed_then_there_is_no_share(String sourceValue) {
        assertThat(BuildingSharePercent.parse(sourceValue)).isEmpty();
    }
}
