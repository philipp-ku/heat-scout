package de.myheatplan.app.api.search;

import static org.assertj.core.api.Assertions.assertThat;

import de.myheatplan.adapters.search.postgis.AddressFixtures;
import de.myheatplan.adapters.search.postgis.AddressFixtures.LocatedAddress;
import de.myheatplan.adapters.shared.postgis.PostgisContainers;
import de.myheatplan.app.api.ApiApplication;
import de.myheatplan.domain.shared.address.Address;
import de.myheatplan.domain.shared.heatsupply.City;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Optional;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * End-to-end test of {@code POST /api/v1/addresses/nearest} (#123, US-206, ADR-0013): the API runs against PostGIS
 * with the Liquibase schema and the default configuration (maximum distance 50 m). The point is sent only in the POST
 * body, never in the URL. Web, JDBC and MyHeatPlan loggers run at DEBUG, so the log capture test also sees request and
 * response body logging (NFR-001, NFR-002).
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
class NearestAddressApiTest {

    private static final String NEAREST_PATH = "/api/v1/addresses/nearest";
    private static final String SEARCH_PATH = "/api/v1/addresses/search";
    private static final String PROBLEM_JSON = "application/problem+json";

    /** Latitude of "Quendelstieg 173K"; one degree of latitude is about 111.3 km there. */
    private static final double QUENDELSTIEG_LATITUDE = 52.43217;

    private static final double QUENDELSTIEG_LONGITUDE = 13.47891;

    /** About 2.6 m from "Quendelstieg 173K", with coordinates that cannot be confused with ports or timestamps. */
    private static final String POINT_NEAR_QUENDELSTIEG = point("13.47893", "52.43219");

    /** Fragments of the requested points and of the found address; none may appear in the log or in a problem. */
    private static final List<String> PERSONAL_FRAGMENTS = List.of(
            "uendelstieg",
            "UENDELSTIEG",
            "173k",
            "173K",
            "173 k",
            "173 K",
            "13.4789",
            "52.4321",
            "193.4789",
            "92.4321");

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer POSTGIS = PostgisContainers.newPostgisContainer();

    @LocalServerPort
    private int port;

    @Autowired
    private DataSource dataSource;

    private final JsonMapper json = JsonMapper.builder().build();

    @BeforeEach
    void insertAddressesOfBothCities() {
        AddressFixtures fixtures = new AddressFixtures(dataSource);
        fixtures.deleteAll();
        fixtures.insertVersionWith(
                "DS-BER-02",
                "ACTIVE",
                List.of(
                        new LocatedAddress(
                                new Address(
                                        City.BERLIN,
                                        "0000999001",
                                        "Quendelstieg",
                                        173,
                                        Optional.of("K"),
                                        "12355",
                                        "Rudow",
                                        "Neukölln"),
                                QUENDELSTIEG_LONGITUDE,
                                QUENDELSTIEG_LATITUDE),
                        new LocatedAddress(
                                new Address(
                                        City.BERLIN,
                                        "0000999002",
                                        "Torstraße",
                                        1,
                                        Optional.empty(),
                                        "10119",
                                        "Mitte",
                                        "Mitte"),
                                QUENDELSTIEG_LONGITUDE + 0.0003,
                                QUENDELSTIEG_LATITUDE)));
        fixtures.insertVersionWith(
                "DS-HH-05",
                "ACTIVE",
                List.of(new LocatedAddress(
                        new Address(
                                City.HAMBURG,
                                "02;1;01;102;0102;R0530;1",
                                "Rathausmarkt",
                                1,
                                Optional.empty(),
                                "20095",
                                "Hamburg-Altstadt",
                                "Hamburg-Mitte"),
                        9.99302,
                        53.55073)));
    }

    // --- criterion 1: the nearest address in the form of the search ---

    @Test
    void givenPointNearSeveralAddresses_whenFindingTheNearest_thenItIsReturnedInTheSameFormAsByTheSearch()
            throws Exception {
        JsonNode body = nearestOk(POINT_NEAR_QUENDELSTIEG);

        assertThat(body.path("result").asString()).isEqualTo("FOUND");
        assertThat(body.path("address").path("formatted").asString()).isEqualTo("Quendelstieg 173K, 12355 Berlin");
        JsonNode search = json.readTree(
                post(SEARCH_PATH, "{\"query\": \"Quendelstieg 173k\"}").body());
        assertThat(search.path("result").asString()).isEqualTo("MATCH");
        assertThat(body.path("address")).isEqualTo(search.path("addresses").get(0));
    }

    @Test
    void givenPointInHamburg_whenFindingTheNearest_thenTheHamburgAddressIsReturnedWithoutASuffix() throws Exception {
        JsonNode body = nearestOk(point("9.99312", "53.55073"));

        assertThat(body.path("result").asString()).isEqualTo("FOUND");
        assertThat(body.path("address").path("formatted").asString()).isEqualTo("Rathausmarkt 1, 20095 Hamburg");
        assertThat(body.path("address").has("houseNumberSuffix"))
                .as("absent suffix is omitted")
                .isFalse();
    }

    // --- criterion 2: no address within the maximum distance of 50 m ---

    @Test
    void givenPointFarFromAnyAddress_whenFindingTheNearest_thenItIsNoneNearbyWithoutAnAddress() throws Exception {
        JsonNode body = nearestOk(point("13.2", "52.6"));

        assertThat(body.path("result").asString()).isEqualTo("NONE_NEARBY");
        assertThat(body.has("address")).as("absent address is omitted").isFalse();
    }

    /** 0.00044 degrees of latitude are about 49.0 m, 0.00046 degrees about 51.2 m. */
    @Test
    void givenDefaultConfiguration_whenFindingTheNearest_thenTheMaximumDistanceIsFiftyMetres() throws Exception {
        String longitude = Double.toString(QUENDELSTIEG_LONGITUDE);

        JsonNode inside = nearestOk(point(longitude, Double.toString(QUENDELSTIEG_LATITUDE + 0.00044)));
        JsonNode outside = nearestOk(point(longitude, Double.toString(QUENDELSTIEG_LATITUDE + 0.00046)));

        assertThat(inside.path("result").asString()).isEqualTo("FOUND");
        assertThat(outside.path("result").asString()).isEqualTo("NONE_NEARBY");
    }

    // --- criterion 5: missing or invalid point ---

    @ParameterizedTest(name = "[{0}]")
    @ValueSource(
            strings = {
                "",
                "null",
                "{}",
                "{\"location\": null}",
                "{\"location\": {\"type\": \"Point\"}}",
                "{\"location\": {\"type\": \"Point\", \"coordinates\": [13.47893]}}",
                "{\"location\": {\"type\": \"LineString\", \"coordinates\": [13.47893, 52.43219]}}",
                "{\"location\": {\"type\": \"Polygon\", \"coordinates\": [[[13.47893, 52.43219]]]}}",
                "{\"location\": {\"type\": \"Point\", \"coordinates\": [193.47893, 52.43219]}}",
                "{\"location\": {\"type\": \"Point\", \"coordinates\": [13.47893, 92.43219]}}",
                "{\"location\": {\"type\": \"Point\", \"coordinates\": [13.47893, 52.43219"
            })
    void givenMissingOrInvalidPoint_whenFindingTheNearest_thenItIsA400ProblemWithoutTheCoordinates(String body)
            throws Exception {
        HttpResponse<String> response = post(NEAREST_PATH, body);

        assertProblem(response, 400);
        assertThat(response.body()).doesNotContain(PERSONAL_FRAGMENTS);
    }

    @Test
    void givenBodyWithAnotherContentType_whenFindingTheNearest_thenItIsA415ProblemWithoutTheCoordinates()
            throws Exception {
        HttpResponse<String> response = post(NEAREST_PATH, "text/plain", POINT_NEAR_QUENDELSTIEG);

        assertProblem(response, 415);
        assertThat(response.body()).doesNotContain(PERSONAL_FRAGMENTS);
    }

    @Test
    void givenAcceptHeaderWithoutJson_whenFindingTheNearest_thenItIsA406ProblemWithoutTheCoordinates()
            throws Exception {
        HttpResponse<String> response = post(NEAREST_PATH, "application/json", "text/html", POINT_NEAR_QUENDELSTIEG);

        assertProblem(response, 406);
        assertThat(response.body()).doesNotContain(PERSONAL_FRAGMENTS);
    }

    @Test
    void givenGetRequest_whenCallingTheNearestPath_thenMethodNotAllowed() throws Exception {
        try (HttpClient client = HttpClient.newHttpClient()) {
            HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + NEAREST_PATH))
                    .GET()
                    .build();

            assertThat(client.send(request, HttpResponse.BodyHandlers.ofString())
                            .statusCode())
                    .isEqualTo(405);
        }
    }

    // --- criterion 6: not logged, not stored ---

    @Test
    void givenFoundNoneAndInvalidRequests_whenLoggedAtDebug_thenNeitherPointNorAddressIsLoggedOrStored(
            CapturedOutput output) throws Exception {
        long addressesBefore = rowCount("address");
        long versionsBefore = rowCount("data_version");

        HttpResponse<String> found = post(NEAREST_PATH, POINT_NEAR_QUENDELSTIEG);
        HttpResponse<String> none = post(NEAREST_PATH, point("13.47891", "52.43299"));
        List<HttpResponse<String>> rejected = List.of(
                post(NEAREST_PATH, point("193.47893", "52.43219")),
                post(
                        NEAREST_PATH,
                        "{\"location\": {\"type\": \"Polygon\", \"coordinates\": [[[13.47893, 52.43219]]]}}"),
                post(NEAREST_PATH, "{\"location\": \"13.47893 52.43219\"}"),
                post(NEAREST_PATH, "{\"location\": {\"type\": \"Point\", \"coordinates\": [13.47893, 52.43219"));

        assertThat(found.statusCode()).isEqualTo(200);
        assertThat(found.body()).as("the address is part of the response body").contains("Quendelstieg");
        assertThat(none.statusCode()).isEqualTo(200);
        assertThat(rejected).allSatisfy(response -> {
            assertThat(response.statusCode()).isEqualTo(400);
            assertThat(response.body()).doesNotContain(PERSONAL_FRAGMENTS);
        });
        assertThat(output.getAll())
                .as("the DEBUG logging is active, so the request handling is visible in the log")
                .contains(NEAREST_PATH);
        assertThat(output.getAll()).doesNotContain(PERSONAL_FRAGMENTS).doesNotContain("52.4329");
        assertThat(rowCount("address")).as("addresses after the requests").isEqualTo(addressesBefore);
        assertThat(rowCount("data_version"))
                .as("data versions after the requests")
                .isEqualTo(versionsBefore);
    }

    // --- helpers ---

    private static String point(String longitude, String latitude) {
        return "{\"location\": {\"type\": \"Point\", \"coordinates\": [" + longitude + ", " + latitude + "]}}";
    }

    private JsonNode nearestOk(String body) throws IOException, InterruptedException {
        HttpResponse<String> response = post(NEAREST_PATH, body);
        assertThat(response.statusCode()).as("status of %s", response.body()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type"))
                .hasValueSatisfying(type -> assertThat(type).startsWith("application/json"));
        return json.readTree(response.body());
    }

    private HttpResponse<String> post(String path, String body) throws IOException, InterruptedException {
        return post(path, "application/json", body);
    }

    private HttpResponse<String> post(String path, String contentType, String body)
            throws IOException, InterruptedException {
        return post(path, contentType, "application/json, application/problem+json", body);
    }

    private HttpResponse<String> post(String path, String contentType, String accept, String body)
            throws IOException, InterruptedException {
        try (HttpClient client = HttpClient.newHttpClient()) {
            HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                    .header("Content-Type", contentType)
                    .header("Accept", accept)
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();
            return client.send(request, HttpResponse.BodyHandlers.ofString());
        }
    }

    private void assertProblem(HttpResponse<String> response, int status) {
        assertThat(response.statusCode()).as("status of %s", response.body()).isEqualTo(status);
        assertThat(response.headers().firstValue("Content-Type"))
                .hasValueSatisfying(type -> assertThat(type).startsWith(PROBLEM_JSON));
        assertThat(json.readTree(response.body()).path("status").asInt()).isEqualTo(status);
    }

    private long rowCount(String table) {
        Long count = new JdbcTemplate(dataSource).queryForObject("SELECT count(*) FROM " + table, Long.class);
        return count == null ? 0 : count;
    }
}
