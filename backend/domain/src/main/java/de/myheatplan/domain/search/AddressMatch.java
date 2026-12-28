package de.myheatplan.domain.search;

import de.myheatplan.domain.shared.Wgs84Point;
import de.myheatplan.domain.shared.address.Address;
import java.util.Objects;

/**
 * Address found by the address search.
 *
 * @param address the found address
 * @param location location of the address
 * @param similarity trigram similarity between the query and the search text of the address, between 0 and 1
 */
public record AddressMatch(Address address, Wgs84Point location, double similarity) {

    public AddressMatch {
        Objects.requireNonNull(address, "address must not be null");
        Objects.requireNonNull(location, "location must not be null");
        if (!(similarity >= 0.0 && similarity <= 1.0)) {
            throw new IllegalArgumentException("similarity must be between 0 and 1");
        }
    }
}
