package de.myheatplan.domain.buildingcheck;

import static org.assertj.core.api.Assertions.assertThat;

import de.myheatplan.domain.shared.buildingcheck.RoofSide;
import de.myheatplan.domain.shared.heatsupply.City;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** All roof sides of a building, grouped by direction, the largest share of the power first (#193, ADR-0017). */
class RoofSideGroupsTest {

    private static final double NORTH = 0;
    private static final double EAST = 90;
    private static final double SOUTH = 180;
    private static final double WEST = 270;

    private static final double VERY_GOOD_YIELD = 950;
    private static final double GOOD_YIELD = 800;
    private static final double LESS_GOOD_YIELD = 600;

    @Test
    void given_no_sides_when_grouping_then_there_is_no_group() {
        assertThat(RoofSideGroups.of(List.of(), City.HAMBURG)).isEmpty();
    }

    @Test
    void given_one_side_when_grouping_then_its_group_has_the_whole_power() {
        assertThat(hamburg(new RoofSide(5.5, GOOD_YIELD, 28, Optional.of(EAST))))
                .containsExactly(new RoofSideGroup(
                        Optional.of(CompassDirection.EAST), 28, 28, 100, Optional.of(RoofRating.GOOD)));
    }

    @Test
    void given_sides_of_several_directions_when_grouping_then_the_group_with_the_largest_power_is_first() {
        List<RoofSideGroup> groups = hamburg(
                new RoofSide(3, GOOD_YIELD, 20, Optional.of(80.0)),
                new RoofSide(5, VERY_GOOD_YIELD, 45, Optional.of(SOUTH)),
                new RoofSide(1, GOOD_YIELD, 3, Optional.empty()),
                new RoofSide(3, GOOD_YIELD, 40, Optional.of(100.0)));

        assertThat(groups)
                .containsExactly(
                        new RoofSideGroup(Optional.of(CompassDirection.EAST), 20, 40, 50, Optional.of(RoofRating.GOOD)),
                        new RoofSideGroup(
                                Optional.of(CompassDirection.SOUTH), 45, 45, 42, Optional.of(RoofRating.VERY_GOOD)),
                        new RoofSideGroup(Optional.empty(), 3, 3, 8, Optional.empty()));
    }

    @Test
    void given_sides_on_both_sides_of_0_degrees_when_grouping_then_both_belong_to_north() {
        assertThat(hamburg(side(1, 350), side(1, 10)))
                .extracting(RoofSideGroup::direction)
                .containsExactly(Optional.of(CompassDirection.NORTH));
    }

    @Test
    void given_only_flat_sides_when_grouping_then_there_is_one_group_without_direction_and_rating() {
        assertThat(hamburg(
                        new RoofSide(1, VERY_GOOD_YIELD, 0, Optional.empty()),
                        new RoofSide(2, VERY_GOOD_YIELD, 9.4, Optional.empty())))
                .containsExactly(new RoofSideGroup(Optional.empty(), 0, 9, 100, Optional.empty()));
    }

    @Test
    void given_groups_with_equal_power_when_grouping_then_they_go_clockwise_from_north_and_flat_is_last() {
        Stream<RoofSide> pitched = Stream.of(315, 90, 0, 225, 45, 270, 135, 180).map(direction -> side(2, direction));
        List<RoofSide> sides = Stream.concat(Stream.of(flatSide(2)), pitched).toList();

        assertThat(RoofSideGroups.of(sides, City.HAMBURG))
                .extracting(RoofSideGroup::direction)
                .containsExactly(
                        Optional.of(CompassDirection.NORTH),
                        Optional.of(CompassDirection.NORTH_EAST),
                        Optional.of(CompassDirection.EAST),
                        Optional.of(CompassDirection.SOUTH_EAST),
                        Optional.of(CompassDirection.SOUTH),
                        Optional.of(CompassDirection.SOUTH_WEST),
                        Optional.of(CompassDirection.WEST),
                        Optional.of(CompassDirection.NORTH_WEST),
                        Optional.empty());
    }

    /** Both shares are 50 percent, but the power is not equal. */
    @Test
    void given_groups_with_an_equal_rounded_share_when_grouping_then_the_power_before_rounding_counts() {
        List<RoofSideGroup> groups = hamburg(side(10, NORTH), side(10.01, WEST));

        assertThat(groups)
                .extracting(RoofSideGroup::direction)
                .containsExactly(Optional.of(CompassDirection.WEST), Optional.of(CompassDirection.NORTH));
        assertThat(groups).extracting(RoofSideGroup::powerSharePercent).containsExactly(50, 50);
    }

    /** The powers add up to a sum with exact shares, so 12.5 and 99.5 percent are the halves themselves. */
    @ParameterizedTest(name = "{0} and {1} kWp: {2} and {3} %")
    @CsvSource({
        "7, 1, 88, 13",
        "3, 1, 75, 25",
        "2, 1, 67, 33",
        "99, 1, 99, 1",
        "99.1, 0.9, 99, 0",
        "199, 1, 100, 0",
        "1000, 1, 100, 0"
    })
    void given_two_groups_when_grouping_then_the_share_is_rounded_half_up_but_0_if_it_is_below_1_percent(
            double larger, double smaller, int largerShare, int smallerShare) {
        assertThat(hamburg(side(smaller, SOUTH), side(larger, EAST)))
                .extracting(RoofSideGroup::powerSharePercent)
                .containsExactly(largerShare, smallerShare);
    }

    @ParameterizedTest(name = "{0}° and {1}°: {2} to {3}")
    @CsvSource({"27.49, 34.5, 27, 35", "27.5, 34.49, 28, 34", "27.6, 28.4, 28, 28", "89.5, 90, 90, 90"})
    void given_two_slopes_in_one_group_when_grouping_then_each_is_rounded_half_up(
            double smallest, double largest, int from, int to) {
        List<RoofSideGroup> groups = hamburg(
                new RoofSide(1, GOOD_YIELD, largest, Optional.of(SOUTH)),
                new RoofSide(1, GOOD_YIELD, smallest, Optional.of(SOUTH)));

        assertThat(groups).extracting(RoofSideGroup::slopeFromDegrees).containsExactly(from);
        assertThat(groups).extracting(RoofSideGroup::slopeToDegrees).containsExactly(to);
    }

    /** The mean without weights is always 775, which would be good. */
    @ParameterizedTest(name = "{0} kWp with 950 and {1} kWp with 600 kWh per kWp: {2}")
    @CsvSource({"3, 1, VERY_GOOD", "1, 1, GOOD", "1, 3, LESS_GOOD"})
    void given_sides_with_different_yields_in_one_group_when_grouping_then_the_rating_is_weighted_by_power(
            double powerOfTheBetter, double powerOfTheWorse, RoofRating expected) {
        List<RoofSideGroup> groups = hamburg(
                new RoofSide(powerOfTheBetter, VERY_GOOD_YIELD, 30, Optional.of(SOUTH)),
                new RoofSide(powerOfTheWorse, LESS_GOOD_YIELD, 30, Optional.of(SOUTH)));

        assertThat(groups).extracting(RoofSideGroup::rating).containsExactly(Optional.of(expected));
    }

    /** The reference of Berlin comes with #194. */
    @Test
    void given_sides_in_Berlin_when_grouping_then_they_are_grouped_without_a_rating() {
        assertThat(RoofSideGroups.of(List.of(side(1, SOUTH)), City.BERLIN))
                .containsExactly(new RoofSideGroup(Optional.of(CompassDirection.SOUTH), 30, 30, 100, Optional.empty()));
    }

    private static List<RoofSideGroup> hamburg(RoofSide... sides) {
        return RoofSideGroups.of(List.of(sides), City.HAMBURG);
    }

    private static RoofSide side(double power, double direction) {
        return new RoofSide(power, GOOD_YIELD, 30, Optional.of(direction));
    }

    private static RoofSide flatSide(double power) {
        return new RoofSide(power, GOOD_YIELD, 0, Optional.empty());
    }
}
