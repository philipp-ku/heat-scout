package de.myheatplan.domain.search;

/** Kind of a lookup result (Q-005). */
public enum LookupResultKind {
    /** An area contains the location. */
    INSIDE,
    /** No area contains the location, but an area lies within the boundary tolerance. */
    NEAREST,
    /** No area contains the location or lies within the boundary tolerance. */
    NO_INFORMATION
}
