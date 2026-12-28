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
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
import tools.jackson.databind.node.ObjectNode;

/**
 * End-to-end test of {@code POST /api/v1/addresses/search} (#71, US-201, US-204, ADR-0013): the API runs against
 * PostGIS with the Liquibase schema and the default configuration (threshold 0.5, limit 20,
 * candidate pool 50). The active address versions of both cities are written with the search text of
 * {@code AddressSearchText.of}, as the import does, so the search text has no city name; city words of the query filter
 * the candidates (decision 4 as changed on 2026-12-22). The typed text is sent only in the POST body, never in the URL.
 * Web, JDBC and MyHeatPlan loggers run at DEBUG, so the
 * log capture test also sees request and response body logging (NFR-001, NFR-002).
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
class AddressSearchApiTest {

    private static final String SEARCH_PATH = "/api/v1/addresses/search";
    private static final String LOOKUP_PATH = "/api/v1/heat-supply-areas/lookup";
    private static final String PROBLEM_JSON = "application/problem+json";
    private static final String BERLIN_ADDRESSES = "DS-BER-02";
    private static final String HAMBURG_ADDRESSES = "DS-HH-05";
    private static final int LIMIT = 20;

    private static final double RATHAUSMARKT_1_LONGITUDE = 9.99302;
    private static final double RATHAUSMARKT_1_LATITUDE = 53.55073;

    /**
     * Distinctive address of the log capture test: a street name and house number that occur nowhere else, with
     * coordinates whose fragments cannot be confused with ports or timestamps. No fragment may appear in the log.
     */
    private static final String TYPED_TEXT = "Quendelstieg 173k";

    private static final List<String> TYPED_FRAGMENTS =
            List.of("uendelstieg", "UENDELSTIEG", "uendel", "173k", "173K", "173 k", "173 K", "13.4789", "52.4321");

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
        List<LocatedAddress> berlin = new ArrayList<>(IntStream.rangeClosed(1, 22)
                .mapToObj(number -> berlin("Unter den Linden", number, Optional.empty(), "10117", "Mitte"))
                .toList());
        berlin.addAll(List.of(
                berlin("Torstraße", 1, Optional.empty(), "10119", "Mitte"),
                berlin("Kurfürstendamm", 21, Optional.empty(), "10719", "Charlottenburg"),
                berlin("Straße des 17. Juni", 135, Optional.empty(), "10623", "Tiergarten"),
                berlin("Hauptstraße", 5, Optional.empty(), "10827", "Schöneberg"),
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
                        13.47891,
                        52.43217)));
        fixtures.insertVersionWith(BERLIN_ADDRESSES, "ACTIVE", berlin);
        fixtures.insertVersionWith(
                HAMBURG_ADDRESSES,
                "ACTIVE",
                List.of(
                        new LocatedAddress(
                                hamburgAddress("Rathausmarkt", 1, "20095", "Hamburg-Altstadt"),
                                RATHAUSMARKT_1_LONGITUDE,
                                RATHAUSMARKT_1_LATITUDE),
                        new LocatedAddress(
                                hamburgAddress("Rathausmarkt", 5, "20095", "Hamburg-Altstadt"), 9.99312, 53.55080),
                        new LocatedAddress(hamburgAddress("Torstraße", 1, "22041", "Wandsbek"), 10.07, 53.58),
                        new LocatedAddress(
                                hamburgAddress("Neue Große Bergstraße", 1, "22767", "Altona-Altstadt"), 9.93, 53.55)));
    }

    // --- criterion 1: a valid address resolves to a single location ---

    /** #71 criterion 1, US-201 AC1: a Berlin address with its formatted text and its point in EPSG:4326. */
    @Test
    void givenValidBerlinAddress_whenSearching_thenItIsAMatchWithFormattedTextPartsAndPoint() throws Exception {
        JsonNode body = searchOk("Kurfürstendamm 21");

        assertThat(body.path("result").asString()).isEqualTo("MATCH");
        assertThat(body.path("addresses")).hasSize(1);
        JsonNode found = body.path("addresses").get(0);
        assertThat(found.path("formatted").asString()).isEqualTo("Kurfürstendamm 21, 10719 Berlin");
        assertThat(found.path("street").asString()).isEqualTo("Kurfürstendamm");
        assertThat(found.path("houseNumber").asInt()).isEqualTo(21);
        assertThat(found.has("houseNumberSuffix"))
                .as("absent suffix is omitted")
                .isFalse();
        assertThat(found.path("postcode").asString()).isEqualTo("10719");
        assertThat(found.path("district").asString()).isEqualTo("Charlottenburg");
        assertThat(found.path("city").asString()).isEqualTo("BERLIN");
        assertThat(found.path("location").path("type").asString()).isEqualTo("Point");
        assertThat(found.path("location").path("coordinates")).hasSize(2);
    }

    /** #71 criterion 1, US-201 AC1: a Hamburg address; its location can be passed unchanged to the lookup (#72). */
    @Test
    void givenValidHamburgAddress_whenSearching_thenItIsAMatchWhoseLocationTheLookupAccepts() throws Exception {
        JsonNode body = searchOk("Rathausmarkt 1");

        assertThat(body.path("result").asString()).isEqualTo("MATCH");
        JsonNode found = body.path("addresses").get(0);
        assertThat(found.path("formatted").asString()).isEqualTo("Rathausmarkt 1, 20095 Hamburg");
        assertThat(found.path("city").asString()).isEqualTo("HAMBURG");
        assertThat(found.path("location").path("coordinates").get(0).asDouble()).isEqualTo(RATHAUSMARKT_1_LONGITUDE);
        assertThat(found.path("location").path("coordinates").get(1).asDouble()).isEqualTo(RATHAUSMARKT_1_LATITUDE);

        ObjectNode lookupRequest = json.createObjectNode();
        lookupRequest.set("location", found.path("location"));
        HttpResponse<String> lookup = post(LOOKUP_PATH, json.writeValueAsString(lookupRequest));
        assertThat(lookup.statusCode())
                .as("lookup with the found location: %s", lookup.body())
                .isEqualTo(200);
    }

    @Test
    void givenAddressWithSuffix_whenSearching_thenTheSuffixIsPartOfTheFormattedTextAndTheResponse() throws Exception {
        JsonNode found = searchOk(TYPED_TEXT).path("addresses").get(0);

        assertThat(found.path("formatted").asString()).isEqualTo("Quendelstieg 173K, 12355 Berlin");
        assertThat(found.path("houseNumberSuffix").asString()).isEqualTo("K");
    }

    /** Decision 4 as changed on 2026-12-22: the city word is removed from the text and filters the candidates. */
    @Test
    void givenStreetNumberAndBerlin_whenSearching_thenItIsAMatch() throws Exception {
        JsonNode body = searchOk("Unter den Linden 1 Berlin");

        assertThat(body.path("result").asString()).isEqualTo("MATCH");
        assertThat(formattedTexts(body)).containsExactly("Unter den Linden 1, 10117 Berlin");
    }

    /** Decision 4 as changed on 2026-12-22: Torstraße 1 exists in both cities; the city filter makes it unique. */
    @Test
    void givenStreetNumberAndHamburgForAnAddressInBothCities_whenSearching_thenTheHamburgAddressIsAMatch()
            throws Exception {
        JsonNode body = searchOk("Torstr. 1 Hamburg");

        assertThat(body.path("result").asString()).isEqualTo("MATCH");
        assertThat(formattedTexts(body)).containsExactly("Torstraße 1, 22041 Hamburg");
    }

    /** Decision 4 as changed on 2026-12-22: a street of both cities plus a city word lists only that city. */
    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "Torstraße Hamburg | HAMBURG | Torstraße 1, 22041 Hamburg",
                "Berlin Torstraße | BERLIN | Torstraße 1, 10119 Berlin"
            })
    void givenStreetOfBothCitiesAndACityWord_whenSearching_thenOnlyAddressesOfThatCityAreCandidates(
            String query, String expectedCity, String expectedFirst) throws Exception {
        JsonNode body = searchOk(query);

        assertThat(body.path("result").asString()).isEqualTo("CANDIDATES");
        assertThat(body.path("addresses")
                        .valueStream()
                        .map(address -> address.path("city").asString()))
                .isNotEmpty()
                .containsOnly(expectedCity);
        assertThat(formattedTexts(body)).first().isEqualTo(expectedFirst);
    }

    /** Decision 4 as changed on 2026-12-22: a district plus a city word lists only addresses of that city. */
    @Test
    void givenDistrictAndBerlin_whenSearching_thenOnlyBerlinAddressesAreCandidates() throws Exception {
        JsonNode body = searchOk("Mitte Berlin");

        assertThat(body.path("result").asString()).isEqualTo("CANDIDATES");
        assertThat(body.path("addresses")
                        .valueStream()
                        .map(address -> address.path("city").asString()))
                .isNotEmpty()
                .containsOnly("BERLIN");
    }

    /**
     * Decisions 3 and 4: without the city in the search text, all query words of "Große Bergstraße 1" are in the
     * search text of "Neue Große Bergstraße 1"; the street is longer, so it is no match.
     */
    @Test
    void givenThePartOfALongerStreetNameAndANumber_whenSearching_thenTheLongerStreetIsACandidateNotAMatch()
            throws Exception {
        JsonNode body = searchOk("Große Bergstraße 1");

        assertThat(body.path("result").asString()).isEqualTo("CANDIDATES");
        assertThat(formattedTexts(body)).first().isEqualTo("Neue Große Bergstraße 1, 22767 Hamburg");
    }

    // --- criterion 2: ambiguous or incomplete input, variants ---

    /** #71 criterion 2, US-201 AC2: the same street and number in both cities. */
    @Test
    void givenAddressInBothCitiesWithoutCity_whenSearching_thenBothAreCandidatesFirst() throws Exception {
        JsonNode body = searchOk("Torstraße 1");

        assertThat(body.path("result").asString()).isEqualTo("CANDIDATES");
        assertThat(body.path("addresses").size()).isBetween(2, LIMIT);
        assertThat(formattedTexts(body).subList(0, 2))
                .containsExactly("Torstraße 1, 10119 Berlin", "Torstraße 1, 22041 Hamburg");
    }

    /** #71 criterion 2: a street without house number gives a ranked list limited to 20 addresses. */
    @Test
    void givenStreetWithoutHouseNumber_whenSearching_thenTwentyRankedCandidatesAreReturned() throws Exception {
        JsonNode body = searchOk("Unter den Linden");

        assertThat(body.path("result").asString()).isEqualTo("CANDIDATES");
        assertThat(body.path("addresses")
                        .valueStream()
                        .map(address -> address.path("houseNumber").asInt())
                        .toList())
                .containsExactlyElementsOf(
                        IntStream.rangeClosed(1, LIMIT).boxed().toList());
    }

    /** #71 criterion 2: "Str." / "Straße", missing umlauts and a small typo are found. */
    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "Strasse des 17. Juni 135 | MATCH      | Straße des 17. Juni 135, 10623 Berlin",
                "Hauptstr. 5              | MATCH      | Hauptstraße 5, 10827 Berlin",
                "Kurfuerstendamm 21       | MATCH      | Kurfürstendamm 21, 10719 Berlin",
                "Kurfürstendam 21         | CANDIDATES | Kurfürstendamm 21, 10719 Berlin",
                "Rathausmrkt 1            | CANDIDATES | Rathausmarkt 1, 20095 Hamburg"
            })
    void givenCommonVariantOrSmallTypo_whenSearching_thenTheAddressIsFoundFirst(
            String query, String expectedResult, String expectedFirst) throws Exception {
        JsonNode body = searchOk(query);

        assertThat(body.path("result").asString()).isEqualTo(expectedResult);
        assertThat(formattedTexts(body)).first().isEqualTo(expectedFirst);
    }

    // --- #84: exact addresses that rank below many similar ones ---

    /** #84 criterion 1, US-201 AC1: 60 addresses "Buchholzer Straße" resemble the input more than the address. */
    @Test
    void givenExactAddressBelowMoreSimilarOnes_whenSearching_thenItIsAMatch() throws Exception {
        replaceBerlinAddresses(berlin("Straße 55", 4, Optional.empty(), "13127", "Französisch Buchholz"));
        assertSimilarAddressesAbove("str 55 4 buchholz", "str 55 4 13127 franzoesisch buchholz");

        JsonNode body = searchOk("Straße 55 4 Buchholz");

        assertThat(body.path("result").asString()).isEqualTo("MATCH");
        assertThat(formattedTexts(body)).containsExactly("Straße 55 4, 13127 Berlin");
    }

    /**
     * #84 criteria 2 and 3, US-201 AC2: the second address ranks below the similar ones, the first above them. The
     * district "Buchholz" is made up, so that the first address is the most similar of all.
     */
    @Test
    void givenTwoExactAddressesOneBelowMoreSimilarOnes_whenSearching_thenBothAreInAListOfAtMostTwenty()
            throws Exception {
        replaceBerlinAddresses(
                berlin("Straße 55", 4, Optional.empty(), "13127", "Französisch Buchholz"),
                berlin("Straße 55", 4, Optional.empty(), "13129", "Buchholz"));
        assertSimilarAddressesAbove("str 55 4 buchholz", "str 55 4 13127 franzoesisch buchholz");

        JsonNode body = searchOk("Straße 55 4 Buchholz");

        assertThat(body.path("result").asString()).isEqualTo("CANDIDATES");
        assertThat(formattedTexts(body))
                .hasSize(LIMIT)
                .contains("Straße 55 4, 13127 Berlin", "Straße 55 4, 13129 Berlin");
    }

    // --- criterion 3: outside coverage ---

    /** #71 criterion 3, US-204 AC1, Q-023: the postcode does not occur in the address index. */
    @Test
    void givenPostcodeOutsideTheIndex_whenSearching_thenItIsOutsideCoverageWithoutAddresses() throws Exception {
        JsonNode body = searchOk("Marienplatz 1, 80331 München");

        assertThat(body.path("result").asString()).isEqualTo("OUTSIDE_COVERAGE");
        assertThat(body.path("addresses").isArray()).isTrue();
        assertThat(body.path("addresses")).isEmpty();
    }

    // --- criterion 4: not found ---

    /** #71 criterion 4, US-201 AC3, US-204 AC2: no match, with a covered postcode, without postcode, other city. */
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"Quatschweg 99, 10117", "Xylophonallee 3", "Marienplatz 1 München"})
    void givenInputWithoutMatch_whenSearching_thenItIsNotFoundWithoutAddresses(String query) throws Exception {
        JsonNode body = searchOk(query);

        assertThat(body.path("result").asString()).isEqualTo("NOT_FOUND");
        assertThat(body.path("addresses").isArray()).isTrue();
        assertThat(body.path("addresses")).isEmpty();
    }

    // --- invalid requests (decision 6) ---

    @ParameterizedTest(name = "{0}")
    @ValueSource(
            strings = {
                "{\"query\": \"ab\"}",
                "{\"query\": \"   \"}",
                "{\"query\": \"...\"}",
                "{\"query\": null}",
                "{}",
                "{\"query\": 5}",
                "{\"query\": [\"Torstraße 1\"]}",
                "{\"query\": \"Torstraße 1"
            })
    void givenInvalidOrUnreadableBody_whenSearching_thenItIsA400ProblemDetail(String body) throws Exception {
        assertProblem(post(SEARCH_PATH, body), 400);
    }

    /** Decisions 4 and 6: city words are removed before the length check, so a city word alone is too short. */
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"Berlin", "Hamburg", "Berlin Hamburg"})
    void givenOnlyCityWords_whenSearching_thenItIsA400ProblemDetailWithoutTheValue(String query) throws Exception {
        HttpResponse<String> response = post(SEARCH_PATH, queryBody(query));

        assertProblem(response, 400);
        assertThat(response.body()).doesNotContain(query);
    }

    @Test
    void givenQueryWith101CharactersAfterNormalisation_whenSearching_thenItIsA400ProblemDetail() throws Exception {
        String query = "Torstraße " + "x".repeat(94); // "torstr " plus 94 characters

        assertProblem(post(SEARCH_PATH, queryBody(query)), 400);
    }

    @Test
    void givenQueryWith100CharactersAfterNormalisation_whenSearching_thenItIsAnswered() throws Exception {
        String query = "Torstraße " + "x".repeat(93); // "torstr " plus 93 characters

        HttpResponse<String> response = post(SEARCH_PATH, queryBody(query));

        assertThat(response.statusCode()).as("status of %s", response.body()).isEqualTo(200);
    }

    @Test
    void givenGetRequest_whenCallingTheSearchPath_thenMethodNotAllowed() throws Exception {
        assertThat(get(SEARCH_PATH).statusCode()).isEqualTo(405);
        assertThat(get(SEARCH_PATH + "?query=Torstra%C3%9Fe%201").statusCode())
                .as("addresses are never accepted in the URL")
                .isEqualTo(405);
    }

    /** ADR-0013, check 7: a body that is not sent as JSON is answered with a documented 415 problem. */
    @Test
    void givenBodyWithAnotherContentType_whenSearching_thenItIsA415ProblemDetail() throws Exception {
        HttpResponse<String> response =
                post(SEARCH_PATH, "text/plain", "application/json, application/problem+json", queryBody("Torstraße 1"));

        assertProblem(response, 415);
    }

    /** ADR-0013, check 7: a client that accepts no JSON gets a documented 406 problem. */
    @Test
    void givenAcceptHeaderWithoutJson_whenSearching_thenItIsA406ProblemDetail() throws Exception {
        HttpResponse<String> response = post(SEARCH_PATH, "application/json", "text/html", queryBody(TYPED_TEXT));

        assertProblem(response, 406);
        assertThat(response.body()).doesNotContain(TYPED_FRAGMENTS);
    }

    // --- criterion 5: not logged, not stored, not in the URL ---

    /**
     * #71 criterion 5, US-201 AC4, NFR-001, NFR-002: neither a valid search, an invalid query, a wrongly typed body nor
     * malformed JSON logs or echoes any fragment of the typed text or of the found location; only the response body of
     * the valid search contains the address. Nothing is stored.
     */
    @Test
    void givenValidInvalidWronglyTypedAndMalformedSearches_whenLoggedAtDebug_thenNoTypedFragmentIsLogged(
            CapturedOutput output) throws Exception {
        long addressesBefore = rowCount("address");
        long versionsBefore = rowCount("data_version");

        HttpResponse<String> valid = post(SEARCH_PATH, queryBody(TYPED_TEXT));
        List<HttpResponse<String>> rejected = List.of(
                post(SEARCH_PATH, queryBody(TYPED_TEXT + " " + "x".repeat(100))),
                post(SEARCH_PATH, "{\"query\": [\"" + TYPED_TEXT + "\"]}"),
                post(SEARCH_PATH, "{\"query\": {\"street\": \"Quendelstieg\", \"houseNumber\": \"173k\"}}"),
                post(SEARCH_PATH, "{\"query\": 5}"),
                post(SEARCH_PATH, "{\"query\": \"" + TYPED_TEXT),
                post(SEARCH_PATH, "{\"query\": " + TYPED_TEXT + "}"),
                post(SEARCH_PATH, "{\"query\": Quendelstieg}"));

        assertThat(valid.statusCode()).isEqualTo(200);
        assertThat(valid.body()).as("the address is part of the response body").contains("Quendelstieg");
        assertThat(rejected).allSatisfy(response -> {
            assertThat(response.statusCode()).isEqualTo(400);
            assertThat(response.body()).doesNotContain(TYPED_FRAGMENTS);
        });
        assertThat(output.getAll())
                .as("the DEBUG logging is active, so the request handling is visible in the log")
                .contains(SEARCH_PATH);
        assertThat(output.getAll()).doesNotContain(TYPED_FRAGMENTS);
        assertThat(rowCount("address")).as("addresses after the searches").isEqualTo(addressesBefore);
        assertThat(rowCount("data_version"))
                .as("data versions after the searches")
                .isEqualTo(versionsBefore);
    }

    // --- helpers ---

    /** Replaces all addresses by the given ones plus "Buchholzer Straße 1" to "60". */
    private void replaceBerlinAddresses(LocatedAddress... addresses) {
        AddressFixtures fixtures = new AddressFixtures(dataSource);
        fixtures.deleteAll();
        List<LocatedAddress> all = new ArrayList<>(IntStream.rangeClosed(1, 60)
                .mapToObj(number -> berlin("Buchholzer Straße", number, Optional.empty(), "13156", "Niederschönhausen"))
                .toList());
        all.addAll(List.of(addresses));
        fixtures.insertVersionWith(BERLIN_ADDRESSES, "ACTIVE", all);
    }

    /** Guards the test data: at least 60 stored addresses are more similar to the text than the exact address. */
    private void assertSimilarAddressesAbove(String text, String exactSearchText) {
        assertThat(new JdbcTemplate(dataSource)
                        .queryForObject(
                                "SELECT count(*) FROM address"
                                        + " WHERE strict_word_similarity(?, search_text) > strict_word_similarity(?, ?)",
                                Integer.class,
                                text,
                                text,
                                exactSearchText))
                .isGreaterThanOrEqualTo(60);
    }

    private JsonNode searchOk(String query) throws IOException, InterruptedException {
        HttpResponse<String> response = post(SEARCH_PATH, queryBody(query));
        assertThat(response.statusCode()).as("status of %s", response.body()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type"))
                .hasValueSatisfying(type -> assertThat(type).startsWith("application/json"));
        return json.readTree(response.body());
    }

    private String queryBody(String query) {
        ObjectNode body = json.createObjectNode();
        body.put("query", query);
        return json.writeValueAsString(body);
    }

    private static List<String> formattedTexts(JsonNode body) {
        return body.path("addresses")
                .valueStream()
                .map(address -> address.path("formatted").asString())
                .toList();
    }

    private HttpResponse<String> post(String path, String body) throws IOException, InterruptedException {
        return post(path, "application/json", "application/json, application/problem+json", body);
    }

    private HttpResponse<String> post(String path, String contentType, String accept, String body)
            throws IOException, InterruptedException {
        try (HttpClient client = HttpClient.newHttpClient()) {
            HttpRequest request = HttpRequest.newBuilder(uri(path))
                    .header("Content-Type", contentType)
                    .header("Accept", accept)
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();
            return client.send(request, HttpResponse.BodyHandlers.ofString());
        }
    }

    private HttpResponse<String> get(String path) throws IOException, InterruptedException {
        try (HttpClient client = HttpClient.newHttpClient()) {
            return client.send(HttpRequest.newBuilder(uri(path)).GET().build(), HttpResponse.BodyHandlers.ofString());
        }
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    private void assertProblem(HttpResponse<String> response, int status) {
        assertThat(response.statusCode()).as("status of %s", response.body()).isEqualTo(status);
        assertThat(response.headers().firstValue("Content-Type"))
                .hasValueSatisfying(type -> assertThat(type).startsWith(PROBLEM_JSON));
        JsonNode problem = json.readTree(response.body());
        assertThat(problem.path("status").asInt()).isEqualTo(status);
    }

    private long rowCount(String table) {
        Long count = new JdbcTemplate(dataSource).queryForObject("SELECT count(*) FROM " + table, Long.class);
        return count == null ? 0 : count;
    }

    private static LocatedAddress berlin(
            String street, int houseNumber, Optional<String> suffix, String postcode, String district) {
        return new LocatedAddress(
                new Address(
                        City.BERLIN,
                        street + " " + houseNumber + suffix.orElse("") + " " + postcode,
                        street,
                        houseNumber,
                        suffix,
                        postcode,
                        district,
                        "Mitte"),
                13.38 + houseNumber / 10_000.0,
                52.51);
    }

    private static Address hamburgAddress(String street, int houseNumber, String postcode, String district) {
        return new Address(
                City.HAMBURG,
                street + " " + houseNumber + " " + postcode,
                street,
                houseNumber,
                Optional.empty(),
                postcode,
                district,
                "Hamburg-Mitte");
    }
}
