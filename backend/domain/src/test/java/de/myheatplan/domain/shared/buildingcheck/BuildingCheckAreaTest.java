package de.myheatplan.domain.shared.buildingcheck;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import de.myheatplan.domain.shared.heatsupply.City;
import de.myheatplan.domain.shared.heatsupply.SourceReference;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

/** An area with one building check fact (#102, ADR-0015). */
class BuildingCheckAreaTest {

    private static final SourceReference SOURCE_REF = new SourceReference("DS-HH-03", "1001");
    private static final BuildingCheckFact FACT = new HeatPumpPotential(HeatPumpType.GROUND_SOURCE, OptionalInt.of(57));

    @Test
    void given_city_source_reference_and_fact_when_created_then_all_are_kept() {
        BuildingCheckArea area = new BuildingCheckArea(City.HAMBURG, SOURCE_REF, FACT);

        assertThat(area.city()).isEqualTo(City.HAMBURG);
        assertThat(area.sourceRef()).isEqualTo(SOURCE_REF);
        assertThat(area.fact()).isEqualTo(FACT);
    }

    @Test
    void given_a_null_city_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new BuildingCheckArea(null, SOURCE_REF, FACT));
    }

    @Test
    void given_a_null_source_reference_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new BuildingCheckArea(City.HAMBURG, null, FACT));
    }

    @Test
    void given_a_null_fact_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new BuildingCheckArea(City.HAMBURG, SOURCE_REF, null));
    }
}
