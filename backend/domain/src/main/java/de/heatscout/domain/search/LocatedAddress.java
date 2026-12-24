package de.heatscout.domain.search;

import de.heatscout.domain.shared.Wgs84Point;
import de.heatscout.domain.shared.address.Address;

/** STUB (#123, test-writer): the null checks are missing. */
public record LocatedAddress(Address address, Wgs84Point location) {}
