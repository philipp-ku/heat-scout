package de.heatscout.adapters.buildingcheck.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import de.heatscout.domain.shared.heatsupply.City;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Result of a building check lookup with one field per fact (#104, decision 1) and, for Berlin, the heat pump
 * hint (US-303); fields of the other city are omitted.
 *
 * @param city city of the request
 * @param heatPumpGroundSource potential of ground-source heat pumps, or {@code null} outside Hamburg
 * @param heatPumpAirSource potential of air-source heat pumps, or {@code null} outside Hamburg
 * @param heatingMix how the buildings of the area are heated (US-304), or {@code null} outside Hamburg
 * @param buildingType predominant building type, or {@code null} outside Berlin
 * @param buildingAge predominant building age, or {@code null} outside Berlin
 * @param geothermalPermission what the source says about the permission of geothermal use (US-305), or {@code null}
 *     outside Berlin
 * @param groundSourceYield how much heat the ground gives to borehole heat exchangers (US-307), or {@code null} outside
 *     Berlin
 * @param solarPotential solar potential of the building that contains the location (US-306), or {@code null} outside
 *     Berlin
 * @param heatPumpHint heat pump hint derived from type and age (US-303), or {@code null} outside Berlin
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(
        description = "Result of a building check lookup. It has one field for every fact that exists for the city,"
                + " and for BERLIN also the heat pump hint; fields of the other city are omitted.")
public record BuildingCheckLookupResponse(
        @Schema(description = "City of the request.", requiredMode = Schema.RequiredMode.REQUIRED)
        City city,

        @Schema(description = "Potential of ground-source heat pumps; only for HAMBURG.")
        HeatPumpPotentialResponse heatPumpGroundSource,

        @Schema(description = "Potential of air-source heat pumps; only for HAMBURG.")
        HeatPumpPotentialResponse heatPumpAirSource,

        @Schema(description = "How the buildings of the area are heated, not the single building; only for HAMBURG.")
        HeatingMixResponse heatingMix,

        @Schema(description = "Predominant building type; only for BERLIN.")
        BuildingTypeResponse buildingType,

        @Schema(description = "Predominant building age; only for BERLIN.")
        BuildingAgeResponse buildingAge,

        @Schema(
                description = "Whether geothermal use can be permitted, for orientation only and not a permit; only for"
                        + " BERLIN.")
        GeothermalPermissionResponse geothermalPermission,

        @Schema(
                description = "How much heat the ground gives to borehole heat exchangers; it does not imply that"
                        + " geothermal use is permitted; only for BERLIN.")
        GroundSourceYieldResponse groundSourceYield,

        @Schema(
                description = "Solar potential of the building that contains the location, not of an area; only for"
                        + " BERLIN.")
        SolarPotentialResponse solarPotential,

        @Schema(
                description =
                        "Heat pump suitability hint derived from buildingType and buildingAge; only for BERLIN and"
                                + " always present there.")
        HeatPumpHintResponse heatPumpHint) {}
