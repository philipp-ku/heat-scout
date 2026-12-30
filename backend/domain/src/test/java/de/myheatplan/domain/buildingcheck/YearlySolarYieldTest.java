package de.myheatplan.domain.buildingcheck;

import static org.assertj.core.api.Assertions.assertThat;

import de.myheatplan.domain.shared.buildingcheck.RoofSide;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Yearly yield of a building as a range of 15 % down and up, rounded to 100 kWh (#193, US-308, ADR-0017). */
class YearlySolarYieldTest {

    @Test
    void given_no_sides_when_calculating_then_there_is_no_yield() {
        assertThat(YearlySolarYield.of(12.5, List.of())).isEmpty();
    }

    /** 1 kWp: 0.85 and 1.15 times the yield per kWp are clearly on one side of the half. */
    @ParameterizedTest(name = "{0} kWh: {1} to {2}")
    @CsvSource({"998, 800, 1100", "1002, 900, 1200", "10000, 8500, 11500"})
    void given_one_side_when_calculating_then_both_ends_are_rounded_to_the_nearest_100_kilowatt_hours(
            double yieldPerKilowatt, long from, long to) {
        assertThat(YearlySolarYield.of(1, List.of(side(1, yieldPerKilowatt)))).contains(new YearlySolarYield(from, to));
    }

    /** 10 kWp and 850 kWh per kWp; the mean without weights would be 750. */
    @Test
    void given_sides_with_different_yields_when_calculating_then_the_mean_is_weighted_by_power() {
        assertThat(YearlySolarYield.of(10, List.of(side(7.5, 950), side(2.5, 550))))
                .contains(new YearlySolarYield(7200, 9800));
    }

    /** In Hamburg the power of the sides does not always add up to that of the building, which the app shows. */
    @Test
    void given_sides_with_less_power_than_the_building_when_calculating_then_the_power_of_the_building_counts() {
        assertThat(YearlySolarYield.of(20, List.of(side(6, 900), side(4, 900))))
                .contains(new YearlySolarYield(15300, 20700));
    }

    @Test
    void given_a_very_small_roof_when_calculating_then_both_ends_can_be_equal() {
        assertThat(YearlySolarYield.of(0.4, List.of(side(0.4, 750)))).contains(new YearlySolarYield(300, 300));
    }

    @Test
    void given_a_flat_side_when_calculating_then_its_yield_counts_like_that_of_any_other_side() {
        RoofSide flat = new RoofSide(5, 700, 0, Optional.empty());

        assertThat(YearlySolarYield.of(10, List.of(side(5, 900), flat))).contains(new YearlySolarYield(6800, 9200));
    }

    private static RoofSide side(double power, double yieldPerKilowatt) {
        return new RoofSide(power, yieldPerKilowatt, 35, Optional.of(180.0));
    }
}
