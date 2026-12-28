package de.myheatplan.domain.search;

import de.myheatplan.domain.shared.Wgs84Point;
import de.myheatplan.domain.shared.address.Address;
import de.myheatplan.domain.shared.heatsupply.City;
import java.util.Optional;

/** Test support for the address search tests (#71): addresses and matches with readable defaults. */
final class SearchTestAddresses {

    static final Wgs84Point BERLIN_POINT = new Wgs84Point(13.39, 52.51);
    static final Wgs84Point HAMBURG_POINT = new Wgs84Point(9.99, 53.55);

    private SearchTestAddresses() {}

    static Address berlin(String street, int houseNumber, String postcode) {
        return berlin(street, houseNumber, Optional.empty(), postcode);
    }

    static Address berlin(String street, int houseNumber, Optional<String> suffix, String postcode) {
        return new Address(
                City.BERLIN,
                street + houseNumber + suffix.orElse("") + postcode,
                street,
                houseNumber,
                suffix,
                postcode,
                "Mitte",
                "Mitte");
    }

    static Address hamburg(String street, int houseNumber, String postcode, String district) {
        return new Address(
                City.HAMBURG,
                street + houseNumber + postcode,
                street,
                houseNumber,
                Optional.empty(),
                postcode,
                district,
                "Hamburg-Mitte");
    }

    static AddressMatch match(Address address, double similarity) {
        Wgs84Point location = address.city() == City.BERLIN ? BERLIN_POINT : HAMBURG_POINT;
        return new AddressMatch(address, location, similarity);
    }
}
