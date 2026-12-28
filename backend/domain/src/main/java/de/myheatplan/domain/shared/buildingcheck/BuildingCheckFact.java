package de.myheatplan.domain.shared.buildingcheck;

/**
 * What a source says about the buildings of an area (ADR-0015) or about a single building (ADR-0016); one immutable
 * type per fact.
 */
public sealed interface BuildingCheckFact
        permits HeatPumpPotential,
                BuildingType,
                BuildingAge,
                GeothermalPermission,
                SolarPotential,
                GroundSourceYield,
                HeatingMix {

    /** Returns the kind of the fact. */
    BuildingCheckKind kind();

    /**
     * Returns whether the source gives a usable value. Values such as unknown, mixed, no residential buildings and 0
     * percent are values.
     */
    boolean hasValue();
}
