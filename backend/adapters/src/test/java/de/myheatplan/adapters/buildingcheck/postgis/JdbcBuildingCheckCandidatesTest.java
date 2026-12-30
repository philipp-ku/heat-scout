package de.myheatplan.adapters.buildingcheck.postgis;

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
import static de.myheatplan.adapters.search.postgis.HeatSupplyAreaFixtures.WGS84_SRID;
import static de.myheatplan.adapters.search.postgis.HeatSupplyAreaFixtures.rectangle;
import static de.myheatplan.adapters.search.postgis.HeatSupplyAreaFixtures.square;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.assertj.core.api.Assertions.within;

import de.myheatplan.adapters.search.postgis.HeatSupplyAreaFixtures;
import de.myheatplan.adapters.shared.postgis.PostgisContainers;
import de.myheatplan.adapters.shared.postgis.PostgisSchema;
import de.myheatplan.domain.buildingcheck.FactCandidate;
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
import de.myheatplan.usecases.shared.BoundaryTolerance;
import de.myheatplan.usecases.shared.LookupLocation;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * PostGIS integration test of the candidate query of the building check lookup (#104, US-301, US-302, ADR-0015): all
 * areas of the city in active data versions that contain the location or lie within the tolerance, each with its fact
 * and the metadata of its version. "Contains" is planar in EPSG:4326 including the boundary, distances are metres on
 * the spheroid (ADR-0005). Areas and locations are built in the source CRS and transformed as in the import; the
 * schema is applied without Liquibase.
 */
@Testcontainers
class JdbcBuildingCheckCandidatesTest {

    private static final String KEY_1 = "001001";
    private static final String KEY_2 = "001002";
    private static final String KEY_3 = "001003";
    private static final String KEY_4 = "001004";

    private static final BuildingCheckFact DETACHED =
            new BuildingType(Optional.of(BuildingTypeCategory.DETACHED_HOUSE));
    private static final BuildingCheckFact APARTMENTS =
            new BuildingType(Optional.of(BuildingTypeCategory.APARTMENT_BUILDING));
    private static final BuildingCheckFact BEFORE_1919 = new BuildingAge(Optional.of(BuildingAgeClass.BEFORE_1919));
    private static final BuildingCheckFact NOT_PERMITTED =
            new GeothermalPermission(Optional.of(GeothermalPermissionType.NOT_PERMITTED));
    private static final BuildingCheckFact NO_FURTHER_MEASURES =
            new GeothermalPermission(Optional.of(GeothermalPermissionType.NO_FURTHER_MEASURES));
    private static final BuildingCheckFact FROM_30_TO_35 =
            new GroundSourceYield(Optional.of(GroundSourceYieldClass.FROM_30_TO_35), 100, 2400);
    private static final BuildingCheckFact NO_YIELD_CLASS = new GroundSourceYield(Optional.empty(), 100, 2400);
    /** Five different shares, so that swapped columns are noticed. */
    private static final BuildingCheckFact FIVE_SHARES =
            new HeatingMix(Optional.of(new HeatingShares(35, 21, 4, 30, 10)));

    private static final BuildingCheckFact NO_SHARES = new HeatingMix(Optional.empty());
    private static final BuildingCheckFact GROUND_64 =
            new HeatPumpPotential(HeatPumpType.GROUND_SOURCE, OptionalInt.of(64));
    private static final BuildingCheckFact AIR_81 = new HeatPumpPotential(HeatPumpType.AIR_SOURCE, OptionalInt.of(81));

    /** Lower left corner of a 2 km square in Berlin (EPSG:25833). */
    private static final double MIN_X = 390000.0;

    private static final double MIN_Y = 5819000.0;
    private static final double SIDE = 2000.0;
    private static final String BERLIN_SQUARE = square(MIN_X, MIN_Y, SIDE);
    /** The middle of the east edge of the square. */
    private static final double EAST_EDGE_X = MIN_X + SIDE;

    private static final double EDGE_MIDDLE_Y = MIN_Y + SIDE / 2;

    /** Lower left corner of a 200 m square in Hamburg (EPSG:25832). */
    private static final double HAMBURG_MIN_X = 566000.0;

    private static final double HAMBURG_MIN_Y = 5934000.0;
    private static final String HAMBURG_SQUARE = square(HAMBURG_MIN_X, HAMBURG_MIN_Y, 200);

    private static final BoundaryTolerance TEN_METRES = new BoundaryTolerance(10.0);
    private static final BoundaryTolerance ZERO_METRES = new BoundaryTolerance(0.0);
    private static final double DISTANCE_TOLERANCE_METRES = 0.05;

    @Container
    private static final PostgreSQLContainer POSTGIS = PostgisContainers.newPostgisContainer();

    private static DataSource dataSource;
    private static JdbcClient jdbc;
    private static HeatSupplyAreaFixtures heatSupplyFixtures;
    private static BuildingCheckFixtures fixtures;

    private JdbcBuildingCheckCandidates candidates;

    @BeforeAll
    static void createSchema() {
        PostgisSchema.apply(POSTGIS);
        dataSource = new DriverManagerDataSource(POSTGIS.getJdbcUrl(), POSTGIS.getUsername(), POSTGIS.getPassword());
        jdbc = JdbcClient.create(dataSource);
        heatSupplyFixtures = new HeatSupplyAreaFixtures(dataSource);
        fixtures = new BuildingCheckFixtures(dataSource);
    }

    @BeforeEach
    void cleanTables() {
        heatSupplyFixtures.deleteAll();
        candidates = new JdbcBuildingCheckCandidates(jdbc);
    }

    // --- facts and their values ---

    static Stream<BuildingCheckFact> berlinFacts() {
        return Stream.of(
                DETACHED,
                new BuildingType(Optional.of(BuildingTypeCategory.UNKNOWN)),
                new BuildingType(Optional.empty()),
                BEFORE_1919,
                new BuildingAge(Optional.of(BuildingAgeClass.MIXED)),
                new BuildingAge(Optional.of(BuildingAgeClass.NO_RESIDENTIAL_BUILDINGS)),
                new BuildingAge(Optional.empty()));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("berlinFacts")
    void given_a_Berlin_fact_when_querying_inside_its_area_then_it_is_returned_with_its_source(BuildingCheckFact fact) {
        insertActiveBerlin(KEY_1, fact, BERLIN_SQUARE);

        List<FactCandidate> result = candidates.within(insideBerlinSquare(), City.BERLIN, TEN_METRES);

        assertThat(result).containsExactly(new FactCandidate(fact, KEY_1, true, 0.0, BERLIN_SOURCE));
    }

    static Stream<BuildingCheckFact> hamburgFacts() {
        return Stream.of(HeatPumpType.values())
                .flatMap(type -> Stream.of(OptionalInt.of(64), OptionalInt.of(0), OptionalInt.empty())
                        .map(share -> new HeatPumpPotential(type, share)));
    }

    /** A missing share is not 0: both are kept apart. */
    @ParameterizedTest(name = "{0}")
    @MethodSource("hamburgFacts")
    void given_a_Hamburg_fact_when_querying_inside_its_area_then_it_is_returned_with_its_source(
            BuildingCheckFact fact) {
        long versionId = fixtures.insertVersion(HAMBURG_SOURCE, HEAT_PUMP_POTENTIAL, "ACTIVE");
        insertHamburg(versionId, fact);

        List<FactCandidate> result = candidates.within(insideHamburgSquare(), City.HAMBURG, TEN_METRES);

        assertThat(result).containsExactly(new FactCandidate(fact, KEY_1, true, 0.0, HAMBURG_SOURCE));
    }

    @Test
    void given_both_Berlin_facts_with_the_same_key_when_querying_then_both_are_returned() {
        long versionId = fixtures.insertVersion(BERLIN_SOURCE, BUILDINGS, "ACTIVE");
        insertBerlin(versionId, KEY_1, DETACHED, BERLIN_SQUARE);
        insertBerlin(versionId, KEY_1, BEFORE_1919, BERLIN_SQUARE);

        List<FactCandidate> result = candidates.within(insideBerlinSquare(), City.BERLIN, TEN_METRES);

        assertThat(result).extracting(FactCandidate::fact).containsExactlyInAnyOrder(DETACHED, BEFORE_1919);
    }

    @Test
    void given_both_Hamburg_facts_with_the_same_key_when_querying_then_both_are_returned() {
        long versionId = fixtures.insertVersion(HAMBURG_SOURCE, HEAT_PUMP_POTENTIAL, "ACTIVE");
        insertHamburg(versionId, GROUND_64);
        insertHamburg(versionId, AIR_81);

        List<FactCandidate> result = candidates.within(insideHamburgSquare(), City.HAMBURG, TEN_METRES);

        assertThat(result).extracting(FactCandidate::fact).containsExactlyInAnyOrder(GROUND_64, AIR_81);
    }

    // --- geothermal permission, #113 ---

    static Stream<BuildingCheckFact> geothermalFacts() {
        return Stream.concat(
                        Stream.of(GeothermalPermissionType.values()).map(Optional::of),
                        Stream.of(Optional.<GeothermalPermissionType>empty()))
                .map(GeothermalPermission::new);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("geothermalFacts")
    void given_a_geothermal_permission_when_querying_inside_its_area_then_it_is_returned_with_its_source(
            BuildingCheckFact fact) {
        insertBerlin(insertGeothermalVersion(), KEY_1, fact, BERLIN_SQUARE);

        List<FactCandidate> result = candidates.within(insideBerlinSquare(), City.BERLIN, TEN_METRES);

        assertThat(result).containsExactly(new FactCandidate(fact, KEY_1, true, 0.0, BERLIN_GEOTHERMAL_SOURCE));
    }

    /** The two areas share the edge of the hole, as the areas of the source do. */
    @Test
    void given_an_area_in_the_hole_of_another_when_querying_near_the_edge_then_one_contains_and_one_is_near() {
        long versionId = insertGeothermalVersion();
        insertBerlin(versionId, KEY_1, NOT_PERMITTED, squareWithHole());
        insertBerlin(versionId, KEY_2, NO_FURTHER_MEASURES, square(MIN_X + 500, MIN_Y + 500, 1000));

        List<FactCandidate> result =
                candidates.within(berlinPoint(MIN_X + 505, EDGE_MIDDLE_Y), City.BERLIN, TEN_METRES);

        assertThat(result)
                .extracting(FactCandidate::areaKey, FactCandidate::fact, FactCandidate::containsLocation)
                .containsExactlyInAnyOrder(tuple(KEY_1, NOT_PERMITTED, false), tuple(KEY_2, NO_FURTHER_MEASURES, true));
        assertThat(result)
                .filteredOn(candidate -> !candidate.containsLocation())
                .allSatisfy(candidate ->
                        assertThat(candidate.distanceMetres()).isCloseTo(5.0, within(DISTANCE_TOLERANCE_METRES)));
    }

    @Test
    void given_a_permission_next_to_the_building_facts_when_querying_then_each_has_the_source_of_its_own_version() {
        insertActiveBerlin(KEY_1, DETACHED, BERLIN_SQUARE);
        insertBerlin(insertGeothermalVersion(), KEY_1, NOT_PERMITTED, BERLIN_SQUARE);

        List<FactCandidate> result = candidates.within(insideBerlinSquare(), City.BERLIN, TEN_METRES);

        assertThat(result)
                .containsExactlyInAnyOrder(
                        new FactCandidate(DETACHED, KEY_1, true, 0.0, BERLIN_SOURCE),
                        new FactCandidate(NOT_PERMITTED, KEY_1, true, 0.0, BERLIN_GEOTHERMAL_SOURCE));
    }

    static Stream<BuildingCheckFact> solarFacts() {
        Optional<URI> link = Optional.of(URI.create("https://solarrechner.berlin.de/solarrechner?g=52.5,%2013.6"));
        return Stream.of(
                new SolarPotential(
                        Optional.of(new SolarCapacity(40.0, Optional.of(252.5))),
                        Optional.of(true),
                        link,
                        Optional.empty()),
                new SolarPotential(
                        Optional.of(new SolarCapacity(0.0, Optional.of(6.0))),
                        Optional.of(false),
                        link,
                        Optional.empty()),
                new SolarPotential(Optional.empty(), Optional.of(false), link, Optional.empty()),
                new SolarPotential(Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty()));
    }

    /** #146: 0 modules, a missing capacity and a missing monument flag are kept apart. */
    @ParameterizedTest(name = "{0}")
    @MethodSource("solarFacts")
    void given_a_solar_potential_when_querying_inside_its_building_then_it_is_returned_with_its_source(
            BuildingCheckFact fact) {
        long versionId = fixtures.insertVersion(BERLIN_SOLAR_SOURCE, SOLAR_POTENTIAL, "ACTIVE");
        insertBerlin(versionId, KEY_1, fact, BERLIN_SQUARE);

        List<FactCandidate> result = candidates.within(insideBerlinSquare(), City.BERLIN, TEN_METRES);

        assertThat(result).containsExactly(new FactCandidate(fact, KEY_1, true, 0.0, BERLIN_SOLAR_SOURCE));
    }

    static Stream<BuildingCheckFact> hamburgSolarFacts() {
        Optional<URI> link = Optional.of(URI.create("https://hamburg.o.geoplex.de/solar/app?building=5001"));
        Optional<SolarCapacity> withoutArea = Optional.of(new SolarCapacity(12.5, Optional.empty()));
        return Stream.of(
                new SolarPotential(withoutArea, Optional.empty(), link, Optional.of(SolarNote.AREA_CONTRADICTS_POWER)),
                new SolarPotential(withoutArea, Optional.empty(), link, Optional.empty()),
                new SolarPotential(
                        Optional.of(new SolarCapacity(0.0, Optional.of(9.5))),
                        Optional.empty(),
                        Optional.empty(),
                        Optional.empty()));
    }

    /** #159 criteria 3 and 5: a missing area is not 0, and the note is read. */
    @ParameterizedTest(name = "{0}")
    @MethodSource("hamburgSolarFacts")
    void given_a_hamburg_solar_potential_when_querying_inside_its_building_then_it_is_returned_with_its_source(
            BuildingCheckFact fact) {
        insertHamburg(fixtures.insertVersion(HAMBURG_SOLAR_SOURCE, SOLAR_POTENTIAL, "ACTIVE"), fact);

        List<FactCandidate> result = candidates.within(insideHamburgSquare(), City.HAMBURG, TEN_METRES);

        assertThat(result).containsExactly(new FactCandidate(fact, KEY_1, true, 0.0, HAMBURG_SOLAR_SOURCE));
    }

    // --- roof sides of a solar potential (#192, US-308) ---

    static Stream<List<RoofSide>> roofSides() {
        RoofSide north = new RoofSide(4.0, 705.5, 35.25, Optional.of(0.0));
        RoofSide flat = new RoofSide(2.0, 900.0, 0.0, Optional.empty());
        List<RoofSide> twelveSides = IntStream.range(0, 12)
                .mapToObj(i -> new RoofSide(20.0 - i, 900.0, 30.0, Optional.of(i * 30.0)))
                .toList();
        return Stream.of(List.of(north), List.of(north, flat), twelveSides);
    }

    /** The fixtures store the last side first, so the order comes from the position. */
    @ParameterizedTest
    @MethodSource("roofSides")
    void given_a_building_with_roof_sides_when_querying_inside_it_then_it_is_one_candidate_with_all_sides_in_order(
            List<RoofSide> sides) {
        BuildingCheckFact fact = solarPotentialWith(sides);
        insertHamburg(fixtures.insertVersion(HAMBURG_SOLAR_SOURCE, SOLAR_POTENTIAL, "ACTIVE"), fact);

        List<FactCandidate> result = candidates.within(insideHamburgSquare(), City.HAMBURG, TEN_METRES);

        assertThat(result).containsExactly(new FactCandidate(fact, KEY_1, true, 0.0, HAMBURG_SOLAR_SOURCE));
    }

    @Test
    void given_two_buildings_at_the_location_when_querying_then_each_has_its_own_roof_sides() {
        BuildingCheckFact first = solarPotentialWith(List.of(
                new RoofSide(6.0, 950.0, 35.0, Optional.of(180.0)), new RoofSide(2.0, 900.0, 0.0, Optional.empty())));
        BuildingCheckFact second = solarPotentialWith(List.of(new RoofSide(4.0, 705.0, 35.0, Optional.of(0.0))));
        BuildingCheckFact third = solarPotentialWith(List.of());
        long versionId = fixtures.insertVersion(HAMBURG_SOLAR_SOURCE, SOLAR_POTENTIAL, "ACTIVE");
        fixtures.insertArea(versionId, City.HAMBURG, KEY_1, first, HAMBURG_SQUARE, HAMBURG_SRID);
        fixtures.insertArea(versionId, City.HAMBURG, KEY_2, second, HAMBURG_SQUARE, HAMBURG_SRID);
        fixtures.insertArea(versionId, City.HAMBURG, KEY_3, third, HAMBURG_SQUARE, HAMBURG_SRID);

        List<FactCandidate> result = candidates.within(insideHamburgSquare(), City.HAMBURG, TEN_METRES);

        assertThat(result)
                .containsExactlyInAnyOrder(
                        new FactCandidate(first, KEY_1, true, 0.0, HAMBURG_SOLAR_SOURCE),
                        new FactCandidate(second, KEY_2, true, 0.0, HAMBURG_SOLAR_SOURCE),
                        new FactCandidate(third, KEY_3, true, 0.0, HAMBURG_SOLAR_SOURCE));
    }

    private static BuildingCheckFact solarPotentialWith(List<RoofSide> sides) {
        return new SolarPotential(
                Optional.of(new SolarCapacity(12.5, Optional.of(80.0))),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                sides);
    }

    // --- ground-source yield, #144 ---

    /** Every class and none; the last one has another depth and other hours, so both are read from the row. */
    static Stream<BuildingCheckFact> yieldFacts() {
        return Stream.concat(
                Stream.of(GroundSourceYieldClass.values())
                        .map(yieldClass -> new GroundSourceYield(Optional.of(yieldClass), 100, 2400)),
                Stream.of(
                        NO_YIELD_CLASS,
                        new GroundSourceYield(Optional.of(GroundSourceYieldClass.FROM_40_TO_45), 40, 1800)));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("yieldFacts")
    void given_a_yield_when_querying_inside_its_area_then_it_is_returned_with_its_source(BuildingCheckFact fact) {
        insertBerlin(insertYieldVersion(), KEY_1, fact, BERLIN_SQUARE);

        List<FactCandidate> result = candidates.within(insideBerlinSquare(), City.BERLIN, TEN_METRES);

        assertThat(result).containsExactly(new FactCandidate(fact, KEY_1, true, 0.0, BERLIN_YIELD_SOURCE));
    }

    @ParameterizedTest(name = "{0} m outside: {1} candidates")
    @CsvSource({"9.5, 1", "10.5, 0"})
    void given_a_yield_area_nearby_when_querying_outside_then_it_is_returned_only_within_ten_metres(
            double distanceMetres, int expectedCandidates) {
        insertBerlin(insertYieldVersion(), KEY_1, FROM_30_TO_35, BERLIN_SQUARE);

        List<FactCandidate> result =
                candidates.within(berlinPoint(EAST_EDGE_X + distanceMetres, EDGE_MIDDLE_Y), City.BERLIN, TEN_METRES);

        assertThat(result).hasSize(expectedCandidates).allSatisfy(candidate -> {
            assertThat(candidate.fact()).isEqualTo(FROM_30_TO_35);
            assertThat(candidate.containsLocation()).isFalse();
            assertThat(candidate.distanceMetres()).isCloseTo(distanceMetres, within(DISTANCE_TOLERANCE_METRES));
        });
    }

    /** The containing area stays without a class; the one of the neighbour belongs only to the neighbour. */
    @Test
    void
            given_an_area_without_a_class_when_querying_near_a_neighbour_then_it_does_not_get_the_class_of_the_neighbour() {
        long versionId = insertYieldVersion();
        insertBerlin(versionId, KEY_1, FROM_30_TO_35, squareWithHole());
        insertBerlin(versionId, KEY_2, NO_YIELD_CLASS, square(MIN_X + 500, MIN_Y + 500, 1000));

        List<FactCandidate> result =
                candidates.within(berlinPoint(MIN_X + 505, EDGE_MIDDLE_Y), City.BERLIN, TEN_METRES);

        assertThat(result)
                .extracting(FactCandidate::areaKey, FactCandidate::fact, FactCandidate::containsLocation)
                .containsExactlyInAnyOrder(tuple(KEY_1, FROM_30_TO_35, false), tuple(KEY_2, NO_YIELD_CLASS, true));
    }

    @Test
    void given_a_yield_next_to_a_permission_when_querying_then_each_has_the_source_of_its_own_version() {
        insertBerlin(insertGeothermalVersion(), KEY_1, NOT_PERMITTED, BERLIN_SQUARE);
        insertBerlin(insertYieldVersion(), KEY_1, FROM_30_TO_35, BERLIN_SQUARE);

        List<FactCandidate> result = candidates.within(insideBerlinSquare(), City.BERLIN, TEN_METRES);

        assertThat(result)
                .containsExactlyInAnyOrder(
                        new FactCandidate(NOT_PERMITTED, KEY_1, true, 0.0, BERLIN_GEOTHERMAL_SOURCE),
                        new FactCandidate(FROM_30_TO_35, KEY_1, true, 0.0, BERLIN_YIELD_SOURCE));
    }

    // --- heating mix, #110 ---

    /** No information and 100 percent unknown are kept apart. */
    static Stream<BuildingCheckFact> heatingMixFacts() {
        return Stream.of(FIVE_SHARES, new HeatingMix(Optional.of(new HeatingShares(0, 0, 0, 0, 100))), NO_SHARES);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("heatingMixFacts")
    void given_a_heating_mix_when_querying_inside_its_area_then_it_is_returned_with_its_source(BuildingCheckFact fact) {
        insertHamburg(insertHeatingMixVersion(), fact);

        List<FactCandidate> result = candidates.within(insideHamburgSquare(), City.HAMBURG, TEN_METRES);

        assertThat(result).containsExactly(new FactCandidate(fact, KEY_1, true, 0.0, HAMBURG_HEATING_MIX_SOURCE));
    }

    @ParameterizedTest(name = "{0} m outside: {1} candidates")
    @CsvSource({"9.5, 1", "10.5, 0"})
    void given_a_heating_mix_area_nearby_when_querying_outside_then_it_is_returned_only_within_ten_metres(
            double distanceMetres, int expectedCandidates) {
        insertHamburg(insertHeatingMixVersion(), FIVE_SHARES);

        List<FactCandidate> result = candidates.within(
                location(HAMBURG_MIN_X + 200 + distanceMetres, HAMBURG_MIN_Y + 100, HAMBURG_SRID),
                City.HAMBURG,
                TEN_METRES);

        assertThat(result).hasSize(expectedCandidates).allSatisfy(candidate -> {
            assertThat(candidate.fact()).isEqualTo(FIVE_SHARES);
            assertThat(candidate.containsLocation()).isFalse();
            assertThat(candidate.distanceMetres()).isCloseTo(distanceMetres, within(DISTANCE_TOLERANCE_METRES));
        });
    }

    /** The containing area stays without shares; those of the neighbour belong only to the neighbour. */
    @Test
    void given_an_area_without_shares_when_querying_near_a_neighbour_then_it_does_not_get_those_of_the_neighbour() {
        long versionId = insertHeatingMixVersion();
        insertHamburg(versionId, NO_SHARES);
        String neighbour = square(HAMBURG_MIN_X + 200, HAMBURG_MIN_Y, 200);
        fixtures.insertArea(versionId, City.HAMBURG, KEY_2, FIVE_SHARES, neighbour, HAMBURG_SRID);

        List<FactCandidate> result = candidates.within(
                location(HAMBURG_MIN_X + 195, HAMBURG_MIN_Y + 100, HAMBURG_SRID), City.HAMBURG, TEN_METRES);

        assertThat(result)
                .extracting(FactCandidate::areaKey, FactCandidate::fact, FactCandidate::containsLocation)
                .containsExactlyInAnyOrder(tuple(KEY_1, NO_SHARES, true), tuple(KEY_2, FIVE_SHARES, false));
    }

    @Test
    void given_a_heating_mix_next_to_a_heat_pump_potential_when_querying_then_each_has_its_own_source() {
        insertHamburg(fixtures.insertVersion(HAMBURG_SOURCE, HEAT_PUMP_POTENTIAL, "ACTIVE"), GROUND_64);
        insertHamburg(insertHeatingMixVersion(), FIVE_SHARES);

        List<FactCandidate> result = candidates.within(insideHamburgSquare(), City.HAMBURG, TEN_METRES);

        assertThat(result)
                .containsExactlyInAnyOrder(
                        new FactCandidate(GROUND_64, KEY_1, true, 0.0, HAMBURG_SOURCE),
                        new FactCandidate(FIVE_SHARES, KEY_1, true, 0.0, HAMBURG_HEATING_MIX_SOURCE));
    }

    // --- metadata of the data version ---

    /** Attribution present and absent are checked with every fact above; here both for the same source. */
    @ParameterizedTest(name = "[{0}]")
    @ValueSource(strings = {"", "Attribution of the source"})
    void given_a_version_with_or_without_attribution_when_querying_then_it_is_returned_as_stored(String text) {
        Optional<String> attribution = Optional.of(text).filter(value -> !value.isEmpty());
        FactSource source = new FactSource(
                BERLIN_SOURCE.sourceId(), HAMBURG_SOURCE.license(), attribution, BERLIN_SOURCE.dataDate());
        insertBerlin(fixtures.insertVersion(source, BUILDINGS, "ACTIVE"), KEY_1, DETACHED, BERLIN_SQUARE);

        List<FactCandidate> result = candidates.within(insideBerlinSquare(), City.BERLIN, TEN_METRES);

        assertThat(result).extracting(FactCandidate::source).containsExactly(source);
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(DataDateKind.class)
    void given_a_kind_of_data_date_when_querying_then_date_and_kind_are_returned(DataDateKind kind) {
        DataDate dataDate = new DataDate(LocalDate.of(2025, 2, 28), kind);
        FactSource source =
                new FactSource(BERLIN_SOURCE.sourceId(), BERLIN_SOURCE.license(), Optional.empty(), dataDate);
        insertBerlin(fixtures.insertVersion(source, BUILDINGS, "ACTIVE"), KEY_1, DETACHED, BERLIN_SQUARE);

        List<FactCandidate> result = candidates.within(insideBerlinSquare(), City.BERLIN, TEN_METRES);

        assertThat(result)
                .extracting(candidate -> candidate.source().dataDate())
                .containsExactly(dataDate);
    }

    // --- location and tolerance ---

    /** The edge is a meridian in EPSG:4326, so the location lies exactly on it without rounding. */
    @ParameterizedTest(name = "tolerance {0} m")
    @ValueSource(doubles = {0.0, 10.0})
    void given_a_location_exactly_on_the_boundary_when_querying_then_the_area_contains_it(double tolerance) {
        long versionId = fixtures.insertVersion(BERLIN_SOURCE, BUILDINGS, "ACTIVE");
        fixtures.insertArea(versionId, City.BERLIN, KEY_1, DETACHED, rectangle(13.39, 52.50, 13.40, 52.51), WGS84_SRID);

        List<FactCandidate> result =
                candidates.within(location(13.40, 52.505, WGS84_SRID), City.BERLIN, new BoundaryTolerance(tolerance));

        assertThat(result)
                .extracting(FactCandidate::containsLocation, FactCandidate::distanceMetres)
                .containsExactly(tuple(true, 0.0));
    }

    @Test
    void given_a_location_9_metres_outside_when_querying_with_10_metres_then_the_area_is_9_metres_away() {
        insertActiveBerlin(KEY_1, DETACHED, BERLIN_SQUARE);

        List<FactCandidate> result =
                candidates.within(berlinPoint(EAST_EDGE_X + 9, EDGE_MIDDLE_Y), City.BERLIN, TEN_METRES);

        assertThat(result).singleElement().satisfies(candidate -> {
            assertThat(candidate.areaKey()).isEqualTo(KEY_1);
            assertThat(candidate.containsLocation()).isFalse();
            assertThat(candidate.distanceMetres()).isCloseTo(9.0, within(DISTANCE_TOLERANCE_METRES));
        });
    }

    @Test
    void given_a_location_11_metres_outside_when_querying_with_10_metres_then_nothing_is_returned() {
        insertActiveBerlin(KEY_1, DETACHED, BERLIN_SQUARE);

        List<FactCandidate> result =
                candidates.within(berlinPoint(EAST_EDGE_X + 11, EDGE_MIDDLE_Y), City.BERLIN, TEN_METRES);

        assertThat(result).isEmpty();
    }

    @Test
    void given_a_tolerance_of_zero_when_querying_one_metre_outside_then_nothing_is_returned() {
        insertActiveBerlin(KEY_1, DETACHED, BERLIN_SQUARE);

        List<FactCandidate> result =
                candidates.within(berlinPoint(EAST_EDGE_X + 1, EDGE_MIDDLE_Y), City.BERLIN, ZERO_METRES);

        assertThat(result).isEmpty();
    }

    /** The hole is the square from 500 m to 1500 m; its middle is 500 m away from the area. */
    @Test
    void given_an_area_with_a_hole_when_querying_in_the_hole_then_the_area_does_not_contain_the_location() {
        insertActiveBerlin(KEY_1, DETACHED, squareWithHole());

        List<FactCandidate> inTheMiddle = candidates.within(insideBerlinSquare(), City.BERLIN, TEN_METRES);
        List<FactCandidate> nearTheEdge =
                candidates.within(berlinPoint(MIN_X + 505, EDGE_MIDDLE_Y), City.BERLIN, TEN_METRES);

        assertThat(inTheMiddle).isEmpty();
        assertThat(nearTheEdge).singleElement().satisfies(candidate -> {
            assertThat(candidate.containsLocation()).isFalse();
            assertThat(candidate.distanceMetres()).isCloseTo(5.0, within(DISTANCE_TOLERANCE_METRES));
        });
    }

    @Test
    void given_overlapping_areas_of_one_kind_when_querying_in_the_overlap_then_both_contain_the_location() {
        long versionId = fixtures.insertVersion(BERLIN_SOURCE, BUILDINGS, "ACTIVE");
        insertBerlin(versionId, KEY_2, DETACHED, BERLIN_SQUARE);
        insertBerlin(versionId, KEY_1, APARTMENTS, square(MIN_X + 500, MIN_Y + 500, SIDE));

        List<FactCandidate> result = candidates.within(insideBerlinSquare(), City.BERLIN, TEN_METRES);

        assertThat(result)
                .extracting(FactCandidate::areaKey, FactCandidate::fact, FactCandidate::containsLocation)
                .containsExactlyInAnyOrder(tuple(KEY_1, APARTMENTS, true), tuple(KEY_2, DETACHED, true));
    }

    // --- data versions ---

    @Test
    void given_versions_that_are_importing_superseded_failed_and_active_when_querying_then_only_active_counts() {
        insertBerlin(fixtures.insertVersion(BERLIN_SOURCE, BUILDINGS, "IMPORTING"), KEY_1, DETACHED, BERLIN_SQUARE);
        insertBerlin(fixtures.insertVersion(BERLIN_SOURCE, BUILDINGS, "SUPERSEDED"), KEY_2, DETACHED, BERLIN_SQUARE);
        insertBerlin(fixtures.insertVersion(BERLIN_SOURCE, BUILDINGS, "FAILED"), KEY_3, DETACHED, BERLIN_SQUARE);
        insertBerlin(fixtures.insertVersion(BERLIN_SOURCE, BUILDINGS, "ACTIVE"), KEY_4, DETACHED, BERLIN_SQUARE);

        List<FactCandidate> result = candidates.within(insideBerlinSquare(), City.BERLIN, TEN_METRES);

        assertThat(result).extracting(FactCandidate::areaKey).containsExactly(KEY_4);
    }

    /** The heat supply version has the same source ID, but another data set with an own active version (#119). */
    @Test
    void given_an_active_heat_supply_version_of_the_same_source_when_querying_then_it_has_no_influence() {
        heatSupplyFixtures.insertVersion(BERLIN_SOURCE.sourceId(), "ACTIVE");
        long buildingsVersion = fixtures.insertVersion(BERLIN_SOURCE, BUILDINGS, "ACTIVE");
        insertBerlin(buildingsVersion, KEY_1, DETACHED, BERLIN_SQUARE);

        assertThat(candidates.within(insideBerlinSquare(), City.BERLIN, TEN_METRES))
                .containsExactly(new FactCandidate(DETACHED, KEY_1, true, 0.0, BERLIN_SOURCE));

        heatSupplyFixtures.setStatus(buildingsVersion, "SUPERSEDED");

        assertThat(candidates.within(insideBerlinSquare(), City.BERLIN, TEN_METRES))
                .isEmpty();
    }

    // --- city ---

    @Test
    void given_areas_of_both_cities_at_the_same_place_when_querying_then_only_those_of_the_city_are_returned() {
        insertActiveBerlin(KEY_1, DETACHED, BERLIN_SQUARE);
        long hamburgVersion = fixtures.insertVersion(HAMBURG_SOURCE, HEAT_PUMP_POTENTIAL, "ACTIVE");
        fixtures.insertArea(hamburgVersion, City.HAMBURG, KEY_2, GROUND_64, BERLIN_SQUARE, BERLIN_SRID);

        assertThat(candidates.within(insideBerlinSquare(), City.BERLIN, TEN_METRES))
                .extracting(FactCandidate::areaKey)
                .containsExactly(KEY_1);
        assertThat(candidates.within(insideBerlinSquare(), City.HAMBURG, TEN_METRES))
                .extracting(FactCandidate::areaKey)
                .containsExactly(KEY_2);
    }

    // --- indexes ---

    /**
     * The query uses both spatial indexes (decision 9). Sequential scans are disabled for new sessions of the test
     * database, so the planner must use an index if the query allows one; the usage counters of the indexes prove it.
     */
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"building_check_area_geom_idx", "building_check_area_geog_idx"})
    void given_sequential_scans_disabled_when_querying_then_the_spatial_index_is_used(String index)
            throws InterruptedException {
        assertThat(indexExists(index)).as("index %s exists", index).isTrue();
        insertActiveBerlin(KEY_1, DETACHED, BERLIN_SQUARE);
        insertHamburg(fixtures.insertVersion(HAMBURG_SOURCE, HEAT_PUMP_POTENTIAL, "ACTIVE"), GROUND_64);
        LookupLocation nearEdge = berlinPoint(EAST_EDGE_X + 3, EDGE_MIDDLE_Y);
        long scansBefore = indexScans(index);

        jdbc.sql("ALTER DATABASE " + POSTGIS.getDatabaseName() + " SET enable_seqscan = off")
                .update();
        try {
            assertThat(candidates.within(nearEdge, City.BERLIN, TEN_METRES)).hasSize(1);
        } finally {
            jdbc.sql("ALTER DATABASE " + POSTGIS.getDatabaseName() + " RESET enable_seqscan")
                    .update();
        }

        assertThat(awaitIndexScansAbove(index, scansBefore))
                .as("scans of %s", index)
                .isGreaterThan(scansBefore);
    }

    // --- helpers ---

    private long insertGeothermalVersion() {
        return fixtures.insertVersion(BERLIN_GEOTHERMAL_SOURCE, GEOTHERMAL_PERMISSION, "ACTIVE");
    }

    private long insertYieldVersion() {
        return fixtures.insertVersion(BERLIN_YIELD_SOURCE, GROUND_SOURCE_YIELD, "ACTIVE");
    }

    private long insertHeatingMixVersion() {
        return fixtures.insertVersion(HAMBURG_HEATING_MIX_SOURCE, HEATING_MIX, "ACTIVE");
    }

    private void insertActiveBerlin(String areaKey, BuildingCheckFact fact, String wkt) {
        insertBerlin(fixtures.insertVersion(BERLIN_SOURCE, BUILDINGS, "ACTIVE"), areaKey, fact, wkt);
    }

    private void insertBerlin(long versionId, String areaKey, BuildingCheckFact fact, String wkt) {
        fixtures.insertArea(versionId, City.BERLIN, areaKey, fact, wkt, BERLIN_SRID);
    }

    private void insertHamburg(long versionId, BuildingCheckFact fact) {
        fixtures.insertArea(versionId, City.HAMBURG, KEY_1, fact, HAMBURG_SQUARE, HAMBURG_SRID);
    }

    private static String squareWithHole() {
        String outerRing = BERLIN_SQUARE.substring("POLYGON(".length(), BERLIN_SQUARE.length() - 1);
        String hole = square(MIN_X + 500, MIN_Y + 500, 1000);
        return "POLYGON(" + outerRing + ", " + hole.substring("POLYGON(".length());
    }

    private LookupLocation insideBerlinSquare() {
        return berlinPoint(MIN_X + 1000, MIN_Y + 1000);
    }

    private LookupLocation insideHamburgSquare() {
        return location(HAMBURG_MIN_X + 100, HAMBURG_MIN_Y + 100, HAMBURG_SRID);
    }

    private LookupLocation berlinPoint(double easting, double northing) {
        return location(easting, northing, BERLIN_SRID);
    }

    private LookupLocation location(double x, double y, int srid) {
        return new LookupLocation(heatSupplyFixtures.pointWkb(x, y, srid));
    }

    private boolean indexExists(String indexName) {
        return jdbc.sql("SELECT count(*) FROM pg_indexes WHERE schemaname = current_schema() AND indexname = ?")
                        .param(indexName)
                        .query(Integer.class)
                        .single()
                > 0;
    }

    private long indexScans(String indexName) {
        return jdbc.sql("SELECT coalesce(sum(idx_scan), 0) FROM pg_stat_user_indexes WHERE indexrelname = ?")
                .param(indexName)
                .query(Long.class)
                .single();
    }

    /** Index statistics are flushed asynchronously when a session ends, so the counter is polled for 10 s. */
    private long awaitIndexScansAbove(String indexName, long previous) throws InterruptedException {
        long scans = indexScans(indexName);
        for (int attempt = 0; attempt < 100 && scans <= previous; attempt++) {
            Thread.sleep(100);
            scans = indexScans(indexName);
        }
        return scans;
    }
}
