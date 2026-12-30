package de.myheatplan.adapters.buildingcheck.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import de.myheatplan.domain.buildingcheck.CompassDirection;
import de.myheatplan.domain.buildingcheck.RoofRating;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Roof sides of a building that face the same direction, or all its flat ones (US-308, ADR-0017).
 *
 * @param direction direction the sides face, or {@code null} for the flat ones
 * @param slopeFromDegrees smallest slope in whole degrees
 * @param slopeToDegrees largest slope in whole degrees
 * @param powerSharePercent share of the power of all sides in whole percent
 * @param rating how well the sides are placed, or {@code null}
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "All roof sides of the building that face the same direction, or all its flat roof sides.")
public record RoofSideGroupResponse(
        @Schema(description = "Compass direction that the roof sides face. Omitted for the flat roof sides.")
        CompassDirection direction,

        @Schema(
                description =
                        "Smallest slope of the roof sides in whole degrees, from 0 (horizontal) to 90" + " (vertical).",
                requiredMode = Schema.RequiredMode.REQUIRED)
        int slopeFromDegrees,

        @Schema(
                description = "Largest slope of the roof sides in whole degrees; equal to slopeFromDegrees if there is"
                        + " only one slope.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        int slopeToDegrees,

        @Schema(
                description = "Share of these roof sides in the power of all roof sides, in whole percent (0 to 100)."
                        + " 0 means less than 1 percent. Because of rounding, the shares may add up to slightly more or"
                        + " less than 100.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        int powerSharePercent,

        @Schema(
                description = "How well the roof sides are placed: their yearly yield per kWp compared with the best"
                        + " placed roof side in the city without shading. VERY_GOOD: from 90 percent. GOOD: from 75"
                        + " percent. LESS_GOOD: below. The limits are set by MyHeatPlan. Omitted for the flat roof"
                        + " sides, because modules on them can be aligned, and if there is no value of the city to"
                        + " compare with.")
        RoofRating rating) {}
