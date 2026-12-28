package de.myheatplan.domain.shared.buildingcheck;

import java.util.Objects;
import java.util.Optional;

/**
 * Calculated solar capacity of the roof of one building.
 *
 * @param peakPowerKilowatts possible power in kWp; 0 means no suitable roof area
 * @param suitableAreaSquareMetres roof area that is suitable for solar modules in m²; can be above 0 without any
 *     power, and is empty if the source gives no usable area
 */
public record SolarCapacity(double peakPowerKilowatts, Optional<Double> suitableAreaSquareMetres) {

    public SolarCapacity {
        requireFiniteAndNotNegative(peakPowerKilowatts, "peakPowerKilowatts");
        Objects.requireNonNull(suitableAreaSquareMetres, "suitableAreaSquareMetres must not be null");
        suitableAreaSquareMetres.ifPresent(area -> requireFiniteAndNotNegative(area, "suitableAreaSquareMetres"));
    }

    /** Returns whether the roof has a suitable area, which means a power above 0. */
    public boolean hasSuitableRoofArea() {
        return peakPowerKilowatts > 0;
    }

    private static void requireFiniteAndNotNegative(double value, String name) {
        if (!Double.isFinite(value) || value < 0) {
            throw new IllegalArgumentException(name + " must be finite and not negative but was " + value);
        }
    }
}
