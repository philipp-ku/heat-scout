package de.myheatplan.adapters.buildingcheck.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import de.myheatplan.domain.buildingcheck.FactRelation;
import de.myheatplan.domain.shared.buildingcheck.BuildingAgeClass;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Predominant building age of the area at a location; without a value, only the status is present.
 *
 * @param status whether there is a value
 * @param ageClass the age class, or {@code null}
 * @param relation relation of the area to the location, or {@code null}
 * @param source source of the value, or {@code null}
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Predominant age of the residential buildings of the area at the location.")
public record BuildingAgeResponse(
        @Schema(
                description = "AVAILABLE: the fact has a value. NO_INFORMATION: there is no value for the location;"
                        + " all other fields are omitted.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        FactStatus status,

        @Schema(
                description = "Age class as stated by the source; MIXED and NO_RESIDENTIAL_BUILDINGS are values of the"
                        + " source.")
        BuildingAgeClass ageClass,

        @Schema(
                description = "CONTAINS: the area of the value contains the location. NEAREST: no area contains the"
                        + " location, the value is that of the nearest area within the boundary tolerance.")
        FactRelation relation,

        @Schema(description = "Source of the value.") FactSourceResponse source) {}
