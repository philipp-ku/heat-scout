package de.myheatplan.adapters.search.web;

import de.myheatplan.adapters.shared.web.GeoJsonGeometry;
import de.myheatplan.domain.shared.Wgs84Point;
import de.myheatplan.domain.shared.address.Address;
import java.util.List;

/** Maps an address and its location to the DTO that the address search and the nearest address share. */
public final class FoundAddressMapper {

    private static final String POINT = "Point";

    /** Returns the DTO of the address with its location as a GeoJSON point. */
    public FoundAddressResponse toFoundAddress(Address address, Wgs84Point location) {
        return new FoundAddressResponse(
                formatted(address),
                address.street(),
                address.houseNumber(),
                address.houseNumberSuffix().orElse(null),
                address.postcode(),
                address.district(),
                address.city(),
                new GeoJsonGeometry(POINT, List.of(location.longitude(), location.latitude())));
    }

    private static String formatted(Address address) {
        return address.street() + " " + address.houseNumber()
                + address.houseNumberSuffix().orElse("") + ", " + address.postcode() + " "
                + address.city().displayName();
    }
}
