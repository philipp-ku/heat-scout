package de.myheatplan.app.api.buildingcheck;

import static de.myheatplan.adapters.buildingcheck.postgis.BuildingCheckFixtures.BERLIN_GEOTHERMAL_SOURCE;
import static de.myheatplan.adapters.buildingcheck.postgis.BuildingCheckFixtures.BERLIN_SOLAR_SOURCE;
import static de.myheatplan.adapters.buildingcheck.postgis.BuildingCheckFixtures.BERLIN_SOURCE;
import static de.myheatplan.adapters.buildingcheck.postgis.BuildingCheckFixtures.BERLIN_YIELD_SOURCE;
import static de.myheatplan.adapters.buildingcheck.postgis.BuildingCheckFixtures.BUILDINGS;
import static de.myheatplan.adapters.buildingcheck.postgis.BuildingCheckFixtures.GEOTHERMAL_PERMISSION;
import static de.myheatplan.adapters.buildingcheck.postgis.BuildingCheckFixtures.GROUND_SOURCE_YIELD;
import static de.myheatplan.adapters.buildingcheck.postgis.BuildingCheckFixtures.HAMBURG_HEATING_MIX_SOURCE;
import static de.myheatplan.adapters.buildingcheck.postgis.BuildingCheckFixtures.HAMBURG_SOLAR_SOURCE;
import static de.myheatplan.adapters.buildingcheck.postgis.BuildingCheckFixtures.HAMBURG_SOURCE;
import static de.myheatplan.adapters.buildingcheck.postgis.BuildingCheckFixtures.HEATING_MIX;
import static de.myheatplan.adapters.buildingcheck.postgis.BuildingCheckFixtures.HEAT_PUMP_POTENTIAL;
import static de.myheatplan.adapters.buildingcheck.postgis.BuildingCheckFixtures.SOLAR_POTENTIAL;
import static de.myheatplan.adapters.search.postgis.HeatSupplyAreaFixtures.BERLIN_SRID;
import static de.myheatplan.adapters.search.postgis.HeatSupplyAreaFixtures.HAMBURG_SRID;
import static de.myheatplan.adapters.search.postgis.HeatSupplyAreaFixtures.square;
import static org.assertj.core.api.Assertions.assertThat;

import de.myheatplan.adapters.buildingcheck.postgis.BuildingCheckFixtures;
import de.myheatplan.adapters.search.postgis.HeatSupplyAreaFixtures;
import de.myheatplan.adapters.search.postgis.HeatSupplyAreaFixtures.Wgs84Point;
import de.myheatplan.adapters.shared.postgis.PostgisContainers;
import de.myheatplan.app.api.ApiApplication;
import de.myheatplan.domain.buildingcheck.FactSource;
import de.myheatplan.domain.shared.DataDate;
import de.myheatplan.domain.shared.DataDateKind;
import de.myheatplan.domain.shared.buildingcheck.BuildingAge;
import de.myheatplan.domain.shared.buildingcheck.BuildingAgeClass;
import de.myheatplan.domain.shared.buildingcheck.BuildingCheckFact;
import de.myheatplan.domain.shared.buildingcheck.BuildingType;
import de.myheatplan.domain.shared.buildingcheck.BuildingTypeCategory;
import de.myheatplan.domain.shared.buildingcheck.GeothermalPermission;
import de.myheatplan.domain.shared.buildingcheck.GeothermalPermissionType;
import de.myheatplan.domain.shared.buildingcheck.GroundSourceYield;
import de.myheatplan.domain.shared.buildingcheck.GroundSourceYieldClass;
import de.myheatplan.domain.shared.buildingcheck.HeatPumpPotential;
import de.myheatplan.domain.shared.buildingcheck.HeatPumpType;
import de.myheatplan.domain.shared.buildingcheck.HeatingMix;
import de.myheatplan.domain.shared.buildingcheck.HeatingShares;
import de.myheatplan.domain.shared.buildingcheck.RoofSide;
import de.myheatplan.domain.shared.buildingcheck.SolarCapacity;
import de.myheatplan.domain.shared.buildingcheck.SolarNote;
import de.myheatplan.domain.shared.buildingcheck.SolarPotential;
import de.myheatplan.domain.shared.heatsupply.City;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.stream.Stream;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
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
 * End-to-end test of {@code POST /api/v1/building-check/lookup} (#104, US-301, US-302, US-304, US-305, US-306, US-307, ADR-0015, ADR-0016,
 * ADR-0013): the API runs against PostGIS with the default configuration (tolerance 10 m) and areas built in the source CRS. Location
 * and city are sent only in the POST body. Web, JDBC and MyHeatPlan loggers run at DEBUG, so the log capture test also
 * sees request body logging (NFR-001, NFR-002).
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
class BuildingCheckLookupApiTest {

    private static final String LOOKUP_PATH = "/api/v1/building-check/lookup";
    private static final String PROBLEM_JSON = "application/problem+json";
    private static final String UNREADABLE_BODY = "The request body is not readable JSON of the expected shape.";
    private static final String CITY_MISSING = "city must be given";
    private static final String KEY_1 = "001001";
    private static final String KEY_2 = "001002";

    /** Lower left corner and side of a 2 km square in Berlin (EPSG:25833). */
    private static final double MIN_X = 390000.0;

    private static final double MIN_Y = 5819000.0;
    private static final double SIDE = 2000.0;
    private static final double EAST_EDGE_X = MIN_X + SIDE;
    private static final double EDGE_MIDDLE_Y = MIN_Y + SIDE / 2;
    private static final String BERLIN_SQUARE = square(MIN_X, MIN_Y, SIDE);

    /** A building of 20 m by 20 m in the square, and its neighbour with a gap of 8 m. */
    private static final double BUILDING_X = MIN_X + 1000;

    private static final double BUILDING_Y = MIN_Y + 1000;
    private static final double BUILDING_SIDE = 20.0;
    private static final double BUILDING_EAST_X = BUILDING_X + BUILDING_SIDE;
    private static final String BUILDING = square(BUILDING_X, BUILDING_Y, BUILDING_SIDE);
    private static final String NEIGHBOUR = square(BUILDING_EAST_X + 8, BUILDING_Y, BUILDING_SIDE);
    private static final URI CALCULATOR_URL = URI.create("https://solarrechner.berlin.de/solarrechner?g=52.5,%2013.6");

    /** Lower left corner of a 200 m square in Hamburg (EPSG:25832). */
    private static final double HAMBURG_MIN_X = 566000.0;

    private static final double HAMBURG_MIN_Y = 5934000.0;
    private static final double HAMBURG_SIDE = 200.0;
    private static final double HAMBURG_EAST_EDGE_X = HAMBURG_MIN_X + HAMBURG_SIDE;
    private static final String HAMBURG_SQUARE = square(HAMBURG_MIN_X, HAMBURG_MIN_Y, HAMBURG_SIDE);

    private static final BuildingCheckFact HAMBURG_SOLAR =
            hamburgSolar(new SolarCapacity(12.5, Optional.of(82.4)), Optional.empty());

    private static final String HAMBURG_SOLAR_SOURCE_JSON = """
            {
              "sourceId": "DS-HH-06",
              "attributionText": "Freie und Hansestadt Hamburg, Landesbetrieb Geoinformation und Vermessung (LGV)",
              "licenseName": "Datenlizenz Deutschland – Namensnennung – Version 2.0",
              "licenseUrl": "https://www.govdata.de/dl-de/by-2-0",
              "dataDate": "2026-12-26",
              "dataDateKind": "IMPORT_DATE"
            }
            """;

    private static final String VALID_LOCATION = "{\"type\": \"Point\", \"coordinates\": [13.4, 52.5]}";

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
    private HeatSupplyAreaFixtures heatSupplyFixtures;
    private BuildingCheckFixtures fixtures;

    @BeforeEach
    void cleanTables() {
        heatSupplyFixtures = new HeatSupplyAreaFixtures(dataSource);
        heatSupplyFixtures.deleteAll();
        fixtures = new BuildingCheckFixtures(dataSource);
    }

    // --- values of a city ---

