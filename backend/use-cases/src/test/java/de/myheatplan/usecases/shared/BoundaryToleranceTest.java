package de.myheatplan.usecases.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Boundary tolerance of the lookup in metres (#72 criterion 2): finite, between 0 and 50 inclusive. */
class BoundaryToleranceTest {

    @ParameterizedTest(name = "{0} m")
    @ValueSource(doubles = {0.0, 10.0, 50.0})
    void given_a_tolerance_between_0_and_50_metres_when_created_then_it_keeps_the_value(double metres) {
        BoundaryTolerance tolerance = new BoundaryTolerance(metres);

        assertThat(tolerance.metres()).isEqualTo(metres);
    }

    @ParameterizedTest(name = "{0} m")
    @ValueSource(doubles = {-0.001, -1.0, 50.001, 51.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void given_a_negative_too_large_or_non_finite_tolerance_when_created_then_it_fails(double metres) {
        assertThatIllegalArgumentException().isThrownBy(() -> new BoundaryTolerance(metres));
    }
}
