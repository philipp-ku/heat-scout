package de.myheatplan.adapters.search.web;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.Map;

/**
 * Description of the heat supply tiles in the format TileJSON 3.0.0, which map libraries read directly. The field names
 * come from that specification, not from the camelCase rule of ADR-0013.
 *
 * @param tilejson version of the TileJSON specification
 * @param tiles absolute tile URLs with the placeholders {@code {z}}, {@code {x}} and {@code {y}}
 * @param minzoom lowest zoom level with tiles
 * @param maxzoom highest zoom level with tiles
 * @param vectorLayers layers of the tiles
 */
@Schema(description = "Description of the heat supply tiles (TileJSON 3.0.0).")
public record TileJsonResponse(
        @Schema(
                description = "Version of the TileJSON specification.",
                example = "3.0.0",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String tilejson,

        @Schema(
                description = "Absolute tile URLs with the placeholders {z}, {x} and {y}; they contain the current"
                        + " version of the data.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        List<String> tiles,

        @Schema(description = "Lowest zoom level with tiles.", requiredMode = Schema.RequiredMode.REQUIRED)
        int minzoom,

        @Schema(
                description = "Highest zoom level with tiles; the map enlarges them for closer views.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        int maxzoom,

        @JsonProperty("vector_layers")
        @Schema(description = "Layers of the tiles.", requiredMode = Schema.RequiredMode.REQUIRED)
        List<VectorLayer> vectorLayers) {

    /**
     * A layer of the tiles.
     *
     * @param id name of the layer
     * @param fields names of the feature properties with their descriptions
     */
    @Schema(description = "A layer of the tiles.")
    public record VectorLayer(
            @Schema(
                    description = "Name of the layer.",
                    example = "heat_supply_areas",
                    requiredMode = Schema.RequiredMode.REQUIRED)
            String id,

            @Schema(
                    description = "Names of the feature properties with their descriptions.",
                    requiredMode = Schema.RequiredMode.REQUIRED)
            Map<String, String> fields) {}
}
