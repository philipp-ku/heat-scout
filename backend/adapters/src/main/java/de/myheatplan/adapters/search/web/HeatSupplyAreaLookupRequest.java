package de.myheatplan.adapters.search.web;

import de.myheatplan.adapters.shared.web.GeoJsonGeometry;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Body of a heat supply area lookup; the location is sent only in the body, never in the URL (ADR-0013).
 *
 * @param location the location to look up
 */
@Schema(description = "Location to look up.")
public record HeatSupplyAreaLookupRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) GeoJsonGeometry location) {}
