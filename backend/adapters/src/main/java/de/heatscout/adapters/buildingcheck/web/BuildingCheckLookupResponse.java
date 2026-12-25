package de.heatscout.adapters.buildingcheck.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import de.heatscout.domain.shared.heatsupply.City;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Result of a building check lookup with one field per fact (#104, decision 1); facts of the other city are omitted.
 *
 * @param city city of the request
 * @param heatPumpGroundSource potential of ground-source heat pumps, or {@code null} outside Hamburg
 * @param heatPumpAirSource potential of air-source heat pumps, or {@code null} outside Hamburg
 * @param buildingType predominant building type, or {@code null} outside Berlin
 * @param buildingAge predominant building age, or {@code null} outside Berlin
 * @param heatPumpHint STUB of the test phase of #108: heat pump hint, or {@code null} outside Berlin
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(
        description = "Result of a building check lookup. It has one field for every fact that exists for the city;"
                + " facts of the other city are omitted.")
public record BuildingCheckLookupResponse(
        @Schema(description = "City of the request.", requiredMode = Schema.RequiredMode.REQUIRED)
        City city,

        @Schema(description = "Potential of ground-source heat pumps; only for HAMBURG.")
        HeatPumpPotentialResponse heatPumpGroundSource,

        @Schema(description = "Potential of air-source heat pumps; only for HAMBURG.")
        HeatPumpPotentialResponse heatPumpAirSource,

        @Schema(description = "Predominant building type; only for BERLIN.")
        BuildingTypeResponse buildingType,

        @Schema(description = "Predominant building age; only for BERLIN.")
        BuildingAgeResponse buildingAge,

        HeatPumpHintResponse heatPumpHint) {}
