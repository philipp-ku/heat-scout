package de.heatscout.domain.shared.buildingcheck;

/**
 * Calculated solar capacity of the roof of one building.
 *
 * <p>STUB for #146: the validation is missing and belongs to the implementation.
 *
 * @param suitableAreaSquareMetres roof area that is suitable for solar modules in m²
 * @param moduleCount number of standard modules that fit on the roof; 0 means no suitable roof area
 * @param peakPowerKilowatts possible power in kWp
 */
public record SolarCapacity(double suitableAreaSquareMetres, int moduleCount, double peakPowerKilowatts) {}