    /** #104 AC1, US-301 AC1 and AC2. */
    @Test
    void givenHamburgLocationWithBothValues_whenLookingUp_thenBothPotentialsAreReturnedWithTheirSource()
            throws Exception {
        long versionId = fixtures.insertVersion(HAMBURG_SOURCE, HEAT_PUMP_POTENTIAL, "ACTIVE");
        insertHamburg(versionId, potential(HeatPumpType.GROUND_SOURCE, OptionalInt.of(64)));
        insertHamburg(versionId, potential(HeatPumpType.AIR_SOURCE, OptionalInt.of(0)));

        JsonNode body = lookUpOk(insideHamburgSquare(), "HAMBURG");

        assertThat(body).isEqualTo(json.readTree("""
                {
                  "city": "HAMBURG",
                  "heatPumpGroundSource": {
                    "status": "AVAILABLE", "buildingSharePercent": 64, "relation": "CONTAINS", "source": %1$s
                  },
                  "heatPumpAirSource": {
                    "status": "AVAILABLE", "buildingSharePercent": 0, "relation": "CONTAINS", "source": %1$s
                  },
                  "heatingMix": { "status": "NO_INFORMATION" },
                  "solarPotential": { "status": "NO_INFORMATION" }
                }
                """.formatted("""
                {
                  "sourceId": "DS-HH-03",
                  "attributionText":
                    "Freie und Hansestadt Hamburg, Behörde für Umwelt, Klima, Energie und Agrarwirtschaft",
                  "licenseName": "Datenlizenz Deutschland – Namensnennung – Version 2.0",
                  "licenseUrl": "https://www.govdata.de/dl-de/by-2-0",
                  "dataDate": "2026-12-24",
                  "dataDateKind": "IMPORT_DATE"
                }
                """)));
    }

    /** #104 AC2, US-302 AC1; the Berlin source has no attribution text, so the field is omitted. */
    @Test
    void givenBerlinLocationWithBothValues_whenLookingUp_thenTypeAndAgeAreReturnedWithTheirSource() throws Exception {
        long versionId = fixtures.insertVersion(BERLIN_SOURCE, BUILDINGS, "ACTIVE");
        insertBerlin(versionId, KEY_1, type(BuildingTypeCategory.APARTMENT_BUILDING), BERLIN_SQUARE);
        insertBerlin(versionId, KEY_1, age(BuildingAgeClass.MIXED), BERLIN_SQUARE);

        JsonNode body = lookUpOk(insideBerlinSquare(), "BERLIN");

        assertThat(body).isEqualTo(json.readTree("""
                {
                  "city": "BERLIN",
                  "buildingType": {
                    "status": "AVAILABLE", "category": "APARTMENT_BUILDING", "relation": "CONTAINS", "source": %1$s
                  },
                  "buildingAge": {
                    "status": "AVAILABLE", "ageClass": "MIXED", "relation": "CONTAINS", "source": %1$s
                  },
                  "geothermalPermission": { "status": "NO_INFORMATION" },
                  "groundSourceYield": { "status": "NO_INFORMATION" },
                  "solarPotential": { "status": "NO_INFORMATION" },
                  "heatPumpHint": { "level": "MORE_COMPLEX", "reason": "APARTMENTS_OLDER_OR_MIXED_AGE" }
                }
                """.formatted("""
                {
                  "sourceId": "DS-BER-01",
                  "licenseName": "Datenlizenz Deutschland – Zero – Version 2.0",
                  "licenseUrl": "https://www.govdata.de/dl-de/zero-2-0",
                  "dataDate": "2026-12-23",
                  "dataDateKind": "IMPORT_DATE"
                }
                """)));
    }

    // --- geothermal permission (#114, US-305) ---

    /** #114 AC1, AC4, AC5 and AC8: the permission has its own source and changes no other field. */
    @Test
    void givenLocationInAWaterProtectionArea_whenLookingUp_thenNotPermittedIsReturnedAndTheOtherFieldsStayTheSame()
            throws Exception {
        insertActiveTypeAndAge();
        JsonNode before = lookUpOk(insideBerlinSquare(), "BERLIN");
        insertBerlin(
                insertGeothermalVersion("ACTIVE"),
                KEY_1,
                permission(GeothermalPermissionType.NOT_PERMITTED),
                BERLIN_SQUARE);

        JsonNode after = lookUpOk(insideBerlinSquare(), "BERLIN");

        assertThat(after.path("geothermalPermission")).isEqualTo(json.readTree("""
                {
                  "status": "AVAILABLE",
                  "permission": "NOT_PERMITTED",
                  "relation": "CONTAINS",
                  "source": {
                    "sourceId": "DS-BER-03",
                    "attributionText": "%s",
                    "licenseName": "Datenlizenz Deutschland – Zero – Version 2.0",
                    "licenseUrl": "https://www.govdata.de/dl-de/zero-2-0",
                    "dataDate": "2026-12-25",
                    "dataDateKind": "IMPORT_DATE"
                  }
                }
                """.formatted(
                        BERLIN_GEOTHERMAL_SOURCE.attributionText().orElseThrow())));
        for (String field : List.of("city", "buildingType", "buildingAge", "heatPumpHint")) {
            assertThat(after.path(field)).as(field).isEqualTo(before.path(field));
        }
        assertThat(after.path("heatPumpHint").path("level").asString()).isEqualTo("MORE_COMPLEX");
    }

    /** #114 AC2: the own area counts, not the water protection area 5 m away, although its key is smaller. */
    @Test
    void givenLocationOutsideButWithin10MetresOfAWaterProtectionArea_whenLookingUp_thenTheOwnAreaIsReturned()
            throws Exception {
        long versionId = insertGeothermalVersion("ACTIVE");
        insertBerlin(versionId, KEY_1, permission(GeothermalPermissionType.NOT_PERMITTED), BERLIN_SQUARE);
        insertBerlin(
                versionId,
                KEY_2,
                permission(GeothermalPermissionType.FIRST_BOREHOLE_SUPERVISED),
                square(EAST_EDGE_X, MIN_Y, SIDE));

        JsonNode body = lookUpOk(berlinPoint(EAST_EDGE_X + 5, EDGE_MIDDLE_Y), "BERLIN");

        assertPermission(body, "FIRST_BOREHOLE_SUPERVISED", "CONTAINS");
    }

    /** #114 AC1. */
    @Test
    void givenLocationInNoAreaButWithin10MetresOfAWaterProtectionArea_whenLookingUp_thenItIsReturnedAsNearest()
            throws Exception {
        insertBerlin(
                insertGeothermalVersion("ACTIVE"),
                KEY_1,
                permission(GeothermalPermissionType.NOT_PERMITTED),
                BERLIN_SQUARE);

        JsonNode body = lookUpOk(berlinPoint(EAST_EDGE_X + 6, EDGE_MIDDLE_Y), "BERLIN");

        assertPermission(body, "NOT_PERMITTED", "NEAREST");
    }

    /** #114 AC8: water is a value of the source, not a missing one. */
    @Test
    void givenLocationInAWaterArea_whenLookingUp_thenWaterIsReturnedAsAvailableValue() throws Exception {
        insertBerlin(
                insertGeothermalVersion("ACTIVE"), KEY_1, permission(GeothermalPermissionType.WATER), BERLIN_SQUARE);

        JsonNode body = lookUpOk(insideBerlinSquare(), "BERLIN");

        assertPermission(body, "WATER", "CONTAINS");
    }

    /** #114 AC6: a running first import is not visible, and the other data set is not affected. */
    @Test
    void givenNoActiveGeothermalVersion_whenLookingUp_thenOnlyThePermissionHasNoInformation() throws Exception {
        insertActiveTypeAndAge();
        insertBerlin(
                insertGeothermalVersion("IMPORTING"),
                KEY_1,
                permission(GeothermalPermissionType.NOT_PERMITTED),
                BERLIN_SQUARE);

        JsonNode body = lookUpOk(insideBerlinSquare(), "BERLIN");

        assertNoInformation(body, "geothermalPermission");
        assertThat(body.path("buildingType").path("category").asString()).isEqualTo("APARTMENT_BUILDING");
        assertThat(body.path("buildingAge").path("ageClass").asString()).isEqualTo("MIXED");
    }

    /** #114 AC7: Hamburg never has the field, even at a location with a permission. */
    @Test
    void givenTheCityHamburg_whenLookingUpInAGeothermalArea_thenThereIsNoGeothermalPermission() throws Exception {
        insertBerlin(
                insertGeothermalVersion("ACTIVE"),
                KEY_1,
                permission(GeothermalPermissionType.NOT_PERMITTED),
                BERLIN_SQUARE);

        JsonNode body = lookUpOk(insideBerlinSquare(), "HAMBURG");

        assertThat(body.propertyNames())
                .containsExactlyInAnyOrder(
                        "city", "heatPumpGroundSource", "heatPumpAirSource", "heatingMix", "solarPotential");
    }

