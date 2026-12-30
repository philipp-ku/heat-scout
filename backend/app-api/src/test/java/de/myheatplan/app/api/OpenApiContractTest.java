package de.myheatplan.app.api;

import static org.assertj.core.api.Assertions.assertThat;

import de.myheatplan.adapters.shared.postgis.PostgisContainers;
import de.myheatplan.domain.shared.buildingcheck.BuildingAgeClass;
import de.myheatplan.domain.shared.buildingcheck.BuildingTypeCategory;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.cfg.JsonNodeFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Drift test of the API contract (ADR-0013, #72): the OpenAPI document that springdoc generates must equal the
 * committed {@code api/openapi.json} (compared as JSON, so formatting and key order do not matter). The document
 * endpoint is enabled only in this test context; it is off by default (see {@code ApiApplicationSmokeTest}).
 *
 * <p>To update the committed file after an intended API change, run
 *
 * <pre>
 * ./gradlew :app-api:test --tests '*OpenApiContractTest' -PupdateOpenApi
 * </pre>
 *
 * which passes the system property {@value #UPDATE_PROPERTY}{@code =true}: the test then writes the generated
 * document pretty-printed with sorted keys instead of comparing it.
 */
@Testcontainers
@SpringBootTest(
        classes = ApiApplication.class,
        webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = {"springdoc.api-docs.enabled=true", "myheatplan.public-base-url=https://myheatplan.example"})
class OpenApiContractTest {

    static final String UPDATE_PROPERTY = "myheatplan.openapi.update";

    /** {@code api/openapi.json} in the repository root, seen from {@code backend/app-api}. */
    private static final Path COMMITTED_DOCUMENT = Path.of("..", "..", "api", "openapi.json");

    private static final String UPDATE_COMMAND =
            "./gradlew :app-api:test --tests '*OpenApiContractTest' -PupdateOpenApi";
    private static final String LOOKUP_PATH = "/api/v1/heat-supply-areas/lookup";
    private static final String SEARCH_PATH = "/api/v1/addresses/search";
    private static final String NEAREST_PATH = "/api/v1/addresses/nearest";
    private static final String TILE_JSON_PATH = "/api/v1/heat-supply-tiles/tilejson.json";
    private static final String TILE_PATH = "/api/v1/heat-supply-tiles/{version}/{z}/{x}/{y}.mvt";
    private static final String BUILDING_CHECK_PATH = "/api/v1/building-check/lookup";
    private static final String PROBLEM_JSON = "application/problem+json";

    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(SerializationFeature.INDENT_OUTPUT)
            .enable(JsonNodeFeature.WRITE_PROPERTIES_SORTED)
            .build();

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer POSTGIS = PostgisContainers.newPostgisContainer();

    @LocalServerPort
    private int port;

    private JsonNode generated;

    @BeforeEach
    void readGeneratedDocument() throws IOException, InterruptedException {
        HttpResponse<String> response = get("/v3/api-docs");
        assertThat(response.statusCode()).as("status of /v3/api-docs").isEqualTo(200);
        generated = JSON.readTree(response.body());
    }

    @Test
    void givenGeneratedDocument_whenComparedWithTheCommittedFile_thenTheyAreEqual() throws IOException {
        if (Boolean.getBoolean(UPDATE_PROPERTY)) {
            write(generated, COMMITTED_DOCUMENT);
        }

        assertThat(COMMITTED_DOCUMENT)
                .as("%s is missing; generate it with %s", COMMITTED_DOCUMENT.normalize(), UPDATE_COMMAND)
                .exists();
        JsonNode committed = JSON.readTree(Files.readString(COMMITTED_DOCUMENT, StandardCharsets.UTF_8));
        assertThat(generated)
                .as(
                        "the generated OpenAPI document differs from %s; if the API change is intended, run %s",
                        COMMITTED_DOCUMENT.normalize(), UPDATE_COMMAND)
                .isEqualTo(committed);
    }

    @Test
    void givenGeneratedDocument_whenWrittenInUpdateMode_thenTheFileHoldsTheSameDocumentPrettyPrinted(
            @TempDir Path directory) throws IOException {
        Path target = directory.resolve("api").resolve("openapi.json");

        write(generated, target);

        String written = Files.readString(target, StandardCharsets.UTF_8);
        assertThat(JSON.readTree(written)).isEqualTo(generated);
        assertThat(written)
                .as("pretty-printed with a final newline")
                .contains("\n  \"")
                .endsWith("}\n");
    }

    @Test
    void givenGeneratedDocument_whenInspectingTheLookup_thenItDocumentsPost200400406415And500WithProblemDetails() {
        JsonNode responses =
                generated.path("paths").path(LOOKUP_PATH).path("post").path("responses");

        assertThat(responses.propertyNames()).contains("200", "400", "406", "415", "500");
        assertThat(responses.path("406").path("content").has(PROBLEM_JSON))
                .as("406 is documented as %s", PROBLEM_JSON)
                .isTrue();
        assertThat(responses.path("415").path("content").has(PROBLEM_JSON))
                .as("415 is documented as %s", PROBLEM_JSON)
                .isTrue();
        assertThat(responses.path("400").path("content").has(PROBLEM_JSON))
                .as("400 is documented as %s", PROBLEM_JSON)
                .isTrue();
        assertThat(responses.path("500").path("content").has(PROBLEM_JSON))
                .as("500 is documented as %s", PROBLEM_JSON)
                .isTrue();
        assertThat(generated.path("paths").path(LOOKUP_PATH).has("get"))
                .as("locations only in POST bodies")
                .isFalse();
    }

    /** #71 criteria 5 and 6: all response cases of the address search; addresses only in the POST body. */
    @Test
    void givenGeneratedDocument_whenInspectingTheAddressSearch_thenItDocumentsPost200400406415And500() {
        JsonNode search = generated.path("paths").path(SEARCH_PATH);
        JsonNode responses = search.path("post").path("responses");

        assertThat(responses.propertyNames()).contains("200", "400", "406", "415", "500");
        assertThat(responses.path("200").path("content").has("application/json"))
                .as("200 is documented as application/json")
                .isTrue();
        for (String status : List.of("400", "406", "415", "500")) {
            assertThat(responses.path(status).path("content").has(PROBLEM_JSON))
                    .as("%s is documented as %s", status, PROBLEM_JSON)
                    .isTrue();
        }
        assertThat(search.path("post").path("requestBody").path("content").has("application/json"))
                .as("the query is sent as a JSON body")
                .isTrue();
        assertThat(search.has("get")).as("addresses only in POST bodies").isFalse();
        assertThat(search.path("post").path("parameters").isMissingNode()
                        || search.path("post").path("parameters").isEmpty())
                .as("no query or path parameters")
                .isTrue();
    }

    /** #75: response cases of the TileJSON of the heat supply tiles. */
    @Test
    void givenGeneratedDocument_whenInspectingTheTileJson_thenItDocumentsGet200406And500() {
        JsonNode responses =
                generated.path("paths").path(TILE_JSON_PATH).path("get").path("responses");

        assertThat(responses.propertyNames()).contains("200", "406", "500");
        assertThat(responses.path("200").path("content").has("application/json"))
                .as("200 is documented as application/json")
                .isTrue();
        for (String status : List.of("406", "500")) {
            assertThat(responses.path(status).path("content").has(PROBLEM_JSON))
                    .as("%s is documented as %s", status, PROBLEM_JSON)
                    .isTrue();
        }
    }

    /** #75: response cases of a heat supply tile, including 304 for a current ETag. */
    @Test
    void givenGeneratedDocument_whenInspectingATile_thenItDocumentsGet200304404And500() {
        JsonNode responses = generated.path("paths").path(TILE_PATH).path("get").path("responses");

        assertThat(responses.propertyNames()).contains("200", "304", "404", "500");
        assertThat(responses.path("200").path("content").propertyNames())
                .as("media types of 200")
                .containsExactly("application/vnd.mapbox-vector-tile");
        for (String status : List.of("404", "500")) {
            assertThat(responses.path(status).path("content").has(PROBLEM_JSON))
                    .as("%s is documented as %s", status, PROBLEM_JSON)
                    .isTrue();
        }
    }

    /** #123: response cases of the nearest address; the point is sent only in a POST body. */
    @Test
    void givenGeneratedDocument_whenInspectingTheNearestAddress_thenItDocumentsPost200400406415And500() {
        JsonNode nearest = generated.path("paths").path(NEAREST_PATH);
        JsonNode responses = nearest.path("post").path("responses");

        assertThat(responses.propertyNames()).contains("200", "400", "406", "415", "500");
        assertThat(responses.path("200").path("content").has("application/json"))
                .as("200 is documented as application/json")
                .isTrue();
        for (String status : List.of("400", "406", "415", "500")) {
            assertThat(responses.path(status).path("content").has(PROBLEM_JSON))
                    .as("%s is documented as %s", status, PROBLEM_JSON)
                    .isTrue();
        }
        assertThat(nearest.has("get")).as("locations only in POST bodies").isFalse();
        assertThat(enumerations(generated)).contains(List.of("FOUND", "NONE_NEARBY"));
    }

    /** #104: response cases of the building check lookup; location and city only in the POST body. */
    @Test
    void givenGeneratedDocument_whenInspectingTheBuildingCheckLookup_thenItDocumentsPost200400406415And500() {
        JsonNode lookup = generated.path("paths").path(BUILDING_CHECK_PATH);
        JsonNode responses = lookup.path("post").path("responses");

        assertThat(lookup.path("post").path("operationId").asString()).isEqualTo("lookUpBuildingCheck");
        assertThat(lookup.path("post")
                        .path("tags")
                        .valueStream()
                        .map(JsonNode::asString)
                        .toList())
                .containsExactly("Building check");
        assertThat(responses.propertyNames()).contains("200", "400", "406", "415", "500");
        assertThat(responses.path("200").path("content").has("application/json"))
                .as("200 is documented as application/json")
                .isTrue();
        for (String status : List.of("400", "406", "415", "500")) {
            assertThat(responses.path(status).path("content").has(PROBLEM_JSON))
                    .as("%s is documented as %s", status, PROBLEM_JSON)
                    .isTrue();
        }
        assertThat(lookup.path("post").path("requestBody").path("content").has("application/json"))
                .as("location and city are sent as a JSON body")
                .isTrue();
        assertThat(lookup.has("get")).as("locations only in POST bodies").isFalse();
        assertThat(lookup.path("post").path("parameters").isEmpty())
                .as("no query or path parameters")
                .isTrue();
    }

    /** #104, decision 1: one named field per fact, each with the exact type of its value. */
    @Test
    void givenGeneratedDocument_whenInspectingTheBuildingCheckResponse_thenItHasOneTypedFieldPerFact() {
        JsonNode schemas = generated.path("components").path("schemas");

        assertThat(schemas.path("BuildingCheckLookupRequest").path("properties").propertyNames())
                .containsExactlyInAnyOrder("location", "city");
        assertThat(schemas.path("BuildingCheckLookupResponse")
                        .path("properties")
                        .propertyNames())
                .containsExactlyInAnyOrder(
                        "city",
                        "heatPumpGroundSource",
                        "heatPumpAirSource",
                        "heatingMix",
                        "buildingType",
                        "buildingAge",
                        "geothermalPermission",
                        "groundSourceYield",
                        "solarPotential",
                        "heatPumpHint");
        assertThat(schemas.path("HeatPumpPotentialResponse").path("properties").propertyNames())
                .containsExactlyInAnyOrder("status", "buildingSharePercent", "relation", "source");
        assertThat(schemas.path("HeatingMixResponse").path("properties").propertyNames())
                .containsExactlyInAnyOrder(
                        "status",
                        "heatNetworkPercent",
                        "electricPercent",
                        "biogenicPercent",
                        "fossilPercent",
                        "unknownPercent",
                        "relation",
                        "source");
        assertThat(schemas.path("BuildingTypeResponse").path("properties").propertyNames())
                .containsExactlyInAnyOrder("status", "category", "relation", "source");
        assertThat(schemas.path("BuildingAgeResponse").path("properties").propertyNames())
                .containsExactlyInAnyOrder("status", "ageClass", "relation", "source");
        assertThat(schemas.path("GeothermalPermissionResponse")
                        .path("properties")
                        .propertyNames())
                .containsExactlyInAnyOrder("status", "permission", "relation", "source");
        assertThat(schemas.path("GroundSourceYieldResponse").path("properties").propertyNames())
                .containsExactlyInAnyOrder(
                        "status", "yieldClass", "boreholeDepthMetres", "operatingHoursPerYear", "relation", "source");
        assertThat(schemas.path("SolarPotentialResponse").path("properties").propertyNames())
                .containsExactlyInAnyOrder(
                        "status",
                        "suitableRoof",
                        "peakPowerKilowatts",
                        "suitableAreaSquareMetres",
                        "monument",
                        "calculatorUrl",
                        "note",
                        "yearlyYield",
                        "roofSides",
                        "source");
        assertThat(schemas.path("YearlySolarYieldResponse").path("properties").propertyNames())
                .containsExactlyInAnyOrder("fromKilowattHours", "toKilowattHours");
        assertThat(schemas.path("RoofSideGroupResponse").path("properties").propertyNames())
                .containsExactlyInAnyOrder(
                        "direction", "slopeFromDegrees", "slopeToDegrees", "powerSharePercent", "rating");
        assertThat(schemas.path("FactSourceResponse").path("properties").propertyNames())
                .containsExactlyInAnyOrder(
                        "sourceId", "attributionText", "licenseName", "licenseUrl", "dataDate", "dataDateKind");
    }

    /** #104: status, relation and the values of every fact are documented. */
    @Test
    void givenGeneratedDocument_whenSearchingTheEnumerations_thenTheBuildingCheckValuesAreListed() {
        assertThat(enumerations(generated))
                .contains(
                        List.of("BERLIN", "HAMBURG"),
                        List.of("AVAILABLE", "NO_INFORMATION"),
                        List.of("CONTAINS", "NEAREST"),
                        List.of("IMPORT_DATE", "REVISION_DATE"),
                        namesOf(BuildingTypeCategory.values()),
                        namesOf(BuildingAgeClass.values()));
    }

    /** #108 AC5: the hint is absent for Hamburg, and the level is absent if there is only a reason. */
    @Test
    void givenGeneratedDocument_whenInspectingTheHeatPumpHint_thenOnlyItsReasonIsRequired() {
        JsonNode schemas = generated.path("components").path("schemas");
        JsonNode hint = schemas.path("HeatPumpHintResponse");

        assertThat(requiredOf(schemas.path("BuildingCheckLookupResponse")))
                .contains("city")
                .doesNotContain("heatPumpHint");
        assertThat(hint.path("properties").propertyNames()).containsExactlyInAnyOrder("level", "reason");
        assertThat(requiredOf(hint)).containsExactly("reason");
    }

    /** #108 AC5: levels and reasons are enum values; the names are the contract, so they are written out. */
    @Test
    void givenGeneratedDocument_whenSearchingTheEnumerations_thenTheHintLevelsAndReasonsAreListed() {
        assertThat(enumerations(generated))
                .contains(
                        List.of("GOOD_CONDITIONS", "POSSIBLE", "MORE_COMPLEX"),
                        List.of(
                                "HOUSES_FROM_1979",
                                "HOUSES_OLDER_OR_MIXED_AGE",
                                "APARTMENTS_FROM_1979",
                                "APARTMENTS_OLDER_OR_MIXED_AGE",
                                "NON_RESIDENTIAL_BUILDINGS",
                                "BUILDING_TYPE_UNKNOWN",
                                "BUILDING_AGE_UNKNOWN"));
    }

    /** #114 AC6 and AC7: the permission is absent for Hamburg, and without a value there is only the status. */
    @Test
    void givenGeneratedDocument_whenInspectingTheGeothermalPermission_thenOnlyItsStatusIsRequired() {
        JsonNode schemas = generated.path("components").path("schemas");

        assertThat(requiredOf(schemas.path("BuildingCheckLookupResponse"))).doesNotContain("geothermalPermission");
        assertThat(requiredOf(schemas.path("GeothermalPermissionResponse"))).containsExactly("status");
    }

    /** #114 AC8: the permission types are enum values; the names are the contract, so they are written out. */
    @Test
    void givenGeneratedDocument_whenSearchingTheEnumerations_thenTheGeothermalPermissionTypesAreListed() {
        assertThat(enumerations(generated))
                .contains(List.of(
                        "NO_FURTHER_MEASURES",
                        "FIRST_BOREHOLE_SUPERVISED",
                        "ALL_BOREHOLES_SUPERVISED_AND_MONITORED",
                        "NOT_PERMITTED",
                        "WATER"));
    }

    /** #141 criteria 2 and 3: every field but the status can be omitted. */
    @Test
    void givenGeneratedDocument_whenInspectingTheSolarPotential_thenOnlyItsStatusIsRequired() {
        JsonNode schemas = generated.path("components").path("schemas");

        assertThat(requiredOf(schemas.path("BuildingCheckLookupResponse"))).doesNotContain("solarPotential");
        assertThat(requiredOf(schemas.path("SolarPotentialResponse"))).containsExactly("status");
    }

    /** #147 criterion 1: the field is no longer only for one city. */
    @Test
    void givenGeneratedDocument_whenInspectingTheSolarPotential_thenItIsNotDescribedAsAFactOfOneCity() {
        assertThat(generated
                        .path("components")
                        .path("schemas")
                        .path("BuildingCheckLookupResponse")
                        .path("properties")
                        .path("solarPotential")
                        .path("description")
                        .asString())
                .contains("BERLIN", "HAMBURG")
                .doesNotContain("only for");
    }

    /** #147 criterion 3: the code of the note is the contract, so it is written out, and it is explained. */
    @Test
    void givenGeneratedDocument_whenInspectingTheSolarNote_thenItsCodeIsListedAndDescribed() {
        JsonNode note = generated
                .path("components")
                .path("schemas")
                .path("SolarPotentialResponse")
                .path("properties")
                .path("note");

        assertThat(enumerations(note)).containsExactly(List.of("AREA_CONTRADICTS_POWER"));
        assertThat(note.path("description").asString()).contains("AREA_CONTRADICTS_POWER");
    }

    /** #147: Hamburg documents the units (R-041), for Berlin they are inferred (R-039). */
    @ParameterizedTest
    @ValueSource(strings = {"peakPowerKilowatts", "suitableAreaSquareMetres"})
    void givenGeneratedDocument_whenInspectingTheSolarNumbers_thenTheOriginOfTheUnitIsGivenForBothCities(
            String number) {
        assertThat(generated
                        .path("components")
                        .path("schemas")
                        .path("SolarPotentialResponse")
                        .path("properties")
                        .path(number)
                        .path("description")
                        .asString())
                .containsIgnoringCase("Berlin")
                .containsIgnoringCase("Hamburg");
    }

    /** #141: a client must be able to read what the numbers mean, because Berlin states no unit (R-039). */
    @Test
    void givenGeneratedDocument_whenInspectingTheSolarPotential_thenTheUnitsOfItsNumbersAreDocumented() {
        JsonNode properties = generated
                .path("components")
                .path("schemas")
                .path("SolarPotentialResponse")
                .path("properties");

        assertThat(properties.path("peakPowerKilowatts").path("type").asString())
                .isEqualTo("number");
        assertThat(properties.path("peakPowerKilowatts").path("description").asString())
                .contains("kWp");
        assertThat(properties.path("suitableAreaSquareMetres").path("type").asString())
                .isEqualTo("number");
        assertThat(properties
                        .path("suitableAreaSquareMetres")
                        .path("description")
                        .asString())
                .contains("m²");
    }

    /** #193: both ends of the range are always given, and a flat group has neither direction nor rating. */
    @Test
    void givenGeneratedDocument_whenInspectingTheRoofSides_thenOnlyDirectionAndRatingCanBeOmitted() {
        JsonNode schemas = generated.path("components").path("schemas");
        JsonNode group = schemas.path("RoofSideGroupResponse");

        assertThat(requiredOf(schemas.path("YearlySolarYieldResponse")))
                .containsExactlyInAnyOrder("fromKilowattHours", "toKilowattHours");
        assertThat(requiredOf(group))
                .containsExactlyInAnyOrder("slopeFromDegrees", "slopeToDegrees", "powerSharePercent");
        for (String number : List.of("slopeFromDegrees", "slopeToDegrees", "powerSharePercent")) {
            assertThat(group.path("properties").path(number).path("type").asString())
                    .as(number)
                    .isEqualTo("integer");
        }
    }

    /** #193: the names of the directions and ratings are the contract, so they are written out. */
    @Test
    void givenGeneratedDocument_whenInspectingTheRoofSides_thenDirectionsAndRatingsAreListed() {
        JsonNode properties = generated
                .path("components")
                .path("schemas")
                .path("RoofSideGroupResponse")
                .path("properties");

        assertThat(enumerations(properties.path("direction")))
                .containsExactly(List.of(
                        "NORTH", "NORTH_EAST", "EAST", "SOUTH_EAST", "SOUTH", "SOUTH_WEST", "WEST", "NORTH_WEST"));
        assertThat(enumerations(properties.path("rating"))).containsExactly(List.of("VERY_GOOD", "GOOD", "LESS_GOOD"));
    }

    /** #193: what a client cannot see from the values: 0 percent, a missing direction and the kind of the range. */
    @Test
    void givenGeneratedDocument_whenInspectingTheRoofSides_thenSpecialValuesAreDescribed() {
        JsonNode schemas = generated.path("components").path("schemas");
        JsonNode group = schemas.path("RoofSideGroupResponse").path("properties");

        assertThat(group.path("powerSharePercent").path("description").asString())
                .containsPattern("(?i)\\b0\\b[^.]*less than 1");
        assertThat(group.path("direction").path("description").asString()).containsIgnoringCase("flat");
        assertThat(group.path("rating").path("description").asString()).containsIgnoringCase("flat");
        assertThat(schemas.path("YearlySolarYieldResponse").path("description").asString())
                .containsIgnoringCase("estimate")
                .contains("15");
    }

    /** US-307 AC4: absent for Hamburg, and without a value there is only the status. */
    @Test
    void givenGeneratedDocument_whenInspectingTheGroundSourceYield_thenOnlyItsStatusIsRequired() {
        JsonNode schemas = generated.path("components").path("schemas");
        JsonNode groundSourceYield = schemas.path("GroundSourceYieldResponse");

        assertThat(requiredOf(schemas.path("BuildingCheckLookupResponse"))).doesNotContain("groundSourceYield");
        assertThat(requiredOf(groundSourceYield)).containsExactly("status");
        for (String number : List.of("boreholeDepthMetres", "operatingHoursPerYear")) {
            assertThat(groundSourceYield
                            .path("properties")
                            .path(number)
                            .path("type")
                            .asString())
                    .as(number)
                    .isEqualTo("integer");
        }
    }

    /** US-307 AC2: the API returns the yield also where geothermal use is not permitted, so it has to say this. */
    @Test
    void givenGeneratedDocument_whenInspectingTheGroundSourceYield_thenItSaysThatItDoesNotImplyAPermission() {
        assertThat(generated
                        .path("components")
                        .path("schemas")
                        .path("GroundSourceYieldResponse")
                        .path("description")
                        .asString())
                .containsPattern("(?i)not imply [^.]*permi");
    }

    /** US-307 AC1: the names of the yield classes are the contract, so they are written out. */
    @Test
    void givenGeneratedDocument_whenSearchingTheEnumerations_thenTheYieldClassesAreListed() {
        assertThat(enumerations(generated))
                .contains(List.of(
                        "UP_TO_25", "FROM_25_TO_30", "FROM_30_TO_35", "FROM_35_TO_40", "FROM_40_TO_45", "ABOVE_45"));
    }

    /** #111 AC4, US-304 AC3: absent for Berlin, and without a value there is only the status. */
    @Test
    void givenGeneratedDocument_whenInspectingTheHeatingMix_thenOnlyItsStatusIsRequired() {
        JsonNode schemas = generated.path("components").path("schemas");
        JsonNode heatingMix = schemas.path("HeatingMixResponse");

        assertThat(requiredOf(schemas.path("BuildingCheckLookupResponse"))).doesNotContain("heatingMix");
        assertThat(requiredOf(heatingMix)).containsExactly("status");
        for (String share : List.of(
                "heatNetworkPercent", "electricPercent", "biogenicPercent", "fossilPercent", "unknownPercent")) {
            assertThat(heatingMix.path("properties").path(share).path("type").asString())
                    .as(share)
                    .isEqualTo("integer");
        }
    }

    /** US-304 AC2, #111 AC2: a client must not read the shares as those of the building or scale them to 100. */
    @Test
    void givenGeneratedDocument_whenInspectingTheHeatingMix_thenItSaysWhatTheSharesMean() {
        String description = generated
                .path("components")
                .path("schemas")
                .path("HeatingMixResponse")
                .path("description")
                .asString();

        assertThat(description).as("area, not building").containsPattern("(?i)area[^.]*\\bnot\\b[^.]*building");
        assertThat(description).as("unknown is a value").containsPattern("(?i)unknown[^.]*\\bvalue\\b");
        assertThat(description).as("sum").containsPattern("(?i)\\b(sum|add up)\\b[^.]*\\b100\\b");
    }

    /** #71 criterion 6: the four result kinds of the address search are documented. */
    @Test
    void givenGeneratedDocument_whenSearchingTheEnumerations_thenTheAddressSearchResultKindsAreListed() {
        assertThat(enumerations(generated)).contains(List.of("MATCH", "CANDIDATES", "NOT_FOUND", "OUTSIDE_COVERAGE"));
    }

    @Test
    void givenGeneratedDocument_whenSearchingTheEnumerations_thenTheResultKindsAndRelationsAreListed() {
        List<List<String>> enumerations = enumerations(generated);

        assertThat(enumerations).contains(List.of("INSIDE", "NEAREST", "NO_INFORMATION"));
        assertThat(enumerations).contains(List.of("CONTAINS", "NEAREST", "NEARBY"));
    }

    @Test
    void givenGeneratedDocument_whenInspectingInfoAndServers_thenTheyAreStable() {
        assertThat(generated.path("openapi").asString()).startsWith("3.1");
        assertThat(generated.path("info").path("title").asString()).isEqualTo("MyHeatPlan API");
        assertThat(generated.path("info").path("version").asString()).isEqualTo("v1");
        assertThat(generated.path("servers")).hasSize(1);
        assertThat(generated.path("servers").get(0).path("url").asString()).isEqualTo("/");
    }

    private static void write(JsonNode document, Path target) throws IOException {
        Files.createDirectories(target.toAbsolutePath().getParent());
        Files.writeString(target, JSON.writeValueAsString(document) + "\n", StandardCharsets.UTF_8);
    }

    private static List<String> namesOf(Enum<?>[] values) {
        return Stream.of(values).map(Enum::name).toList();
    }

    private static List<String> requiredOf(JsonNode schema) {
        return schema.path("required").valueStream().map(JsonNode::asString).toList();
    }

    /** All {@code enum} arrays anywhere in the document, in document order. */
    private static List<List<String>> enumerations(JsonNode node) {
        List<List<String>> own = node.isObject() && node.path("enum").isArray()
                ? List.of(StreamSupport.stream(node.path("enum").spliterator(), false)
                        .map(JsonNode::asString)
                        .toList())
                : List.of();
        List<List<String>> nested = StreamSupport.stream(node.spliterator(), false)
                .flatMap(child -> enumerations(child).stream())
                .toList();
        return Stream.concat(own.stream(), nested.stream()).toList();
    }

    private HttpResponse<String> get(String path) throws IOException, InterruptedException {
        try (HttpClient client = HttpClient.newHttpClient()) {
            HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                    .GET()
                    .build();
            return client.send(request, HttpResponse.BodyHandlers.ofString());
        }
    }
}
