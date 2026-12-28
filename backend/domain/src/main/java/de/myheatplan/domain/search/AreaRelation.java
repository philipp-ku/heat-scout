package de.myheatplan.domain.search;

/** Relation of a looked-up area to the location (Q-005). */
public enum AreaRelation {
    /** The area contains the location, including its boundary. */
    CONTAINS,
    /** No area contains the location; this is the nearest area within the boundary tolerance. */
    NEAREST,
    /** A further area within the boundary tolerance with a category profile not shown yet. */
    NEARBY
}
