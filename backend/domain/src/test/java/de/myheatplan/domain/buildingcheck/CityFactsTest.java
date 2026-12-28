package de.myheatplan.domain.buildingcheck;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import de.myheatplan.domain.shared.buildingcheck.BuildingCheckKind;
import de.myheatplan.domain.shared.heatsupply.City;
import org.junit.jupiter.api.Test;

/** Kinds of facts that exist for a city (#104, #111, #114, #141, #142, #147, ADR-0015 decision 3), in a fixed order. */
class CityFactsTest {

    /** US-304 AC1: the heating mix exists for Hamburg; #111 AC4: not for Berlin, see the test below. */
    @Test
    void
            given_Hamburg_when_asking_for_the_kinds_then_they_are_the_heat_pump_types_the_heating_mix_and_the_solar_potential() {
        assertThat(CityFacts.kindsOf(City.HAMBURG))
                .containsExactly(
                        BuildingCheckKind.HEAT_PUMP_GROUND_SOURCE,
                        BuildingCheckKind.HEAT_PUMP_AIR_SOURCE,
                        BuildingCheckKind.SOLAR_POTENTIAL,
                        BuildingCheckKind.HEATING_MIX);
    }

    @Test
    void given_Berlin_when_asking_for_the_kinds_then_they_are_the_facts_of_buildings_and_ground() {
        assertThat(CityFacts.kindsOf(City.BERLIN))
                .containsExactly(
                        BuildingCheckKind.BUILDING_TYPE,
                        BuildingCheckKind.BUILDING_AGE,
                        BuildingCheckKind.GEOTHERMAL_PERMISSION,
                        BuildingCheckKind.SOLAR_POTENTIAL,
                        BuildingCheckKind.GROUND_SOURCE_YIELD);
    }

    @Test
    void given_a_null_city_when_asking_for_the_kinds_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> CityFacts.kindsOf(null));
    }
}
