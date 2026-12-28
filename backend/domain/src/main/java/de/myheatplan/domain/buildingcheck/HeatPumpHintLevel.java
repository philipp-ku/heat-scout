package de.myheatplan.domain.buildingcheck;

/**
 * Level of the heat pump hint (US-303, R-013). There is no level "unsuitable", because area data cannot rule out a heat
 * pump.
 */
public enum HeatPumpHintLevel {
    /** A heat pump is usually a realistic option here. */
    GOOD_CONDITIONS,
    /** Possible, but the building needs a closer look. */
    POSSIBLE,
    /** More effort is likely and needs an individual check. */
    MORE_COMPLEX
}