    // --- ground-source yield (#142, US-307) ---

    /**
     * US-307 AC1 to AC3: the yield has its own source and changes no other field. It is returned also where geothermal
     * use is not permitted, because the frontend decides on the display.
     */
    @ParameterizedTest
    @EnumSource(
            value = GeothermalPermissionType.class,
            names = {"NO_FURTHER_MEASURES", "NOT_PERMITTED"})
    void givenAnActiveGroundSourceYield_whenLookingUp_thenItIsReturnedAndTheOtherFieldsStayTheSame(
            GeothermalPermissionType permission) throws Exception {
        insertActiveTypeAndAge();
        insertBerlin(insertGeothermalVersion("ACTIVE"), KEY_1, permission(permission), BERLIN_SQUARE);
        insertActiveBuildings(solar(new SolarCapacity(12.0, Optional.of(82.4)), Optional.of(true)), BUILDING);
        JsonNode before = lookUpOk(insideBuilding(), "BERLIN");
        insertBerlin(
                insertYieldVersion("ACTIVE"), KEY_1, groundYield(GroundSourceYieldClass.FROM_30_TO_35), BERLIN_SQUARE);

        JsonNode after = lookUpOk(insideBuilding(), "BERLIN");

        assertThat(after.path("groundSourceYield")).isEqualTo(json.readTree("""
                {
                  "status": "AVAILABLE",
                  "yieldClass": "FROM_30_TO_35",
                  "boreholeDepthMetres": 100,
                  "operatingHoursPerYear": 2400,
                  "relation": "CONTAINS",
                  "source": {
                    "sourceId": "DS-BER-05",
                    "attributionText": "%s",
                    "licenseName": "Datenlizenz Deutschland – Zero – Version 2.0",
                    "licenseUrl": "https://www.govdata.de/dl-de/zero-2-0",
                    "dataDate": "2026-12-25",
                    "dataDateKind": "IMPORT_DATE"
                  }
                }
                """.formatted(
                        BERLIN_YIELD_SOURCE.attributionText().orElseThrow())));
        for (String field : List.of(
                "city", "buildingType", "buildingAge", "geothermalPermission", "solarPotential", "heatPumpHint")) {
            assertThat(after.path(field)).as(field).isEqualTo(before.path(field));
        }
        assertThat(after.path("geothermalPermission").path("permission").asString())
                .isEqualTo(permission.name());
        assertThat(after.path("heatPumpHint").path("level").asString()).isEqualTo("MORE_COMPLEX");
    }

    /** #142: the nearest area within 10 m, independent of the area of the permission. */
    @Test
    void givenLocationInNoYieldAreaButWithin10Metres_whenLookingUp_thenOnlyTheYieldIsReturnedAsNearest()
            throws Exception {
        insertBerlin(
                insertGeothermalVersion("ACTIVE"),
                KEY_1,
                permission(GeothermalPermissionType.NO_FURTHER_MEASURES),
                square(EAST_EDGE_X, MIN_Y, SIDE));
        insertBerlin(
                insertYieldVersion("ACTIVE"), KEY_1, groundYield(GroundSourceYieldClass.FROM_35_TO_40), BERLIN_SQUARE);

        JsonNode body = lookUpOk(berlinPoint(EAST_EDGE_X + 6, EDGE_MIDDLE_Y), "BERLIN");

        assertThat(body.path("groundSourceYield").path("yieldClass").asString()).isEqualTo("FROM_35_TO_40");
        assertThat(body.path("groundSourceYield").path("relation").asString()).isEqualTo("NEAREST");
        assertPermission(body, "NO_FURTHER_MEASURES", "CONTAINS");
    }

    /** US-307 AC4: the value of the neighbour 2 m away is not shown as the own one. */
    @Test
    void givenAYieldAreaWithoutClassNextToOneWithAClass_whenLookingUp_thenThereIsNoInformation() throws Exception {
        long versionId = insertYieldVersion("ACTIVE");
        insertBerlin(versionId, KEY_2, new GroundSourceYield(Optional.empty(), 100, 2400), BERLIN_SQUARE);
        insertBerlin(
                versionId,
                KEY_1,
                groundYield(GroundSourceYieldClass.FROM_30_TO_35),
                square(EAST_EDGE_X + 1, MIN_Y, SIDE));

        JsonNode body = lookUpOk(berlinPoint(EAST_EDGE_X - 1, EDGE_MIDDLE_Y), "BERLIN");

        assertNoInformation(body, "groundSourceYield");
    }

    /** US-307 AC4: a running first import is not visible, and the permission is not affected. */
    @Test
    void givenNoActiveYieldVersion_whenLookingUp_thenOnlyTheYieldHasNoInformation() throws Exception {
        insertBerlin(
                insertGeothermalVersion("ACTIVE"),
                KEY_1,
                permission(GeothermalPermissionType.NO_FURTHER_MEASURES),
                BERLIN_SQUARE);
        insertBerlin(
                insertYieldVersion("IMPORTING"),
                KEY_1,
                groundYield(GroundSourceYieldClass.FROM_30_TO_35),
                BERLIN_SQUARE);

        JsonNode body = lookUpOk(insideBerlinSquare(), "BERLIN");

        assertNoInformation(body, "groundSourceYield");
        assertPermission(body, "NO_FURTHER_MEASURES", "CONTAINS");
    }

    /** #142, decision 7: Hamburg never has this field, even at a location with a yield. */
    @Test
    void givenTheCityHamburg_whenLookingUpInAYieldArea_thenThereIsNoGroundSourceYield() throws Exception {
        insertBerlin(
                insertYieldVersion("ACTIVE"), KEY_1, groundYield(GroundSourceYieldClass.FROM_30_TO_35), BERLIN_SQUARE);

        JsonNode body = lookUpOk(insideBerlinSquare(), "HAMBURG");

        assertThat(body.propertyNames())
                .containsExactlyInAnyOrder(
                        "city", "heatPumpGroundSource", "heatPumpAirSource", "heatingMix", "solarPotential");
    }

    // --- heating mix (#110, US-304) ---

    /** US-304 AC1, #111 AC5: the heating mix has its own source, and the heat pump fields stay the same. */
    @Test
    void givenAnActiveHeatingMix_whenLookingUp_thenItsSharesAreReturnedAndTheOtherFieldsStayTheSame() throws Exception {
        insertActivePotentials();
        JsonNode before = lookUpOk(insideHamburgSquare(), "HAMBURG");
        insertHamburg(insertHeatingMixVersion("ACTIVE"), heatingMix(35, 25, 0, 30, 10));

        JsonNode after = lookUpOk(insideHamburgSquare(), "HAMBURG");

        assertThat(after.path("heatingMix")).isEqualTo(json.readTree("""
                {
                  "status": "AVAILABLE",
                  "heatNetworkPercent": 35,
                  "electricPercent": 25,
                  "biogenicPercent": 0,
                  "fossilPercent": 30,
                  "unknownPercent": 10,
                  "relation": "CONTAINS",
                  "source": {
                    "sourceId": "DS-HH-01",
                    "attributionText": "%s",
                    "licenseName": "Datenlizenz Deutschland – Zero – Version 2.0",
                    "licenseUrl": "https://www.govdata.de/dl-de/zero-2-0",
                    "dataDate": "2026-12-25",
                    "dataDateKind": "IMPORT_DATE"
                  }
                }
                """.formatted(
                        HAMBURG_HEATING_MIX_SOURCE.attributionText().orElseThrow())));
        assertThat(before.path("heatPumpAirSource").path("buildingSharePercent").asInt())
                .isEqualTo(81);
        for (String field : List.of("city", "heatPumpGroundSource", "heatPumpAirSource")) {
            assertThat(after.path(field)).as(field).isEqualTo(before.path(field));
        }
    }

