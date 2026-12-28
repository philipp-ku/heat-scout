package de.myheatplan.usecases.search;

import de.myheatplan.domain.search.LocatedAddress;
import de.myheatplan.usecases.shared.LookupLocation;
import java.util.Optional;

/**
 * Use case: finds the nearest address to a point on the map (US-206). It logs neither the location nor the address
 * (NFR-001, NFR-002).
 */
public final class FindNearestAddress {

    private final NearestAddresses addresses;
    private final NearestAddressDistance maximum;

    public FindNearestAddress(NearestAddresses addresses, NearestAddressDistance maximum) {
        this.addresses = addresses;
        this.maximum = maximum;
    }

    /** Finds the nearest address within the configured maximum distance; empty if there is none. */
    public Optional<LocatedAddress> find(LookupLocation location) {
        return addresses.nearest(location, maximum);
    }
}
