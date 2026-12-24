package de.heatscout.usecases.search;

import de.heatscout.domain.search.LocatedAddress;
import de.heatscout.usecases.shared.LookupLocation;
import java.util.Optional;

/** Port: finds the nearest address of the active address index. STUB (#123, test-writer): the contract is missing. */
public interface NearestAddresses {

    Optional<LocatedAddress> nearest(LookupLocation location, NearestAddressDistance maximum);
}
