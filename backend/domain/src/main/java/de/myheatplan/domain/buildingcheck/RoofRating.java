package de.myheatplan.domain.buildingcheck;

import de.myheatplan.domain.shared.heatsupply.City;
import java.util.Optional;

/**
 * How well roof sides are placed for solar power, compared with the best placed roof side of the same city without
 * shading (US-308). The limits are a choice of MyHeatPlan and not a standard (ADR-0017).
 */
public enum RoofRating {
    VERY_GOOD,
    GOOD,
    LESS_GOOD;

    /** R-042: a side facing south with a slope of 40°. */
    private static final double BEST_YIELD_IN_HAMBURG = 951;

    private static final double VERY_GOOD_FROM = 0.9;
    private static final double GOOD_FROM = 0.75;

    /**
     * Returns the rating of a yearly yield in kWh per kWp; empty if there is no best yield of the city to compare with,
     * which is the case for Berlin.
     */
    public static Optional<RoofRating> of(double yieldKilowattHoursPerKilowatt, City city) {
        return bestYieldIn(city).map(best -> comparedWith(best, yieldKilowattHoursPerKilowatt));
    }

    private static Optional<Double> bestYieldIn(City city) {
        return switch (city) {
            case HAMBURG -> Optional.of(BEST_YIELD_IN_HAMBURG);
            case BERLIN -> Optional.empty();
        };
    }

    private static RoofRating comparedWith(double bestYield, double yield) {
        if (yield >= VERY_GOOD_FROM * bestYield) {
            return VERY_GOOD;
        }
        return yield >= GOOD_FROM * bestYield ? GOOD : LESS_GOOD;
    }
}
