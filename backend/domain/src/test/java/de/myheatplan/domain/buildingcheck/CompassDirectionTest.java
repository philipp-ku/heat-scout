package de.myheatplan.domain.buildingcheck;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** The eight directions of 45° each in which roof sides are grouped (#193, US-308, ADR-0017). */
class CompassDirectionTest {

    @ParameterizedTest(name = "{0}° is {1}")
    @CsvSource({
        "0.0, NORTH",
        "22.49, NORTH",
        "22.5, NORTH_EAST",
        "67.49, NORTH_EAST",
        "67.5, EAST",
        "112.49, EAST",
        "112.5, SOUTH_EAST",
        "157.49, SOUTH_EAST",
        "157.5, SOUTH",
        "202.49, SOUTH",
        "202.5, SOUTH_WEST",
        "247.49, SOUTH_WEST",
        "247.5, WEST",
        "292.49, WEST",
        "292.5, NORTH_WEST",
        "337.49, NORTH_WEST",
        "337.5, NORTH",
        "359.99, NORTH"
    })
    void given_an_angle_at_a_border_when_asking_for_the_direction_then_the_lower_border_belongs_to_it(
            double degrees, CompassDirection expected) {
        assertThat(CompassDirection.of(degrees)).isEqualTo(expected);
    }

    @ParameterizedTest
    @ValueSource(doubles = {-0.1, 360.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void given_an_angle_outside_the_circle_when_asking_for_the_direction_then_it_fails(double degrees) {
        assertThatIllegalArgumentException().isThrownBy(() -> CompassDirection.of(degrees));
    }
}