    /** US-304 AC3: the shares of the neighbour 2 m away are not shown as the own ones. */
    @Test
    void givenAnAreaWithoutSharesNextToOneWithShares_whenLookingUp_thenThereIsNoInformation() throws Exception {
        long versionId = insertHeatingMixVersion("ACTIVE");
        insertHamburg(versionId, KEY_2, new HeatingMix(Optional.empty()), HAMBURG_SQUARE);
        insertHamburg(
                versionId,
                KEY_1,
                heatingMix(35, 25, 0, 30, 10),
                square(HAMBURG_EAST_EDGE_X + 1, HAMBURG_MIN_Y, HAMBURG_SIDE));

        JsonNode body = lookUpOk(eastOfHamburgSquare(-1), "HAMBURG");

        assertNoInformation(body, "heatingMix");
    }

    /** #111: the nearest area within 10 m. */
    @Test
    void givenLocationInNoHeatingMixAreaButWithin10Metres_whenLookingUp_thenItIsReturnedAsNearest() throws Exception {
        insertHamburg(insertHeatingMixVersion("ACTIVE"), heatingMix(35, 25, 0, 30, 10));

        JsonNode heatingMix = lookUpOk(eastOfHamburgSquare(6), "HAMBURG").path("heatingMix");

        assertThat(heatingMix.path("status").asString()).isEqualTo("AVAILABLE");
        assertThat(heatingMix.path("relation").asString()).isEqualTo("NEAREST");
        assertThat(heatingMix.path("heatNetworkPercent").asInt()).isEqualTo(35);
    }

    /** US-304 AC3. */
    @Test
    void givenLocationMoreThan10MetresFromEveryHeatingMixArea_whenLookingUp_thenThereIsNoInformation()
            throws Exception {
        insertHamburg(insertHeatingMixVersion("ACTIVE"), heatingMix(35, 25, 0, 30, 10));

        JsonNode body = lookUpOk(eastOfHamburgSquare(11), "HAMBURG");

        assertNoInformation(body, "heatingMix");
    }

    /** US-304 AC3: a running first import is not visible, and the heat pump potentials are not affected. */
    @Test
    void givenNoActiveHeatingMixVersion_whenLookingUp_thenOnlyTheHeatingMixHasNoInformation() throws Exception {
        insertActivePotentials();
        insertHamburg(insertHeatingMixVersion("IMPORTING"), heatingMix(35, 25, 0, 30, 10));

        JsonNode body = lookUpOk(insideHamburgSquare(), "HAMBURG");

        assertNoInformation(body, "heatingMix");
        assertThat(body.path("heatPumpGroundSource")
                        .path("buildingSharePercent")
                        .asInt())
                .isEqualTo(64);
        assertThat(body.path("heatPumpAirSource").path("buildingSharePercent").asInt())
                .isEqualTo(81);
    }

    /** #111 AC4: Berlin never has the field, even at a location with a heating mix. */
    @Test
    void givenTheCityBerlin_whenLookingUpInAHeatingMixArea_thenThereIsNoHeatingMix() throws Exception {
        insertHamburg(insertHeatingMixVersion("ACTIVE"), heatingMix(35, 25, 0, 30, 10));

        JsonNode body = lookUpOk(insideHamburgSquare(), "BERLIN");

        assertThat(body.path("city").asString()).isEqualTo("BERLIN");
        assertThat(body.has("heatingMix")).isFalse();
    }

    // --- solar potential (#141, US-306) ---

    /** #141 criteria 1, 4, 5 and 6: the solar potential has its own source and changes no other field. */
    @Test
    void givenLocationInsideOneBuilding_whenLookingUp_thenItsSolarPotentialIsReturnedAndTheOtherFieldsStayTheSame()
            throws Exception {
        insertActiveTypeAndAge();
        JsonNode before = lookUpOk(insideBuilding(), "BERLIN");
        insertActiveBuildings(solar(new SolarCapacity(12.0, Optional.of(82.4)), Optional.of(true)), BUILDING);

        JsonNode after = lookUpOk(insideBuilding(), "BERLIN");

        assertThat(after.path("solarPotential")).isEqualTo(json.readTree("""
                {
                  "status": "AVAILABLE",
                  "suitableRoof": true,
                  "peakPowerKilowatts": 12.0,
                  "suitableAreaSquareMetres": 82.4,
                  "monument": true,
                  "calculatorUrl": "https://solarrechner.berlin.de/solarrechner?g=52.5,%%2013.6",
                  "source": {
                    "sourceId": "DS-BER-04",
                    "attributionText": "%s",
                    "licenseName": "Datenlizenz Deutschland – Zero – Version 2.0",
                    "licenseUrl": "https://www.govdata.de/dl-de/zero-2-0",
                    "dataDate": "2026-12-25",
                    "dataDateKind": "IMPORT_DATE"
                  }
                }
                """.formatted(
                        BERLIN_SOLAR_SOURCE.attributionText().orElseThrow())));
        for (String field : List.of("city", "buildingType", "buildingAge", "geothermalPermission", "heatPumpHint")) {
            assertThat(after.path(field)).as(field).isEqualTo(before.path(field));
        }
        assertThat(after.path("heatPumpHint").path("level").asString()).isEqualTo("MORE_COMPLEX");
    }

    /** #141 criterion 2: 0 modules with a small area is no suitable roof, and there is no number to misread. */
    @Test
    void givenLocationInsideABuildingWithoutModules_whenLookingUp_thenThereIsNoSuitableRoofAndNoNumber()
            throws Exception {
        insertActiveBuildings(solar(new SolarCapacity(0.0, Optional.of(6.0)), Optional.of(false)), BUILDING);

        JsonNode solarPotential = lookUpOk(insideBuilding(), "BERLIN").path("solarPotential");

        assertThat(solarPotential.propertyNames())
                .containsExactlyInAnyOrder("status", "suitableRoof", "monument", "calculatorUrl", "source");
        assertThat(solarPotential.path("status").asString()).isEqualTo("AVAILABLE");
        assertThat(solarPotential.path("suitableRoof")).isEqualTo(json.readTree("false"));
        assertThat(solarPotential.path("monument")).isEqualTo(json.readTree("false"));
    }

    /** #141 criterion 4: a missing monument value is omitted and not false. */
    @Test
    void givenABuildingWithoutMonumentValue_whenLookingUp_thenOnlyTheMonumentIsOmitted() throws Exception {
        insertActiveBuildings(solar(new SolarCapacity(12.0, Optional.of(82.4)), Optional.empty()), BUILDING);

        JsonNode solarPotential = lookUpOk(insideBuilding(), "BERLIN").path("solarPotential");

        assertThat(solarPotential.propertyNames())
                .containsExactlyInAnyOrder(
                        "status",
                        "suitableRoof",
                        "peakPowerKilowatts",
                        "suitableAreaSquareMetres",
                        "calculatorUrl",
                        "source");
    }

    /** #141 criterion 3, ADR-0016: the tolerance of 10 m is only for areas, so the block is still found. */
    @Test
    void givenLocationOutsideEveryBuildingButWithin10Metres_whenLookingUp_thenOnlyTheSolarPotentialHasNoInformation()
            throws Exception {
        insertActiveBerlin(KEY_1, type(BuildingTypeCategory.DETACHED_HOUSE), BUILDING);
        insertActiveBuildings(solar(new SolarCapacity(12.0, Optional.of(82.4)), Optional.of(false)), BUILDING);

        JsonNode body = lookUpOk(berlinPoint(BUILDING_EAST_X + 2, BUILDING_Y + 10), "BERLIN");

        assertNoInformation(body, "solarPotential");
        assertThat(body.path("buildingType").path("relation").asString()).isEqualTo("NEAREST");
    }

    /** #141 criterion 3: the location is 1 m inside the own building and 9 m away from the neighbour. */
    @Test
    void givenABuildingWithoutUsableValueNextToOneWithAValue_whenLookingUp_thenThereIsNoInformation() throws Exception {
        long versionId = insertSolarVersion("ACTIVE");
        insertBerlin(
                versionId,
                KEY_2,
                new SolarPotential(Optional.empty(), Optional.of(true), Optional.of(CALCULATOR_URL), Optional.empty()),
                BUILDING);
        insertBerlin(
                versionId, KEY_1, solar(new SolarCapacity(12.0, Optional.of(82.4)), Optional.of(false)), NEIGHBOUR);

        JsonNode body = lookUpOk(berlinPoint(BUILDING_EAST_X - 1, BUILDING_Y + 10), "BERLIN");

        assertNoInformation(body, "solarPotential");
    }

