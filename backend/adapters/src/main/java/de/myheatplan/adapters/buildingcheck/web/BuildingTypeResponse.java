package de.myheatplan.adapters.buildingcheck.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import de.myheatplan.domain.buildingcheck.FactRelation;
import de.myheatplan.domain.shared.buildingcheck.BuildingTypeCategory;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Predominant building type of the area at a location; without a value, only the status is present.
 *
 * @param status whether there is a value
 * @param category the building type, or {@code null}
 * @param relation relation of the area to the location, or {@code null}
 * @param source source of the value, or {@code null}
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Predominant building type of the area at the location.")
public record BuildingTypeResponse(
        @Schema(
                description = "AVAILABLE: the fact has a value. NO_INFORMATION: there is no value for the location;"
                        + " all other fields are omitted.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        FactStatus status,

        @Schema(description = "Building type as stated by the source; UNKNOWN is a value of the source.")
        BuildingTypeCategory category,

        @Schema(
                description = "CONTAINS: the area of the value contains the location. NEAREST: no area contains the"
                        + " location, the value is that of the nearest area within the boundary tolerance.")
        FactRelation relation,

        @Schema(description = "Source of the value.") FactSourceResponse source) {}
