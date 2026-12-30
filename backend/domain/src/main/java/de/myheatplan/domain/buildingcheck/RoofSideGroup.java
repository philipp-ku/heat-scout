package de.myheatplan.domain.buildingcheck;

import java.util.Objects;
import java.util.Optional;

/**
 * All roof sides of a building that face the same direction, or all its flat ones (US-308, ADR-0017).
 *
 * @param direction direction the sides face; empty for the flat sides
 * @param slopeFromDegrees smallest slope in whole degrees, from 0 (horizontal) to 90 (vertical)
 * @param slopeToDegrees largest slope in whole degrees, at most 90
 * @param powerSharePercent share of the power of all sides in whole percent; 0 if it is less than 1 percent
 * @param rating how well the sides are placed; always empty for the flat sides, because modules on them can be aligned
 */
public record RoofSideGroup(
        Optional<CompassDirection> direction,
        int slopeFromDegrees,
        int slopeToDegrees,
        int powerSharePercent,
        Optional<RoofRating> rating) {

    private static final int VERTICAL_DEGREES = 90;
    private static final int WHOLE_PERCENT = 100;

    public RoofSideGroup {
        Objects.requireNonNull(direction, "direction must not be null");
        Objects.requireNonNull(rating, "rating must not be null");
        require(
                0 <= slopeFromDegrees && slopeFromDegrees <= slopeToDegrees && slopeToDegrees <= VERTICAL_DEGREES,
                "slopes must be ascending from 0 to 90 but were " + slopeFromDegrees + " and " + slopeToDegrees);
        require(
                0 <= powerSharePercent && powerSharePercent <= WHOLE_PERCENT,
                "powerSharePercent must be from 0 to 100 but was " + powerSharePercent);
        require(direction.isPresent() || rating.isEmpty(), "flat sides have no rating but it was " + rating);
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalArgumentException(message);
        }
    }
}
