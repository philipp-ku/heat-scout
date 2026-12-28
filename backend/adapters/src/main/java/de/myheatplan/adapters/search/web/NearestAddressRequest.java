package de.myheatplan.adapters.search.web;

import de.myheatplan.adapters.shared.web.GeoJsonGeometry;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Body of a nearest address request; the point is sent only in the body, never in the URL (ADR-0013).
 *
 * @param location the point whose nearest address is requested
 */
@Schema(description = "Point whose nearest address is requested.")
public record NearestAddressRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) GeoJsonGeometry location) {}
