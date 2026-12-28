package de.myheatplan.adapters.search.web;

/** Kind of the result of a nearest address request (US-206). */
public enum NearestAddressResultKind {
    /** An address lies within the maximum distance. */
    FOUND,
    /** No address lies within the maximum distance. */
    NONE_NEARBY
}
