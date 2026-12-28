package de.myheatplan.adapters.search.postgis;

import static de.myheatplan.adapters.search.postgis.HeatSupplyAreaFixtures.BERLIN_SRID;
import static de.myheatplan.adapters.search.postgis.HeatSupplyAreaFixtures.HAMBURG_SRID;
import static de.myheatplan.adapters.search.postgis.HeatSupplyAreaFixtures.WGS84_SRID;
import static de.myheatplan.adapters.search.postgis.HeatSupplyAreaFixtures.rectangle;
import static de.myheatplan.adapters.search.postgis.HeatSupplyAreaFixtures.square;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.assertj.core.api.Assertions.within;

import de.myheatplan.adapters.shared.postgis.PostgisContainers;
import de.myheatplan.adapters.shared.postgis.PostgisSchema;
import de.myheatplan.domain.search.AreaCandidate;
import de.myheatplan.domain.shared.heatsupply.City;
import de.myheatplan.domain.shared.heatsupply.ExpectedPeriod;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyArea;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyCategory;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyQualifier;
import de.myheatplan.domain.shared.heatsupply.NetworkKind;
import de.myheatplan.domain.shared.heatsupply.SourceReference;
import de.myheatplan.domain.shared.heatsupply.StatementKind;
import de.myheatplan.domain.shared.heatsupply.SupplyStatement;
import de.myheatplan.usecases.shared.BoundaryTolerance;
import de.myheatplan.usecases.shared.LookupLocation;
import java.time.Year;
import java.util.List;
import java.util.Optional;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * PostGIS integration test of the candidate query of the lookup (#72, Q-005, ADR-0005): all areas of active data
 * versions that contain the location or lie within the tolerance, with their full outlook. "Contains" is planar in
 * EPSG:4326, distances are metres on the spheroid (geography). Areas and locations are built in the source CRS and
 * transformed as in the import, through {@link HeatSupplyAreaFixtures}; the schema is applied without Liquibase.
 */
@Testcontainers
class JdbcHeatSupplyAreaCandidatesTest {

    private static final String BERLIN = "DS-BER-01";
    private static final String HAMBURG = "DS-HH-04";
    private static final String KEY_1 = "0011000011000001";
    private static final String KEY_2 = "0011000011000002";
    private static final String KEY_3 = "0011000011000003";
    private static final String KEY_4 = "0011000011000004";

    /** Lower left corner of a 2 km square in Berlin (EPSG:25833). */
    private static final double MIN_X = 390000.0;

    private static final double MIN_Y = 5819000.0;
    private static final double SIDE = 2000.0;
    /** The middle of the east edge of the square. */
    private static final double EAST_EDGE_X = MIN_X + SIDE;

    private static final double EDGE_MIDDLE_Y = MIN_Y + SIDE / 2;

    private static final BoundaryTolerance TEN_METRES = new BoundaryTolerance(10.0);
    private static final BoundaryTolerance ZERO_METRES = new BoundaryTolerance(0.0);
    private static final double DISTANCE_TOLERANCE_METRES = 0.05;

    private static final String GEOGRAPHY_INDEX = "heat_supply_area_geog_idx";

    @Container
    private static final PostgreSQLContainer POSTGIS = PostgisContainers.newPostgisContainer();

    private static DataSource dataSource;
    private static JdbcClient jdbc;
    private static HeatSupplyAreaFixtures fixtures;

    private JdbcHeatSupplyAreaCandidates candidates;

    @BeforeAll
    static void createSchema() {
        PostgisSchema.apply(POSTGIS);
        dataSource = new DriverManagerDataSource(POSTGIS.getJdbcUrl(), POSTGIS.getUsername(), POSTGIS.getPassword());
        jdbc = JdbcClient.create(dataSource);
        fixtures = new HeatSupplyAreaFixtures(dataSource);
    }

    @BeforeEach
    void cleanTables() {
        fixtures.deleteAll();
        candidates = new JdbcHeatSupplyAreaCandidates(JdbcClient.create(dataSource));
    }

    @Test
    void given_a_location_inside_an_area_when_querying_then_the_area_contains_it_at_distance_zero() {
        HeatSupplyArea area = berlin(KEY_1, HeatSupplyCategory.DECENTRALISED);
        insertActive(BERLIN, area, square(MIN_X, MIN_Y, SIDE), BERLIN_SRID);

        List<AreaCandidate> result = candidates.within(berlinPoint(MIN_X + 1000, MIN_Y + 1000), TEN_METRES);

        assertThat(result).containsExactly(new AreaCandidate(area, true, 0.0));
    }

    /** ADR-0005 near-edge test: one metre outside the middle of a 2 km edge after the CRS transformation. */
    @Test
    void given_a_location_one_metre_outside_the_middle_of_a_long_edge_when_querying_then_it_is_one_metre_away() {
        insertActive(BERLIN, berlin(KEY_1, HeatSupplyCategory.DECENTRALISED), square(MIN_X, MIN_Y, SIDE), BERLIN_SRID);

        List<AreaCandidate> result = candidates.within(berlinPoint(EAST_EDGE_X + 1, EDGE_MIDDLE_Y), TEN_METRES);

        assertThat(result).singleElement().satisfies(candidate -> {
            assertThat(candidate.containsLocation()).isFalse();
            assertThat(candidate.distanceMetres()).isCloseTo(1.0, within(DISTANCE_TOLERANCE_METRES));
        });
    }

    /** ADR-0005 near-edge test: one metre inside the middle of a 2 km edge after the CRS transformation. */
    @Test
    void given_a_location_one_metre_inside_the_middle_of_a_long_edge_when_querying_then_the_area_contains_it() {
        insertActive(BERLIN, berlin(KEY_1, HeatSupplyCategory.DECENTRALISED), square(MIN_X, MIN_Y, SIDE), BERLIN_SRID);

        List<AreaCandidate> result = candidates.within(berlinPoint(EAST_EDGE_X - 1, EDGE_MIDDLE_Y), TEN_METRES);

        assertThat(result)
                .extracting(AreaCandidate::containsLocation, AreaCandidate::distanceMetres)
                .containsExactly(tuple(true, 0.0));
    }

    /**
     * The shared edge is a meridian in EPSG:4326 here, so the location lies exactly on it; a point on a transformed
     * edge would be off by floating-point rounding.
     */
    @Test
    void given_a_location_exactly_on_a_shared_edge_when_querying_then_both_areas_contain_it() {
        insertActive(
                BERLIN,
                List.of(
                        new Placed(
                                berlin(KEY_1, HeatSupplyCategory.DECENTRALISED),
                                rectangle(13.39, 52.50, 13.40, 52.51),
                                WGS84_SRID),
                        new Placed(
                                berlin(KEY_2, HeatSupplyCategory.HEAT_NETWORK_PLANNED),
                                rectangle(13.40, 52.50, 13.41, 52.51),
                                WGS84_SRID)));

        List<AreaCandidate> result = candidates.within(location(13.40, 52.505, WGS84_SRID), TEN_METRES);

        assertThat(result)
                .extracting(candidate -> candidate.area().sourceRef().areaKey(), AreaCandidate::containsLocation)
                .containsExactlyInAnyOrder(tuple(KEY_1, true), tuple(KEY_2, true));
    }

    @Test
    void given_a_location_on_a_shared_vertex_when_querying_then_both_areas_contain_it() {
        insertActive(
                BERLIN,
                List.of(
                        new Placed(
                                berlin(KEY_1, HeatSupplyCategory.DECENTRALISED),
                                square(MIN_X, MIN_Y, SIDE),
                                BERLIN_SRID),
                        new Placed(
                                berlin(KEY_2, HeatSupplyCategory.HEAT_NETWORK_PLANNED),
                                square(EAST_EDGE_X, MIN_Y, SIDE),
                                BERLIN_SRID)));

        List<AreaCandidate> result = candidates.within(berlinPoint(EAST_EDGE_X, MIN_Y + SIDE), TEN_METRES);

        assertThat(result)
                .extracting(candidate -> candidate.area().sourceRef().areaKey(), AreaCandidate::containsLocation)
                .containsExactlyInAnyOrder(tuple(KEY_1, true), tuple(KEY_2, true));
    }

    /** The tolerance is in metres, not degrees: 20 m is outside 10 m, 5 m is inside. */
    @Test
    void given_areas_5_and_20_metres_away_when_querying_with_10_metres_then_only_the_nearer_one_is_returned() {
        double x = MIN_X + 1000;
        double y = MIN_Y + 1000;
        insertActive(
                BERLIN,
                List.of(
                        new Placed(
                                berlin(KEY_1, HeatSupplyCategory.DECENTRALISED),
                                rectangle(x + 5, y - 50, x + 105, y + 50),
                                BERLIN_SRID),
                        new Placed(
                                berlin(KEY_2, HeatSupplyCategory.HEAT_NETWORK_PLANNED),
                                rectangle(x - 120, y - 50, x - 20, y + 50),
                                BERLIN_SRID)));

        List<AreaCandidate> result = candidates.within(berlinPoint(x, y), TEN_METRES);

        assertThat(result).singleElement().satisfies(candidate -> {
            assertThat(candidate.area().sourceRef().areaKey()).isEqualTo(KEY_1);
            assertThat(candidate.containsLocation()).isFalse();
            assertThat(candidate.distanceMetres()).isCloseTo(5.0, within(DISTANCE_TOLERANCE_METRES));
        });
    }

    @Test
    void given_a_tolerance_of_zero_when_querying_one_metre_outside_an_area_then_nothing_is_returned() {
        insertActive(BERLIN, berlin(KEY_1, HeatSupplyCategory.DECENTRALISED), square(MIN_X, MIN_Y, SIDE), BERLIN_SRID);

        List<AreaCandidate> result = candidates.within(berlinPoint(EAST_EDGE_X + 1, EDGE_MIDDLE_Y), ZERO_METRES);

        assertThat(result).isEmpty();
    }

    @Test
    void given_a_tolerance_of_zero_when_querying_exactly_on_the_edge_then_the_area_is_returned() {
        insertActive(
                BERLIN,
                berlin(KEY_1, HeatSupplyCategory.DECENTRALISED),
                rectangle(13.39, 52.50, 13.40, 52.51),
                WGS84_SRID);

        List<AreaCandidate> result = candidates.within(location(13.40, 52.505, WGS84_SRID), ZERO_METRES);

        assertThat(result)
                .extracting(AreaCandidate::containsLocation, AreaCandidate::distanceMetres)
                .containsExactly(tuple(true, 0.0));
    }

    @Test
    void given_two_areas_with_identical_geometries_when_querying_then_both_are_returned_with_equal_distance() {
        String geometry = square(MIN_X, MIN_Y, SIDE);
        insertActive(
                BERLIN,
                List.of(
                        new Placed(berlin(KEY_2, HeatSupplyCategory.DECENTRALISED), geometry, BERLIN_SRID),
                        new Placed(berlin(KEY_1, HeatSupplyCategory.DECENTRALISED), geometry, BERLIN_SRID)));

        List<AreaCandidate> result = candidates.within(berlinPoint(EAST_EDGE_X + 3, EDGE_MIDDLE_Y), TEN_METRES);

        assertThat(result)
                .extracting(candidate -> candidate.area().sourceRef().areaKey())
                .containsExactlyInAnyOrder(KEY_1, KEY_2);
        assertThat(result.get(0).distanceMetres())
                .isCloseTo(3.0, within(DISTANCE_TOLERANCE_METRES))
                .isEqualTo(result.get(1).distanceMetres());
    }

    @Test
    void given_a_Hamburg_area_built_in_epsg_25832_when_querying_inside_then_its_2040_target_is_returned() {
        HeatSupplyArea area = new HeatSupplyArea(
                City.HAMBURG,
                new SourceReference(HAMBURG, "4711"),
                List.of(new SupplyStatement(
                        StatementKind.TARGET,
                        Year.of(2040),
                        HeatSupplyCategory.HEAT_NETWORK_PLANNED,
                        Optional.empty(),
                        Optional.of(new ExpectedPeriod(Optional.of(Year.of(2030)), Optional.empty())),
                        Optional.of(NetworkKind.NEW_HEAT_NETWORK))));
        insertActive(HAMBURG, area, square(566000, 5934000, 200), HAMBURG_SRID);

        List<AreaCandidate> result = candidates.within(location(566100, 5934100, HAMBURG_SRID), TEN_METRES);

        assertThat(result).containsExactly(new AreaCandidate(area, true, 0.0));
    }

    @Test
    void given_versions_that_are_importing_superseded_failed_and_active_when_querying_then_only_active_counts() {
        String geometry = square(MIN_X, MIN_Y, SIDE);
        insert(BERLIN, "IMPORTING", berlin(KEY_1, HeatSupplyCategory.DECENTRALISED), geometry);
        insert(BERLIN, "SUPERSEDED", berlin(KEY_2, HeatSupplyCategory.DECENTRALISED), geometry);
        insert(BERLIN, "FAILED", berlin(KEY_3, HeatSupplyCategory.DECENTRALISED), geometry);
        insert(BERLIN, "ACTIVE", berlin(KEY_4, HeatSupplyCategory.DECENTRALISED), geometry);

        List<AreaCandidate> result = candidates.within(berlinPoint(MIN_X + 1000, MIN_Y + 1000), TEN_METRES);

        assertThat(result)
                .extracting(candidate -> candidate.area().sourceRef().areaKey())
                .containsExactly(KEY_4);
    }

    @Test
    void given_a_version_switch_when_querying_again_then_the_category_of_the_new_active_version_is_returned() {
        String geometry = square(MIN_X, MIN_Y, SIDE);
        LookupLocation inside = berlinPoint(MIN_X + 1000, MIN_Y + 1000);
        long oldVersion = insert(BERLIN, "ACTIVE", berlin(KEY_1, HeatSupplyCategory.DECENTRALISED), geometry);
        assertThat(categoriesIn2045(candidates.within(inside, TEN_METRES)))
                .containsExactly(HeatSupplyCategory.DECENTRALISED);

        long newVersion = insert(BERLIN, "IMPORTING", berlin(KEY_1, HeatSupplyCategory.HEAT_NETWORK_PLANNED), geometry);
        fixtures.setStatus(oldVersion, "SUPERSEDED");
        fixtures.setStatus(newVersion, "ACTIVE");

        assertThat(categoriesIn2045(candidates.within(inside, TEN_METRES)))
                .containsExactly(HeatSupplyCategory.HEAT_NETWORK_PLANNED);
    }

    @Test
    void given_active_versions_of_both_cities_when_querying_in_Berlin_then_only_the_nearby_Berlin_area_is_returned() {
        insertActive(BERLIN, berlin(KEY_1, HeatSupplyCategory.DECENTRALISED), square(MIN_X, MIN_Y, SIDE), BERLIN_SRID);
        insertActive(
                HAMBURG,
                new HeatSupplyArea(
                        City.HAMBURG,
                        new SourceReference(HAMBURG, "4711"),
                        List.of(statement(StatementKind.TARGET, 2040, HeatSupplyCategory.HEAT_NETWORK_PLANNED))),
                square(566000, 5934000, 200),
                HAMBURG_SRID);

        List<AreaCandidate> result = candidates.within(berlinPoint(MIN_X + 1000, MIN_Y + 1000), TEN_METRES);

        assertThat(result)
                .extracting(candidate -> candidate.area().sourceRef())
                .containsExactly(new SourceReference(BERLIN, KEY_1));
    }

    @Test
    void given_an_area_with_qualifier_expected_periods_and_network_kinds_when_querying_then_the_outlook_is_complete() {
        HeatSupplyArea area = new HeatSupplyArea(
                City.BERLIN,
                new SourceReference(BERLIN, KEY_1),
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
                                Optional.of(NetworkKind.NEW_HEAT_NETWORK)),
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
        insertActive(BERLIN, area, square(MIN_X, MIN_Y, SIDE), BERLIN_SRID);

        List<AreaCandidate> result = candidates.within(berlinPoint(MIN_X + 1000, MIN_Y + 1000), TEN_METRES);

        assertThat(result).extracting(AreaCandidate::area).containsExactly(area);
    }

    /**
     * The query uses the geography index (decision 6A). Sequential scans are disabled for new sessions of the test
     * database, so the planner must use an index if the query allows one; the usage counter of the index proves it.
     */
    @Test
    void given_sequential_scans_disabled_when_querying_then_the_geography_index_is_used() throws InterruptedException {
        assertThat(indexExists(GEOGRAPHY_INDEX))
                .as("index %s exists", GEOGRAPHY_INDEX)
                .isTrue();
        insertActive(BERLIN, berlin(KEY_1, HeatSupplyCategory.DECENTRALISED), square(MIN_X, MIN_Y, SIDE), BERLIN_SRID);
        insertActive(
                HAMBURG,
                new HeatSupplyArea(
                        City.HAMBURG,
                        new SourceReference(HAMBURG, "4711"),
                        List.of(statement(StatementKind.TARGET, 2040, HeatSupplyCategory.HEAT_NETWORK_PLANNED))),
                square(566000, 5934000, 200),
                HAMBURG_SRID);
        LookupLocation nearEdge = berlinPoint(EAST_EDGE_X + 3, EDGE_MIDDLE_Y);
        long scansBefore = indexScans(GEOGRAPHY_INDEX);

        jdbc.sql("ALTER DATABASE " + POSTGIS.getDatabaseName() + " SET enable_seqscan = off")
                .update();
        try {
            assertThat(candidates.within(nearEdge, TEN_METRES)).hasSize(1);
        } finally {
            jdbc.sql("ALTER DATABASE " + POSTGIS.getDatabaseName() + " RESET enable_seqscan")
                    .update();
        }

        assertThat(awaitIndexScansAbove(GEOGRAPHY_INDEX, scansBefore))
                .as("scans of %s", GEOGRAPHY_INDEX)
                .isGreaterThan(scansBefore);
    }

    private LookupLocation berlinPoint(double easting, double northing) {
        return location(easting, northing, BERLIN_SRID);
    }

    private LookupLocation location(double x, double y, int srid) {
        return new LookupLocation(fixtures.pointWkb(x, y, srid));
    }

    private void insertActive(String sourceId, HeatSupplyArea area, String wkt, int srid) {
        insertActive(sourceId, List.of(new Placed(area, wkt, srid)));
    }

    private void insertActive(String sourceId, List<Placed> areas) {
        long versionId = fixtures.insertVersion(sourceId, "ACTIVE");
        areas.forEach(placed -> fixtures.insertArea(versionId, placed.area(), placed.wkt(), placed.srid()));
    }

    private long insert(String sourceId, String status, HeatSupplyArea area, String wkt) {
        long versionId = fixtures.insertVersion(sourceId, status);
        fixtures.insertArea(versionId, area, wkt, BERLIN_SRID);
        return versionId;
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

    private static List<HeatSupplyCategory> categoriesIn2045(List<AreaCandidate> result) {
        return result.stream()
                .map(candidate -> candidate.area().outlook().getLast().category())
                .toList();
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

    /** An area with its geometry in the given CRS. */
    private record Placed(HeatSupplyArea area, String wkt, int srid) {}
}
