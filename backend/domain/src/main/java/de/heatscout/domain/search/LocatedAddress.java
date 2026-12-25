package de.heatscout.domain.search;

import de.heatscout.domain.shared.Wgs84Point;
import de.heatscout.domain.shared.address.Address;
import java.util.Objects;

/**
 * Address of the address index with its location (US-206).
 *
 * @param address the address
 * @param location location of the address
 */
public record LocatedAddress(Address address, Wgs84Point location) {

    public LocatedAddress {
        Objects.requireNonNull(address, "address must not be null");
        Objects.requireNonNull(location, "location must not be null");
    }
}
