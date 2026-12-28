package de.myheatplan.app.api.search;

import static de.myheatplan.adapters.search.postgis.HeatSupplyAreaFixtures.BERLIN_SRID;
import static de.myheatplan.adapters.search.postgis.HeatSupplyAreaFixtures.HAMBURG_SRID;
import static de.myheatplan.adapters.search.postgis.HeatSupplyAreaFixtures.rectangle;
import static de.myheatplan.adapters.search.postgis.HeatSupplyAreaFixtures.square;
import static org.assertj.core.api.Assertions.assertThat;

import de.myheatplan.adapters.search.postgis.HeatSupplyAreaFixtures;
import de.myheatplan.adapters.search.postgis.HeatSupplyAreaFixtures.Wgs84Point;
import de.myheatplan.adapters.shared.postgis.PostgisContainers;
import de.myheatplan.app.api.ApiApplication;
import de.myheatplan.domain.shared.heatsupply.City;
import de.myheatplan.domain.shared.heatsupply.ExpectedPeriod;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyArea;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyCategory;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyQualifier;
import de.myheatplan.domain.shared.heatsupply.NetworkKind;
import de.myheatplan.domain.shared.heatsupply.SourceReference;
import de.myheatplan.domain.shared.heatsupply.StatementKind;
import de.myheatplan.domain.shared.heatsupply.SupplyStatement;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Year;
import java.util.List;
import java.util.Optional;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * End-to-end test of {@code POST /api/v1/heat-supply-areas/lookup} (#72, US-202, US-203, ADR-0013): the API runs
 * against PostGIS with the default configuration (tolerance 10 m) and areas built in the source CRS. Locations are
 * sent only in the POST body, never in the URL. Web, JDBC and MyHeatPlan loggers run at DEBUG, so the log capture
 * test also sees request body logging (NFR-001, NFR-002).
 */
@Testcontainers
@ExtendWith(OutputCaptureExtension.class)
@SpringBootTest(
        classes = ApiApplication.class,
        webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = {
            "myheatplan.public-base-url=https://myheatplan.example",
            "logging.level.org.springframework.web=DEBUG",
            "logging.level.org.springframework.http=DEBUG",
            "logging.level.org.springframework.jdbc=DEBUG",
            "logging.level.de.myheatplan=DEBUG"
        })
class HeatSupplyAreaLookupApiTest {

    private static final String LOOKUP_PATH = "/api/v1/heat-supply-areas/lookup";
    private static final String PROBLEM_JSON = "application/problem+json";
    private static final String BERLIN = "DS-BER-01";
    private static final String HAMBURG = "DS-HH-04";
    private static final String KEY_1 = "0011000011000001";
    private static final String KEY_2 = "0011000011000002";

    /** Lower left corner and side of a 2 km square in Berlin (EPSG:25833). */
    private static final double MIN_X = 390000.0;

    private static final double MIN_Y = 5819000.0;
    private static final double SIDE = 2000.0;
    private static final double EAST_EDGE_X = MIN_X + SIDE;
    private static final double EDGE_MIDDLE_Y = MIN_Y + SIDE / 2;

    /** Distinctive coordinates of the log capture test; no fragment of them may appear in the log. */
    private static final String LONGITUDE_TEXT = "13.40123";

    private static final String LATITUDE_TEXT = "52.51234";
    private static final List<String> COORDINATE_FRAGMENTS =
            List.of(LONGITUDE_TEXT, LATITUDE_TEXT, "13.4012", "52.5123");

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer POSTGIS = PostgisContainers.newPostgisContainer();

    @LocalServerPort
    private int port;

    @Autowired
    private DataSource dataSource;

    private final JsonMapper json = JsonMapper.builder().build();
    private HeatSupplyAreaFixtures fixtures;

    @BeforeEach
    void cleanTables() {
        fixtures = new HeatSupplyAreaFixtures(dataSource);
        fixtures.deleteAll();
    }

    /** #72 criterion 1, US-202 AC1, US-203 AC1 and AC3. */
    @Test
    void givenLocationInsideBerlinArea_whenLookingUp_thenTheAreaWithItsFiveStatementsIsReturned() throws Exception {
        insertActive(BERLIN, berlinAreaWithDetails(KEY_1), square(MIN_X, MIN_Y, SIDE), BERLIN_SRID);

        JsonNode body = lookUpOk(fixtures.toWgs84(MIN_X + 1000, MIN_Y + 1000, BERLIN_SRID));

        assertThat(body.path("result").asString()).isEqualTo("INSIDE");
        assertThat(body.path("boundary").asBoolean()).isFalse();
        assertThat(body.path("areas")).hasSize(1);
        JsonNode area = body.path("areas").get(0);
        assertThat(area.path("relation").asString()).isEqualTo("CONTAINS");
        assertThat(area.path("city").asString()).isEqualTo("BERLIN");
        assertThat(area.path("sourceId").asString()).isEqualTo(BERLIN);
        assertThat(area.path("areaKey").asString()).isEqualTo(KEY_1);
        assertThat(area.path("uncoveredYears")).isEmpty();
        JsonNode statements = area.path("statements");
        assertThat(statements
                        .valueStream()
                        .map(s -> s.path("kind").asString() + " "
                                + s.path("referenceYear").asInt() + " "
                                + s.path("category").asString())
                        .toList())
                .containsExactly(
                        "STATUS_QUO 2025 HEAT_NETWORK_EXISTING",
                        "BASE_YEAR 2030 HEAT_NETWORK_POSSIBLE",
                        "BASE_YEAR 2035 HEAT_NETWORK_PLANNED",
                        "BASE_YEAR 2040 HEAT_NETWORK_PLANNED",
                        "BASE_YEAR 2045 NO_INFORMATION");
        assertThat(statements.get(0).path("networkKind").asString()).isEqualTo("DISTRICT_HEATING_EXTENSION");
        assertThat(statements.get(1).path("qualifier").asString()).isEqualTo("HIGH_SUITABILITY");
        assertThat(statements.get(2).path("expectedPeriod").path("from").asInt())
                .isEqualTo(2030);
        assertThat(statements.get(2).path("expectedPeriod").path("until").asInt())
                .isEqualTo(2035);
        assertThat(statements.get(3).path("expectedPeriod").has("from"))
                .as("absent bound is omitted")
                .isFalse();
        assertThat(statements.get(4).propertyNames())
                .as("absent optional values are omitted")
                .containsExactlyInAnyOrder("kind", "referenceYear", "category");
    }

    /** #72 criterion 5, US-203 AC2. */
    @Test
    void givenLocationInsideHamburgArea_whenLookingUp_thenTheTarget2040AndTheUncoveredYearsAreReturned()
            throws Exception {
        HeatSupplyArea hamburg = new HeatSupplyArea(
                City.HAMBURG,
                new SourceReference(HAMBURG, "4711"),
                List.of(statement(StatementKind.TARGET, 2040, HeatSupplyCategory.DECENTRALISED)));
        insertActive(HAMBURG, hamburg, square(566000, 5934000, 200), HAMBURG_SRID);

        JsonNode body = lookUpOk(fixtures.toWgs84(566100, 5934100, HAMBURG_SRID));

        assertThat(body.path("result").asString()).isEqualTo("INSIDE");
        JsonNode area = body.path("areas").get(0);
        assertThat(area.path("city").asString()).isEqualTo("HAMBURG");
        assertThat(area.path("statements")).hasSize(1);
        assertThat(area.path("statements").get(0).path("kind").asString()).isEqualTo("TARGET");
        assertThat(area.path("statements").get(0).path("referenceYear").asInt()).isEqualTo(2040);
        assertThat(area.path("uncoveredYears")
                        .valueStream()
                        .map(JsonNode::asInt)
                        .toList())
                .containsExactly(2025, 2030, 2035, 2045);
    }

    /** #72 criterion 2, US-202 AC3: another category 6 m away, within the 10 m tolerance. */
    @Test
    void givenAreaOfAnotherCategoryWithinTolerance_whenLookingUp_thenItIsNearbyAndTheBoundaryFlagIsSet()
            throws Exception {
        long versionId = fixtures.insertVersion(BERLIN, "ACTIVE");
        fixtures.insertArea(
                versionId, berlin(KEY_1, HeatSupplyCategory.DECENTRALISED), square(MIN_X, MIN_Y, SIDE), BERLIN_SRID);
        fixtures.insertArea(
                versionId,
                berlin(KEY_2, HeatSupplyCategory.HEAT_NETWORK_PLANNED),
                rectangle(EAST_EDGE_X + 5, MIN_Y, EAST_EDGE_X + 500, MIN_Y + SIDE),
                BERLIN_SRID);

        JsonNode body = lookUpOk(fixtures.toWgs84(EAST_EDGE_X - 1, EDGE_MIDDLE_Y, BERLIN_SRID));

        assertThat(body.path("result").asString()).isEqualTo("INSIDE");
        assertThat(body.path("boundary").asBoolean()).isTrue();
        assertThat(body.path("areas")
                        .valueStream()
                        .map(a -> a.path("areaKey").asString() + " "
                                + a.path("relation").asString())
                        .toList())
                .containsExactly(KEY_1 + " CONTAINS", KEY_2 + " NEARBY");
    }

    /**
     * #72 criterion 3, US-202 AC5: no containing area, two equally near areas with identical geometry and category;
     * the smallest identifier is returned as the nearest area.
     */
    @Test
    void givenLocationInNoAreaButWithinTolerance_whenLookingUp_thenTheNearestAreaWithTheSmallestKeyIsReturned()
            throws Exception {
        long versionId = fixtures.insertVersion(BERLIN, "ACTIVE");
        fixtures.insertArea(
                versionId, berlin(KEY_2, HeatSupplyCategory.DECENTRALISED), square(MIN_X, MIN_Y, SIDE), BERLIN_SRID);
        fixtures.insertArea(
                versionId, berlin(KEY_1, HeatSupplyCategory.DECENTRALISED), square(MIN_X, MIN_Y, SIDE), BERLIN_SRID);

        JsonNode body = lookUpOk(fixtures.toWgs84(EAST_EDGE_X + 3, EDGE_MIDDLE_Y, BERLIN_SRID));

        assertThat(body.path("result").asString()).isEqualTo("NEAREST");
        assertThat(body.path("boundary").asBoolean()).isFalse();
        assertThat(body.path("areas")).hasSize(1);
        assertThat(body.path("areas").get(0).path("areaKey").asString()).isEqualTo(KEY_1);
        assertThat(body.path("areas").get(0).path("relation").asString()).isEqualTo("NEAREST");
    }

    /** #72 criterion 4, US-202 AC2: the nearest area is 500 m away. */
    @Test
    void givenLocationInTheCityWithNoAreaWithinTolerance_whenLookingUp_thenNoInformationIsReturned() throws Exception {
        insertActive(BERLIN, berlin(KEY_1, HeatSupplyCategory.DECENTRALISED), square(MIN_X, MIN_Y, SIDE), BERLIN_SRID);

        JsonNode body = lookUpOk(fixtures.toWgs84(EAST_EDGE_X + 500, EDGE_MIDDLE_Y, BERLIN_SRID));

        assertNoInformation(body);
    }

    /** Decision 4: the lookup does not detect the city; outside both cities it answers "no information". */
    @Test
    void givenLocationFarOutsideBothCities_whenLookingUp_thenNoInformationIsReturned() throws Exception {
        insertActive(BERLIN, berlin(KEY_1, HeatSupplyCategory.DECENTRALISED), square(MIN_X, MIN_Y, SIDE), BERLIN_SRID);

        JsonNode body = lookUpOk(new Wgs84Point(11.5755, 48.1374));

        assertNoInformation(body);
    }

    @Test
    void givenMalformedJson_whenLookingUp_thenItIsA400ProblemDetail() throws Exception {
        HttpResponse<String> response = post("{\"location\": {\"type\": \"Point\", \"coordinates\": [13.4");

        assertProblem(response, 400);
    }

    @Test
    void givenPolygonLocation_whenLookingUp_thenItIsA400ProblemDetail() throws Exception {
        HttpResponse<String> response = post("""
                {"location": {"type": "Polygon", "coordinates": [[[13.38, 52.51], [13.39, 52.51], [13.39, 52.52],
                [13.38, 52.51]]]}}
                """);

        assertProblem(response, 400);
    }

    @Test
    void givenGetRequest_whenCallingTheLookupPath_thenMethodNotAllowed() throws Exception {
        try (HttpClient client = HttpClient.newHttpClient()) {
            HttpResponse<String> response =
                    client.send(HttpRequest.newBuilder(uri()).GET().build(), HttpResponse.BodyHandlers.ofString());

            assertThat(response.statusCode()).isEqualTo(405);
        }
    }

    /** ADR-0013, check 7: a body that is not sent as JSON is answered with a documented 415 problem. */
    @Test
    void givenBodyWithAnotherContentType_whenLookingUp_thenItIsA415ProblemDetail() throws Exception {
        HttpResponse<String> response = post(
                "text/plain", "application/json, application/problem+json", "{\"location\": {\"type\": \"Point\"}}");

        assertProblem(response, 415);
    }

    /** ADR-0013, check 7: a client that accepts no JSON gets a documented 406 problem. */
    @Test
    void givenAcceptHeaderWithoutJson_whenLookingUp_thenItIsA406ProblemDetail() throws Exception {
        HttpResponse<String> response = post(
                "application/json",
                "text/html",
                "{\"location\": {\"type\": \"Point\", \"coordinates\": [13.4, 52.5]}}");

        assertProblem(response, 406);
        assertThat(response.body()).doesNotContain("13.4", "52.5");
    }

    /** ADR-0013, NFR-001, NFR-002: neither valid, invalid nor malformed lookups log or echo the coordinates. */
    @Test
    void givenValidInvalidAndMalformedLookups_whenRequestsAreLoggedAtDebug_thenNoCoordinateFragmentIsLogged(
            CapturedOutput output) throws Exception {
        insertActive(BERLIN, berlin(KEY_1, HeatSupplyCategory.DECENTRALISED), square(MIN_X, MIN_Y, SIDE), BERLIN_SRID);
        String coordinates = "[" + LONGITUDE_TEXT + ", " + LATITUDE_TEXT;

        HttpResponse<String> valid =
                post("{\"location\": {\"type\": \"Point\", \"coordinates\": " + coordinates + "]}}");
        HttpResponse<String> invalid =
                post("{\"location\": {\"type\": \"Point\", \"coordinates\": " + coordinates + ", 34.0]}}");
        HttpResponse<String> malformed = post("{\"location\": {\"type\": \"Point\", \"coordinates\": " + coordinates);

        assertThat(valid.statusCode()).isEqualTo(200);
        assertThat(invalid.statusCode()).isEqualTo(400);
        assertThat(malformed.statusCode()).isEqualTo(400);
        assertThat(List.of(valid.body(), invalid.body(), malformed.body()))
                .as("response bodies")
                .allSatisfy(body -> assertThat(body).doesNotContain(COORDINATE_FRAGMENTS));
        assertThat(output.getAll())
                .as("the DEBUG logging is active, so the request handling is visible in the log")
                .contains(LOOKUP_PATH);
        assertThat(output.getAll()).doesNotContain(COORDINATE_FRAGMENTS);
    }

    private JsonNode lookUpOk(Wgs84Point location) throws IOException, InterruptedException {
        HttpResponse<String> response = post("{\"location\": {\"type\": \"Point\", \"coordinates\": ["
                + location.longitude() + ", " + location.latitude() + "]}}");
        assertThat(response.statusCode()).as("status of %s", response.body()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type"))
                .hasValueSatisfying(type -> assertThat(type).startsWith("application/json"));
        return json.readTree(response.body());
    }

    private HttpResponse<String> post(String body) throws IOException, InterruptedException {
        return post("application/json", "application/json, application/problem+json", body);
    }

    private HttpResponse<String> post(String contentType, String accept, String body)
            throws IOException, InterruptedException {
        try (HttpClient client = HttpClient.newHttpClient()) {
            HttpRequest request = HttpRequest.newBuilder(uri())
                    .header("Content-Type", contentType)
                    .header("Accept", accept)
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();
            return client.send(request, HttpResponse.BodyHandlers.ofString());
        }
    }

    private URI uri() {
        return URI.create("http://localhost:" + port + LOOKUP_PATH);
    }

    private void assertProblem(HttpResponse<String> response, int status) {
        assertThat(response.statusCode()).isEqualTo(status);
        assertThat(response.headers().firstValue("Content-Type"))
                .hasValueSatisfying(type -> assertThat(type).startsWith(PROBLEM_JSON));
        JsonNode problem = json.readTree(response.body());
        assertThat(problem.path("status").asInt()).isEqualTo(status);
    }

    private static void assertNoInformation(JsonNode body) {
        assertThat(body.path("result").asString()).isEqualTo("NO_INFORMATION");
        assertThat(body.path("boundary").asBoolean()).isFalse();
        assertThat(body.path("areas").isArray()).isTrue();
        assertThat(body.path("areas")).isEmpty();
    }

    private void insertActive(String sourceId, HeatSupplyArea area, String wkt, int srid) {
        long versionId = fixtures.insertVersion(sourceId, "ACTIVE");
        fixtures.insertArea(versionId, area, wkt, srid);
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

    /** Berlin area with optional values and a base year without data (2045, US-203 AC3). */
    private static HeatSupplyArea berlinAreaWithDetails(String areaKey) {
        return new HeatSupplyArea(
                City.BERLIN,
                new SourceReference(BERLIN, areaKey),
                List.of(
                        new SupplyStatement(
                                StatementKind.STATUS_QUO,
                                Year.of(2025),
                                HeatSupplyCategory.HEAT_NETWORK_EXISTING,
                                Optional.empty(),
                                Optional.empty(),
                                Optional.of(NetworkKind.DISTRICT_HEATING_EXTENSION)),
                        new SupplyStatement(
                                StatementKind.BASE_YEAR,
                                Year.of(2030),
                                HeatSupplyCategory.HEAT_NETWORK_POSSIBLE,
                                Optional.of(HeatSupplyQualifier.HIGH_SUITABILITY),
                                Optional.empty(),
                                Optional.empty()),
                        new SupplyStatement(
                                StatementKind.BASE_YEAR,
                                Year.of(2035),
                                HeatSupplyCategory.HEAT_NETWORK_PLANNED,
                                Optional.empty(),
                                Optional.of(new ExpectedPeriod(Optional.of(Year.of(2030)), Optional.of(Year.of(2035)))),
                                Optional.empty()),
                        new SupplyStatement(
                                StatementKind.BASE_YEAR,
                                Year.of(2040),
                                HeatSupplyCategory.HEAT_NETWORK_PLANNED,
                                Optional.empty(),
                                Optional.of(new ExpectedPeriod(Optional.empty(), Optional.of(Year.of(2040)))),
                                Optional.empty()),
                        statement(StatementKind.BASE_YEAR, 2045, HeatSupplyCategory.NO_INFORMATION)));
    }

    private static SupplyStatement statement(StatementKind kind, int year, HeatSupplyCategory category) {
        return new SupplyStatement(kind, Year.of(year), category, Optional.empty(), Optional.empty(), Optional.empty());
    }
}
