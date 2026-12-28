package de.myheatplan.app.api.search;

import static de.myheatplan.adapters.search.postgis.HeatSupplyAreaFixtures.WGS84_SRID;
import static org.assertj.core.api.Assertions.assertThat;

import de.myheatplan.adapters.search.postgis.HeatSupplyAreaFixtures;
import de.myheatplan.adapters.search.postgis.TileGrid;
import de.myheatplan.adapters.search.postgis.VectorTiles;
import de.myheatplan.adapters.search.postgis.VectorTiles.DecodedFeature;
import de.myheatplan.adapters.shared.postgis.PostgisContainers;
import de.myheatplan.app.api.ApiApplication;
import de.myheatplan.domain.shared.heatsupply.City;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyArea;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyCategory;
import de.myheatplan.domain.shared.heatsupply.SourceReference;
import de.myheatplan.domain.shared.heatsupply.StatementKind;
import de.myheatplan.domain.shared.heatsupply.SupplyStatement;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Year;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.logging.LogLevel;
import org.springframework.boot.logging.LoggingSystem;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * End-to-end test of the heat supply tiles (#75, US-205, ADR-0006, ADR-0013): the API runs against PostGIS with the
 * default configuration and the default log levels, so the log capture test sees what production would log. The tile
 * URL comes from the TileJSON, as MapLibre uses it; only its public address is replaced by the local test server.
 */
@Testcontainers
@ExtendWith(OutputCaptureExtension.class)
@SpringBootTest(
        classes = ApiApplication.class,
        webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = "myheatplan.public-base-url=" + HeatSupplyTilesApiTest.PUBLIC_BASE_URL)
class HeatSupplyTilesApiTest {

    static final String PUBLIC_BASE_URL = "https://myheatplan.example";

    private static final String TILES_PATH = "/api/v1/heat-supply-tiles/";
    private static final String TILE_JSON_PATH = TILES_PATH + "tilejson.json";
    private static final String MVT = "application/vnd.mapbox-vector-tile";
    private static final String PROBLEM_JSON = "application/problem+json";
    private static final String BERLIN = "DS-BER-01";

    /** A zoom 14 tile in central Berlin and one in Munich, where no city has data. */
    private static final TileGrid BERLIN_TILE = new TileGrid(14, 8802, 5373);

    private static final String AREAS = "heat_supply_areas";

    private static final TileGrid EMPTY_TILE = TileGrid.containing(11.5755, 48.1374, 14);

    /** Tomcat does not compress responses below 2 KB by default, so the gzip test uses a larger tile. */
    private static final int DEFAULT_MIN_COMPRESSED_BYTES = 2048;

    /**
     * Loggers that other API tests set to DEBUG. The levels belong to the JVM and outlive the context of a test class,
     * so the log capture test puts them back to the configured level first.
     */
    private static final List<String> LOGGERS_CHANGED_BY_OTHER_TESTS =
            List.of("org.springframework.web", "org.springframework.http", "org.springframework.jdbc", "de.myheatplan");

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer POSTGIS = PostgisContainers.newPostgisContainer();

    @LocalServerPort
    private int port;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private LoggingSystem loggingSystem;

    @Autowired
    private Environment environment;

    private final JsonMapper json = JsonMapper.builder().build();
    private HeatSupplyAreaFixtures fixtures;

    @BeforeEach
    void cleanTables() {
        fixtures = new HeatSupplyAreaFixtures(dataSource);
        fixtures.deleteAll();
    }

    /** Required by TileJSON 3.0.0: tilejson, tiles and vector_layers with id and fields. */
    @Test
    void givenTileJson_whenRequested_thenItHasTheRequiredFieldsAndTheConfiguredPublicAddress() throws Exception {
        HttpResponse<byte[]> response = get(TILE_JSON_PATH);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(header(response, "Content-Type"))
                .hasValueSatisfying(type -> assertThat(type).startsWith("application/json"));
        assertThat(header(response, "Cache-Control")).hasValue("no-cache");
        JsonNode tileJson = json.readTree(response.body());
        assertThat(tileJson.path("tilejson").asString()).isEqualTo("3.0.0");
        assertThat(tileJson.path("tiles")).hasSize(1);
        assertThat(tileJson.path("tiles").get(0).asString())
                .startsWith(PUBLIC_BASE_URL + TILES_PATH)
                .endsWith("/{z}/{x}/{y}.mvt");
        assertThat(tileJson.path("vector_layers").valueStream())
                .extracting(layer -> layer.path("id").asString())
                .containsExactlyInAnyOrder(AREAS, "heat_supply_area_labels");
        assertThat(tileJson.path("vector_layers").valueStream())
                .allMatch(layer -> layer.path("fields").isObject());
    }

    /** #75 criterion 1. */
    @Test
    void givenTileOfAKnownArea_whenRequestedWithTheUrlOfTheTileJson_thenItContainsTheAreaWithItsCategories()
            throws Exception {
        insertArea("ACTIVE", HeatSupplyCategory.HEAT_NETWORK_PLANNED);

        HttpResponse<byte[]> response = get(pathOf(tileUrlTemplate(), BERLIN_TILE));

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(header(response, "Content-Type")).hasValue(MVT);
        assertThat(cacheDirectives(response)).containsExactlyInAnyOrder("public", "max-age=31536000", "immutable");
        assertThat(VectorTiles.decode(response.body()).featuresOf(AREAS))
                .singleElement()
                .extracting(DecodedFeature::properties)
                .satisfies(properties -> assertThat(properties)
                        .containsEntry("city", "BERLIN")
                        .containsEntry("category_2025", "HEAT_NETWORK_PLANNED")
                        .containsEntry("category_2030", "HEAT_NETWORK_PLANNED")
                        .containsEntry("category_2035", "HEAT_NETWORK_PLANNED")
                        .containsEntry("category_2040", "HEAT_NETWORK_PLANNED")
                        .containsEntry("category_2045", "HEAT_NETWORK_PLANNED"));
    }

    /** #75 criterion 2. */
    @Test
    void givenTileOutsideTheCities_whenRequested_thenAnEmptyTileIsReturned() throws Exception {
        insertArea("ACTIVE", HeatSupplyCategory.DECENTRALISED);

        HttpResponse<byte[]> response = get(pathOf(tileUrlTemplate(), EMPTY_TILE));

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(header(response, "Content-Type")).hasValue(MVT);
        assertThat(response.body()).isEmpty();
    }

    /** #75 criterion 3. */
    @Test
    void givenNewActiveVersion_whenTilesAreRequestedAgain_thenUrlEtagAndContentAreNew() throws Exception {
        long oldVersion = insertArea("ACTIVE", HeatSupplyCategory.DECENTRALISED);
        String oldUrl = tileUrlTemplate();
        HttpResponse<byte[]> before = get(pathOf(oldUrl, BERLIN_TILE));

        activateInsteadOf(oldVersion, insertArea("IMPORTING", HeatSupplyCategory.HEAT_NETWORK_PLANNED));
        String newUrl = tileUrlTemplate();
        HttpResponse<byte[]> after = get(pathOf(newUrl, BERLIN_TILE));

        assertThat(categoryIn2045(before)).isEqualTo("DECENTRALISED");
        assertThat(newUrl).isNotEqualTo(oldUrl);
        assertThat(after.statusCode()).isEqualTo(200);
        assertThat(categoryIn2045(after)).isEqualTo("HEAT_NETWORK_PLANNED");
        assertThat(header(before, "ETag")).isPresent();
        assertThat(header(after, "ETag")).isPresent().isNotEqualTo(header(before, "ETag"));
    }

    /** #75 criterion 3, decision 4: an open map keeps working, and new data is never cached under the old URL. */
    @Test
    void givenNewActiveVersion_whenTheOldUrlIsRequested_thenItHasTheNewContentAndIsNotStored() throws Exception {
        long oldVersion = insertArea("ACTIVE", HeatSupplyCategory.DECENTRALISED);
        String oldUrl = tileUrlTemplate();
        activateInsteadOf(oldVersion, insertArea("IMPORTING", HeatSupplyCategory.HEAT_NETWORK_PLANNED));

        HttpResponse<byte[]> response = get(pathOf(oldUrl, BERLIN_TILE));

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(categoryIn2045(response)).isEqualTo("HEAT_NETWORK_PLANNED");
        assertThat(cacheDirectives(response)).containsExactly("no-store");
        assertThat(header(response, "ETag")).isEmpty();
    }

    @Test
    void givenCurrentEtag_whenRequestedWithIfNoneMatch_thenItIsNotModified() throws Exception {
        insertArea("ACTIVE", HeatSupplyCategory.DECENTRALISED);
        String path = pathOf(tileUrlTemplate(), BERLIN_TILE);
        String etag = header(get(path), "ETag").orElseThrow();

        HttpResponse<byte[]> response = get(path, "If-None-Match", etag);

        assertThat(response.statusCode()).isEqualTo(304);
        assertThat(response.body()).isEmpty();
    }

    @Test
    void givenClientThatAcceptsGzip_whenRequestingATile_thenItIsCompressedWithTheSameContent() throws Exception {
        insertGridOfAreas();
        String path = pathOf(tileUrlTemplate(), BERLIN_TILE);

        HttpResponse<byte[]> plain = get(path);
        HttpResponse<byte[]> compressed = get(path, "Accept-Encoding", "gzip");

        assertThat(plain.body()).hasSizeGreaterThan(DEFAULT_MIN_COMPRESSED_BYTES);
        assertThat(header(plain, "Content-Encoding"))
                .as("encoding without Accept-Encoding")
                .isEmpty();
        assertThat(header(compressed, "Content-Encoding")).hasValue("gzip");
        assertThat(compressed.body()).hasSizeLessThan(plain.body().length);
        assertThat(gunzip(compressed.body())).isEqualTo(plain.body());
    }

    /** Zoom 9 has 512 tiles per side, zoom 14 has 16384. The problem does not repeat the coordinates. */
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"8/137/83", "15/17604/10746", "9/7512/167", "14/16399/5373", "14/8802/16399"})
    void givenCoordinateOutsideTheZoomRangeOrGrid_whenRequested_thenItIsA404ProblemWithoutTheCoordinate(
            String coordinate) throws Exception {
        HttpResponse<byte[]> response = get(currentTilesPath() + coordinate + ".mvt");

        assertNotFoundProblem(response);
        List<String> position = List.of(coordinate.split("/")).subList(1, 3);
        assertThat(new String(response.body(), StandardCharsets.UTF_8)).doesNotContain(position);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"abc/8802/5373", "14/abc/5373", "14/8802/abc", "14/8802.5/5373", "14/99999999999/5373"})
    void givenCoordinateThatIsNoIntegerOrTooLarge_whenRequested_thenItIsA404Problem(String coordinate)
            throws Exception {
        assertNotFoundProblem(get(currentTilesPath() + coordinate + ".mvt"));
    }

    /** NFR-012: the problem of a path that no endpoint matches does not repeat the path. */
    @Test
    void givenCoordinateThatIsNoInteger_whenRequested_thenTheProblemDoesNotRepeatThePath() throws Exception {
        HttpResponse<byte[]> response = get(currentTilesPath() + "14/abc/5373.mvt");

        assertThat(json.readTree(response.body()).path("detail").asString()).doesNotContain("abc", "5373", ".mvt");
    }

    /** NFR-012: Tomcat rejects the malformed request itself, before any code of the API runs. */
    @Test
    void givenMalformedTileRequest_whenLoggedAtDefaultLevels_thenNoPathIsLogged(CapturedOutput output)
            throws Exception {
        String statusLine;
        try (Socket socket = new Socket("localhost", port)) {
            socket.getOutputStream()
                    .write("GET /api/v1/heat-supply-tiles/v/14/8802/5373|.mvt HTTP/1.1\r\nHost: localhost\r\n\r\n"
                            .getBytes(StandardCharsets.US_ASCII));
            statusLine = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII))
                    .readLine();
        }

        assertThat(statusLine).contains("400");
        assertThat(messagesOf(output)).doesNotContain("heat-supply-tiles", "8802", "5373");
    }

    /** #75 criterion 4, NFR-001: with the default log levels no tile request leaves a trace of its location. */
    @Test
    void givenSuccessfulEmptyAndFailingTileRequests_whenLoggedAtDefaultLevels_thenNoPathAndNoCoordinateIsLogged(
            CapturedOutput output) throws Exception {
        restoreConfiguredLogLevels();
        insertArea("ACTIVE", HeatSupplyCategory.DECENTRALISED);
        String template = tileUrlTemplate();
        TileGrid outsideTheGrid = new TileGrid(14, 16399, 5381);

        int successful = get(pathOf(template, BERLIN_TILE)).statusCode();
        int empty = get(pathOf(template, EMPTY_TILE)).statusCode();
        int notFound = get(pathOf(template, outsideTheGrid)).statusCode();
        int notNumeric = get(currentTilesPath() + "14/abc/5373.mvt").statusCode();
        int databaseError = statusWithoutAreaTable(pathOf(template, BERLIN_TILE));

        assertThat(List.of(successful, empty, notFound, notNumeric, databaseError))
                .containsExactly(200, 200, 404, 404, 500);
        String messages = messagesOf(output);
        assertThat(messages)
                .as("the database error is logged, so the capture works")
                .contains("while handling a request");
        assertThat(messages).doesNotContain("heat-supply-tiles", ".mvt");
        assertThat(Stream.of(BERLIN_TILE, EMPTY_TILE, outsideTheGrid).flatMap(tile -> Stream.of(tile.x(), tile.y())))
                .allSatisfy(number -> assertThat(messages).doesNotContainPattern("(?<!\\d)" + number + "(?!\\d)"));
    }

    private void restoreConfiguredLogLevels() {
        LOGGERS_CHANGED_BY_OTHER_TESTS.forEach(logger ->
                loggingSystem.setLogLevel(logger, environment.getProperty("logging.level." + logger, LogLevel.class)));
    }

    /** Requests the path while the table of the areas is missing, so the tile query fails. */
    private int statusWithoutAreaTable(String path) throws IOException, InterruptedException {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("ALTER TABLE heat_supply_area RENAME TO heat_supply_area_away");
        try {
            return get(path).statusCode();
        } finally {
            jdbc.execute("ALTER TABLE heat_supply_area_away RENAME TO heat_supply_area");
        }
    }

    /** The log without timestamp, level and process id, whose digits could equal a coordinate by chance. */
    private static String messagesOf(CapturedOutput output) {
        return Pattern.compile("(?m)^\\S+ +[A-Z]+ \\d+ --- ")
                .matcher(output.getAll())
                .replaceAll("");
    }

    /** The tile URL of the TileJSON with its placeholders. */
    private String tileUrlTemplate() throws IOException, InterruptedException {
        HttpResponse<byte[]> response = get(TILE_JSON_PATH);
        assertThat(response.statusCode()).as("status of the TileJSON").isEqualTo(200);
        return json.readTree(response.body()).path("tiles").get(0).asString();
    }

    /** Path of the tiles of the current version, up to the coordinate. */
    private String currentTilesPath() throws IOException, InterruptedException {
        String template = tileUrlTemplate();
        return template.substring(PUBLIC_BASE_URL.length(), template.indexOf("{z}"));
    }

    private static String pathOf(String urlTemplate, TileGrid tile) {
        assertThat(urlTemplate).startsWith(PUBLIC_BASE_URL);
        return urlTemplate
                .substring(PUBLIC_BASE_URL.length())
                .replace("{z}", String.valueOf(tile.zoom()))
                .replace("{x}", String.valueOf(tile.x()))
                .replace("{y}", String.valueOf(tile.y()));
    }

    private HttpResponse<byte[]> get(String path, String... headers) throws IOException, InterruptedException {
        try (HttpClient client = HttpClient.newHttpClient()) {
            HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
            if (headers.length > 0) {
                request.headers(headers);
            }
            return client.send(request.GET().build(), HttpResponse.BodyHandlers.ofByteArray());
        }
    }

    private static Optional<String> header(HttpResponse<?> response, String name) {
        return response.headers().firstValue(name);
    }

    private static List<String> cacheDirectives(HttpResponse<?> response) {
        return Stream.of(header(response, "Cache-Control").orElseThrow().split(","))
                .map(String::trim)
                .toList();
    }

    private void assertNotFoundProblem(HttpResponse<byte[]> response) {
        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(header(response, "Content-Type"))
                .hasValueSatisfying(type -> assertThat(type).startsWith(PROBLEM_JSON));
        assertThat(json.readTree(response.body()).path("status").asInt()).isEqualTo(404);
    }

    private static byte[] gunzip(byte[] compressed) throws IOException {
        try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(compressed))) {
            return in.readAllBytes();
        }
    }

    private static Object categoryIn2045(HttpResponse<byte[]> response) {
        List<DecodedFeature> features = VectorTiles.decode(response.body()).featuresOf(AREAS);
        assertThat(features).as("areas of the tile").hasSize(1);
        return features.getFirst().properties().get("category_2045");
    }

    private void activateInsteadOf(long oldVersion, long newVersion) {
        fixtures.setStatus(oldVersion, "SUPERSEDED");
        fixtures.setStatus(newVersion, "ACTIVE");
    }

    /** Inserts a new Berlin data version with one area in {@link #BERLIN_TILE}. */
    private long insertArea(String status, HeatSupplyCategory category) {
        long versionId = fixtures.insertVersion(BERLIN, status);
        fixtures.insertArea(
                versionId,
                berlin("0011000011000001", category),
                BERLIN_TILE.rectangle(1000, 1000, 2000, 2000),
                WGS84_SRID);
        return versionId;
    }

    /** Inserts 144 areas in {@link #BERLIN_TILE}, enough for a tile that is worth compressing. */
    private void insertGridOfAreas() {
        long versionId = fixtures.insertVersion(BERLIN, "ACTIVE");
        for (int index = 0; index < 144; index++) {
            int minX = 300 * (index % 12) + 100;
            int minY = 300 * (index / 12) + 100;
            fixtures.insertArea(
                    versionId,
                    berlin("%016d".formatted(index), HeatSupplyCategory.DECENTRALISED),
                    BERLIN_TILE.rectangle(minX, minY, minX + 200, minY + 200),
                    WGS84_SRID);
        }
    }

    private static HeatSupplyArea berlin(String areaKey, HeatSupplyCategory category) {
        return new HeatSupplyArea(
                City.BERLIN,
                new SourceReference(BERLIN, areaKey),
                List.of(
                        statement(StatementKind.STATUS_QUO, 2025, category),
                        statement(StatementKind.BASE_YEAR, 2030, category),
                        statement(StatementKind.BASE_YEAR, 2035, category),
                        statement(StatementKind.BASE_YEAR, 2040, category),
                        statement(StatementKind.BASE_YEAR, 2045, category)));
    }

    private static SupplyStatement statement(StatementKind kind, int year, HeatSupplyCategory category) {
        return new SupplyStatement(kind, Year.of(year), category, Optional.empty(), Optional.empty(), Optional.empty());
    }
}
