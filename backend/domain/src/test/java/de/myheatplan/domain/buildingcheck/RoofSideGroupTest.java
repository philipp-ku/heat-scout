package de.myheatplan.domain.buildingcheck;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Roof sides with the same direction, or all flat ones (#193, US-308, ADR-0017). */
class RoofSideGroupTest {

    private static final Optional<CompassDirection> SOUTH = Optional.of(CompassDirection.SOUTH);
    private static final Optional<CompassDirection> FLAT = Optional.empty();
    private static final Optional<RoofRating> GOOD = Optional.of(RoofRating.GOOD);
    private static final Optional<RoofRating> NO_RATING = Optional.empty();

    @Test
    void given_a_group_with_a_direction_when_created_then_all_values_are_kept() {
        RoofSideGroup group = new RoofSideGroup(SOUTH, 28, 35, 60, GOOD);

        assertThat(group.direction()).contains(CompassDirection.SOUTH);
        assertThat(group.slopeFromDegrees()).isEqualTo(28);
        assertThat(group.slopeToDegrees()).isEqualTo(35);
        assertThat(group.powerSharePercent()).isEqualTo(60);
        assertThat(group.rating()).contains(RoofRating.GOOD);
    }

    /** Berlin has no reference until #194. */
    @Test
    void given_a_group_with_a_direction_when_created_without_a_rating_then_it_is_valid() {
        assertThat(new RoofSideGroup(SOUTH, 28, 35, 60, NO_RATING).rating()).isEmpty();
    }

    @Test
    void given_a_flat_group_when_created_with_a_rating_then_it_fails() {
        assertThat(new RoofSideGroup(FLAT, 0, 5, 60, NO_RATING).direction()).isEmpty();
        assertThatIllegalArgumentException().isThrownBy(() -> new RoofSideGroup(FLAT, 0, 5, 60, GOOD));
    }

    @ParameterizedTest(name = "{0}° to {1}°, {2} %")
    @CsvSource({"0, 0, 0", "0, 90, 100", "90, 90, 50"})
    void given_slopes_and_share_at_their_limits_when_created_then_it_is_valid(int from, int to, int share) {
        RoofSideGroup group = new RoofSideGroup(SOUTH, from, to, share, GOOD);

        assertThat(group.slopeFromDegrees()).isEqualTo(from);
        assertThat(group.slopeToDegrees()).isEqualTo(to);
        assertThat(group.powerSharePercent()).isEqualTo(share);
    }

    @ParameterizedTest(name = "{0}° to {1}°, {2} %")
    @CsvSource({"-1, 35, 60", "36, 35, 60", "35, 91, 60", "28, 35, -1", "28, 35, 101"})
    void given_a_slope_or_share_outside_its_limits_when_created_then_it_fails(int from, int to, int share) {
        assertThatIllegalArgumentException().isThrownBy(() -> new RoofSideGroup(SOUTH, from, to, share, GOOD));
    }

    @Test
    void given_a_null_direction_or_rating_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new RoofSideGroup(null, 28, 35, 60, NO_RATING));
        assertThatNullPointerException().isThrownBy(() -> new RoofSideGroup(SOUTH, 28, 35, 60, null));
    }
}
