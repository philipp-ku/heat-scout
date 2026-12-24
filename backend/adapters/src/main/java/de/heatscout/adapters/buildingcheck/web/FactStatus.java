package de.heatscout.adapters.buildingcheck.web;

/** Whether a fact of the building check has a value (ADR-0015, decision 3). */
public enum FactStatus {
    /** The fact has a value, its relation and its source. */
    AVAILABLE,
    /** There is no value for the location; the fact has no other fields. */
    NO_INFORMATION
}
