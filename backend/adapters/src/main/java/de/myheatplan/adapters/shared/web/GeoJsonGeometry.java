package de.myheatplan.adapters.shared.web;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/**
 * GeoJSON geometry (RFC 7946) in EPSG:4326. The coordinates are personal data, so {@link #toString()} does not show
 * them; Spring logs request bodies at DEBUG through it (NFR-001, NFR-002).
 *
 * @param type geometry type; only {@code Point} is accepted for now
 * @param coordinates {@code [longitude, latitude]} of the point
 */
@Schema(description = "GeoJSON geometry in EPSG:4326 (RFC 7946). Only the type Point is accepted for now.")
public record GeoJsonGeometry(
        @Schema(
                description = "Geometry type.",
                allowableValues = {"Point"},
                requiredMode = Schema.RequiredMode.REQUIRED)
        String type,

        @ArraySchema(
                arraySchema =
                        @Schema(
                                description = "[longitude, latitude] in WGS 84; longitude in [-180, 180],"
                                        + " latitude in [-90, 90].",
                                requiredMode = Schema.RequiredMode.REQUIRED),
                minItems = 2,
                maxItems = 2)
        List<Double> coordinates) {

    @Override
    public String toString() {
        return "GeoJsonGeometry[type=" + type + ", coordinates=<redacted>]";
    }
}
