package de.heatscout.domain.buildingcheck;

import java.util.Optional;

/** STUB of the test phase of #108: reason of the heat pump hint, one per rule B1 to B7 of R-013. */
public enum HeatPumpHintReason {
    HOUSES_FROM_1979,
    HOUSES_OLDER_OR_MIXED_AGE,
    APARTMENTS_FROM_1979,
    APARTMENTS_OLDER_OR_MIXED_AGE,
    NON_RESIDENTIAL_BUILDINGS,
    BUILDING_TYPE_UNKNOWN,
    BUILDING_AGE_UNKNOWN;

    /** STUB: replaced by the implementation of #108. */
    public Optional<HeatPumpHintLevel> level() {
        throw new UnsupportedOperationException("stub of #108: level() is not implemented yet");
    }
}
