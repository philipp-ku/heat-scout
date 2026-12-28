package de.myheatplan.domain.shared.buildingcheck;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The solar capacity of the roof of one building (#146, #159, US-306): 0 is a value, negative values are not, and the
 * area can be missing next to a power.
 */
class SolarCapacityTest {

    @Test
    void given_the_values_of_a_roof_when_created_then_power_and_area_are_kept() {
        SolarCapacity capacity = new SolarCapacity(40.0, Optional.of(252.0));

        assertThat(capacity.peakPowerKilowatts()).isEqualTo(40.0);
        assertThat(capacity.suitableAreaSquareMetres()).contains(252.0);
    }

    /** #159 criterion 5: the power is known although the source gives no usable area. */
    @Test
    void given_a_power_without_an_area_when_created_then_the_area_is_empty_and_differs_from_0() {
        SolarCapacity capacity = new SolarCapacity(40.0, Optional.empty());

        assertThat(capacity.peakPowerKilowatts()).isEqualTo(40.0);
        assertThat(capacity.suitableAreaSquareMetres()).isEmpty();
        assertThat(capacity).isNotEqualTo(new SolarCapacity(40.0, Optional.of(0.0)));
    }

    /** #146 criterion 2 and #159 criterion 3: no suitable roof area; such buildings have an area of 0 or above. */
    @ParameterizedTest(name = "area {0}")
    @ValueSource(doubles = {0.0, 6.0})
    void given_a_power_of_0_with_any_area_when_created_then_both_are_kept(double area) {
        SolarCapacity capacity = new SolarCapacity(0.0, Optional.of(area));

        assertThat(capacity.peakPowerKilowatts()).isZero();
        assertThat(capacity.suitableAreaSquareMetres()).contains(area);
    }

    /** #141 criterion 1, #159: the power decides. */
    @ParameterizedTest(name = "power {0}, area {1}")
    @CsvSource({"0.4, 2.8", "40.0, 252.0", "0.00000001, 0.0", "12.0,"})
    void given_a_power_above_0_when_asking_for_a_suitable_roof_area_then_there_is_one(double power, Double area) {
        assertThat(new SolarCapacity(power, Optional.ofNullable(area)).hasSuitableRoofArea())
                .isTrue();
    }

    /** #141 criterion 2, #159 criterion 3: also if the source gives an area. */
    @ParameterizedTest(name = "area {0}")
    @NullSource
    @ValueSource(doubles = {0.0, 6.0})
    void given_a_power_of_0_when_asking_for_a_suitable_roof_area_then_there_is_none(Double area) {
        assertThat(new SolarCapacity(0.0, Optional.ofNullable(area)).hasSuitableRoofArea())
                .isFalse();
    }

    @Test
    void given_a_negative_power_when_created_then_it_fails() {
        assertThatIllegalArgumentException().isThrownBy(() -> new SolarCapacity(-0.4, Optional.of(2.8)));
        assertThatIllegalArgumentException().isThrownBy(() -> new SolarCapacity(-0.4, Optional.empty()));
    }

    @Test
    void given_a_negative_area_when_created_then_it_fails() {
        assertThatIllegalArgumentException().isThrownBy(() -> new SolarCapacity(0.4, Optional.of(-0.1)));
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(doubles = {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void given_a_power_that_is_not_finite_when_created_then_it_fails(double notFinite) {
        assertThatIllegalArgumentException().isThrownBy(() -> new SolarCapacity(notFinite, Optional.of(2.8)));
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(doubles = {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void given_an_area_that_is_not_finite_when_created_then_it_fails(double notFinite) {
        assertThatIllegalArgumentException().isThrownBy(() -> new SolarCapacity(0.4, Optional.of(notFinite)));
    }

    @Test
    void given_a_null_area_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new SolarCapacity(0.4, null));
    }
}
