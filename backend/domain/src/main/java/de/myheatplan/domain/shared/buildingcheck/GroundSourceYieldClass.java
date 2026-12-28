package de.myheatplan.domain.shared.buildingcheck;

/**
 * How much heat the ground gives in watts per metre of borehole (W/m); every class of the source (US-307). The lower
 * bound is exclusive and the upper bound inclusive.
 */
public enum GroundSourceYieldClass {
    UP_TO_25,
    FROM_25_TO_30,
    FROM_30_TO_35,
    FROM_35_TO_40,
    FROM_40_TO_45,
    ABOVE_45
}
