package de.myheatplan.usecases.importing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;

/**
 * Unit test of the plausibility threshold of an import run (#59, US-106 criterion 3): a run is implausible if
 * it reads fewer than {@code (100 - percent) %} of the areas of the active version.
 */
class MaxAreaDropTest {

    private static final MaxAreaDrop DEFAULT = new MaxAreaDrop(MaxAreaDrop.DEFAULT_PERCENT);

    // --- #59 criterion 4: valid range 0–100 % and default 20 % ---

    @Test
    void given_the_default_when_read_then_it_is_20_percent() {
        assertThat(MaxAreaDrop.DEFAULT_PERCENT).isEqualTo(20);
        assertThat(DEFAULT.percent()).isEqualTo(20);
    }

    @Test
    void given_0_percent_when_created_then_it_is_valid() {
        assertThat(new MaxAreaDrop(0).percent()).isZero();
    }

    @Test
    void given_100_percent_when_created_then_it_is_valid() {
        assertThat(new MaxAreaDrop(100).percent()).isEqualTo(100);
    }

    @Test
    void given_minus_1_percent_when_created_then_it_is_rejected() {
        assertThatIllegalArgumentException().isThrownBy(() -> new MaxAreaDrop(-1));
    }

    @Test
    void given_101_percent_when_created_then_it_is_rejected() {
        assertThatIllegalArgumentException().isThrownBy(() -> new MaxAreaDrop(101));
    }

    // --- #59 criterion 1 and 2: boundary at 80 % of the active areas with the default of 20 % ---

    @Test
    void given_10_active_areas_and_20_percent_when_8_are_read_then_it_is_plausible() {
        assertThat(DEFAULT.isImplausible(10, 8)).isFalse();
    }

    @Test
    void given_10_active_areas_and_20_percent_when_7_are_read_then_it_is_implausible() {
        assertThat(DEFAULT.isImplausible(10, 7)).isTrue();
    }

    @Test
    void given_3_active_areas_and_20_percent_when_2_are_read_then_it_is_implausible() {
        assertThat(DEFAULT.isImplausible(3, 2)).as("2 < 0.8 × 3 = 2.4").isTrue();
    }

    @Test
    void given_3_active_areas_and_20_percent_when_3_are_read_then_it_is_plausible() {
        assertThat(DEFAULT.isImplausible(3, 3)).isFalse();
    }

    @Test
    void given_26397_active_areas_and_20_percent_when_21118_are_read_then_it_is_plausible() {
        assertThat(DEFAULT.isImplausible(26_397, 21_118))
                .as("21,118 ≥ 0.8 × 26,397 = 21,117.6")
                .isFalse();
    }

    @Test
    void given_26397_active_areas_and_20_percent_when_21117_are_read_then_it_is_implausible() {
        assertThat(DEFAULT.isImplausible(26_397, 21_117))
                .as("21,117 < 0.8 × 26,397 = 21,117.6")
                .isTrue();
    }

    @Test
    void given_more_areas_than_before_when_checked_then_it_is_plausible() {
        assertThat(DEFAULT.isImplausible(10, 11)).isFalse();
    }

    // --- edge cases of the range ---

    @Test
    void given_0_percent_when_one_area_fewer_is_read_then_it_is_implausible() {
        assertThat(new MaxAreaDrop(0).isImplausible(10, 9)).isTrue();
    }

    @Test
    void given_0_percent_when_the_same_number_of_areas_is_read_then_it_is_plausible() {
        assertThat(new MaxAreaDrop(0).isImplausible(10, 10)).isFalse();
    }

    @Test
    void given_100_percent_when_one_area_is_read_then_it_is_plausible() {
        assertThat(new MaxAreaDrop(100).isImplausible(26_397, 1)).isFalse();
    }

    @Test
    void given_counts_near_integer_max_when_checked_then_no_overflow_distorts_the_result() {
        assertThat(DEFAULT.isImplausible(Integer.MAX_VALUE, Integer.MAX_VALUE)).isFalse();
        assertThat(DEFAULT.isImplausible(Integer.MAX_VALUE, 1)).isTrue();
        assertThat(new MaxAreaDrop(0).isImplausible(Integer.MAX_VALUE, Integer.MAX_VALUE - 1))
                .isTrue();
    }

    @Test
    void given_a_drop_when_asked_for_the_minimum_share_then_it_is_100_minus_the_drop() {
        assertThat(DEFAULT.minimumSharePercent()).isEqualTo(80);
        assertThat(new MaxAreaDrop(0).minimumSharePercent()).isEqualTo(100);
        assertThat(new MaxAreaDrop(100).minimumSharePercent()).isZero();
    }
}
