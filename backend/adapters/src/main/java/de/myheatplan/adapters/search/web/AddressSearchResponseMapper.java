package de.myheatplan.adapters.search.web;

import de.myheatplan.domain.search.AddressSearchResult;

/** Maps the domain result of an address search to the response DTOs. */
public final class AddressSearchResponseMapper {

    private final FoundAddressMapper addressMapper = new FoundAddressMapper();

    /** Returns the response for the given search result. */
    public AddressSearchResponse toResponse(AddressSearchResult result) {
        return new AddressSearchResponse(
                result.kind(),
                result.addresses().stream()
                        .map(match -> addressMapper.toFoundAddress(match.address(), match.location()))
                        .toList());
    }
}
