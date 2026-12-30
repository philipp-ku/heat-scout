package de.myheatplan.adapters.buildingcheck.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import de.myheatplan.adapters.search.web.ApiProblemHandler;
import de.myheatplan.adapters.shared.web.GeoJsonGeometry;
import de.myheatplan.adapters.shared.web.InvalidCityException;
import de.myheatplan.adapters.shared.web.InvalidLocationException;
import de.myheatplan.domain.buildingcheck.FactCandidate;
import de.myheatplan.domain.buildingcheck.FactRelation;
import de.myheatplan.domain.buildingcheck.FactSource;
import de.myheatplan.domain.shared.DataDate;
import de.myheatplan.domain.shared.DataDateKind;
import de.myheatplan.domain.shared.License;
import de.myheatplan.domain.shared.buildingcheck.BuildingAge;
import de.myheatplan.domain.shared.buildingcheck.BuildingAgeClass;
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
import de.myheatplan.usecases.buildingcheck.BuildingCheckCandidates;
import de.myheatplan.usecases.buildingcheck.LookUpBuildingCheck;
import de.myheatplan.usecases.shared.BoundaryTolerance;
import de.myheatplan.usecases.shared.LookupLocation;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.io.ParseException;
import org.locationtech.jts.io.WKBReader;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Controller of {@code POST /api/v1/building-check/lookup} (#104, ADR-0015): request → use case → response, with the
 * real use case and a fake port. The JSON shape and unreadable bodies are checked through a standalone MockMvc with
 * the problem handler of the API; no Spring context.
 */
class BuildingCheckLookupControllerTest {

    private static final String PATH = "/api/v1/building-check/lookup";
    private static final String POINT = "{\"type\": \"Point\", \"coordinates\": [9.99619, 53.55074]}";
    private static final GeoJsonGeometry LOCATION = new GeoJsonGeometry("Point", List.of(9.99619, 53.55074));
    private static final DataDate DATA_DATE = new DataDate(LocalDate.of(2026, 12, 24), DataDateKind.IMPORT_DATE);
    private static final FactSource HAMBURG_SOURCE = new FactSource(
            "DS-HH-03",
            new License(
                    "dl-de/by-2-0",
                    "Datenlizenz Deutschland – Namensnennung – Version 2.0",
                    URI.create("https://www.govdata.de/dl-de/by-2-0")),
            Optional.of("Freie und Hansestadt Hamburg"),
            DATA_DATE);
    private static final FactSource BERLIN_SOURCE = new FactSource(
            "DS-BER-01",
            new License(
                    "dl-de/zero-2-0",
                    "Datenlizenz Deutschland – Zero – Version 2.0",
                    URI.create("https://www.govdata.de/dl-de/zero-2-0")),
            Optional.empty(),
            DATA_DATE);

    private static final FactSource BERLIN_GEOTHERMAL_SOURCE =
            new FactSource("DS-BER-03", BERLIN_SOURCE.license(), Optional.of("Geoportal Berlin"), DATA_DATE);

    private static final FactSource BERLIN_SOLAR_SOURCE =
            new FactSource("DS-BER-04", BERLIN_SOURCE.license(), Optional.of("Geoportal Berlin"), DATA_DATE);

    private static final FactSource HAMBURG_SOLAR_SOURCE = new FactSource(
            "DS-HH-06", HAMBURG_SOURCE.license(), Optional.of("Freie und Hansestadt Hamburg (LGV)"), DATA_DATE);

    private static final FactSource BERLIN_YIELD_SOURCE =
            new FactSource("DS-BER-05", BERLIN_SOURCE.license(), Optional.of("Geoportal Berlin"), DATA_DATE);

    private static final FactSource HAMBURG_HEATING_MIX_SOURCE =
            new FactSource("DS-HH-01", BERLIN_SOURCE.license(), Optional.of("Freie und Hansestadt Hamburg"), DATA_DATE);

    private final FakeCandidates candidates = new FakeCandidates();
    private final BuildingCheckLookupController controller =
            new BuildingCheckLookupController(new LookUpBuildingCheck(candidates, new BoundaryTolerance(10.0)));
    private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(controller)
            .setControllerAdvice(new ApiProblemHandler())
            .build();
    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    void given_a_point_and_a_city_when_looking_up_then_the_use_case_result_is_returned_as_response()
            throws ParseException {
        candidates.result = List.of(groundSource(64));

        BuildingCheckLookupResponse response =
                controller.lookUp(new BuildingCheckLookupRequest(LOCATION, City.HAMBURG));

        assertThat(response.city()).isEqualTo(City.HAMBURG);
        assertThat(response.heatPumpGroundSource().status()).isEqualTo(FactStatus.AVAILABLE);
        assertThat(response.heatPumpGroundSource().buildingSharePercent()).isEqualTo(64);
        assertThat(response.heatPumpGroundSource().relation()).isEqualTo(FactRelation.CONTAINS);
        assertThat(response.heatPumpAirSource().status()).isEqualTo(FactStatus.NO_INFORMATION);
        assertThat(candidates.requestedCities).containsExactly(City.HAMBURG);
        assertThat(candidates.requestedLocations).hasSize(1);
        assertThat(new WKBReader()
                        .read(candidates.requestedLocations.getFirst().wkb())
                        .getCoordinate())
                .isEqualTo(new Coordinate(9.99619, 53.55074));
    }

    @Test
    void given_a_request_without_city_when_looking_up_then_it_is_rejected_before_the_use_case() {
        BuildingCheckLookupRequest request = new BuildingCheckLookupRequest(LOCATION, null);

        assertThatExceptionOfType(InvalidCityException.class)
                .isThrownBy(() -> controller.lookUp(request))
                .withMessage("city must be given");
        assertThat(candidates.requestedLocations).isEmpty();
    }

    @Test
    void given_a_request_without_location_when_looking_up_then_it_is_rejected_before_the_use_case() {
        BuildingCheckLookupRequest request = new BuildingCheckLookupRequest(null, City.BERLIN);

        assertThatExceptionOfType(InvalidLocationException.class).isThrownBy(() -> controller.lookUp(request));
        assertThat(candidates.requestedLocations).isEmpty();
    }

    @Test
    void given_a_polygon_request_when_looking_up_then_the_location_is_rejected_before_the_use_case() {
        BuildingCheckLookupRequest request = new BuildingCheckLookupRequest(
                new GeoJsonGeometry("Polygon", List.of(9.99619, 53.55074)), City.HAMBURG);

        assertThatExceptionOfType(InvalidLocationException.class).isThrownBy(() -> controller.lookUp(request));
        assertThat(candidates.requestedLocations).isEmpty();
    }

    /** Ticket criteria 1 and 3: value with source, and only the status for a missing value; no Berlin fields. */
    @Test
    void given_Hamburg_with_one_missing_value_when_posting_then_the_json_has_the_agreed_fields_only() throws Exception {
        candidates.result = List.of(groundSource(64), airSourceWithoutValue());

        MockHttpServletResponse response = postJson("{\"location\": " + POINT + ", \"city\": \"HAMBURG\"}");

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(jsonOf(response)).isEqualTo(json.readTree("""
                {
                  "city": "HAMBURG",
                  "heatPumpGroundSource": {
                    "status": "AVAILABLE",
                    "buildingSharePercent": 64,
                    "relation": "CONTAINS",
                    "source": {
                      "sourceId": "DS-HH-03",
                      "attributionText": "Freie und Hansestadt Hamburg",
                      "licenseName": "Datenlizenz Deutschland – Namensnennung – Version 2.0",
                      "licenseUrl": "https://www.govdata.de/dl-de/by-2-0",
                      "dataDate": "2026-12-24",
                      "dataDateKind": "IMPORT_DATE"
                    }
                  },
                  "heatPumpAirSource": { "status": "NO_INFORMATION" },
                  "heatingMix": { "status": "NO_INFORMATION" },
                  "solarPotential": { "status": "NO_INFORMATION" }
                }
                """));
    }

    /** Ticket criterion 2: both Berlin values; no Hamburg fields and no attribution field if there is none. */
    @Test
    void given_Berlin_with_both_values_when_posting_then_the_json_has_the_agreed_fields_only() throws Exception {
        candidates.result = List.of(
                new FactCandidate(
                        new BuildingType(Optional.of(BuildingTypeCategory.TERRACED_HOUSE)),
                        "1001",
                        true,
                        0.0,
                        BERLIN_SOURCE),
                new FactCandidate(
                        new BuildingAge(Optional.of(BuildingAgeClass.MIXED)), "1001", false, 4.0, BERLIN_SOURCE));

        MockHttpServletResponse response = postJson("{\"location\": " + POINT + ", \"city\": \"BERLIN\"}");

        String source = """
                {
                  "sourceId": "DS-BER-01",
                  "licenseName": "Datenlizenz Deutschland – Zero – Version 2.0",
                  "licenseUrl": "https://www.govdata.de/dl-de/zero-2-0",
                  "dataDate": "2026-12-24",
                  "dataDateKind": "IMPORT_DATE"
                }
                """;
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(jsonOf(response)).isEqualTo(json.readTree("""
                {
                  "city": "BERLIN",
                  "buildingType": {
                    "status": "AVAILABLE", "category": "TERRACED_HOUSE", "relation": "CONTAINS", "source": %s
                  },
                  "buildingAge": {
                    "status": "AVAILABLE", "ageClass": "MIXED", "relation": "NEAREST", "source": %s
                  },
                  "geothermalPermission": { "status": "NO_INFORMATION" },
                  "groundSourceYield": { "status": "NO_INFORMATION" },
                  "solarPotential": { "status": "NO_INFORMATION" },
                  "heatPumpHint": { "level": "GOOD_CONDITIONS", "reason": "HOUSES_OLDER_OR_MIXED_AGE" }
                }
                """.formatted(source, source)));
    }

    /** #108 AC2: without a level, the field is omitted and not {@code null}. */
    @Test
    void given_Berlin_without_a_level_when_posting_then_the_hint_in_the_json_has_only_the_reason() throws Exception {
        candidates.result = List.of(new FactCandidate(
                new BuildingType(Optional.of(BuildingTypeCategory.NON_RESIDENTIAL_BUILDING)),
                "1001",
                true,
                0.0,
                BERLIN_SOURCE));

        MockHttpServletResponse response = postJson("{\"location\": " + POINT + ", \"city\": \"BERLIN\"}");

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(jsonOf(response).path("heatPumpHint"))
                .isEqualTo(json.readTree("{ \"reason\": \"NON_RESIDENTIAL_BUILDINGS\" }"));
    }

    /** #114 AC1, AC2, AC4 and AC8. */
    @ParameterizedTest
    @EnumSource(GeothermalPermissionType.class)
    void given_Berlin_with_a_geothermal_permission_when_posting_then_the_json_has_its_type_relation_and_source(
            GeothermalPermissionType type) throws Exception {
        candidates.result = List.of(geothermalPermission(Optional.of(type)));

        MockHttpServletResponse response = postJson("{\"location\": " + POINT + ", \"city\": \"BERLIN\"}");

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(jsonOf(response).path("geothermalPermission")).isEqualTo(json.readTree("""
                {
                  "status": "AVAILABLE",
                  "permission": "%s",
                  "relation": "CONTAINS",
                  "source": {
                    "sourceId": "DS-BER-03",
                    "attributionText": "Geoportal Berlin",
                    "licenseName": "Datenlizenz Deutschland – Zero – Version 2.0",
                    "licenseUrl": "https://www.govdata.de/dl-de/zero-2-0",
                    "dataDate": "2026-12-24",
                    "dataDateKind": "IMPORT_DATE"
                  }
                }
                """.formatted(type.name())));
    }

    /** #114 AC6: the area of the location has no usable value, which is not the same as {@code WATER}. */
    @Test
    void given_Berlin_with_a_geothermal_area_without_value_when_posting_then_the_json_has_only_the_status()
            throws Exception {
        candidates.result = List.of(geothermalPermission(Optional.empty()));

        MockHttpServletResponse response = postJson("{\"location\": " + POINT + ", \"city\": \"BERLIN\"}");

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(jsonOf(response).path("geothermalPermission"))
                .isEqualTo(json.readTree("{ \"status\": \"NO_INFORMATION\" }"));
    }

    /** #114 AC7. */
    @Test
    void given_Hamburg_when_posting_then_the_json_has_no_geothermal_permission() throws Exception {
        candidates.result = List.of(groundSource(64));

        MockHttpServletResponse response = postJson("{\"location\": " + POINT + ", \"city\": \"HAMBURG\"}");

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(jsonOf(response).has("geothermalPermission")).isFalse();
    }

    /** #141 criteria 1, 4 and 5; the module count and the relation are not part of the API. */
    @Test
    void given_Berlin_with_a_solar_potential_when_posting_then_the_json_has_the_agreed_fields_only() throws Exception {
        candidates.result = List.of(solar(true, Optional.of(new SolarCapacity(12.0, Optional.of(82.4)))));

        MockHttpServletResponse response = postJson("{\"location\": " + POINT + ", \"city\": \"BERLIN\"}");

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(jsonOf(response).path("solarPotential")).isEqualTo(json.readTree("""
                {
                  "status": "AVAILABLE",
                  "suitableRoof": true,
                  "peakPowerKilowatts": 12.0,
                  "suitableAreaSquareMetres": 82.4,
                  "monument": true,
                  "calculatorUrl": "https://solarrechner.berlin.de/solarrechner?g=52.5",
                  "source": {
                    "sourceId": "DS-BER-04",
                    "attributionText": "Geoportal Berlin",
                    "licenseName": "Datenlizenz Deutschland – Zero – Version 2.0",
                    "licenseUrl": "https://www.govdata.de/dl-de/zero-2-0",
                    "dataDate": "2026-12-24",
                    "dataDateKind": "IMPORT_DATE"
                  }
                }
                """));
    }

    /** #141 criterion 2: no number instead of 0. */
    @Test
    void given_Berlin_with_a_building_without_suitable_roof_when_posting_then_the_json_has_no_power_and_no_area()
            throws Exception {
        candidates.result = List.of(solar(true, Optional.of(new SolarCapacity(0.0, Optional.of(6.0)))));

        MockHttpServletResponse response = postJson("{\"location\": " + POINT + ", \"city\": \"BERLIN\"}");

        assertThat(response.getStatus()).isEqualTo(200);
        JsonNode solarPotential = jsonOf(response).path("solarPotential");
        assertThat(solarPotential.propertyNames())
                .containsExactlyInAnyOrder("status", "suitableRoof", "monument", "calculatorUrl", "source");
        assertThat(solarPotential.path("suitableRoof").isBoolean()).isTrue();
        assertThat(solarPotential.path("suitableRoof").asBoolean()).isFalse();
    }

    /** #141 criterion 3: a building without a usable value, or a location 0.5 m outside of a building. */
    @ParameterizedTest(name = "contains the location: {0}")
    @ValueSource(booleans = {true, false})
    void given_Berlin_without_a_usable_solar_potential_when_posting_then_the_json_has_only_the_status(boolean contains)
            throws Exception {
        candidates.result = List.of(
                contains
                        ? solar(true, Optional.empty())
                        : solar(false, Optional.of(new SolarCapacity(12.0, Optional.of(82.4)))));

        MockHttpServletResponse response = postJson("{\"location\": " + POINT + ", \"city\": \"BERLIN\"}");

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(jsonOf(response).path("solarPotential"))
                .isEqualTo(json.readTree("{ \"status\": \"NO_INFORMATION\" }"));
    }

    /** #193 criteria 1 to 3: a flat group has neither direction nor rating in the JSON, not even as null. */
    @Test
    void given_Hamburg_with_roof_sides_when_posting_then_the_json_has_yearly_yield_and_groups() throws Exception {
        SolarPotential potential = new SolarPotential(
                Optional.of(new SolarCapacity(12.5, Optional.empty())),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                List.of(
                        new RoofSide(2.0, 900.0, 0.0, Optional.empty()),
                        new RoofSide(6.0, 950.0, 35.0, Optional.of(180.0))));
        candidates.result = List.of(new FactCandidate(potential, "5001", true, 0.0, HAMBURG_SOLAR_SOURCE));

        MockHttpServletResponse response = postJson("{\"location\": " + POINT + ", \"city\": \"HAMBURG\"}");

        assertThat(response.getStatus()).isEqualTo(200);
        JsonNode solarPotential = jsonOf(response).path("solarPotential");
        assertThat(solarPotential.path("yearlyYield"))
                .isEqualTo(json.readTree("{ \"fromKilowattHours\": 10000, \"toKilowattHours\": 13500 }"));
        assertThat(solarPotential.path("roofSides")).isEqualTo(json.readTree("""
                [
                  {
                    "direction": "SOUTH",
                    "slopeFromDegrees": 35,
                    "slopeToDegrees": 35,
                    "powerSharePercent": 75,
                    "rating": "VERY_GOOD"
                  },
                  { "slopeFromDegrees": 0, "slopeToDegrees": 0, "powerSharePercent": 25 }
                ]
                """));
    }

    /** #147 criteria 1 and 3: the note is a code; area and monument are omitted and not null. */
    @Test
    void given_Hamburg_with_a_noted_solar_potential_when_posting_then_the_json_has_the_agreed_fields_only()
            throws Exception {
        SolarPotential potential = new SolarPotential(
                Optional.of(new SolarCapacity(12.5, Optional.empty())),
                Optional.empty(),
                Optional.of(URI.create("https://hamburg.o.geoplex.de/solar/app?building=5001")),
                Optional.of(SolarNote.AREA_CONTRADICTS_POWER));
        candidates.result = List.of(new FactCandidate(potential, "5001", true, 0.0, HAMBURG_SOLAR_SOURCE));

        MockHttpServletResponse response = postJson("{\"location\": " + POINT + ", \"city\": \"HAMBURG\"}");

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(jsonOf(response).path("solarPotential")).isEqualTo(json.readTree("""
                {
                  "status": "AVAILABLE",
                  "suitableRoof": true,
                  "peakPowerKilowatts": 12.5,
                  "calculatorUrl": "https://hamburg.o.geoplex.de/solar/app?building=5001",
                  "note": "AREA_CONTRADICTS_POWER",
                  "source": {
                    "sourceId": "DS-HH-06",
                    "attributionText": "Freie und Hansestadt Hamburg (LGV)",
                    "licenseName": "Datenlizenz Deutschland – Namensnennung – Version 2.0",
                    "licenseUrl": "https://www.govdata.de/dl-de/by-2-0",
                    "dataDate": "2026-12-24",
                    "dataDateKind": "IMPORT_DATE"
                  }
                }
                """));
    }

    /** US-307 AC1 to AC3: the yield is returned also where geothermal use is not permitted. */
    @Test
    void given_Berlin_with_a_yield_but_without_permission_when_posting_then_the_json_has_both_facts() throws Exception {
        candidates.result = List.of(
                geothermalPermission(Optional.of(GeothermalPermissionType.NOT_PERMITTED)),
                groundSourceYield(Optional.of(GroundSourceYieldClass.FROM_30_TO_35), true));

        MockHttpServletResponse response = postJson("{\"location\": " + POINT + ", \"city\": \"BERLIN\"}");

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(jsonOf(response)
                        .path("geothermalPermission")
                        .path("permission")
                        .asString())
                .isEqualTo("NOT_PERMITTED");
        assertThat(jsonOf(response).path("groundSourceYield")).isEqualTo(json.readTree("""
                {
                  "status": "AVAILABLE",
                  "yieldClass": "FROM_30_TO_35",
                  "boreholeDepthMetres": 100,
                  "operatingHoursPerYear": 2400,
                  "relation": "CONTAINS",
                  "source": {
                    "sourceId": "DS-BER-05",
                    "attributionText": "Geoportal Berlin",
                    "licenseName": "Datenlizenz Deutschland – Zero – Version 2.0",
                    "licenseUrl": "https://www.govdata.de/dl-de/zero-2-0",
                    "dataDate": "2026-12-24",
                    "dataDateKind": "IMPORT_DATE"
                  }
                }
                """));
    }

    /** US-307 AC4: the area of the location has no class, for example water; depth and hours are omitted, too. */
    @Test
    void given_Berlin_with_a_yield_area_without_class_when_posting_then_the_json_has_only_the_status()
            throws Exception {
        candidates.result = List.of(
                groundSourceYield(Optional.empty(), true),
                groundSourceYield(Optional.of(GroundSourceYieldClass.FROM_30_TO_35), false));

        MockHttpServletResponse response = postJson("{\"location\": " + POINT + ", \"city\": \"BERLIN\"}");

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(jsonOf(response).path("groundSourceYield"))
                .isEqualTo(json.readTree("{ \"status\": \"NO_INFORMATION\" }"));
    }

    /** #142, decision 7. */
    @Test
    void given_Hamburg_when_posting_then_the_json_has_no_ground_source_yield() throws Exception {
        candidates.result = List.of(groundSource(64));

        MockHttpServletResponse response = postJson("{\"location\": " + POINT + ", \"city\": \"HAMBURG\"}");

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(jsonOf(response).has("groundSourceYield")).isFalse();
    }

    /** US-304 AC1, #111 AC5: also a share of 0 is in the JSON. */
    @Test
    void given_Hamburg_with_a_heating_mix_when_posting_then_the_json_has_all_shares_relation_and_source()
            throws Exception {
        candidates.result = List.of(heatingMix(Optional.of(new HeatingShares(35, 25, 0, 30, 10)), true));

        MockHttpServletResponse response = postJson("{\"location\": " + POINT + ", \"city\": \"HAMBURG\"}");

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(jsonOf(response).path("heatingMix")).isEqualTo(json.readTree("""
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
                    "attributionText": "Freie und Hansestadt Hamburg",
                    "licenseName": "Datenlizenz Deutschland – Zero – Version 2.0",
                    "licenseUrl": "https://www.govdata.de/dl-de/zero-2-0",
                    "dataDate": "2026-12-24",
                    "dataDateKind": "IMPORT_DATE"
                  }
                }
                """));
    }

    /** US-304 AC3: the area of the location has no shares; those of the neighbour are not used. */
    @Test
    void given_Hamburg_with_an_area_without_shares_when_posting_then_the_json_has_only_the_status() throws Exception {
        candidates.result = List.of(
                heatingMix(Optional.empty(), true),
                heatingMix(Optional.of(new HeatingShares(35, 25, 0, 30, 10)), false));

        MockHttpServletResponse response = postJson("{\"location\": " + POINT + ", \"city\": \"HAMBURG\"}");

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(jsonOf(response).path("heatingMix")).isEqualTo(json.readTree("{ \"status\": \"NO_INFORMATION\" }"));
    }

    /** #111 AC4: the field is omitted and not {@code null}. */
    @Test
    void given_Berlin_when_posting_then_the_json_has_no_heating_mix() throws Exception {
        MockHttpServletResponse response = postJson("{\"location\": " + POINT + ", \"city\": \"BERLIN\"}");

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(jsonOf(response).has("heatingMix")).isFalse();
    }

    @ParameterizedTest(name = "city {0}")
    @ValueSource(strings = {"\"MUNICH\"", "\"Berlin\"", "\"hamburg\"", "\"0\"", "0", "1"})
    void given_an_unknown_city_another_case_or_a_number_when_posting_then_it_is_a_400_without_the_value(String city)
            throws Exception {
        MockHttpServletResponse response = postJson("{\"location\": " + POINT + ", \"city\": " + city + "}");

        assertThat(response.getStatus()).isEqualTo(400);
        assertThat(jsonOf(response).path("detail").asString())
                .isEqualTo("The request body is not readable JSON of the expected shape.");
        assertThat(candidates.requestedLocations).isEmpty();
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"{\"location\": " + POINT + "}", "{\"location\": " + POINT + ", \"city\": null}"})
    void given_no_city_when_posting_then_it_is_a_400_that_names_the_field(String body) throws Exception {
        MockHttpServletResponse response = postJson(body);

        assertThat(response.getStatus()).isEqualTo(400);
        assertThat(jsonOf(response).path("detail").asString()).isEqualTo("city must be given");
        assertThat(candidates.requestedLocations).isEmpty();
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
            strings = {
                "{\"city\": \"HAMBURG\"}",
                "{\"city\": \"HAMBURG\", \"location\": {\"type\": \"Point\", \"coordinates\": [180.0001, 53.55074]}}",
                "{\"city\": \"HAMBURG\", \"location\": {\"type\": \"Point\", \"coordinates\": [9.99619]}}"
            })
    void given_a_missing_or_invalid_location_when_posting_then_it_is_a_400_without_the_values(String body)
            throws Exception {
        MockHttpServletResponse response = postJson(body);

        assertThat(response.getStatus()).isEqualTo(400);
        assertThat(jsonOf(response).path("detail").asString())
                .isNotBlank()
                .doesNotContain("180.0001", "53.55", "9.996");
        assertThat(candidates.requestedLocations).isEmpty();
    }

    private MockHttpServletResponse postJson(String body) throws Exception {
        return mockMvc.perform(
                        post(PATH).contentType(MediaType.APPLICATION_JSON).content(body))
                .andReturn()
                .getResponse();
    }

    private JsonNode jsonOf(MockHttpServletResponse response) {
        return json.readTree(new String(response.getContentAsByteArray(), StandardCharsets.UTF_8));
    }

    private static FactCandidate groundSource(int sharePercent) {
        return new FactCandidate(
                new HeatPumpPotential(HeatPumpType.GROUND_SOURCE, OptionalInt.of(sharePercent)),
                "1001",
                true,
                0.0,
                HAMBURG_SOURCE);
    }

    private static FactCandidate airSourceWithoutValue() {
        return new FactCandidate(
                new HeatPumpPotential(HeatPumpType.AIR_SOURCE, OptionalInt.empty()), "1001", true, 0.0, HAMBURG_SOURCE);
    }

    private static FactCandidate solar(boolean contains, Optional<SolarCapacity> capacity) {
        SolarPotential potential = new SolarPotential(
                capacity,
                Optional.of(true),
                Optional.of(URI.create("https://solarrechner.berlin.de/solarrechner?g=52.5")),
                Optional.empty());
        return new FactCandidate(potential, "DEBE01YYA0000001", contains, contains ? 0.0 : 0.5, BERLIN_SOLAR_SOURCE);
    }

    private static FactCandidate geothermalPermission(Optional<GeothermalPermissionType> type) {
        return new FactCandidate(new GeothermalPermission(type), "1001", true, 0.0, BERLIN_GEOTHERMAL_SOURCE);
    }

    private static FactCandidate groundSourceYield(Optional<GroundSourceYieldClass> yieldClass, boolean contains) {
        return new FactCandidate(
                new GroundSourceYield(yieldClass, 100, 2400),
                contains ? "1002" : "1001",
                contains,
                contains ? 0.0 : 0.5,
                BERLIN_YIELD_SOURCE);
    }

    private static FactCandidate heatingMix(Optional<HeatingShares> shares, boolean contains) {
        return new FactCandidate(
                new HeatingMix(shares),
                contains ? "1002" : "1001",
                contains,
                contains ? 0.0 : 0.5,
                HAMBURG_HEATING_MIX_SOURCE);
    }

    /** Fake port: returns the given candidates and records the arguments of the calls. */
    private static final class FakeCandidates implements BuildingCheckCandidates {

        private final List<LookupLocation> requestedLocations = new ArrayList<>();
        private final List<City> requestedCities = new ArrayList<>();
        private List<FactCandidate> result = List.of();

        @Override
        public List<FactCandidate> within(LookupLocation location, City city, BoundaryTolerance tolerance) {
            requestedLocations.add(location);
            requestedCities.add(city);
            return result;
        }
    }
}
