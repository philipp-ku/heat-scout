package de.myheatplan.adapters.buildingcheck.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import de.myheatplan.domain.buildingcheck.FactRelation;
import de.myheatplan.domain.shared.buildingcheck.GroundSourceYieldClass;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * How much heat the ground at a location gives to borehole heat exchangers (US-307); without a value, only the status is
 * present. A value does not imply that geothermal use is permitted.
 *
 * @param status whether there is a value
 * @param yieldClass the class in W/m, or {@code null}
 * @param boreholeDepthMetres depth of the boreholes in metres the class is valid for, or {@code null}
 * @param operatingHoursPerYear operating hours of the heat pump per year the class is valid for, or {@code null}
 * @param relation relation of the area to the location, or {@code null}
 * @param source source of the value, or {@code null}
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(
        description = "How much heat the ground in the area at the location gives to borehole heat exchangers. A value"
                + " does not imply that geothermal use is permitted, see geothermalPermission. The city calculated it"
                + " for a detached house with two boreholes of 100 m each; it is orientation, not advice.")
public record GroundSourceYieldResponse(
        @Schema(
                description = "AVAILABLE: the fact has a value. NO_INFORMATION: there is no value for the location;"
                        + " all other fields are omitted.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        FactStatus status,

        @Schema(
                description = "Yield class in watts per metre of borehole (W/m). The lower bound is exclusive and the"
                        + " upper bound inclusive: FROM_30_TO_35 means over 30 and up to 35 W/m.")
        GroundSourceYieldClass yieldClass,

        @Schema(description = "Depth of each borehole in metres the class is valid for.")
        Integer boreholeDepthMetres,

        @Schema(description = "Operating hours of the heat pump per year the class is valid for.")
        Integer operatingHoursPerYear,

        @Schema(
                description = "CONTAINS: the area of the value contains the location. NEAREST: no area contains the"
                        + " location, the value is that of the nearest area within the boundary tolerance.")
        FactRelation relation,

        @Schema(description = "Source of the value.") FactSourceResponse source) {}
