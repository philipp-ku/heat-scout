package de.myheatplan.adapters.buildingcheck.web;

import de.myheatplan.domain.buildingcheck.CompassDirection;
import de.myheatplan.domain.buildingcheck.RoofRating;

/** TDD stub (#193): the OpenAPI documentation and the omission of absent fields are missing. */
public record RoofSideGroupResponse(
        CompassDirection direction,
        int slopeFromDegrees,
        int slopeToDegrees,
        int powerSharePercent,
        RoofRating rating) {}
