package de.myheatplan.domain.buildingcheck;

import de.myheatplan.domain.shared.buildingcheck.RoofSide;
import java.util.List;
import java.util.Optional;

/**
 * Electricity a building could supply in a year if all its suitable roof sides are covered (US-308). The range is an
 * estimate of MyHeatPlan and not a measured error (ADR-0017).
 *
 * @param fromKilowattHours lower end in kWh, rounded to 100
 * @param toKilowattHours upper end in kWh, rounded to 100; equal to the lower end for a very small roof
 */
public record YearlySolarYield(long fromKilowattHours, long toKilowattHours) {

    private static final double LOWER_END = 0.85;
    private static final double UPPER_END = 1.15;
    private static final int ROUNDED_TO_KILOWATT_HOURS = 100;

    /**
     * Returns the yearly yield; empty without roof sides.
     *
     * @param peakPowerKilowatts power of the whole building in kWp, which can differ from the sum of its sides
     * @param sides the roof sides of the building, which give the yield per kWp
     */
    public static Optional<YearlySolarYield> of(double peakPowerKilowatts, List<RoofSide> sides) {
        if (sides.isEmpty()) {
            return Optional.empty();
        }
        double expected = peakPowerKilowatts * perKilowatt(sides);
        return Optional.of(new YearlySolarYield(rounded(LOWER_END * expected), rounded(UPPER_END * expected)));
    }

    /** Returns the mean yearly yield of at least one roof side in kWh per kWp, weighted by power. */
    static double perKilowatt(List<RoofSide> sides) {
        double power = 0;
        double yield = 0;
        for (RoofSide side : sides) {
            power += side.peakPowerKilowatts();
            yield += side.peakPowerKilowatts() * side.yieldKilowattHoursPerKilowatt();
        }
        return yield / power;
    }

    private static long rounded(double kilowattHours) {
        return Math.round(kilowattHours / ROUNDED_TO_KILOWATT_HOURS) * ROUNDED_TO_KILOWATT_HOURS;
    }
}
