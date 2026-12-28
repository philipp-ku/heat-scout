package de.myheatplan.domain.buildingcheck;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

/** Reasons of the heat pump hint, one per rule B1 to B7 of R-013, each with its level (#108 AC1 and AC2). */
class HeatPumpHintReasonTest {

    @ParameterizedTest(name = "{0} has the level {1}")
    @CsvSource({
        "HOUSES_FROM_1979, GOOD_CONDITIONS",
        "HOUSES_OLDER_OR_MIXED_AGE, GOOD_CONDITIONS",
        "APARTMENTS_FROM_1979, POSSIBLE",
        "APARTMENTS_OLDER_OR_MIXED_AGE, MORE_COMPLEX"
    })
    void given_a_reason_of_the_rules_B1_to_B4_when_asking_for_the_level_then_it_is_the_one_of_the_rule(
            HeatPumpHintReason reason, HeatPumpHintLevel level) {
        assertThat(reason.level()).contains(level);
    }

    @ParameterizedTest
    @EnumSource(names = {"NON_RESIDENTIAL_BUILDINGS", "BUILDING_TYPE_UNKNOWN", "BUILDING_AGE_UNKNOWN"})
    void given_a_reason_of_the_rules_B5_to_B7_when_asking_for_the_level_then_there_is_none(HeatPumpHintReason reason) {
        assertThat(reason.level()).isEmpty();
    }

    /** A new reason must be added to one of the two tests above. */
    @Test
    void values_are_exactly_one_per_rule_in_the_order_of_the_rules() {
        assertThat(HeatPumpHintReason.values())
                .containsExactly(
                        HeatPumpHintReason.HOUSES_FROM_1979,
                        HeatPumpHintReason.HOUSES_OLDER_OR_MIXED_AGE,
                        HeatPumpHintReason.APARTMENTS_FROM_1979,
                        HeatPumpHintReason.APARTMENTS_OLDER_OR_MIXED_AGE,
                        HeatPumpHintReason.NON_RESIDENTIAL_BUILDINGS,
                        HeatPumpHintReason.BUILDING_TYPE_UNKNOWN,
                        HeatPumpHintReason.BUILDING_AGE_UNKNOWN);
    }
}
