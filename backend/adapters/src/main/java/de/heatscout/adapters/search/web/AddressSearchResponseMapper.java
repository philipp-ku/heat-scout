package de.heatscout.adapters.search.web;

import de.heatscout.adapters.shared.web.GeoJsonGeometry;
import de.heatscout.domain.search.AddressMatch;
import de.heatscout.domain.search.AddressSearchResult;
import de.heatscout.domain.shared.address.Address;
import java.util.List;

/** Maps the domain result of an address search to the response DTOs. */
public final class AddressSearchResponseMapper {

    private static final String POINT = "Point";

    /** Returns the response for the given search result. */
    public AddressSearchResponse toResponse(AddressSearchResult result) {
        return new AddressSearchResponse(
                result.kind(),
                result.addresses().stream()
                        .map(AddressSearchResponseMapper::toFoundAddress)
                        .toList());
    }

    private static FoundAddressResponse toFoundAddress(AddressMatch match) {
        Address address = match.address();
        String suffix = address.houseNumberSuffix().orElse(null);
        return new FoundAddressResponse(
                formatted(address),
                address.street(),
                address.houseNumber(),
                suffix,
                address.postcode(),
                address.district(),
                address.city(),
                new GeoJsonGeometry(
                        POINT,
                        List.of(match.location().longitude(), match.location().latitude())));
    }

    private static String formatted(Address address) {
        return address.street() + " " + address.houseNumber()
                + address.houseNumberSuffix().orElse("") + ", " + address.postcode() + " "
                + address.city().displayName();
    }
}
