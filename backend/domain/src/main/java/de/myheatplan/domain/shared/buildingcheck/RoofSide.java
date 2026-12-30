package de.myheatplan.domain.shared.buildingcheck;

import java.util.Optional;

/** TDD stub (#192): the validation is missing. */
public record RoofSide(
        double peakPowerKilowatts,
        double yieldKilowattHoursPerKilowatt,
        double slopeDegrees,
        Optional<Double> directionDegrees) {

    /** A side with a smaller slope is flat and has no direction (ADR-0017). */
    public static final double FLAT_BELOW_DEGREES = 10;
}
