package de.myheatplan.domain.shared.buildingcheck;

/** Predominant building age of the residential buildings of an area; every value of the source is kept (US-302). */
public enum BuildingAgeClass {
    BEFORE_1919,
    FROM_1919_TO_1948,
    FROM_1949_TO_1978,
    FROM_1979_TO_1990,
    FROM_1991_TO_2000,
    FROM_2001_TO_2010,
    FROM_2011_TO_2019,
    SINCE_2020,
    /** Residential buildings of various ages without a predominant one. */
    MIXED,
    NO_RESIDENTIAL_BUILDINGS
}
