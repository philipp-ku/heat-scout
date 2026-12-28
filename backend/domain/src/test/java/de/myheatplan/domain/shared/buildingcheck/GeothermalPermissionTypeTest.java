package de.myheatplan.domain.shared.buildingcheck;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** The values of the source, each kept as its own value (#113, US-305). */
class GeothermalPermissionTypeTest {

    @Test
    void values_are_exactly_those_of_the_source_in_order() {
        assertThat(GeothermalPermissionType.values())
                .containsExactly(
                        GeothermalPermissionType.NO_FURTHER_MEASURES,
                        GeothermalPermissionType.FIRST_BOREHOLE_SUPERVISED,
                        GeothermalPermissionType.ALL_BOREHOLES_SUPERVISED_AND_MONITORED,
                        GeothermalPermissionType.NOT_PERMITTED,
                        GeothermalPermissionType.WATER);
    }
}
