package de.heatscout.usecases.search;

import de.heatscout.domain.search.AreaCandidate;
import java.util.List;

/** Port: finds the heat supply areas around a location. */
public interface HeatSupplyAreaCandidates {

    /**
     * Returns all areas of the active data versions that contain the location or lie within the tolerance, with
     * their full outlook, in one consistent snapshot.
     */
    List<AreaCandidate> within(LookupLocation location, BoundaryTolerance tolerance);
}
