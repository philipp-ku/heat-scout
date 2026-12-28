package de.myheatplan.usecases.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Maximum distance of the nearest address in metres (#123 criterion 2): finite, above 0, at most 200. */
class NearestAddressDistanceTest {

    @ParameterizedTest(name = "{0} m")
    @ValueSource(doubles = {0.001, 50.0, 200.0})
    void given_a_distance_above_0_up_to_200_metres_when_created_then_it_keeps_the_value(double metres) {
        assertThat(new NearestAddressDistance(metres).metres()).isEqualTo(metres);
    }

    @ParameterizedTest(name = "{0} m")
    @ValueSource(
            doubles = {0.0, -0.001, -50.0, 200.001, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void given_a_zero_negative_too_large_or_non_finite_distance_when_created_then_it_fails(double metres) {
        assertThatIllegalArgumentException().isThrownBy(() -> new NearestAddressDistance(metres));
    }
}
