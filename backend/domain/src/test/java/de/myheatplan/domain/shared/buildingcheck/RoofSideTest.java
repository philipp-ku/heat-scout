package de.myheatplan.domain.shared.buildingcheck;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** One suitable side of a roof (#192, US-308, ADR-0017): a flat side has no direction, any other needs one. */
class RoofSideTest {

    private static final double POWER = 5.5;
    private static final double YIELD = 900.0;
    private static final double SLOPE = 35.0;
    private static final Optional<Double> SOUTH = Optional.of(180.0);
    private static final Optional<Double> NO_DIRECTION = Optional.empty();

    @Test
    void given_a_pitched_side_when_created_then_all_values_are_kept() {
        RoofSide side = new RoofSide(POWER, YIELD, SLOPE, SOUTH);

        assertThat(side.peakPowerKilowatts()).isEqualTo(5.5);
        assertThat(side.yieldKilowattHoursPerKilowatt()).isEqualTo(900.0);
        assertThat(side.slopeDegrees()).isEqualTo(35.0);
        assertThat(side.directionDegrees()).contains(180.0);
    }

    // --- flat or pitched, criterion 4 ---

    @Test
    void given_the_constant_then_a_side_is_flat_below_10_degrees() {
        assertThat(RoofSide.FLAT_BELOW_DEGREES).isEqualTo(10);
    }

    @ParameterizedTest
    @ValueSource(doubles = {0.0, 9.99})
    void given_a_slope_below_10_degrees_when_created_without_direction_then_the_side_is_flat(double slope) {
        RoofSide side = new RoofSide(POWER, YIELD, slope, NO_DIRECTION);

        assertThat(side.slopeDegrees()).isEqualTo(slope);
        assertThat(side.directionDegrees()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(doubles = {0.0, 9.99})
    void given_a_slope_below_10_degrees_when_created_with_a_direction_then_it_fails(double slope) {
        assertThatIllegalArgumentException().isThrownBy(() -> new RoofSide(POWER, YIELD, slope, SOUTH));
    }

    @ParameterizedTest
    @ValueSource(doubles = {10.0, 90.0})
    void given_a_slope_from_10_to_90_degrees_when_created_then_it_needs_a_direction(double slope) {
        assertThat(new RoofSide(POWER, YIELD, slope, SOUTH).slopeDegrees()).isEqualTo(slope);
        assertThatIllegalArgumentException().isThrownBy(() -> new RoofSide(POWER, YIELD, slope, NO_DIRECTION));
    }

    // --- limits, criterion 5 ---

    @ParameterizedTest
    @ValueSource(doubles = {0.0, 359.99})
    void given_a_direction_from_0_to_below_360_degrees_when_created_then_it_is_kept(double direction) {
        assertThat(new RoofSide(POWER, YIELD, SLOPE, Optional.of(direction)).directionDegrees())
                .contains(direction);
    }

    @ParameterizedTest
    @ValueSource(doubles = {-0.1, 360.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void given_a_direction_outside_the_circle_when_created_then_it_fails(double direction) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new RoofSide(POWER, YIELD, SLOPE, Optional.of(direction)));
    }

    /** The side has the direction that its slope needs, so only the slope itself can be the reason. */
    @ParameterizedTest
    @ValueSource(doubles = {90.1, Double.POSITIVE_INFINITY})
    void given_a_slope_above_90_degrees_when_created_then_it_fails(double slope) {
        assertThatIllegalArgumentException().isThrownBy(() -> new RoofSide(POWER, YIELD, slope, SOUTH));
    }

    @ParameterizedTest
    @ValueSource(doubles = {-0.1, Double.NEGATIVE_INFINITY})
    void given_a_slope_below_0_degrees_when_created_then_it_fails(double slope) {
        assertThatIllegalArgumentException().isThrownBy(() -> new RoofSide(POWER, YIELD, slope, NO_DIRECTION));
    }

    @Test
    void given_a_slope_that_is_no_number_when_created_with_or_without_direction_then_it_fails() {
        assertThatIllegalArgumentException().isThrownBy(() -> new RoofSide(POWER, YIELD, Double.NaN, SOUTH));
        assertThatIllegalArgumentException().isThrownBy(() -> new RoofSide(POWER, YIELD, Double.NaN, NO_DIRECTION));
    }

    @ParameterizedTest
    @ValueSource(doubles = {0.0, -0.1, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void given_a_power_that_is_not_positive_or_not_finite_when_created_then_it_fails(double power) {
        assertThatIllegalArgumentException().isThrownBy(() -> new RoofSide(power, YIELD, SLOPE, SOUTH));
    }

    @ParameterizedTest
    @ValueSource(doubles = {0.0, -0.1, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void given_a_yield_that_is_not_positive_or_not_finite_when_created_then_it_fails(double kilowattHours) {
        assertThatIllegalArgumentException().isThrownBy(() -> new RoofSide(POWER, kilowattHours, SLOPE, SOUTH));
    }

    @Test
    void given_a_null_direction_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new RoofSide(POWER, YIELD, SLOPE, null));
    }
}
