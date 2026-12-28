package de.myheatplan.adapters.buildingcheck.web;

import de.myheatplan.adapters.shared.web.GeoJsonGeometry;
import de.myheatplan.domain.shared.heatsupply.City;
import io.swagger.v3.oas.annotations.media.Schema;
import tools.jackson.databind.annotation.JsonDeserialize;

/**
 * Body of a building check lookup; the location is sent only in the body, never in the URL (ADR-0013).
 *
 * @param location the location to look up
 * @param city city of the address at the location
 */
@Schema(description = "Location to look up and the city of its address.")
public record BuildingCheckLookupRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) GeoJsonGeometry location,

        @Schema(
                description = "City of the address; it decides which facts the response contains.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @JsonDeserialize(using = StrictCityDeserializer.class)
        City city) {}
