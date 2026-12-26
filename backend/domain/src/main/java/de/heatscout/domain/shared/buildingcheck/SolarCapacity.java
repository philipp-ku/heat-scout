package de.heatscout.domain.shared.buildingcheck;

import java.util.Optional;

/**
 * Calculated solar capacity of the roof of one building.
 *
 * @param peakPowerKilowatts possible power in kWp; 0 means no suitable roof area
 * @param suitableAreaSquareMetres roof area that is suitable for solar modules in m²; can be above 0 without any
 *     power, and is empty if the source gives no usable area
 */
public record SolarCapacity(double peakPowerKilowatts, Optional<Double> suitableAreaSquareMetres) {

    // STUB for #159: the area is not checked yet.
    public SolarCapacity {
        requireFiniteAndNotNegative(peakPowerKilowatts, "peakPowerKilowatts");
    }

    /** Returns whether the roof has a suitable area, which means a power above 0. */
    public boolean hasSuitableRoofArea() {
        throw new UnsupportedOperationException("STUB for #159");
    }

    private static void requireFiniteAndNotNegative(double value, String name) {
        if (!Double.isFinite(value) || value < 0) {
            throw new IllegalArgumentException(name + " must be finite and not negative but was " + value);
        }
    }
}