    /** #141 criterion 3: 29 Berlin addresses are inside two buildings. */
    @Test
    void givenLocationInsideTwoOverlappingBuildings_whenLookingUp_thenThereIsNoInformation() throws Exception {
        long versionId = insertSolarVersion("ACTIVE");
        insertBerlin(versionId, KEY_1, solar(new SolarCapacity(12.0, Optional.of(82.4)), Optional.of(false)), BUILDING);
        insertBerlin(
                versionId,
                KEY_2,
                solar(new SolarCapacity(0.4, Optional.of(2.8)), Optional.of(false)),
                square(BUILDING_X + 5, BUILDING_Y, BUILDING_SIDE));

        JsonNode body = lookUpOk(insideBuilding(), "BERLIN");

        assertNoInformation(body, "solarPotential");
    }

    /** #141 criterion 3: a running first import is not visible, and the other data sets are not affected. */
    @Test
    void givenNoActiveSolarVersion_whenLookingUp_thenOnlyTheSolarPotentialHasNoInformation() throws Exception {
        insertActiveTypeAndAge();
        insertBerlin(
                insertSolarVersion("IMPORTING"),
                KEY_1,
                solar(new SolarCapacity(12.0, Optional.of(82.4)), Optional.of(false)),
                BUILDING);

        JsonNode body = lookUpOk(insideBuilding(), "BERLIN");

        assertNoInformation(body, "solarPotential");
        assertThat(body.path("buildingType").path("category").asString()).isEqualTo("APARTMENT_BUILDING");
    }

    // --- solar potential of Hamburg (#147, US-306) ---

    /** #147 criterion 1: power, area, link and source like in Berlin; there is no monument value and no note. */
    @Test
    void
            givenHamburgLocationInsideOneBuilding_whenLookingUp_thenItsSolarPotentialIsReturnedAndTheOtherFieldsStayTheSame()
                    throws Exception {
        insertHamburg(
                fixtures.insertVersion(HAMBURG_SOURCE, HEAT_PUMP_POTENTIAL, "ACTIVE"),
                potential(HeatPumpType.GROUND_SOURCE, OptionalInt.of(64)));
        JsonNode before = lookUpOk(insideHamburgSquare(), "HAMBURG");
        insertHamburg(insertHamburgSolarVersion(), HAMBURG_SOLAR);

        JsonNode after = lookUpOk(insideHamburgSquare(), "HAMBURG");

        assertThat(after.path("solarPotential")).isEqualTo(json.readTree("""
                {
                  "status": "AVAILABLE",
                  "suitableRoof": true,
                  "peakPowerKilowatts": 12.5,
                  "suitableAreaSquareMetres": 82.4,
                  "calculatorUrl": "https://hamburg.o.geoplex.de/solar/app?building=5001",
                  "source": %s
                }
                """.formatted(HAMBURG_SOLAR_SOURCE_JSON)));
        assertThat(after.propertyNames())
                .containsExactlyInAnyOrder(
                        "city", "heatPumpGroundSource", "heatPumpAirSource", "heatingMix", "solarPotential");
        for (String field : List.of("city", "heatPumpGroundSource", "heatPumpAirSource")) {
            assertThat(after.path(field)).as(field).isEqualTo(before.path(field));
        }
    }

    /**
     * #193 criteria 1 to 3: the sides are grouped by direction, the largest share first; the flat group has neither
     * direction nor rating. All other fields are the same as without the sides.
     */
    @Test
    void givenAHamburgBuildingWithSeveralRoofSides_whenLookingUp_thenOnlyYearlyYieldAndGroupsAreAdded()
            throws Exception {
        long versionId = insertHamburgSolarVersion();
        insertHamburg(versionId, HAMBURG_SOLAR);
        JsonNode before = lookUpOk(insideHamburgSquare(), "HAMBURG").path("solarPotential");
        heatSupplyFixtures.setStatus(versionId, "SUPERSEDED");
        insertActiveHamburgRoof(
                new RoofSide(3.0, 760.0, 30.0, Optional.of(90.0)),
                new RoofSide(4.0, 940.0, 35.4, Optional.of(180.0)),
                new RoofSide(1.0, 900.0, 2.0, Optional.empty()),
                new RoofSide(2.0, 910.0, 28.2, Optional.of(170.0)));

        JsonNode after = lookUpOk(insideHamburgSquare(), "HAMBURG").path("solarPotential");

        assertThat(after.path("yearlyYield"))
                .isEqualTo(json.readTree("{ \"fromKilowattHours\": 9300, \"toKilowattHours\": 12600 }"));
        assertThat(after.path("roofSides")).isEqualTo(json.readTree("""
                [
                  {
                    "direction": "SOUTH",
                    "slopeFromDegrees": 28,
                    "slopeToDegrees": 35,
                    "powerSharePercent": 60,
                    "rating": "VERY_GOOD"
                  },
                  {
                    "direction": "EAST",
                    "slopeFromDegrees": 30,
                    "slopeToDegrees": 30,
                    "powerSharePercent": 30,
                    "rating": "GOOD"
                  },
                  { "slopeFromDegrees": 2, "slopeToDegrees": 2, "powerSharePercent": 10 }
                ]
                """));
        assertThat(after.propertyNames())
                .containsExactlyInAnyOrderElementsOf(
                        Stream.concat(before.propertyNames().stream(), Stream.of("yearlyYield", "roofSides"))
                                .toList());
        for (String field : before.propertyNames()) {
            assertThat(after.path(field)).as(field).isEqualTo(before.path(field));
        }
    }

    /** #193 criteria 1 and 2. */
    @Test
    void givenAHamburgBuildingWithOneRoofSide_whenLookingUp_thenItsGroupHasTheWholePower() throws Exception {
        insertActiveHamburgRoof(new RoofSide(8.0, 700.0, 45.0, Optional.of(0.0)));

        JsonNode solarPotential = lookUpOk(insideHamburgSquare(), "HAMBURG").path("solarPotential");

        assertThat(solarPotential.path("yearlyYield"))
                .isEqualTo(json.readTree("{ \"fromKilowattHours\": 7400, \"toKilowattHours\": 10100 }"));
        assertThat(solarPotential.path("roofSides")).isEqualTo(json.readTree("""
                [
                  {
                    "direction": "NORTH",
                    "slopeFromDegrees": 45,
                    "slopeToDegrees": 45,
                    "powerSharePercent": 100,
                    "rating": "LESS_GOOD"
                  }
                ]
                """));
    }

    /** #147 criterion 3: the stored note is returned as its code, and the area is omitted. */
    @Test
    void givenHamburgLocationInsideABuildingWithANote_whenLookingUp_thenTheNoteIsReturnedWithoutAnArea()
            throws Exception {
        insertHamburg(
                insertHamburgSolarVersion(),
                hamburgSolar(new SolarCapacity(12.5, Optional.empty()), Optional.of(SolarNote.AREA_CONTRADICTS_POWER)));

        JsonNode body = lookUpOk(insideHamburgSquare(), "HAMBURG");

        assertThat(body.path("solarPotential")).isEqualTo(json.readTree("""
                {
                  "status": "AVAILABLE",
                  "suitableRoof": true,
                  "peakPowerKilowatts": 12.5,
                  "calculatorUrl": "https://hamburg.o.geoplex.de/solar/app?building=5001",
                  "note": "AREA_CONTRADICTS_POWER",
                  "source": %s
                }
                """.formatted(HAMBURG_SOLAR_SOURCE_JSON)));
    }

    /** #147 criterion 2: class 6 of the source is stored as a power of 0, without a link. */
    @Test
    void givenHamburgLocationInsideABuildingWithoutPower_whenLookingUp_thenThereIsNoSuitableRoofAndNoNumber()
            throws Exception {
        insertHamburg(
                insertHamburgSolarVersion(),
                new SolarPotential(
                        Optional.of(new SolarCapacity(0.0, Optional.of(9.5))),
                        Optional.empty(),
                        Optional.empty(),
                        Optional.empty()));

        JsonNode solarPotential = lookUpOk(insideHamburgSquare(), "HAMBURG").path("solarPotential");

        assertThat(solarPotential.propertyNames()).containsExactlyInAnyOrder("status", "suitableRoof", "source");
        assertThat(solarPotential.path("status").asString()).isEqualTo("AVAILABLE");
        assertThat(solarPotential.path("suitableRoof")).isEqualTo(json.readTree("false"));
    }

