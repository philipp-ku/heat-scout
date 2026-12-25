package de.heatscout.domain.shared.buildingcheck;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** The solar capacity of the roof of one building (#146, US-306): 0 is a value, negative values are not. */
class SolarCapacityTest {

    @Test
    void given_the_values_of_a_roof_when_created_then_area_modules_and_power_are_kept() {
        SolarCapacity capacity = new SolarCapacity(252.0, 100, 40.0);

        assertThat(capacity.suitableAreaSquareMetres()).isEqualTo(252.0);
        assertThat(capacity.moduleCount()).isEqualTo(100);
        assertThat(capacity.peakPowerKilowatts()).isEqualTo(40.0);
    }

    /** #146 criterion 2: no suitable roof area; the source has such buildings with and without an area above 0. */
    @ParameterizedTest(name = "area {0}")
    @ValueSource(doubles = {0.0, 6.0})
    void given_0_modules_with_or_without_an_area_when_created_then_it_is_a_valid_capacity(double area) {
        assertThatCode(() -> new SolarCapacity(area, 0, 0.0)).doesNotThrowAnyException();
    }

    /** #141 criterion 1. */
    @ParameterizedTest(name = "area {0}, modules {1}, power {2}")
    @CsvSource({"2.8, 1, 0.4", "252.0, 100, 40.0"})
    void given_at_least_one_module_when_asking_for_a_suitable_roof_area_then_there_is_one(
            double area, int modules, double power) {
        assertThat(new SolarCapacity(area, modules, power).hasSuitableRoofArea())
                .isTrue();
    }

    /** #141 criterion 2: the module count decides, also if the source gives a small area. */
    @ParameterizedTest(name = "area {0}")
    @ValueSource(doubles = {0.0, 6.0})
    void given_0_modules_with_or_without_an_area_when_asking_for_a_suitable_roof_area_then_there_is_none(double area) {
        assertThat(new SolarCapacity(area, 0, 0.0).hasSuitableRoofArea()).isFalse();
    }

    @ParameterizedTest(name = "area {0}, modules {1}, power {2}")
    @CsvSource({"-0.1, 1, 0.4", "2.8, -1, 0.4", "2.8, 1, -0.4"})
    void given_a_negative_value_when_created_then_it_fails(double area, int modules, double power) {
        assertThatIllegalArgumentException().isThrownBy(() -> new SolarCapacity(area, modules, power));
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(doubles = {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void given_an_area_or_power_that_is_not_finite_when_created_then_it_fails(double notFinite) {
        assertThatIllegalArgumentException().isThrownBy(() -> new SolarCapacity(notFinite, 1, 0.4));
        assertThatIllegalArgumentException().isThrownBy(() -> new SolarCapacity(2.8, 1, notFinite));
    }
}
