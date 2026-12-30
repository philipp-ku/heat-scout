package de.myheatplan.domain.shared.buildingcheck;

import java.util.Objects;
import java.util.Optional;

/**
 * One side of a roof that is suitable for solar modules (US-308, ADR-0017).
 *
 * @param peakPowerKilowatts possible power in kWp, above 0
 * @param yieldKilowattHoursPerKilowatt yearly yield in kWh per kWp, above 0
 * @param slopeDegrees slope from 0° (horizontal) to 90° (vertical)
 * @param directionDegrees compass direction the side faces, from 0° (north) clockwise to below 360°; empty exactly if
 *     the side is flat
 */
public record RoofSide(
        double peakPowerKilowatts,
        double yieldKilowattHoursPerKilowatt,
        double slopeDegrees,
        Optional<Double> directionDegrees) {

    /** A side with a smaller slope is flat and has no direction (ADR-0017). */
    public static final double FLAT_BELOW_DEGREES = 10;

    private static final double VERTICAL_DEGREES = 90;
    private static final double FULL_CIRCLE_DEGREES = 360;

    public RoofSide {
        requireFiniteAndPositive(peakPowerKilowatts, "peakPowerKilowatts");
        requireFiniteAndPositive(yieldKilowattHoursPerKilowatt, "yieldKilowattHoursPerKilowatt");
        require(
                slopeDegrees >= 0 && slopeDegrees <= VERTICAL_DEGREES,
                "slopeDegrees must be from 0 to 90 but was " + slopeDegrees);
        Objects.requireNonNull(directionDegrees, "directionDegrees must not be null");
        directionDegrees.ifPresent(direction -> require(
                direction >= 0 && direction < FULL_CIRCLE_DEGREES,
                "directionDegrees must be from 0 to below 360 but was " + direction));
        boolean flat = slopeDegrees < FLAT_BELOW_DEGREES;
        require(
                flat == directionDegrees.isEmpty(),
                "only a flat side has no direction but the slope was " + slopeDegrees + " and the direction "
                        + directionDegrees);
    }

    private static void requireFiniteAndPositive(double value, String name) {
        require(Double.isFinite(value) && value > 0, name + " must be finite and above 0 but was " + value);
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalArgumentException(message);
        }
    }
}