    /** #147 criterion 2: classes 0 and 8 of the source are stored without a value. */
    @Test
    void givenHamburgLocationInsideABuildingWithoutUsableValue_whenLookingUp_thenThereIsNoInformation()
            throws Exception {
        insertHamburg(
                insertHamburgSolarVersion(),
                new SolarPotential(Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty()));

        assertNoInformation(lookUpOk(insideHamburgSquare(), "HAMBURG"), "solarPotential");
    }

    /** #147 criterion 2, ADR-0016: the tolerance of 10 m is only for areas. */
    @Test
    void givenHamburgLocationOutsideEveryBuildingButWithin10Metres_whenLookingUp_thenThereIsNoInformation()
            throws Exception {
        insertHamburg(
                fixtures.insertVersion(HAMBURG_SOURCE, HEAT_PUMP_POTENTIAL, "ACTIVE"),
                potential(HeatPumpType.GROUND_SOURCE, OptionalInt.of(64)));
        insertHamburg(insertHamburgSolarVersion(), HAMBURG_SOLAR);
        Wgs84Point twoMetresOutside =
                heatSupplyFixtures.toWgs84(HAMBURG_MIN_X + 202, HAMBURG_MIN_Y + 100, HAMBURG_SRID);

        JsonNode body = lookUpOk(twoMetresOutside, "HAMBURG");

        assertNoInformation(body, "solarPotential");
        assertThat(body.path("heatPumpGroundSource").path("relation").asString())
                .isEqualTo("NEAREST");
    }

    /** #147 criterion 2: a repeated building id is stored with a second key, so its polygons can overlap. */
    @Test
    void givenHamburgLocationInsideTwoBuildings_whenLookingUp_thenThereIsNoInformation() throws Exception {
        long versionId = insertHamburgSolarVersion();
        insertHamburg(versionId, HAMBURG_SOLAR);
        fixtures.insertArea(
                versionId,
                City.HAMBURG,
                KEY_1 + "-2",
                HAMBURG_SOLAR,
                square(HAMBURG_MIN_X + 50, HAMBURG_MIN_Y, 200),
                HAMBURG_SRID);

        assertNoInformation(lookUpOk(insideHamburgSquare(), "HAMBURG"), "solarPotential");
    }

    /** #147 decision 7 and #104 decision 6: the city of the request decides, never the location. */
    @Test
    void givenABuildingOfTheOtherCity_whenLookingUp_thenItsSolarPotentialIsNotReturned() throws Exception {
        insertActiveBuildings(solar(new SolarCapacity(12.0, Optional.of(82.4)), Optional.of(false)), BUILDING);
        insertHamburg(insertHamburgSolarVersion(), HAMBURG_SOLAR);

        assertNoInformation(lookUpOk(insideBuilding(), "HAMBURG"), "solarPotential");
        assertNoInformation(lookUpOk(insideHamburgSquare(), "BERLIN"), "solarPotential");
    }

    // --- missing values ---

    /** #104 AC3, US-301 AC3. */
    @Test
    void givenHamburgLocationWithOneMissingValue_whenLookingUp_thenOnlyThatValueHasNoInformation() throws Exception {
        long versionId = fixtures.insertVersion(HAMBURG_SOURCE, HEAT_PUMP_POTENTIAL, "ACTIVE");
        insertHamburg(versionId, potential(HeatPumpType.GROUND_SOURCE, OptionalInt.of(64)));
        insertHamburg(versionId, potential(HeatPumpType.AIR_SOURCE, OptionalInt.empty()));

        JsonNode body = lookUpOk(insideHamburgSquare(), "HAMBURG");

        assertThat(body.path("heatPumpGroundSource").path("status").asString()).isEqualTo("AVAILABLE");
        assertNoInformation(body, "heatPumpAirSource");
    }

    /** #104 AC3, US-302 AC3: the block is in only one of the two layers. */
    @Test
    void givenBerlinLocationWithOnlyAType_whenLookingUp_thenTheAgeHasNoInformation() throws Exception {
        insertActiveBerlin(KEY_1, type(BuildingTypeCategory.UNKNOWN), BERLIN_SQUARE);

        JsonNode body = lookUpOk(insideBerlinSquare(), "BERLIN");

        assertThat(body.path("buildingType").path("status").asString()).isEqualTo("AVAILABLE");
        assertThat(body.path("buildingType").path("category").asString()).isEqualTo("UNKNOWN");
        assertNoInformation(body, "buildingAge");
    }

    /** #104 AC3, US-301 AC3, US-302 AC3, US-304 AC3, US-305 AC4, US-307 AC4: no active version of the data sets. */
    @ParameterizedTest(name = "{0}")
    @CsvSource({
        "HAMBURG, heatPumpGroundSource heatPumpAirSource heatingMix solarPotential,"
                + " city heatPumpGroundSource heatPumpAirSource heatingMix solarPotential",
        "BERLIN, buildingType buildingAge geothermalPermission groundSourceYield solarPotential,"
                + " city buildingType buildingAge geothermalPermission groundSourceYield solarPotential heatPumpHint"
    })
    void givenNoDataAtAll_whenLookingUp_thenEveryFactOfTheCityHasNoInformation(String city, String facts, String fields)
            throws Exception {
        JsonNode body = lookUpOk(insideBerlinSquare(), city);

        assertThat(body.path("city").asString()).isEqualTo(city);
        assertThat(body.propertyNames()).containsExactlyInAnyOrder(fields.split(" "));
        for (String fact : facts.split(" ")) {
            assertNoInformation(body, fact);
        }
    }

    /** #108 AC2: a level needs both values. */
    @Test
    void givenBerlinLocationWithAMissingAge_whenLookingUp_thenTheHintHasNoLevelAndNamesTheAge() throws Exception {
        insertActiveBerlin(KEY_1, type(BuildingTypeCategory.DETACHED_HOUSE), BERLIN_SQUARE);

        JsonNode body = lookUpOk(insideBerlinSquare(), "BERLIN");

        assertThat(body.path("heatPumpHint")).isEqualTo(json.readTree("{ \"reason\": \"BUILDING_AGE_UNKNOWN\" }"));
        assertNoInformation(body, "buildingAge");
    }

    /** #108 AC2, decision 4: Berlin always has a hint. */
    @Test
    void givenBerlinWithoutAnyData_whenLookingUp_thenTheHintHasNoLevelAndNamesTheType() throws Exception {
        JsonNode body = lookUpOk(insideBerlinSquare(), "BERLIN");

        assertThat(body.path("heatPumpHint")).isEqualTo(json.readTree("{ \"reason\": \"BUILDING_TYPE_UNKNOWN\" }"));
    }

    /** Decision 6: the city of the request decides the facts, not the location. */
    @Test
    void givenABerlinLocationWithTheCityHamburg_whenLookingUp_thenEveryFactHasNoInformation() throws Exception {
        insertActiveBerlin(KEY_1, type(BuildingTypeCategory.DETACHED_HOUSE), BERLIN_SQUARE);
        insertHamburg(
                fixtures.insertVersion(HAMBURG_SOURCE, HEAT_PUMP_POTENTIAL, "ACTIVE"),
                potential(HeatPumpType.GROUND_SOURCE, OptionalInt.of(64)));

        JsonNode body = lookUpOk(insideBerlinSquare(), "HAMBURG");

        assertThat(body.propertyNames())
                .containsExactlyInAnyOrder(
                        "city", "heatPumpGroundSource", "heatPumpAirSource", "heatingMix", "solarPotential");
        assertNoInformation(body, "heatPumpGroundSource");
        assertNoInformation(body, "heatPumpAirSource");
        assertNoInformation(body, "solarPotential");
    }

    // --- choice of the area ---

    /** #104 AC4. */
    @Test
    void givenLocationInNoAreaButWithinTolerance_whenLookingUp_thenTheValueOfTheNearestAreaIsReturned()
            throws Exception {
        long versionId = fixtures.insertVersion(BERLIN_SOURCE, BUILDINGS, "ACTIVE");
        insertBerlin(versionId, KEY_1, type(BuildingTypeCategory.DETACHED_HOUSE), BERLIN_SQUARE);
        insertBerlin(versionId, KEY_2, type(BuildingTypeCategory.TERRACED_HOUSE), square(EAST_EDGE_X + 9, MIN_Y, SIDE));

        JsonNode body = lookUpOk(berlinPoint(EAST_EDGE_X + 6, EDGE_MIDDLE_Y), "BERLIN");

        assertThat(body.path("buildingType").path("relation").asString()).isEqualTo("NEAREST");
        assertThat(body.path("buildingType").path("category").asString()).isEqualTo("TERRACED_HOUSE");
    }

