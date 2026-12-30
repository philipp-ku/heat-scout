package de.myheatplan.domain.buildingcheck;

import static org.assertj.core.api.Assertions.assertThat;

import de.myheatplan.domain.shared.heatsupply.City;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Rating of a yield compared with the best placed roof side of the city (#193, US-308, ADR-0017). Hamburg: 951 kWh per
 * kWp (R-042), so the limits are 855.9 (90 %) and 713.25 (75 %).
 */
class RoofRatingTest {

    /** 713.25 has an exact binary value and is the limit itself; 855.9 has none, so its neighbours are used. */
    @ParameterizedTest(name = "{0} kWh per kWp is {1}")
    @CsvSource({
        "1000.0, VERY_GOOD",
        "951.0, VERY_GOOD",
        "855.91, VERY_GOOD",
        "855.89, GOOD",
        "713.25, GOOD",
        "713.24, LESS_GOOD",
        "0.1, LESS_GOOD"
    })
    void given_a_yield_in_Hamburg_when_rating_it_then_the_limits_are_90_and_75_percent(
            double yieldPerKilowatt, RoofRating expected) {
        assertThat(RoofRating.of(yieldPerKilowatt, City.HAMBURG)).contains(expected);
    }

    /** The reference of Berlin comes with #194. */
    @ParameterizedTest
    @ValueSource(doubles = {951.0, 100.0})
    void given_a_yield_in_Berlin_when_rating_it_then_there_is_no_rating(double yieldPerKilowatt) {
        assertThat(RoofRating.of(yieldPerKilowatt, City.BERLIN)).isEmpty();
    }
}
