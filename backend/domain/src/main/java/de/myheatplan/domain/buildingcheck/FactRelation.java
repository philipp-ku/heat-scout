package de.myheatplan.domain.buildingcheck;

/** Relation of the area of a looked-up fact to the location (ADR-0015). */
public enum FactRelation {
    /** The area contains the location, including its boundary. */
    CONTAINS,
    /** No area contains the location; this is the nearest area within the boundary tolerance. */
    NEAREST
}
