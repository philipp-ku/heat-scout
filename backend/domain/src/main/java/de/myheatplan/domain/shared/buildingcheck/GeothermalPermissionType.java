package de.myheatplan.domain.shared.buildingcheck;

/** Whether geothermal use is permitted in an area and with which measures; every value of the source (US-305). */
public enum GeothermalPermissionType {
    NO_FURTHER_MEASURES,
    FIRST_BOREHOLE_SUPERVISED,
    ALL_BOREHOLES_SUPERVISED_AND_MONITORED,
    NOT_PERMITTED,
    WATER
}
