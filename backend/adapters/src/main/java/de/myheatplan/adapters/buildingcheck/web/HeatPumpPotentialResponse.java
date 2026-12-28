package de.myheatplan.adapters.buildingcheck.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import de.myheatplan.domain.buildingcheck.FactRelation;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Heat pump potential of the area at a location; without a value, only the status is present.
 *
 * @param status whether there is a value
 * @param buildingSharePercent share of the buildings in whole percent, or {@code null}
 * @param relation relation of the area to the location, or {@code null}
 * @param source source of the value, or {@code null}
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Heat pump potential of the area at the location, for one type of heat pump.")
public record HeatPumpPotentialResponse(
        @Schema(
                description = "AVAILABLE: the fact has a value. NO_INFORMATION: there is no value for the location;"
                        + " all other fields are omitted.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        FactStatus status,

        @Schema(
                description = "Share of the buildings of the area that could theoretically be heated with this type of"
                        + " heat pump, in whole percent (0 to 100). 0 is a value.")
        Integer buildingSharePercent,

        @Schema(
                description = "CONTAINS: the area of the value contains the location. NEAREST: no area contains the"
                        + " location, the value is that of the nearest area within the boundary tolerance.")
        FactRelation relation,

        @Schema(description = "Source of the value.") FactSourceResponse source) {}