    @Test
    void givenLocationOutsideTheTolerance_whenLookingUp_thenThereIsNoInformation() throws Exception {
        insertActiveBerlin(KEY_1, type(BuildingTypeCategory.DETACHED_HOUSE), BERLIN_SQUARE);

        JsonNode body = lookUpOk(berlinPoint(EAST_EDGE_X + 11, EDGE_MIDDLE_Y), "BERLIN");

        assertNoInformation(body, "buildingType");
    }

    /** Decision 2: the value of a neighbour is not shown as the own one. */
    @Test
    void givenContainingAreaWithoutValueNextToOneWithAValue_whenLookingUp_thenThereIsNoInformation() throws Exception {
        long versionId = fixtures.insertVersion(BERLIN_SOURCE, BUILDINGS, "ACTIVE");
        insertBerlin(versionId, KEY_2, new BuildingType(Optional.empty()), BERLIN_SQUARE);
        insertBerlin(versionId, KEY_1, type(BuildingTypeCategory.TERRACED_HOUSE), square(EAST_EDGE_X + 1, MIN_Y, SIDE));

        JsonNode body = lookUpOk(berlinPoint(EAST_EDGE_X - 1, EDGE_MIDDLE_Y), "BERLIN");

        assertNoInformation(body, "buildingType");
    }

    /** Decision 4: overlapping areas always give the same answer, whatever their order in the table is. */
    @Test
    void givenOverlappingAreas_whenLookingUp_thenTheOneWithTheSmallestKeyIsUsed() throws Exception {
        long versionId = fixtures.insertVersion(BERLIN_SOURCE, BUILDINGS, "ACTIVE");
        insertBerlin(versionId, KEY_2, type(BuildingTypeCategory.DETACHED_HOUSE), BERLIN_SQUARE);
        insertBerlin(versionId, KEY_1, type(BuildingTypeCategory.TERRACED_HOUSE), BERLIN_SQUARE);

        JsonNode body = lookUpOk(insideBerlinSquare(), "BERLIN");

        assertThat(body.path("buildingType").path("category").asString()).isEqualTo("TERRACED_HOUSE");
    }

    // --- data versions ---

    /** #104 AC5: value, attribution and data date come from the version that is active at the time of the request. */
    @Test
    void givenASecondImport_whenItsVersionIsActivated_thenItsValueAttributionAndDataDateAreReturned() throws Exception {
        FactSource secondSource = new FactSource(
                HAMBURG_SOURCE.sourceId(),
                HAMBURG_SOURCE.license(),
                Optional.of("Attribution of the second import"),
                new DataDate(LocalDate.of(2027, 1, 31), DataDateKind.REVISION_DATE));
        long firstVersion = fixtures.insertVersion(HAMBURG_SOURCE, HEAT_PUMP_POTENTIAL, "ACTIVE");
        insertHamburg(firstVersion, potential(HeatPumpType.GROUND_SOURCE, OptionalInt.of(64)));
        long secondVersion = fixtures.insertVersion(secondSource, HEAT_PUMP_POTENTIAL, "IMPORTING");
        insertHamburg(secondVersion, potential(HeatPumpType.GROUND_SOURCE, OptionalInt.of(65)));

        JsonNode before = lookUpOk(insideHamburgSquare(), "HAMBURG").path("heatPumpGroundSource");
        heatSupplyFixtures.setStatus(firstVersion, "SUPERSEDED");
        heatSupplyFixtures.setStatus(secondVersion, "ACTIVE");
        JsonNode after = lookUpOk(insideHamburgSquare(), "HAMBURG").path("heatPumpGroundSource");

        assertThat(before.path("buildingSharePercent").asInt()).isEqualTo(64);
        assertThat(before.path("source").path("attributionText").asString())
                .isEqualTo(HAMBURG_SOURCE.attributionText().orElseThrow());
        assertThat(after.path("buildingSharePercent").asInt()).isEqualTo(65);
        assertThat(after.path("source").path("attributionText").asString())
                .isEqualTo("Attribution of the second import");
        assertThat(after.path("source").path("dataDate").asString()).isEqualTo("2027-01-31");
        assertThat(after.path("source").path("dataDateKind").asString()).isEqualTo("REVISION_DATE");
    }

