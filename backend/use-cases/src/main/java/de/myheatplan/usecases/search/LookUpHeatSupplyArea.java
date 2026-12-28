package de.myheatplan.usecases.search;

import de.myheatplan.domain.search.AreaLookupResult;
import de.myheatplan.domain.search.BoundaryRule;
import de.myheatplan.usecases.shared.BoundaryTolerance;
import de.myheatplan.usecases.shared.LookupLocation;

/**
 * Use case: looks up the heat supply areas at a location (US-202, US-203). It does not log the location (NFR-001,
 * NFR-002).
 */
public final class LookUpHeatSupplyArea {

    private final HeatSupplyAreaCandidates candidates;
    private final BoundaryTolerance tolerance;

    public LookUpHeatSupplyArea(HeatSupplyAreaCandidates candidates, BoundaryTolerance tolerance) {
        this.candidates = candidates;
        this.tolerance = tolerance;
    }

    /** Finds the candidates within the configured tolerance and applies the boundary rules of Q-005. */
    public AreaLookupResult lookUp(LookupLocation location) {
        return BoundaryRule.select(candidates.within(location, tolerance));
    }
}
