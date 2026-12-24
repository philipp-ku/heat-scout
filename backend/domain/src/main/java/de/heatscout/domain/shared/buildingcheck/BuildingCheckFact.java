package de.heatscout.domain.shared.buildingcheck;

/** What a source says about the buildings of an area; one immutable type per fact (ADR-0015). */
public sealed interface BuildingCheckFact permits HeatPumpPotential {

    /** Returns the kind of the fact. */
    BuildingCheckKind kind();
}
