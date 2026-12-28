package de.myheatplan.domain.shared.buildingcheck;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** The classes of the source in W/m, each kept as its own value (#144, US-307). */
class GroundSourceYieldClassTest {

    @Test
    void values_are_exactly_the_six_classes_of_the_source_in_ascending_order() {
        assertThat(GroundSourceYieldClass.values())
                .containsExactly(
                        GroundSourceYieldClass.UP_TO_25,
                        GroundSourceYieldClass.FROM_25_TO_30,
                        GroundSourceYieldClass.FROM_30_TO_35,
                        GroundSourceYieldClass.FROM_35_TO_40,
                        GroundSourceYieldClass.FROM_40_TO_45,
                        GroundSourceYieldClass.ABOVE_45);
    }
}
