package de.myheatplan.domain.shared.buildingcheck;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.util.OptionalInt;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

/** The heat pump potential of one area (#102, US-301, ADR-0015). */
class HeatPumpPotentialTest {

    @ParameterizedTest(name = "share {0}")
    @ValueSource(ints = {0, 57, 100})
    void given_a_share_from_0_to_100_when_created_then_type_and_share_are_kept(int share) {
        HeatPumpPotential potential = new HeatPumpPotential(HeatPumpType.GROUND_SOURCE, OptionalInt.of(share));

        assertThat(potential.type()).isEqualTo(HeatPumpType.GROUND_SOURCE);
        assertThat(potential.buildingSharePercent()).hasValue(share);
    }

    @ParameterizedTest(name = "share {0}")
    @ValueSource(ints = {-1, 101})
    void given_a_share_outside_0_to_100_when_created_then_it_fails_and_names_the_value(int share) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new HeatPumpPotential(HeatPumpType.AIR_SOURCE, OptionalInt.of(share)))
                .withMessageContaining(String.valueOf(share));
    }

    @Test
    void given_a_missing_share_when_created_then_it_is_empty_and_differs_from_0_percent() {
        HeatPumpPotential missing = new HeatPumpPotential(HeatPumpType.GROUND_SOURCE, OptionalInt.empty());

        assertThat(missing.buildingSharePercent()).isEmpty();
        assertThat(missing).isNotEqualTo(new HeatPumpPotential(HeatPumpType.GROUND_SOURCE, OptionalInt.of(0)));
    }

    @ParameterizedTest(name = "{0} is {1}")
    @CsvSource({"GROUND_SOURCE, HEAT_PUMP_GROUND_SOURCE", "AIR_SOURCE, HEAT_PUMP_AIR_SOURCE"})
    void given_a_heat_pump_type_when_asked_for_the_kind_then_it_is_the_kind_of_that_type(
            HeatPumpType type, BuildingCheckKind expected) {
        BuildingCheckFact fact = new HeatPumpPotential(type, OptionalInt.empty());

        assertThat(fact.kind()).isEqualTo(expected);
    }

    @Test
    void given_a_null_type_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new HeatPumpPotential(null, OptionalInt.of(50)));
    }

    @Test
    void given_a_null_share_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new HeatPumpPotential(HeatPumpType.AIR_SOURCE, null));
    }

    /** #104: 0 percent is a statement of the source, so it is a value. */
    @ParameterizedTest(name = "share {0}")
    @ValueSource(ints = {0, 57, 100})
    void given_a_share_including_0_percent_when_asked_for_a_value_then_it_has_one(int share) {
        BuildingCheckFact fact = new HeatPumpPotential(HeatPumpType.AIR_SOURCE, OptionalInt.of(share));

        assertThat(fact.hasValue()).isTrue();
    }

    @ParameterizedTest
    @EnumSource(HeatPumpType.class)
    void given_a_missing_share_when_asked_for_a_value_then_it_has_none(HeatPumpType type) {
        BuildingCheckFact fact = new HeatPumpPotential(type, OptionalInt.empty());

        assertThat(fact.hasValue()).isFalse();
    }
}
