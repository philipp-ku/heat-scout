package de.myheatplan.domain.buildingcheck;

import java.util.Optional;

/** Reason of the heat pump hint (US-303), one per rule B1 to B7 of R-013 and in their order. */
public enum HeatPumpHintReason {
    /** B1: mostly houses, mostly built from 1979 on. */
    HOUSES_FROM_1979(HeatPumpHintLevel.GOOD_CONDITIONS),
    /** B2: mostly houses, older or of various ages. */
    HOUSES_OLDER_OR_MIXED_AGE(HeatPumpHintLevel.GOOD_CONDITIONS),
    /** B3: mostly apartment buildings, mostly built from 1979 on. */
    APARTMENTS_FROM_1979(HeatPumpHintLevel.POSSIBLE),
    /** B4: mostly apartment buildings, older or of various ages. */
    APARTMENTS_OLDER_OR_MIXED_AGE(HeatPumpHintLevel.MORE_COMPLEX),
    /** B5: mostly non-residential buildings. */
    NON_RESIDENTIAL_BUILDINGS,
    /** B6: the building type is stated as unknown or missing. */
    BUILDING_TYPE_UNKNOWN,
    /** B7: residential buildings whose age is missing, or stated by the source as "no residential buildings". */
    BUILDING_AGE_UNKNOWN;

    private final Optional<HeatPumpHintLevel> level;

    HeatPumpHintReason() {
        this.level = Optional.empty();
    }

    HeatPumpHintReason(HeatPumpHintLevel level) {
        this.level = Optional.of(level);
    }

    /** Returns the level of the rule; empty if the data do not support a statement. */
    public Optional<HeatPumpHintLevel> level() {
        return level;
    }
}
