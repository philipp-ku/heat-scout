package de.myheatplan.adapters.search.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import de.myheatplan.usecases.search.HeatSupplyTile;
import de.myheatplan.usecases.search.HeatSupplyTiles;
import de.myheatplan.usecases.search.TileCoordinate;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Controller of the heat supply tiles (#75, ADR-0006, ADR-0013) with a fake port and without Spring context: cache
 * headers, media type, TileJSON 3.0.0 content and the rejection of invalid coordinates.
 */
class HeatSupplyTileControllerTest {

    private static final String BASE_URL = "https://myheatplan.example";
    private static final String CURRENT_VERSION = "3f9a1c0b72de";
    private static final String OUTDATED_VERSION = "aaaaaaaaaaaa";
    private static final byte[] CONTENT = {1, 2, 3};
    private static final int ZOOM = 14;
    private static final int X = 8802;
    private static final int Y = 5373;

    private final FakeTiles tiles = new FakeTiles(CURRENT_VERSION, new HeatSupplyTile(CURRENT_VERSION, CONTENT));
    private final HeatSupplyTileController controller =
            new HeatSupplyTileController(tiles, new PublicBaseUrl(BASE_URL));

    @Test
    void given_the_current_version_when_requesting_a_tile_then_it_is_cached_for_a_year_with_a_weak_etag() {
        ResponseEntity<byte[]> response = controller.tile(CURRENT_VERSION, ZOOM, X, Y);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isEqualTo(CONTENT);
        assertThat(cacheDirectives(response)).containsExactlyInAnyOrder("public", "max-age=31536000", "immutable");
        assertThat(response.getHeaders().getETag())
                .startsWith("W/\"")
                .endsWith("\"")
                .contains(CURRENT_VERSION);
        assertThat(tiles.requested).containsExactly(new TileCoordinate(ZOOM, X, Y));
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {OUTDATED_VERSION, "unknown"})
    void given_an_outdated_or_unknown_version_when_requesting_a_tile_then_the_current_data_is_not_stored(
            String version) {
        ResponseEntity<byte[]> response = controller.tile(version, ZOOM, X, Y);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isEqualTo(CONTENT);
        assertThat(cacheDirectives(response)).containsExactly("no-store");
        assertThat(response.getHeaders().getETag()).isNull();
    }

    /** The version that was read together with the content counts, not a version read separately before. */
    @Test
    void given_an_import_that_switches_during_the_request_when_requesting_a_tile_then_the_new_data_is_not_stored() {
        FakeTiles switching = new FakeTiles(OUTDATED_VERSION, new HeatSupplyTile(CURRENT_VERSION, CONTENT));

        ResponseEntity<byte[]> response =
                new HeatSupplyTileController(switching, new PublicBaseUrl(BASE_URL)).tile(OUTDATED_VERSION, ZOOM, X, Y);

        assertThat(cacheDirectives(response)).containsExactly("no-store");
        assertThat(response.getHeaders().getETag()).isNull();
    }

    @ParameterizedTest(name = "version {0}")
    @ValueSource(strings = {CURRENT_VERSION, OUTDATED_VERSION})
    void given_any_version_when_requesting_a_tile_then_the_media_type_is_mapbox_vector_tile(String version) {
        ResponseEntity<byte[]> response = controller.tile(version, ZOOM, X, Y);

        assertThat(response.getHeaders().getContentType())
                .isEqualTo(MediaType.parseMediaType("application/vnd.mapbox-vector-tile"));
    }

    @ParameterizedTest(name = "{0}/{1}/{2}")
    @CsvSource({"8, 0, 0", "15, 0, 0", "9, 512, 0", "9, 0, 512", "14, -1, 0", "14, 0, -1"})
    void given_a_coordinate_outside_the_zoom_range_or_grid_when_requesting_a_tile_then_it_is_not_found(
            int zoom, int x, int y) {
        assertThatExceptionOfType(TileNotFoundException.class)
                .isThrownBy(() -> controller.tile(CURRENT_VERSION, zoom, x, y));
        assertThat(tiles.requested).isEmpty();
    }

    @Test
    void given_the_tilejson_when_requested_then_it_is_never_used_from_cache_without_checking() {
        ResponseEntity<TileJsonResponse> response = controller.tileJson();

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(cacheDirectives(response)).containsExactly("no-cache");
    }

    @Test
    void given_the_tilejson_when_requested_then_the_tile_url_has_the_public_address_and_the_current_version() {
        JsonNode tileJson = tileJson();

        assertThat(tileJson.path("tilejson").asString()).isEqualTo("3.0.0");
        assertThat(tileJson.path("tiles")).hasSize(1);
        assertThat(tileJson.path("tiles").get(0).asString())
                .isEqualTo(BASE_URL + "/api/v1/heat-supply-tiles/" + CURRENT_VERSION + "/{z}/{x}/{y}.mvt");
    }

    @Test
    void given_the_tilejson_when_requested_then_its_zoom_range_is_that_of_the_tile_coordinate() {
        JsonNode tileJson = tileJson();

        assertThat(tileJson.path("minzoom").asInt()).isEqualTo(TileCoordinate.MIN_ZOOM);
        assertThat(tileJson.path("maxzoom").asInt()).isEqualTo(TileCoordinate.MAX_ZOOM);
    }

    @Test
    void given_the_tilejson_when_requested_then_it_describes_areas_and_labels_with_all_their_fields() {
        JsonNode layers = tileJson().path("vector_layers");

        assertThat(layers.valueStream().map(layer -> layer.path("id").asString()))
                .containsExactlyInAnyOrder("heat_supply_areas", "heat_supply_area_labels");
        assertThat(layers.valueStream().map(layer -> layer.path("fields"))).allSatisfy(fields -> {
            assertThat(fields.propertyNames()).containsExactlyInAnyOrderElementsOf(expectedFields());
            assertThat(fields.valueStream().map(JsonNode::asString))
                    .as("descriptions of the fields")
                    .allSatisfy(description -> assertThat(description).isNotBlank());
        });
    }

    /** The credits are shown by the web app (#76); MapLibre would show an attribution of the TileJSON twice. */
    @Test
    void given_the_tilejson_when_requested_then_it_has_only_the_agreed_fields_and_no_attribution() {
        assertThat(tileJson().propertyNames())
                .containsExactlyInAnyOrder("tilejson", "tiles", "minzoom", "maxzoom", "vector_layers");
    }

    private JsonNode tileJson() {
        return JsonMapper.builder().build().valueToTree(controller.tileJson().getBody());
    }

    private static List<String> expectedFields() {
        Stream<String> perYear = IntStream.of(2025, 2030, 2035, 2040, 2045)
                .boxed()
                .flatMap(year -> Stream.of("category_" + year, "expected_from_" + year, "expected_until_" + year));
        return Stream.concat(Stream.of("city"), perYear).toList();
    }

    private static List<String> cacheDirectives(ResponseEntity<?> response) {
        return Stream.of(response.getHeaders().getCacheControl().split(","))
                .map(String::trim)
                .toList();
    }

    /** Port that returns fixed values and records the requested coordinates. */
    private static final class FakeTiles implements HeatSupplyTiles {

        private final String currentVersion;
        private final HeatSupplyTile tile;
        private final List<TileCoordinate> requested = new ArrayList<>();

        private FakeTiles(String currentVersion, HeatSupplyTile tile) {
            this.currentVersion = currentVersion;
            this.tile = tile;
        }

        @Override
        public String currentVersion() {
            return currentVersion;
        }

        @Override
        public HeatSupplyTile tileAt(TileCoordinate coordinate) {
            requested.add(coordinate);
            return tile;
        }
    }
}
