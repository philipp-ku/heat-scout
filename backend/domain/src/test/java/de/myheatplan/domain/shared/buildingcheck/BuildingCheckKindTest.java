package de.myheatplan.domain.shared.buildingcheck;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Scope of the facts (#141, ADR-0016): every kind describes either an area or a single building. */
class BuildingCheckKindTest {

    @Test
    void given_the_solar_potential_when_asking_for_its_scope_then_it_describes_a_single_building() {
        assertThat(BuildingCheckKind.SOLAR_POTENTIAL.describesSingleBuilding()).isTrue();
    }

    @ParameterizedTest
    @EnumSource(mode = EnumSource.Mode.EXCLUDE, names = "SOLAR_POTENTIAL")
    void given_any_other_kind_when_asking_for_its_scope_then_it_describes_an_area(BuildingCheckKind kind) {
        assertThat(kind.describesSingleBuilding()).isFalse();
    }
}
