package de.myheatplan.domain.shared.buildingcheck;

/** Predominant building type of an area; every value of the source is kept (US-302). */
public enum BuildingTypeCategory {
    DETACHED_HOUSE,
    TERRACED_HOUSE,
    APARTMENT_BUILDING,
    /** The source does not say what separates it from {@link #APARTMENT_BUILDING} (Q-027). */
    LARGE_APARTMENT_BUILDING,
    NON_RESIDENTIAL_BUILDING,
    /** Stated as unknown by the source, which is not the same as a missing value (Q-027). */
    UNKNOWN
}
