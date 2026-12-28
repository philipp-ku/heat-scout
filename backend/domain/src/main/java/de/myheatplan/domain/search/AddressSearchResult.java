package de.myheatplan.domain.search;

import java.util.List;
import java.util.Objects;

/**
 * Result of an address search.
 *
 * @param kind kind of the result
 * @param addresses exactly one address for {@code MATCH}, at least one ranked address for {@code CANDIDATES}, none
 *     for {@code NOT_FOUND} and {@code OUTSIDE_COVERAGE}
 */
public record AddressSearchResult(AddressSearchResultKind kind, List<AddressMatch> addresses) {

    public AddressSearchResult {
        Objects.requireNonNull(kind, "kind must not be null");
        addresses = List.copyOf(addresses);
        requireAddressCountMatchingKind(kind, addresses.size());
    }

    /** Returns the result for the one address that matches the query. */
    public static AddressSearchResult match(AddressMatch address) {
        return new AddressSearchResult(AddressSearchResultKind.MATCH, List.of(address));
    }

    /** Returns the result for ranked addresses that resemble the query, best first. */
    public static AddressSearchResult candidates(List<AddressMatch> addresses) {
        return new AddressSearchResult(AddressSearchResultKind.CANDIDATES, addresses);
    }

    /** Returns the result for a query that no address resembles. */
    public static AddressSearchResult notFound() {
        return new AddressSearchResult(AddressSearchResultKind.NOT_FOUND, List.of());
    }

    /** Returns the result for a query with a postcode outside the covered cities. */
    public static AddressSearchResult outsideCoverage() {
        return new AddressSearchResult(AddressSearchResultKind.OUTSIDE_COVERAGE, List.of());
    }

    private static void requireAddressCountMatchingKind(AddressSearchResultKind kind, int count) {
        boolean valid = switch (kind) {
            case MATCH -> count == 1;
            case CANDIDATES -> count > 0;
            case NOT_FOUND, OUTSIDE_COVERAGE -> count == 0;
        };
        if (!valid) {
            throw new IllegalArgumentException("the number of addresses does not match the result kind " + kind);
        }
    }
}
