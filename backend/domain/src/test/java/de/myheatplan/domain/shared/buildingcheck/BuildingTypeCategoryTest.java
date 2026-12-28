package de.myheatplan.domain.shared.buildingcheck;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** The building types of the source, each kept as its own value (#103, US-302 AC3). */
class BuildingTypeCategoryTest {

    @Test
    void values_are_exactly_those_of_the_source_in_order() {
        assertThat(BuildingTypeCategory.values())
                .containsExactly(
                        BuildingTypeCategory.DETACHED_HOUSE,
                        BuildingTypeCategory.TERRACED_HOUSE,
                        BuildingTypeCategory.APARTMENT_BUILDING,
                        BuildingTypeCategory.LARGE_APARTMENT_BUILDING,
                        BuildingTypeCategory.NON_RESIDENTIAL_BUILDING,
                        BuildingTypeCategory.UNKNOWN);
    }
}
