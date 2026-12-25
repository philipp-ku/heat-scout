package de.heatscout.domain.shared.buildingcheck;

import java.util.Optional;

/** STUB (#144): without validation, so that the tests compile. */
public record GroundSourceYield(
        Optional<GroundSourceYieldClass> yieldClass, int boreholeDepthMetres, int operatingHoursPerYear)
        implements BuildingCheckFact {

    @Override
    public BuildingCheckKind kind() {
        throw new UnsupportedOperationException("STUB (#144)");
    }

    @Override
    public boolean hasValue() {
        throw new UnsupportedOperationException("STUB (#144)");
    }
}
