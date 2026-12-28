package de.myheatplan.domain.shared.buildingcheck;

import java.util.Objects;
import java.util.Optional;

/**
 * How much heat the ground of an area gives to borehole heat exchangers. The class is valid only for the given depth
 * and operating hours, and it does not imply that geothermal use is permitted.
 *
 * @param yieldClass the class in W/m; empty if the source gives no usable class, for example for water
 * @param boreholeDepthMetres depth of the boreholes in metres the class is valid for
 * @param operatingHoursPerYear operating hours of the heat pump per year the class is valid for
 */
public record GroundSourceYield(
        Optional<GroundSourceYieldClass> yieldClass, int boreholeDepthMetres, int operatingHoursPerYear)
        implements BuildingCheckFact {

    public GroundSourceYield {
        Objects.requireNonNull(yieldClass, "yieldClass must not be null");
        requirePositive(boreholeDepthMetres, "boreholeDepthMetres");
        requirePositive(operatingHoursPerYear, "operatingHoursPerYear");
    }

    @Override
    public BuildingCheckKind kind() {
        return BuildingCheckKind.GROUND_SOURCE_YIELD;
    }

    @Override
    public boolean hasValue() {
        return yieldClass.isPresent();
    }

    private static void requirePositive(int value, String name) {
        if (value <= 0) {
            throw new IllegalArgumentException(name + " must be positive but was " + value);
        }
    }
}
