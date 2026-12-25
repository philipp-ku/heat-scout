package de.heatscout.domain.shared.buildingcheck;

/**
 * Calculated solar capacity of the roof of one building.
 *
 * @param suitableAreaSquareMetres roof area that is suitable for solar modules in m²; can be above 0 without any module
 * @param moduleCount number of standard modules that fit on the roof; 0 means no suitable roof area
 * @param peakPowerKilowatts possible power in kWp
 */
public record SolarCapacity(double suitableAreaSquareMetres, int moduleCount, double peakPowerKilowatts) {

    public SolarCapacity {
        requireFiniteAndNotNegative(suitableAreaSquareMetres, "suitableAreaSquareMetres");
        requireFiniteAndNotNegative(moduleCount, "moduleCount");
        requireFiniteAndNotNegative(peakPowerKilowatts, "peakPowerKilowatts");
    }

    /** Returns whether the roof has a suitable area, which means at least one module. STUB for #141. */
    public boolean hasSuitableRoofArea() {
        throw new UnsupportedOperationException("STUB for #141");
    }

    private static void requireFiniteAndNotNegative(double value, String name) {
        if (!Double.isFinite(value) || value < 0) {
            throw new IllegalArgumentException(name + " must be finite and not negative but was " + value);
        }
    }
}
