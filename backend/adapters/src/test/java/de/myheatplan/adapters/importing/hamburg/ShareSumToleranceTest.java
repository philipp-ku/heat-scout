package de.myheatplan.adapters.importing.hamburg;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** How far the sum of the building shares of an area may be from 100 percent (#110, US-304). */
class ShareSumToleranceTest {

    @ParameterizedTest(name = "tolerance {0}, sum {1}: {2}")
    @CsvSource({
        "0.0, 100, true",
        "0.0, 99, false",
        "0.0, 101, false",
        "0.9, 99, false",
        "1.0, 99, true",
        "1.0, 101, true",
        "1.0, 98, false",
        "1.0, 102, false",
        "1.5, 101, true",
        "5.0, 95, true",
        "5.0, 106, false",
        "5.0, 0, false"
    })
    void given_a_tolerance_when_a_sum_is_checked_then_it_may_differ_from_100_by_at_most_the_tolerance(
            double percentagePoints, int sum, boolean accepted) {
        assertThat(new ShareSumTolerance(percentagePoints).accepts(sum)).isEqualTo(accepted);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(doubles = {0.0, 2.5, 5.0})
    void given_a_tolerance_from_0_to_5_when_created_then_it_is_kept(double percentagePoints) {
        assertThat(new ShareSumTolerance(percentagePoints).percentagePoints()).isEqualTo(percentagePoints);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(doubles = {-0.1, 5.1, 100.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void given_a_tolerance_outside_0_to_5_when_created_then_it_fails(double percentagePoints) {
        assertThatIllegalArgumentException().isThrownBy(() -> new ShareSumTolerance(percentagePoints));
    }
}
