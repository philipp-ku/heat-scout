package de.myheatplan.usecases.importing;

import de.myheatplan.domain.shared.address.Address;
import java.util.Objects;

/** An address read from a source together with its point geometry in the CRS of the source. */
public record ImportedAddress(Address address, AreaGeometry geometry) {

    public ImportedAddress {
        Objects.requireNonNull(address, "address must not be null");
        Objects.requireNonNull(geometry, "geometry must not be null");
    }
}
