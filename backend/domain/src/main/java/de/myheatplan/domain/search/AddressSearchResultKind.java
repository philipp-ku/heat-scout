package de.myheatplan.domain.search;

/** Kind of the result of an address search (US-201, US-204). */
public enum AddressSearchResultKind {
    /** Exactly one address matches the query. */
    MATCH,
    /** One or more ranked addresses resemble the query. */
    CANDIDATES,
    /** No address of the covered cities resembles the query. */
    NOT_FOUND,
    /** The query names a postcode that the address index does not cover (Q-023). */
    OUTSIDE_COVERAGE
}
