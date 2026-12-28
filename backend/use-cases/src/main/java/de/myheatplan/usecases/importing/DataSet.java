package de.myheatplan.usecases.importing;

/** Data set of a source; a source and a data set together identify what a data version belongs to (ADR-0015). */
public enum DataSet {
    HEAT_SUPPLY_AREAS,
    ADDRESSES,
    HEAT_PUMP_POTENTIAL,
    BUILDINGS,
    GEOTHERMAL_PERMISSION,
    SOLAR_POTENTIAL,
    GROUND_SOURCE_YIELD,
    HEATING_MIX
}
