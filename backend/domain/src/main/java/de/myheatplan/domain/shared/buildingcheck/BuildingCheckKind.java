package de.myheatplan.domain.shared.buildingcheck;

/** Kind of a building check fact; the area key of a source is unique only within a kind (ADR-0015). */
public enum BuildingCheckKind {
    HEAT_PUMP_GROUND_SOURCE,
    HEAT_PUMP_AIR_SOURCE,
    BUILDING_TYPE,
    BUILDING_AGE,
    GEOTHERMAL_PERMISSION,
    SOLAR_POTENTIAL,
    GROUND_SOURCE_YIELD,
    HEATING_MIX;

    /** Returns whether a fact of this kind describes a single building and not an area (ADR-0016). */
    public boolean describesSingleBuilding() {
        return switch (this) {
            case SOLAR_POTENTIAL -> true;
            case HEAT_PUMP_GROUND_SOURCE,
                    HEAT_PUMP_AIR_SOURCE,
                    BUILDING_TYPE,
                    BUILDING_AGE,
                    GEOTHERMAL_PERMISSION,
                    GROUND_SOURCE_YIELD,
                    HEATING_MIX -> false;
        };
    }
}
