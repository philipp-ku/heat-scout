package de.myheatplan.usecases.search;

import de.myheatplan.domain.search.LocatedAddress;
import de.myheatplan.usecases.shared.LookupLocation;
import java.util.Optional;

/** Port: finds the nearest address of the active address index. */
public interface NearestAddresses {

    /**
     * Returns the address of the active data versions of all cities with the smallest distance to the location, or
     * nothing if none lies within the maximum distance, which is inclusive. Among addresses at the same distance the
     * same one is always returned.
     */
    Optional<LocatedAddress> nearest(LookupLocation location, NearestAddressDistance maximum);
}
