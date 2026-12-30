package de.myheatplan.domain.buildingcheck;

import java.util.Optional;

/** TDD stub (#193): the validation is missing. */
public record RoofSideGroup(
        Optional<CompassDirection> direction,
        int slopeFromDegrees,
        int slopeToDegrees,
        int powerSharePercent,
        Optional<RoofRating> rating) {}
