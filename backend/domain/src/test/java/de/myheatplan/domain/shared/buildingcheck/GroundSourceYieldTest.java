package de.myheatplan.domain.shared.buildingcheck;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

/** How much heat the ground of one area gives (#144, US-307, ADR-0015). */
class GroundSourceYieldTest {

    private static final int DEPTH = 100;
    private static final int HOURS = 2400;

    @ParameterizedTest
    @EnumSource(GroundSourceYieldClass.class)
    void given_a_class_when_created_then_it_is_kept_with_depth_and_hours_and_has_a_value(
            GroundSourceYieldClass yieldClass) {
        GroundSourceYield yielded = new GroundSourceYield(Optional.of(yieldClass), DEPTH, HOURS);

        assertThat(yielded.yieldClass()).contains(yieldClass);
        assertThat(yielded.boreholeDepthMetres()).isEqualTo(DEPTH);
        assertThat(yielded.operatingHoursPerYear()).isEqualTo(HOURS);
        assertThat(yielded.hasValue()).isTrue();
    }

    /** Depth and hours alone say nothing about the ground. */
    @Test
    void given_no_class_when_created_then_depth_and_hours_are_kept_but_it_has_no_value() {
        GroundSourceYield missing = new GroundSourceYield(Optional.empty(), DEPTH, HOURS);

        assertThat(missing.yieldClass()).isEmpty();
        assertThat(missing.boreholeDepthMetres()).isEqualTo(DEPTH);
        assertThat(missing.operatingHoursPerYear()).isEqualTo(HOURS);
        assertThat(missing.hasValue()).isFalse();
    }

    @Test
    void given_a_fact_with_and_without_class_when_asked_for_the_kind_then_it_is_ground_source_yield() {
        BuildingCheckFact withClass =
                new GroundSourceYield(Optional.of(GroundSourceYieldClass.FROM_30_TO_35), DEPTH, HOURS);
        BuildingCheckFact withoutClass = new GroundSourceYield(Optional.empty(), DEPTH, HOURS);

        assertThat(withClass.kind()).isEqualTo(BuildingCheckKind.GROUND_SOURCE_YIELD);
        assertThat(withoutClass.kind()).isEqualTo(BuildingCheckKind.GROUND_SOURCE_YIELD);
    }

    @Test
    void given_a_null_class_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new GroundSourceYield(null, DEPTH, HOURS));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, Integer.MIN_VALUE})
    void given_a_borehole_depth_that_is_not_positive_when_created_then_it_fails_and_names_it(int depth) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new GroundSourceYield(Optional.empty(), depth, HOURS))
                .withMessageContaining("boreholeDepthMetres")
                .withMessageContaining(String.valueOf(depth));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, Integer.MIN_VALUE})
    void given_operating_hours_that_are_not_positive_when_created_then_it_fails_and_names_them(int hours) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new GroundSourceYield(Optional.empty(), DEPTH, hours))
                .withMessageContaining("operatingHoursPerYear")
                .withMessageContaining(String.valueOf(hours));
    }

    @Test
    void given_the_smallest_positive_depth_and_hours_when_created_then_they_are_kept() {
        GroundSourceYield smallest = new GroundSourceYield(Optional.empty(), 1, 1);

        assertThat(smallest.boreholeDepthMetres()).isEqualTo(1);
        assertThat(smallest.operatingHoursPerYear()).isEqualTo(1);
    }
}
