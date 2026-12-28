package de.myheatplan.usecases.search;

import de.myheatplan.domain.search.AreaCandidate;
import de.myheatplan.usecases.shared.BoundaryTolerance;
import de.myheatplan.usecases.shared.LookupLocation;
import java.util.List;

/** Port: finds the heat supply areas around a location. */
public interface HeatSupplyAreaCandidates {

    /**
     * Returns all areas of the active data versions that contain the location or lie within the tolerance, with
     * their full outlook, in one consistent snapshot.
     */
    List<AreaCandidate> within(LookupLocation location, BoundaryTolerance tolerance);
}
