package de.myheatplan.usecases.buildingcheck;

import de.myheatplan.domain.buildingcheck.BuildingCheckResult;
import de.myheatplan.domain.buildingcheck.FactSelectionRule;
import de.myheatplan.domain.shared.heatsupply.City;
import de.myheatplan.usecases.shared.BoundaryTolerance;
import de.myheatplan.usecases.shared.LookupLocation;

/**
 * Use case: looks up the building check facts of a city at a location (US-301, US-302, US-304, US-305,
 * US-306, US-307). It does not log the location (NFR-001, NFR-002).
 */
public final class LookUpBuildingCheck {

    private final BuildingCheckCandidates candidates;
    private final BoundaryTolerance tolerance;

    public LookUpBuildingCheck(BuildingCheckCandidates candidates, BoundaryTolerance tolerance) {
        this.candidates = candidates;
        this.tolerance = tolerance;
    }

    /** Finds the candidates within the configured tolerance and applies the rule for the area of each fact. */
    public BuildingCheckResult lookUp(LookupLocation location, City city) {
        return FactSelectionRule.select(city, candidates.within(location, city, tolerance));
    }
}
