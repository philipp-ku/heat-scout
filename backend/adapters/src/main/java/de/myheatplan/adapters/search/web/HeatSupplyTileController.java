package de.myheatplan.adapters.search.web;

import de.myheatplan.usecases.search.HeatSupplyTile;
import de.myheatplan.usecases.search.HeatSupplyTiles;
import de.myheatplan.usecases.search.TileCoordinate;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * {@code GET /api/v1/heat-supply-tiles/…}: the heat supply areas as vector tiles and their TileJSON (US-205, ADR-0006).
 * Tile coordinates can show where a user looks, so they are neither logged nor repeated in problems (NFR-012).
 */
@RestController
@Tag(name = "Heat supply tiles", description = "Heat supply areas of Berlin and Hamburg as vector tiles for the map.")
public class HeatSupplyTileController {

    private static final String TILES_PATH = "/api/v1/heat-supply-tiles";
    private static final String MAPBOX_VECTOR_TILE = "application/vnd.mapbox-vector-tile";

    /** Whole numbers that always fit into an int; any other path matches no endpoint and is a 404. */
    private static final String INTEGER = "\\d{1,9}";

    private static final Duration ONE_YEAR = Duration.ofDays(365);

    private final HeatSupplyTiles heatSupplyTiles;
    private final PublicBaseUrl publicBaseUrl;

    public HeatSupplyTileController(HeatSupplyTiles heatSupplyTiles, PublicBaseUrl publicBaseUrl) {
        this.heatSupplyTiles = heatSupplyTiles;
        this.publicBaseUrl = publicBaseUrl;
    }

    /** Describes the tiles; the tile URL contains the current version, so new data gets new URLs. */
    @GetMapping(path = TILES_PATH + "/tilejson.json", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "getHeatSupplyTileJson",
            summary = "Describe the heat supply tiles",
            description = "TileJSON 3.0.0 document that map libraries such as MapLibre read directly. The tile URL"
                    + " contains the version of the data, so it changes when new data becomes active. The response"
                    + " must be revalidated before it is used from a cache.")
    @ApiResponse(
            responseCode = "200",
            description = "Tile URL, zoom range and layers with their properties.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = TileJsonResponse.class)))
    @ApiResponse(
            responseCode = "406",
            description = "The Accept header allows no JSON representation; the problem is still sent as"
                    + " application/problem+json.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(
            responseCode = "500",
            description = "Unexpected error; the problem has a generic detail.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<TileJsonResponse> tileJson() {
        TileJsonResponse tileJson = new TileJsonResponse(
                "3.0.0",
                List.of(publicBaseUrl.value() + TILES_PATH + "/" + heatSupplyTiles.currentVersion()
                        + "/{z}/{x}/{y}.mvt"),
                TileCoordinate.MIN_ZOOM,
                TileCoordinate.MAX_ZOOM,
                vectorLayers());
        return ResponseEntity.ok().cacheControl(CacheControl.noCache()).body(tileJson);
    }

    /**
     * Returns a tile with the current data. Only the current version may be cached: an outdated URL keeps an open map
     * working, but the new data must not be stored under it.
     *
     * @throws TileNotFoundException if the coordinate is outside the zoom range or the grid
     */
    @GetMapping(TILES_PATH + "/{version}/{z:" + INTEGER + "}/{x:" + INTEGER + "}/{y:" + INTEGER + "}.mvt")
    @Operation(
            operationId = "getHeatSupplyTile",
            summary = "Get a heat supply tile",
            description = "Mapbox Vector Tile with the heat supply areas in the layer heat_supply_areas. At zoom"
                    + " level 14, the layer heat_supply_area_labels has one point with the same properties for each area"
                    + " with a planned heat network, to label it once across tiles. The tile URL comes from the"
                    + " TileJSON. The tile always has the current data. With the current version it"
                    + " may be cached for a year and has a weak ETag; with any other version it must not be stored.")
    @ApiResponse(
            responseCode = "200",
            description = "The tile; an empty body is a valid tile without areas.",
            content = @Content(mediaType = MAPBOX_VECTOR_TILE, schema = @Schema(type = "string", format = "binary")))
    @ApiResponse(responseCode = "304", description = "The ETag in If-None-Match is still current.", content = @Content)
    @ApiResponse(
            responseCode = "404",
            description = "The zoom level is outside 9 to 14, or x or y is outside the grid of the zoom level or not"
                    + " a whole number. The problem does not repeat the values.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(
            responseCode = "500",
            description = "Unexpected error; the problem has a generic detail.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<byte[]> tile(
            @Parameter(description = "Version of the data, from the tile URL of the TileJSON.") @PathVariable("version")
                    String version,
            @Parameter(description = "Zoom level, 9 to 14.") @PathVariable("z") int zoom,
            @Parameter(description = "Column of the tile, counted from the west.") @PathVariable("x") int x,
            @Parameter(description = "Row of the tile, counted from the north.") @PathVariable("y") int y) {
        HeatSupplyTile tile = heatSupplyTiles.tileAt(toCoordinate(zoom, x, y));
        return withCaching(tile, version)
                .contentType(MediaType.parseMediaType(MAPBOX_VECTOR_TILE))
                .body(tile.content());
    }

    private static TileCoordinate toCoordinate(int zoom, int x, int y) {
        try {
            return new TileCoordinate(zoom, x, y);
        } catch (IllegalArgumentException outside) {
            throw new TileNotFoundException("There is no tile at this zoom level and position.");
        }
    }

    private static ResponseEntity.BodyBuilder withCaching(HeatSupplyTile tile, String requestedVersion) {
        if (!tile.version().equals(requestedVersion)) {
            return ResponseEntity.ok().cacheControl(CacheControl.noStore());
        }
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(ONE_YEAR).cachePublic().immutable())
                .eTag("W/\"" + tile.version() + "\"");
    }

    /** Both layers have the same fields. */
    private static List<TileJsonResponse.VectorLayer> vectorLayers() {
        return Stream.of(HeatSupplyTile.LAYER, HeatSupplyTile.LABEL_LAYER)
                .map(layer -> new TileJsonResponse.VectorLayer(layer, fieldDescriptions()))
                .toList();
    }

    private static Map<String, String> fieldDescriptions() {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put(HeatSupplyTile.CITY, "City of the heat plan: BERLIN or HAMBURG");
        for (int year : HeatSupplyTile.YEARS) {
            fields.put(HeatSupplyTile.CATEGORY_PREFIX + year, "Heat supply category in " + year);
            fields.put(
                    HeatSupplyTile.EXPECTED_FROM_PREFIX + year,
                    "First year of the period in which the supply stated for " + year + " is expected");
            fields.put(
                    HeatSupplyTile.EXPECTED_UNTIL_PREFIX + year,
                    "Last year of the period in which the supply stated for " + year + " is expected");
        }
        return fields;
    }
}
