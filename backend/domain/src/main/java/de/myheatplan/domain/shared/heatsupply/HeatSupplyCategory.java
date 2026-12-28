package de.myheatplan.domain.shared.heatsupply;

/** Domain category of the heat supply of an area (ADR-0004). */
public enum HeatSupplyCategory {
    HEAT_NETWORK_EXISTING,
    HEAT_NETWORK_PLANNED,
    HEAT_NETWORK_POSSIBLE,
    DECENTRALISED,
    NO_RELEVANT_HEAT_DEMAND,
    NO_INFORMATION,
    UNKNOWN
}