    // --- errors ---

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"", ", \"city\": null"})
    void givenNoCity_whenLookingUp_thenItIsA400ProblemThatNamesTheCity(String city) throws Exception {
        HttpResponse<String> response = post("{\"location\": " + VALID_LOCATION + city + "}");

        assertProblem(response, 400, CITY_MISSING);
        assertThat(response.body()).doesNotContain("13.4", "52.5");
    }

    /** The number is a valid position of the enum, which a JSON parser could accept. */
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"\"MUNICH\"", "\"Berlin\"", "\"hamburg\"", "0"})
    void givenAnUnknownCityAnotherCaseOrANumber_whenLookingUp_thenItIsA400ProblemThatDoesNotRepeatIt(String city)
            throws Exception {
        HttpResponse<String> response = post("{\"location\": " + VALID_LOCATION + ", \"city\": " + city + "}");

        assertProblem(response, 400, UNREADABLE_BODY);
        assertThat(response.body()).doesNotContain("MUNICH", "Berlin", "hamburg", "13.4", "52.5");
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
            strings = {
                "{\"city\": \"BERLIN\"}",
                "{\"city\": \"BERLIN\", \"location\": {\"type\": \"Point\", \"coordinates\": [181.25, 52.5]}}",
                "{\"city\": \"BERLIN\", \"location\": {\"type\": \"LineString\", \"coordinates\": [181.25, 52.5]}}"
            })
    void givenMissingOrInvalidLocation_whenLookingUp_thenItIsA400ProblemThatDoesNotRepeatIt(String body)
            throws Exception {
        HttpResponse<String> response = post(body);

        assertProblem(response, 400);
        assertThat(response.body()).doesNotContain("181.25", "52.5");
    }

    @Test
    void givenMalformedJson_whenLookingUp_thenItIsA400ProblemDetail() throws Exception {
        HttpResponse<String> response =
                post("{\"city\": \"BERLIN\", \"location\": {\"type\": \"Point\", \"coordinates\": [13.4");

        assertProblem(response, 400, UNREADABLE_BODY);
    }

    @Test
    void givenGetRequest_whenCallingTheLookupPath_thenItIsA405ProblemDetail() throws Exception {
        try (HttpClient client = HttpClient.newHttpClient()) {
            HttpResponse<String> response =
                    client.send(HttpRequest.newBuilder(uri()).GET().build(), HttpResponse.BodyHandlers.ofString());

            assertProblem(response, 405);
        }
    }

    @Test
    void givenAcceptHeaderWithoutJson_whenLookingUp_thenItIsA406ProblemDetail() throws Exception {
        HttpResponse<String> response =
                post("application/json", "text/html", "{\"location\": " + VALID_LOCATION + ", \"city\": \"BERLIN\"}");

        assertProblem(response, 406);
        assertThat(response.body()).doesNotContain("13.4", "52.5");
    }

    @Test
    void givenBodyWithAnotherContentType_whenLookingUp_thenItIsA415ProblemDetail() throws Exception {
        HttpResponse<String> response = post(
                "text/plain",
                "application/json, application/problem+json",
                "{\"location\": " + VALID_LOCATION + ", \"city\": \"BERLIN\"}");

        assertProblem(response, 415);
    }

    // --- privacy ---

    /** #104 AC6, ADR-0013, NFR-001, NFR-002: no lookup logs or echoes the coordinates, whatever is wrong with it. */
    @Test
    void givenValidInvalidAndMalformedLookups_whenRequestsAreLoggedAtDebug_thenNoCoordinateFragmentIsLogged(
            CapturedOutput output) throws Exception {
        insertActiveBerlin(KEY_1, type(BuildingTypeCategory.DETACHED_HOUSE), BERLIN_SQUARE);
        String location =
                "\"location\": {\"type\": \"Point\", \"coordinates\": [" + LONGITUDE_TEXT + ", " + LATITUDE_TEXT;

        HttpResponse<String> valid = post("{" + location + "]}, \"city\": \"BERLIN\"}");
        HttpResponse<String> invalidLocation = post("{" + location + ", 34.0]}, \"city\": \"BERLIN\"}");
        HttpResponse<String> missingCity = post("{" + location + "]}}");
        HttpResponse<String> unknownCity = post("{" + location + "]}, \"city\": \"MUNICH\"}");
        HttpResponse<String> malformed = post("{\"city\": \"BERLIN\", " + location);

        assertThat(valid.statusCode()).isEqualTo(200);
        assertThat(List.of(invalidLocation, missingCity, unknownCity, malformed))
                .extracting(HttpResponse::statusCode)
                .containsOnly(400);
        assertThat(List.of(valid, invalidLocation, missingCity, unknownCity, malformed))
                .as("response bodies")
                .allSatisfy(response -> assertThat(response.body()).doesNotContain(COORDINATE_FRAGMENTS));
        assertThat(output.getAll())
                .as("the DEBUG logging is active, so the request handling is visible in the log")
                .contains(LOOKUP_PATH);
        assertThat(output.getAll()).doesNotContain(COORDINATE_FRAGMENTS);
    }

    // --- helpers ---

    private JsonNode lookUpOk(Wgs84Point location, String city) throws IOException, InterruptedException {
        HttpResponse<String> response = post("{\"location\": {\"type\": \"Point\", \"coordinates\": ["
                + location.longitude() + ", " + location.latitude() + "]}, \"city\": \"" + city + "\"}");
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

    private void assertProblem(HttpResponse<String> response, int status, String detail) {
        assertProblem(response, status);
        assertThat(json.readTree(response.body()).path("detail").asString()).isEqualTo(detail);
    }

    private void assertProblem(HttpResponse<String> response, int status) {
        assertThat(response.statusCode()).isEqualTo(status);
        assertThat(response.headers().firstValue("Content-Type"))
                .hasValueSatisfying(type -> assertThat(type).startsWith(PROBLEM_JSON));
        assertThat(json.readTree(response.body()).path("status").asInt()).isEqualTo(status);
    }

    /** Only the status is present, without value, relation and source. */
    private static void assertNoInformation(JsonNode body, String fact) {
        assertThat(body.path(fact).propertyNames()).as("fields of %s", fact).containsExactly("status");
        assertThat(body.path(fact).path("status").asString()).isEqualTo("NO_INFORMATION");
    }

    private static void assertPermission(JsonNode body, String permission, String relation) {
        JsonNode fact = body.path("geothermalPermission");
        assertThat(fact.path("status").asString()).isEqualTo("AVAILABLE");
        assertThat(fact.path("permission").asString()).isEqualTo(permission);
        assertThat(fact.path("relation").asString()).isEqualTo(relation);
        assertThat(fact.path("source").path("sourceId").asString()).isEqualTo("DS-BER-03");
    }

    private void insertActiveTypeAndAge() {
        long versionId = fixtures.insertVersion(BERLIN_SOURCE, BUILDINGS, "ACTIVE");
        insertBerlin(versionId, KEY_1, type(BuildingTypeCategory.APARTMENT_BUILDING), BERLIN_SQUARE);
        insertBerlin(versionId, KEY_1, age(BuildingAgeClass.MIXED), BERLIN_SQUARE);
    }

    private long insertGeothermalVersion(String status) {
        return fixtures.insertVersion(BERLIN_GEOTHERMAL_SOURCE, GEOTHERMAL_PERMISSION, status);
    }

    private long insertYieldVersion(String status) {
        return fixtures.insertVersion(BERLIN_YIELD_SOURCE, GROUND_SOURCE_YIELD, status);
    }

    private long insertSolarVersion(String status) {
        return fixtures.insertVersion(BERLIN_SOLAR_SOURCE, SOLAR_POTENTIAL, status);
    }

    private long insertHamburgSolarVersion() {
        return fixtures.insertVersion(HAMBURG_SOLAR_SOURCE, SOLAR_POTENTIAL, "ACTIVE");
    }

    /** Stores the Hamburg building with the given roof sides in a new active version. */
    private void insertActiveHamburgRoof(RoofSide... sides) {
        insertHamburg(insertHamburgSolarVersion(), ((SolarPotential) HAMBURG_SOLAR).withRoofSides(List.of(sides)));
    }

    private void insertActiveBuildings(BuildingCheckFact fact, String wkt) {
        insertBerlin(insertSolarVersion("ACTIVE"), KEY_1, fact, wkt);
    }

    private void insertActiveBerlin(String areaKey, BuildingCheckFact fact, String wkt) {
        insertBerlin(fixtures.insertVersion(BERLIN_SOURCE, BUILDINGS, "ACTIVE"), areaKey, fact, wkt);
    }

    private void insertBerlin(long versionId, String areaKey, BuildingCheckFact fact, String wkt) {
        fixtures.insertArea(versionId, City.BERLIN, areaKey, fact, wkt, BERLIN_SRID);
    }

    private void insertActivePotentials() {
        long versionId = fixtures.insertVersion(HAMBURG_SOURCE, HEAT_PUMP_POTENTIAL, "ACTIVE");
        insertHamburg(versionId, potential(HeatPumpType.GROUND_SOURCE, OptionalInt.of(64)));
        insertHamburg(versionId, potential(HeatPumpType.AIR_SOURCE, OptionalInt.of(81)));
    }

    private long insertHeatingMixVersion(String status) {
        return fixtures.insertVersion(HAMBURG_HEATING_MIX_SOURCE, HEATING_MIX, status);
    }

    private void insertHamburg(long versionId, BuildingCheckFact fact) {
        insertHamburg(versionId, KEY_1, fact, HAMBURG_SQUARE);
    }

    private void insertHamburg(long versionId, String areaKey, BuildingCheckFact fact, String wkt) {
        fixtures.insertArea(versionId, City.HAMBURG, areaKey, fact, wkt, HAMBURG_SRID);
    }

    /** A location at the middle of the east edge of the Hamburg square, moved to the east by the given metres. */
    private Wgs84Point eastOfHamburgSquare(double metres) {
        return heatSupplyFixtures.toWgs84(HAMBURG_EAST_EDGE_X + metres, HAMBURG_MIN_Y + HAMBURG_SIDE / 2, HAMBURG_SRID);
    }

    private Wgs84Point insideHamburgSquare() {
        return heatSupplyFixtures.toWgs84(HAMBURG_MIN_X + 100, HAMBURG_MIN_Y + 100, HAMBURG_SRID);
    }

    private Wgs84Point insideBerlinSquare() {
        return berlinPoint(MIN_X + 1000, MIN_Y + 1000);
    }

    private Wgs84Point insideBuilding() {
        return berlinPoint(BUILDING_X + 10, BUILDING_Y + 10);
    }

    private Wgs84Point berlinPoint(double easting, double northing) {
        return heatSupplyFixtures.toWgs84(easting, northing, BERLIN_SRID);
    }

    private static BuildingCheckFact potential(HeatPumpType type, OptionalInt share) {
        return new HeatPumpPotential(type, share);
    }

    private static BuildingCheckFact heatingMix(int heatNetwork, int electric, int biogenic, int fossil, int unknown) {
        return new HeatingMix(Optional.of(new HeatingShares(heatNetwork, electric, biogenic, fossil, unknown)));
    }

    private static BuildingCheckFact type(BuildingTypeCategory category) {
        return new BuildingType(Optional.of(category));
    }

    private static BuildingCheckFact permission(GeothermalPermissionType type) {
        return new GeothermalPermission(Optional.of(type));
    }

    private static BuildingCheckFact groundYield(GroundSourceYieldClass yieldClass) {
        return new GroundSourceYield(Optional.of(yieldClass), 100, 2400);
    }

    private static BuildingCheckFact solar(SolarCapacity capacity, Optional<Boolean> monument) {
        return new SolarPotential(Optional.of(capacity), monument, Optional.of(CALCULATOR_URL), Optional.empty());
    }

    private static BuildingCheckFact hamburgSolar(SolarCapacity capacity, Optional<SolarNote> note) {
        URI calculatorUrl = URI.create("https://hamburg.o.geoplex.de/solar/app?building=5001");
        return new SolarPotential(Optional.of(capacity), Optional.empty(), Optional.of(calculatorUrl), note);
    }

    private static BuildingCheckFact age(BuildingAgeClass ageClass) {
        return new BuildingAge(Optional.of(ageClass));
    }
}
