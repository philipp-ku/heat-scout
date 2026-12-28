package de.myheatplan.domain.shared.buildingcheck;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** The building age classes of the source, each kept as its own value (#103, US-302 AC3). */
class BuildingAgeClassTest {

    @Test
    void values_are_exactly_those_of_the_source_in_order() {
        assertThat(BuildingAgeClass.values())
                .containsExactly(
                        BuildingAgeClass.BEFORE_1919,
                        BuildingAgeClass.FROM_1919_TO_1948,
                        BuildingAgeClass.FROM_1949_TO_1978,
                        BuildingAgeClass.FROM_1979_TO_1990,
                        BuildingAgeClass.FROM_1991_TO_2000,
                        BuildingAgeClass.FROM_2001_TO_2010,
                        BuildingAgeClass.FROM_2011_TO_2019,
                        BuildingAgeClass.SINCE_2020,
                        BuildingAgeClass.MIXED,
                        BuildingAgeClass.NO_RESIDENTIAL_BUILDINGS);
    }
}
