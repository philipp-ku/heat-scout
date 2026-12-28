package de.myheatplan.usecases.buildingcheck;

import de.myheatplan.domain.buildingcheck.FactCandidate;
import de.myheatplan.domain.shared.heatsupply.City;
import de.myheatplan.usecases.shared.BoundaryTolerance;
import de.myheatplan.usecases.shared.LookupLocation;
import java.util.List;

/** Port: finds the building check facts of a city around a location. */
public interface BuildingCheckCandidates {

    /**
     * Returns the facts of all areas of the city in active data versions that contain the location or lie within the
     * tolerance, also those without a value, in one consistent snapshot.
     */
    List<FactCandidate> within(LookupLocation location, City city, BoundaryTolerance tolerance);
}
