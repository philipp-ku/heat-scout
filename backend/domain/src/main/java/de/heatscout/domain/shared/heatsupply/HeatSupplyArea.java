package de.heatscout.domain.shared.heatsupply;

import java.util.List;

/** Heat supply area of a city with its outlook statements; identified by its source reference. */
public record HeatSupplyArea(City city, SourceReference sourceRef, List<SupplyStatement> outlook) {
    // Stub for TDD (#22): validation to be implemented
}
