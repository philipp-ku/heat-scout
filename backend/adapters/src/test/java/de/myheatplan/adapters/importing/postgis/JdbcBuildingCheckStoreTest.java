package de.myheatplan.adapters.importing.postgis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.tuple;
import static org.assertj.core.api.Assertions.within;

import de.myheatplan.adapters.shared.postgis.PostgisContainers;
import de.myheatplan.adapters.shared.postgis.PostgisSchema;
import de.myheatplan.domain.shared.DataDate;
import de.myheatplan.domain.shared.DataDateKind;
import de.myheatplan.domain.shared.License;
import de.myheatplan.domain.shared.buildingcheck.BuildingAge;
import de.myheatplan.domain.shared.buildingcheck.BuildingAgeClass;
import de.myheatplan.domain.shared.buildingcheck.BuildingCheckArea;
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
import de.myheatplan.domain.shared.heatsupply.SourceReference;
import de.myheatplan.usecases.importing.AreaGeometry;
import de.myheatplan.usecases.importing.BuildingCheckStore;
import de.myheatplan.usecases.importing.DataSet;
import de.myheatplan.usecases.importing.DataSetKey;
import de.myheatplan.usecases.importing.DataVersionMetadata;
import de.myheatplan.usecases.importing.ImportedBuildingCheckArea;
import de.myheatplan.usecases.importing.SourceDescription;
import de.myheatplan.usecases.importing.SourceLock;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.stream.IntStream;
import javax.sql.DataSource;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.LinearRing;
import org.locationtech.jts.geom.MultiPolygon;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.io.WKBWriter;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * PostGIS integration test of the building check store (#102, US-301, ADR-0015): areas of both heat pump kinds with
 * their share, 0 and missing values, the transformation from EPSG:25832 to EPSG:4326 including the repair of
 * invalid geometries (ADR-0005), storing all or nothing, the version switch, the count of the areas of the active
 * version of the data set and the deletion of old data versions with their areas and values. Building type and
 * building age (#103, US-302) are stored with their value or NULL, transformed from EPSG:25833, and also all or
 * nothing. The geothermal permission (#113, US-305) and the ground-source yield (#144, US-307), which also has a
 * borehole depth and operating hours, are stored in the same way, and so is the Hamburg heating mix (#110, US-304)
 * with its five shares. The schema is applied without Liquibase through
 * {@link PostgisSchema}.
 */
@Testcontainers
class JdbcBuildingCheckStoreTest {

    private static final DataSetKey HEAT_PUMP = new DataSetKey("DS-HH-03", DataSet.HEAT_PUMP_POTENTIAL);
    /** Artificial second data set of the source DS-HH-03. */
    private static final DataSetKey SAME_SOURCE_OTHER_DATA_SET = new DataSetKey("DS-HH-03", DataSet.HEAT_SUPPLY_AREAS);
    /** Artificial second source of the data set. */
    private static final DataSetKey OTHER_SOURCE = new DataSetKey("DS-HH-04", DataSet.HEAT_PUMP_POTENTIAL);

    private static final DataSetKey BUILDINGS = new DataSetKey("DS-BER-01", DataSet.BUILDINGS);

    private static final DataSetKey GEOTHERMAL = new DataSetKey("DS-BER-03", DataSet.GEOTHERMAL_PERMISSION);

    private static final DataSetKey SOLAR = new DataSetKey("DS-BER-04", DataSet.SOLAR_POTENTIAL);
    private static final String SOLAR_KIND = "SOLAR_POTENTIAL";
    private static final URI CALCULATOR =
            URI.create("https://solarrechner.berlin.de/solarrechner?g=52.50461641553436,%2013.611919809608327");
    private static final SolarPotential NORMAL_ROOF = new SolarPotential(
            Optional.of(new SolarCapacity(40.0, Optional.of(252.5))),
            Optional.of(true),
            Optional.of(CALCULATOR),
            Optional.empty());

    private static final DataSetKey HAMBURG_SOLAR = new DataSetKey("DS-HH-06", DataSet.SOLAR_POTENTIAL);
    private static final Optional<SolarNote> CONTRADICTION = Optional.of(SolarNote.AREA_CONTRADICTS_POWER);

    private static final RoofSide SOUTH_SIDE = new RoofSide(6.5, 950.5, 35.25, Optional.of(180.75));
    private static final RoofSide NORTH_SIDE = new RoofSide(4.0, 705.0, 35.25, Optional.of(0.0));
    private static final RoofSide FLAT_SIDE = new RoofSide(2.0, 900.0, 0.0, Optional.empty());

    private static final DataSetKey YIELD = new DataSetKey("DS-BER-05", DataSet.GROUND_SOURCE_YIELD);

    private static final DataSetKey MIX = new DataSetKey("DS-HH-01", DataSet.HEATING_MIX);
    private static final String MIX_KIND = "HEATING_MIX";
    /** Five different shares, so that swapped columns are noticed. */
    private static final HeatingShares FIVE_SHARES = new HeatingShares(35, 21, 4, 30, 10);

    private static final int SOURCE_SRID = 25832;
    private static final int BERLIN_SOURCE_SRID = 25833;
    private static final long UNKNOWN_VERSION_ID = 999_999L;
    private static final String AREA_KEY = "9818";
    private static final String GROUND_SOURCE_KIND = "HEAT_PUMP_GROUND_SOURCE";
    private static final String AIR_SOURCE_KIND = "HEAT_PUMP_AIR_SOURCE";
    private static final String BUILDING_TYPE_KIND = "BUILDING_TYPE";
    private static final String BUILDING_AGE_KIND = "BUILDING_AGE";
    private static final String GEOTHERMAL_KIND = "GEOTHERMAL_PERMISSION";
    private static final String YIELD_KIND = "GROUND_SOURCE_YIELD";
    private static final String ATTRIBUTION =
            "Freie und Hansestadt Hamburg, Behörde für Umwelt, Klima, Energie und Agrarwirtschaft";
    private static final LocalDate IMPORT_DATE = LocalDate.of(2026, 12, 24);
    private static final License BY_LICENSE = new License(
            "dl-de/by-2-0",
            "Datenlizenz Deutschland – Namensnennung – Version 2.0",
            URI.create("https://www.govdata.de/dl-de/by-2-0"));
    private static final License ZERO_LICENSE = new License(
            "dl-de/zero-2-0",
            "Datenlizenz Deutschland – Zero – Version 2.0",
            URI.create("https://www.govdata.de/dl-de/zero-2-0"));

    /**
     * Hamburg reference point EPSG:25832 (566000, 5934000), reference values computed independently with PROJ (same
     * values as in PostgisCoordinateTransformationTest):
     *
     * <pre>
     * pyproj 3.8.0, PROJ 9.8.1
     * Transformer.from_crs(25832, 4326, always_xy=True).transform(566000.0, 5934000.0)
     * </pre>
     */
    private static final double REFERENCE_EASTING = 566000.0;

    private static final double REFERENCE_NORTHING = 5934000.0;
    private static final double REFERENCE_LONGITUDE = 9.996191674290971;
    private static final double REFERENCE_LATITUDE = 53.55073812999071;
    /**
     * Berlin reference point EPSG:25833 (390000, 5819000), reference values computed independently with PROJ (same
     * values as in PostgisCoordinateTransformationTest).
     */
    private static final double BERLIN_REFERENCE_EASTING = 390000.0;

    private static final double BERLIN_REFERENCE_NORTHING = 5819000.0;
    private static final double BERLIN_REFERENCE_LONGITUDE = 13.379142551154517;
    private static final double BERLIN_REFERENCE_LATITUDE = 52.51000874411442;
    /** About 1 cm. */
    private static final double TOLERANCE_DEGREES = 1e-7;

    /**
     * The two triangles {@code ST_MakeValid} makes of {@link #bowTie()}: the ring crosses itself at (566005,
     * 5934005).
     */
    private static final String BOW_TIE_REPAIRED_WKT = "MULTIPOLYGON(((566000 5934000, 566005 5934005, 566000 5934010,"
            + " 566000 5934000)), ((566005 5934005, 566010 5934010, 566010 5934000, 566005 5934005)))";

    @Container
    private static final PostgreSQLContainer POSTGIS = PostgisContainers.newPostgisContainer();

    private static DataSource dataSource;
    private static JdbcClient jdbc;
    private static TransactionTemplate transactionTemplate;

    private final GeometryFactory geometryFactory = new GeometryFactory();
    private BuildingCheckStore store;

    @BeforeAll
    static void createSchema() {
        PostgisSchema.apply(POSTGIS);
        dataSource = new DriverManagerDataSource(POSTGIS.getJdbcUrl(), POSTGIS.getUsername(), POSTGIS.getPassword());
        jdbc = JdbcClient.create(dataSource);
        transactionTemplate = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
    }

    @BeforeEach
    void cleanTables() {
        jdbc.sql("TRUNCATE data_version RESTART IDENTITY CASCADE").update();
        store = newStore();
    }

    // --- constructor ---

    @Test
    void given_a_null_jdbc_client_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new JdbcBuildingCheckStore(null, transactionTemplate, dataSource));
    }

    @Test
    void given_a_null_transaction_template_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new JdbcBuildingCheckStore(jdbc, null, dataSource));
    }

    @Test
    void given_a_null_data_source_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new JdbcBuildingCheckStore(jdbc, transactionTemplate, null));
    }

    // --- beginVersion ---

    @Test
    void given_the_heat_pump_data_set_when_beginning_a_version_then_an_importing_row_with_its_metadata_is_created() {
        long versionId = store.beginVersion(metadataOf(HEAT_PUMP));

        assertThat(jdbc.sql("""
                        SELECT source_id, data_set, status, license_id, attribution_text, data_date
                        FROM data_version WHERE id = ?
                        """)
                        .param(versionId)
                        .query((rs, rowNum) -> tuple(
                                rs.getString(1),
                                rs.getString(2),
                                rs.getString(3),
                                rs.getString(4),
                                rs.getString(5),
                                rs.getObject(6, LocalDate.class)))
                        .list())
                .containsExactly(tuple(
                        "DS-HH-03", "HEAT_PUMP_POTENTIAL", "IMPORTING", "dl-de/by-2-0", ATTRIBUTION, IMPORT_DATE));
    }

    // --- storeAreas: values, AC1 and AC2 ---

    @Test
    void
            given_areas_of_both_kinds_with_value_zero_and_no_value_when_stored_then_each_has_its_value_and_missing_is_null() {
        long versionId = store.beginVersion(metadataOf(HEAT_PUMP));

        store.storeAreas(
                versionId,
                List.of(
                        groundSource("9818", OptionalInt.of(62)),
                        groundSource("4995", OptionalInt.of(0)),
                        groundSource("11124", OptionalInt.empty()),
                        airSource("9818", OptionalInt.of(100)),
                        airSource("4995", OptionalInt.empty()),
                        airSource("11124", OptionalInt.of(0))));

        assertThat(storedValuesOf(versionId))
                .containsExactlyInAnyOrder(
                        tuple("HAMBURG", GROUND_SOURCE_KIND, "9818", 62),
                        tuple("HAMBURG", GROUND_SOURCE_KIND, "4995", 0),
                        tuple("HAMBURG", GROUND_SOURCE_KIND, "11124", null),
                        tuple("HAMBURG", AIR_SOURCE_KIND, "9818", 100),
                        tuple("HAMBURG", AIR_SOURCE_KIND, "4995", null),
                        tuple("HAMBURG", AIR_SOURCE_KIND, "11124", 0));
    }

    @Test
    void given_many_areas_when_stored_then_every_area_has_its_own_value() {
        long versionId = store.beginVersion(metadataOf(HEAT_PUMP));
        List<ImportedBuildingCheckArea> areas = IntStream.range(0, 500)
                .mapToObj(index -> groundSource(String.valueOf(index), OptionalInt.of(index % 101)))
                .toList();

        store.storeAreas(versionId, areas);

        assertThat(storedValuesOf(versionId))
                .containsExactlyInAnyOrderElementsOf(IntStream.range(0, 500)
                        .mapToObj(index -> tuple("HAMBURG", GROUND_SOURCE_KIND, String.valueOf(index), index % 101))
                        .toList());
    }

    @Test
    void given_no_areas_when_stored_then_nothing_is_stored_and_the_version_stays_importing() {
        long versionId = store.beginVersion(metadataOf(HEAT_PUMP));

        store.storeAreas(versionId, List.of());

        assertThat(countRows("building_check_area")).isZero();
        assertThat(statusOf(versionId)).isEqualTo("IMPORTING");
    }

    // --- storeAreas: geometry in EPSG:4326, AC1 ---

    @Test
    void given_an_area_in_epsg_25832_when_stored_then_its_first_vertex_matches_the_proj_reference() {
        long versionId = store.beginVersion(metadataOf(HEAT_PUMP));

        store.storeAreas(versionId, List.of(groundSource(AREA_KEY, OptionalInt.of(62))));

        Map<String, Object> vertex = jdbc.sql("""
                        SELECT ST_X(p) AS lon, ST_Y(p) AS lat, ST_SRID(p) AS srid
                        FROM (SELECT ST_PointN(ST_ExteriorRing(ST_GeometryN(geom, 1)), 1) AS p
                              FROM building_check_area) AS first_vertex
                        """).query().singleRow();
        assertThat((Integer) vertex.get("srid")).isEqualTo(4326);
        assertThat((Double) vertex.get("lon")).isCloseTo(REFERENCE_LONGITUDE, within(TOLERANCE_DEGREES));
        assertThat((Double) vertex.get("lat")).isCloseTo(REFERENCE_LATITUDE, within(TOLERANCE_DEGREES));
    }

    // --- storeAreas: repair, holes and several polygons, AC3 ---

    @Test
    void given_a_self_intersecting_bow_tie_when_stored_then_both_triangles_are_kept_as_a_valid_multipolygon() {
        long versionId = store.beginVersion(metadataOf(HEAT_PUMP));

        store.storeAreas(versionId, List.of(area(HeatPumpType.AIR_SOURCE, AREA_KEY, OptionalInt.of(45), bowTie())));

        assertThat(jdbc.sql("""
                        SELECT ST_IsValid(geom), GeometryType(geom), ST_SRID(geom), ST_NumGeometries(geom),
                               ST_Equals(geom, ST_Transform(ST_GeomFromText(?, ?), 4326))
                        FROM building_check_area
                        """)
                        .param(BOW_TIE_REPAIRED_WKT)
                        .param(SOURCE_SRID)
                        .query((rs, rowNum) ->
                                tuple(rs.getBoolean(1), rs.getString(2), rs.getInt(3), rs.getInt(4), rs.getBoolean(5)))
                        .list())
                .containsExactly(tuple(true, "MULTIPOLYGON", 4326, 2, true));
        assertThat(storedValuesOf(versionId)).containsExactly(tuple("HAMBURG", AIR_SOURCE_KIND, AREA_KEY, 45));
    }

    @Test
    void given_several_polygons_and_a_hole_when_stored_then_they_are_kept_exactly_as_the_plain_transform() {
        long versionId = store.beginVersion(metadataOf(HEAT_PUMP));
        ImportedBuildingCheckArea imported =
                area(HeatPumpType.GROUND_SOURCE, AREA_KEY, OptionalInt.of(62), twoSquaresOneWithAHole());

        store.storeAreas(versionId, List.of(imported));

        assertThat(jdbc.sql("""
                        SELECT ST_NumGeometries(geom), ST_NumInteriorRings(ST_GeometryN(geom, 1)),
                               ST_NumInteriorRings(ST_GeometryN(geom, 2)),
                               ST_AsBinary(geom) = ST_AsBinary(ST_Multi(ST_Transform(ST_GeomFromWKB(?, ?), 4326)))
                        FROM building_check_area
                        """)
                        .param(imported.geometry().wkb())
                        .param(imported.geometry().srid())
                        .query((rs, rowNum) -> tuple(rs.getInt(1), rs.getInt(2), rs.getInt(3), rs.getBoolean(4)))
                        .list())
                .containsExactly(tuple(2, 1, 0, true));
    }

    // --- storeAreas: all or nothing, AC4 ---

    @Test
    void given_a_duplicate_key_of_one_kind_when_stored_then_it_fails_and_no_row_of_the_call_remains() {
        long versionId = store.beginVersion(metadataOf(HEAT_PUMP));
        List<ImportedBuildingCheckArea> areas = List.of(
                groundSource("9818", OptionalInt.of(62)),
                groundSource("4995", OptionalInt.of(10)),
                groundSource("9818", OptionalInt.of(62)));

        assertThatExceptionOfType(DataAccessException.class).isThrownBy(() -> store.storeAreas(versionId, areas));

        assertThat(countRows("building_check_area")).isZero();
        assertThat(countRows("heat_pump_potential")).isZero();
    }

    @Test
    void given_a_value_that_cannot_be_stored_when_stored_then_it_fails_and_no_area_without_its_value_remains() {
        long versionId = store.beginVersion(metadataOf(HEAT_PUMP));
        List<ImportedBuildingCheckArea> areas =
                List.of(groundSource("9818", OptionalInt.of(62)), groundSource("4995", OptionalInt.of(13)));
        jdbc.sql("ALTER TABLE heat_pump_potential ADD CONSTRAINT reject_13 CHECK (building_share_percent <> 13)")
                .update();
        try {
            assertThatExceptionOfType(DataAccessException.class).isThrownBy(() -> store.storeAreas(versionId, areas));
        } finally {
            jdbc.sql("ALTER TABLE heat_pump_potential DROP CONSTRAINT reject_13")
                    .update();
        }

        assertThat(countRows("building_check_area")).isZero();
        assertThat(countRows("heat_pump_potential")).isZero();
    }

    // --- storeAreas: building type and building age, #103 AC1 to AC3 ---

    @Test
    void given_both_building_facts_in_mixed_order_when_stored_then_each_area_has_its_own_value_and_missing_is_null() {
        long versionId = store.beginVersion(buildingsMetadata());

        store.storeAreas(
                versionId,
                List.of(
                        buildingType("001001", Optional.of(BuildingTypeCategory.APARTMENT_BUILDING)),
                        buildingAge("001001", Optional.of(BuildingAgeClass.FROM_1949_TO_1978)),
                        buildingAge("001002", Optional.empty()),
                        buildingType("001002", Optional.of(BuildingTypeCategory.UNKNOWN)),
                        buildingType("001003", Optional.empty()),
                        buildingAge("001004", Optional.of(BuildingAgeClass.NO_RESIDENTIAL_BUILDINGS)),
                        buildingAge("001005", Optional.of(BuildingAgeClass.MIXED))));

        assertThat(storedBuildingTypesOf(versionId))
                .containsExactlyInAnyOrder(
                        tuple("BERLIN", BUILDING_TYPE_KIND, "001001", "APARTMENT_BUILDING"),
                        tuple("BERLIN", BUILDING_TYPE_KIND, "001002", "UNKNOWN"),
                        tuple("BERLIN", BUILDING_TYPE_KIND, "001003", null));
        assertThat(storedBuildingAgesOf(versionId))
                .containsExactlyInAnyOrder(
                        tuple("BERLIN", BUILDING_AGE_KIND, "001001", "FROM_1949_TO_1978"),
                        tuple("BERLIN", BUILDING_AGE_KIND, "001002", null),
                        tuple("BERLIN", BUILDING_AGE_KIND, "001004", "NO_RESIDENTIAL_BUILDINGS"),
                        tuple("BERLIN", BUILDING_AGE_KIND, "001005", "MIXED"));
        assertThat(countRows("building_check_area")).isEqualTo(7);
        assertThat(countRows("heat_pump_potential")).isZero();
    }

    @Test
    void given_only_building_types_when_stored_then_they_are_stored_and_no_building_age_is() {
        long versionId = store.beginVersion(buildingsMetadata());

        store.storeAreas(versionId, List.of(buildingType("001001", Optional.of(BuildingTypeCategory.DETACHED_HOUSE))));

        assertThat(storedBuildingTypesOf(versionId))
                .containsExactly(tuple("BERLIN", BUILDING_TYPE_KIND, "001001", "DETACHED_HOUSE"));
        assertThat(countRows("building_age")).isZero();
    }

    @Test
    void given_only_building_ages_when_stored_then_they_are_stored_and_no_building_type_is() {
        long versionId = store.beginVersion(buildingsMetadata());

        store.storeAreas(versionId, List.of(buildingAge("001001", Optional.of(BuildingAgeClass.BEFORE_1919))));

        assertThat(storedBuildingAgesOf(versionId))
                .containsExactly(tuple("BERLIN", BUILDING_AGE_KIND, "001001", "BEFORE_1919"));
        assertThat(countRows("building_type")).isZero();
    }

    @Test
    void given_both_building_facts_in_epsg_25833_when_stored_then_their_first_vertex_matches_the_proj_reference() {
        long versionId = store.beginVersion(buildingsMetadata());

        store.storeAreas(
                versionId,
                List.of(
                        buildingType("001001", Optional.of(BuildingTypeCategory.TERRACED_HOUSE)),
                        buildingAge("001001", Optional.of(BuildingAgeClass.SINCE_2020))));

        List<Map<String, Object>> vertices = jdbc.sql("""
                        SELECT ST_X(p) AS lon, ST_Y(p) AS lat, ST_SRID(p) AS srid
                        FROM (SELECT ST_PointN(ST_ExteriorRing(ST_GeometryN(geom, 1)), 1) AS p
                              FROM building_check_area) AS first_vertex
                        """).query().listOfRows();
        assertThat(vertices).hasSize(2).allSatisfy(vertex -> {
            assertThat((Integer) vertex.get("srid")).isEqualTo(4326);
            assertThat((Double) vertex.get("lon")).isCloseTo(BERLIN_REFERENCE_LONGITUDE, within(TOLERANCE_DEGREES));
            assertThat((Double) vertex.get("lat")).isCloseTo(BERLIN_REFERENCE_LATITUDE, within(TOLERANCE_DEGREES));
        });
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({"building_type, category, UNKNOWN", "building_age, age_class, MIXED"})
    void given_a_detail_table_that_rejects_a_value_when_storing_both_facts_then_it_fails_and_no_row_remains(
            String table, String column, String rejectedValue) {
        long versionId = store.beginVersion(buildingsMetadata());
        List<ImportedBuildingCheckArea> areas = List.of(
                buildingType("001001", Optional.of(BuildingTypeCategory.APARTMENT_BUILDING)),
                buildingType("001002", Optional.of(BuildingTypeCategory.UNKNOWN)),
                buildingAge("001001", Optional.of(BuildingAgeClass.BEFORE_1919)),
                buildingAge("001002", Optional.of(BuildingAgeClass.MIXED)));
        jdbc.sql("ALTER TABLE " + table + " ADD CONSTRAINT reject_value CHECK (" + column + " <> '" + rejectedValue
                        + "')")
                .update();
        try {
            assertThatExceptionOfType(DataAccessException.class)
                    .isThrownBy(() -> store.storeAreas(versionId, areas))
                    .withStackTraceContaining("reject_value");
        } finally {
            jdbc.sql("ALTER TABLE " + table + " DROP CONSTRAINT reject_value").update();
        }

        assertThat(countRows("building_check_area")).isZero();
        assertThat(countRows("building_type")).isZero();
        assertThat(countRows("building_age")).isZero();
    }

    // --- storeAreas: geothermal permission, #113 AC2 ---

    @Test
    void given_areas_with_every_permission_type_and_none_when_stored_then_each_has_its_value_and_missing_is_null() {
        long versionId = store.beginVersion(berlinMetadata(GEOTHERMAL));

        store.storeAreas(
                versionId,
                List.of(
                        geothermal("7", Optional.of(GeothermalPermissionType.ALL_BOREHOLES_SUPERVISED_AND_MONITORED)),
                        geothermal("416", Optional.of(GeothermalPermissionType.FIRST_BOREHOLE_SUPERVISED)),
                        geothermal("604", Optional.of(GeothermalPermissionType.NOT_PERMITTED)),
                        geothermal("862", Optional.of(GeothermalPermissionType.WATER)),
                        geothermal("1443", Optional.of(GeothermalPermissionType.NO_FURTHER_MEASURES)),
                        geothermal("1444", Optional.empty())));

        assertThat(storedPermissionsOf(versionId))
                .containsExactlyInAnyOrder(
                        tuple("BERLIN", GEOTHERMAL_KIND, "7", "ALL_BOREHOLES_SUPERVISED_AND_MONITORED"),
                        tuple("BERLIN", GEOTHERMAL_KIND, "416", "FIRST_BOREHOLE_SUPERVISED"),
                        tuple("BERLIN", GEOTHERMAL_KIND, "604", "NOT_PERMITTED"),
                        tuple("BERLIN", GEOTHERMAL_KIND, "862", "WATER"),
                        tuple("BERLIN", GEOTHERMAL_KIND, "1443", "NO_FURTHER_MEASURES"),
                        tuple("BERLIN", GEOTHERMAL_KIND, "1444", null));
        assertThat(countRows("building_check_area")).isEqualTo(6);
        assertThat(countRows("building_type")).isZero();
        assertThat(countRows("building_age")).isZero();
    }

    @Test
    void given_a_permission_area_with_a_hole_in_epsg_25833_when_stored_then_it_is_in_4326_and_keeps_the_hole() {
        long versionId = store.beginVersion(berlinMetadata(GEOTHERMAL));
        Polygon withHole = geometryFactory.createPolygon(
                squareRing(BERLIN_REFERENCE_EASTING, BERLIN_REFERENCE_NORTHING, 100),
                new LinearRing[] {squareRing(BERLIN_REFERENCE_EASTING + 40, BERLIN_REFERENCE_NORTHING + 40, 20)});

        store.storeAreas(
                versionId,
                List.of(berlinArea(
                        GEOTHERMAL,
                        "1314",
                        new GeothermalPermission(Optional.of(GeothermalPermissionType.NOT_PERMITTED)),
                        withHole)));

        Map<String, Object> stored = jdbc.sql("""
                        SELECT ST_X(ST_PointN(ST_ExteriorRing(ST_GeometryN(geom, 1)), 1)) AS lon,
                               ST_Y(ST_PointN(ST_ExteriorRing(ST_GeometryN(geom, 1)), 1)) AS lat,
                               ST_SRID(geom) AS srid, ST_NumInteriorRings(ST_GeometryN(geom, 1)) AS holes
                        FROM building_check_area
                        """).query().singleRow();
        assertThat(stored).containsEntry("srid", 4326).containsEntry("holes", 1);
        assertThat((Double) stored.get("lon")).isCloseTo(BERLIN_REFERENCE_LONGITUDE, within(TOLERANCE_DEGREES));
        assertThat((Double) stored.get("lat")).isCloseTo(BERLIN_REFERENCE_LATITUDE, within(TOLERANCE_DEGREES));
    }

    @Test
    void given_a_permission_type_that_cannot_be_stored_when_stored_then_it_fails_and_no_row_remains() {
        long versionId = store.beginVersion(berlinMetadata(GEOTHERMAL));
        List<ImportedBuildingCheckArea> areas = List.of(
                geothermal("604", Optional.of(GeothermalPermissionType.NOT_PERMITTED)),
                geothermal("862", Optional.of(GeothermalPermissionType.WATER)));
        jdbc.sql("ALTER TABLE geothermal_permission ADD CONSTRAINT reject_value CHECK (permission_type <> 'WATER')")
                .update();
        try {
            assertThatExceptionOfType(DataAccessException.class)
                    .isThrownBy(() -> store.storeAreas(versionId, areas))
                    .withStackTraceContaining("reject_value");
        } finally {
            jdbc.sql("ALTER TABLE geothermal_permission DROP CONSTRAINT reject_value")
                    .update();
        }

        assertThat(countRows("building_check_area")).isZero();
        assertThat(countRows("geothermal_permission")).isZero();
    }

    // --- storeAreas: several batches in one version (#146) ---

    @Test
    void given_two_batches_when_stored_into_one_version_then_the_areas_of_both_are_in_it_and_counted() {
        long versionId = store.beginVersion(solarMetadata());

        store.storeAreas(versionId, List.of(solar("1", NORMAL_ROOF), solar("2", NORMAL_ROOF)));
        store.storeAreas(versionId, List.of(solar("3", NORMAL_ROOF)));
        store.activate(versionId);

        assertThat(storedSolarPotentialsOf(versionId))
                .extracting(row -> row.toArray()[2])
                .containsExactlyInAnyOrder("1", "2", "3");
        assertThat(store.countActiveAreas(SOLAR)).isEqualTo(OptionalInt.of(3));
    }

    @Test
    void given_a_second_batch_with_a_stored_key_when_stored_then_it_fails_as_a_whole_and_the_first_batch_remains() {
        long versionId = store.beginVersion(solarMetadata());
        store.storeAreas(versionId, List.of(solar("1", NORMAL_ROOF)));

        assertThatExceptionOfType(DataAccessException.class)
                .isThrownBy(
                        () -> store.storeAreas(versionId, List.of(solar("2", NORMAL_ROOF), solar("1", NORMAL_ROOF))));

        assertThat(storedSolarPotentialsOf(versionId))
                .extracting(row -> row.toArray()[2])
                .containsExactly("1");
        assertThat(countRows("building_check_area")).isEqualTo(1);
    }

    // --- storeAreas: solar potential, #146 criteria 1 and 2 ---

    @Test
    void given_solar_potentials_with_values_zero_and_no_values_when_stored_then_zero_and_missing_are_kept_apart() {
        long versionId = store.beginVersion(solarMetadata());

        store.storeAreas(
                versionId,
                List.of(
                        solar("1", NORMAL_ROOF),
                        solar(
                                "2",
                                new SolarPotential(
                                        Optional.of(new SolarCapacity(0.0, Optional.of(6.0))),
                                        Optional.of(false),
                                        Optional.empty(),
                                        Optional.empty())),
                        solar(
                                "3",
                                new SolarPotential(
                                        Optional.empty(),
                                        Optional.of(true),
                                        Optional.of(CALCULATOR),
                                        Optional.empty())),
                        solar(
                                "4",
                                new SolarPotential(
                                        Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty()))));

        assertThat(storedSolarPotentialsOf(versionId))
                .containsExactlyInAnyOrder(
                        tuple("BERLIN", SOLAR_KIND, "1", 252.5, 40.0, true, CALCULATOR.toString(), null),
                        tuple("BERLIN", SOLAR_KIND, "2", 6.0, 0.0, false, null, null),
                        tuple("BERLIN", SOLAR_KIND, "3", null, null, true, CALCULATOR.toString(), null),
                        tuple("BERLIN", SOLAR_KIND, "4", null, null, null, null, null));
    }

    /** #159 criteria 3, 4 and 5, Hamburg: a note, a missing area without a note, no suitable roof area and no value. */
    @Test
    void given_hamburg_solar_potentials_when_stored_then_note_and_missing_area_are_kept_apart() {
        Optional<URI> link = Optional.of(URI.create("https://hamburg.o.geoplex.de/solar/app?building=5001"));
        long versionId = store.beginVersion(metadataOf(HAMBURG_SOLAR));

        store.storeAreas(
                versionId,
                List.of(
                        hamburgBuilding("5001", hamburgSolar(12.5, Optional.of(80.0), link, Optional.empty())),
                        hamburgBuilding("5002", hamburgSolar(12.5, Optional.empty(), link, CONTRADICTION)),
                        hamburgBuilding("5003", hamburgSolar(12.5, Optional.empty(), link, Optional.empty())),
                        hamburgBuilding(
                                "5004", hamburgSolar(0.0, Optional.of(9.5), Optional.empty(), Optional.empty())),
                        hamburgBuilding(
                                "5005",
                                new SolarPotential(
                                        Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty()))));

        String storedLink = link.orElseThrow().toString();
        assertThat(storedSolarPotentialsOf(versionId))
                .containsExactlyInAnyOrder(
                        tuple("HAMBURG", SOLAR_KIND, "5001", 80.0, 12.5, null, storedLink, null),
                        tuple("HAMBURG", SOLAR_KIND, "5002", null, 12.5, null, storedLink, "AREA_CONTRADICTS_POWER"),
                        tuple("HAMBURG", SOLAR_KIND, "5003", null, 12.5, null, storedLink, null),
                        tuple("HAMBURG", SOLAR_KIND, "5004", 9.5, 0.0, null, null, null),
                        tuple("HAMBURG", SOLAR_KIND, "5005", null, null, null, null, null));
    }

    @Test
    void given_a_solar_potential_in_epsg_25833_when_stored_then_its_first_vertex_matches_the_proj_reference() {
        long versionId = store.beginVersion(solarMetadata());

        store.storeAreas(versionId, List.of(solar("1", NORMAL_ROOF)));

        Map<String, Object> vertex = jdbc.sql("""
                        SELECT ST_X(p) AS lon, ST_Y(p) AS lat, ST_SRID(p) AS srid
                        FROM (SELECT ST_PointN(ST_ExteriorRing(ST_GeometryN(geom, 1)), 1) AS p
                              FROM building_check_area) AS first_vertex
                        """).query().singleRow();
        assertThat((Integer) vertex.get("srid")).isEqualTo(4326);
        assertThat((Double) vertex.get("lon")).isCloseTo(BERLIN_REFERENCE_LONGITUDE, within(TOLERANCE_DEGREES));
        assertThat((Double) vertex.get("lat")).isCloseTo(BERLIN_REFERENCE_LATITUDE, within(TOLERANCE_DEGREES));
    }

    // --- storeAreas: roof sides of a solar potential, #192, US-308 ---

    /** Criteria 2 and 4: all values and the order are kept, and a flat side differs from one facing north. */
    @Test
    void given_buildings_with_several_no_and_one_roof_side_when_stored_then_each_building_has_its_sides_in_order() {
        long versionId = store.beginVersion(metadataOf(HAMBURG_SOLAR));

        store.storeAreas(
                versionId,
                List.of(
                        hamburgBuilding("5001", hamburgSolar(SOUTH_SIDE, NORTH_SIDE, FLAT_SIDE)),
                        hamburgBuilding("5002", hamburgSolar()),
                        hamburgBuilding("5003", hamburgSolar(NORTH_SIDE))));

        assertThat(storedRoofSidesOf(versionId))
                .containsExactly(
                        tuple("5001", 0, 6.5, 950.5, 35.25, 180.75),
                        tuple("5001", 1, 4.0, 705.0, 35.25, 0.0),
                        tuple("5001", 2, 2.0, 900.0, 0.0, null),
                        tuple("5003", 0, 4.0, 705.0, 35.25, 0.0));
        assertThat(storedSolarPotentialsOf(versionId)).hasSize(3);
    }

    @Test
    void given_two_batches_with_roof_sides_when_the_second_fails_then_only_the_sides_of_the_first_are_stored() {
        long versionId = store.beginVersion(metadataOf(HAMBURG_SOLAR));
        store.storeAreas(versionId, List.of(hamburgBuilding("5001", hamburgSolar(SOUTH_SIDE))));

        assertThatExceptionOfType(DataAccessException.class)
                .isThrownBy(() -> store.storeAreas(
                        versionId,
                        List.of(
                                hamburgBuilding("5002", hamburgSolar(NORTH_SIDE)),
                                hamburgBuilding("5001", hamburgSolar(NORTH_SIDE)))));

        assertThat(storedRoofSidesOf(versionId)).containsExactly(tuple("5001", 0, 6.5, 950.5, 35.25, 180.75));
    }

    @Test
    void given_versions_with_roof_sides_when_old_versions_are_deleted_then_their_sides_are_gone_as_well() {
        long orphan = store.beginVersion(metadataOf(HAMBURG_SOLAR));
        store.storeAreas(orphan, List.of(hamburgBuilding("5001", hamburgSolar(SOUTH_SIDE, FLAT_SIDE))));
        long active = store.beginVersion(metadataOf(HAMBURG_SOLAR));
        store.storeAreas(active, List.of(hamburgBuilding("5001", hamburgSolar(NORTH_SIDE))));
        store.activate(active);

        store.deleteOldVersions(HAMBURG_SOLAR);

        assertThat(countRows("solar_roof_side")).isEqualTo(1);
        assertThat(storedRoofSidesOf(active)).hasSize(1);
    }

    // --- storeAreas: ground-source yield, #144 AC2 ---

    @Test
    void given_areas_with_every_yield_class_and_none_when_stored_then_each_has_class_depth_and_hours_in_one_row() {
        long versionId = store.beginVersion(berlinMetadata(YIELD));

        store.storeAreas(
                versionId,
                List.of(
                        yieldArea("93", yieldOf(GroundSourceYieldClass.UP_TO_25)),
                        yieldArea("128", yieldOf(GroundSourceYieldClass.FROM_25_TO_30)),
                        yieldArea("5", yieldOf(GroundSourceYieldClass.FROM_30_TO_35)),
                        yieldArea("27", yieldOf(GroundSourceYieldClass.FROM_35_TO_40)),
                        yieldArea("801", yieldOf(GroundSourceYieldClass.FROM_40_TO_45)),
                        yieldArea("802", new GroundSourceYield(Optional.of(GroundSourceYieldClass.ABOVE_45), 40, 1800)),
                        yieldArea("689", new GroundSourceYield(Optional.empty(), 100, 2400))));

        assertThat(storedYieldsOf(versionId))
                .containsExactlyInAnyOrder(
                        tuple("BERLIN", YIELD_KIND, "93", "UP_TO_25", 100, 2400),
                        tuple("BERLIN", YIELD_KIND, "128", "FROM_25_TO_30", 100, 2400),
                        tuple("BERLIN", YIELD_KIND, "5", "FROM_30_TO_35", 100, 2400),
                        tuple("BERLIN", YIELD_KIND, "27", "FROM_35_TO_40", 100, 2400),
                        tuple("BERLIN", YIELD_KIND, "801", "FROM_40_TO_45", 100, 2400),
                        tuple("BERLIN", YIELD_KIND, "802", "ABOVE_45", 40, 1800),
                        tuple("BERLIN", YIELD_KIND, "689", null, 100, 2400));
        assertThat(countRows("building_check_area")).isEqualTo(7);
        assertThat(countRows("geothermal_permission")).isZero();
    }

    @Test
    void given_a_yield_area_in_epsg_25833_when_stored_then_its_first_vertex_matches_the_proj_reference() {
        long versionId = store.beginVersion(berlinMetadata(YIELD));

        store.storeAreas(versionId, List.of(yieldArea("5", yieldOf(GroundSourceYieldClass.FROM_30_TO_35))));

        Map<String, Object> stored = jdbc.sql("""
                        SELECT ST_X(ST_PointN(ST_ExteriorRing(ST_GeometryN(geom, 1)), 1)) AS lon,
                               ST_Y(ST_PointN(ST_ExteriorRing(ST_GeometryN(geom, 1)), 1)) AS lat,
                               ST_SRID(geom) AS srid
                        FROM building_check_area
                        """).query().singleRow();
        assertThat(stored).containsEntry("srid", 4326);
        assertThat((Double) stored.get("lon")).isCloseTo(BERLIN_REFERENCE_LONGITUDE, within(TOLERANCE_DEGREES));
        assertThat((Double) stored.get("lat")).isCloseTo(BERLIN_REFERENCE_LATITUDE, within(TOLERANCE_DEGREES));
    }

    /**
     * Real area 375 of DS-BER-05, one of seven whose only ring has just two distinct points. Nothing is left of it
     * after the repair, so the area is stored with its class and an empty multipolygon.
     */
    @Test
    void given_an_area_that_is_only_a_collapsed_ring_when_stored_then_it_is_kept_as_a_valid_empty_multipolygon() {
        long versionId = store.beginVersion(berlinMetadata(YIELD));

        store.storeAreas(versionId, List.of(yieldArea("375", collapsedRing())));

        assertThat(storedShapes()).containsExactly(tuple("375", true, "MULTIPOLYGON", 4326, 0));
        assertThat(storedYieldsOf(versionId))
                .containsExactly(tuple("BERLIN", YIELD_KIND, "375", "FROM_30_TO_35", 100, 2400));
    }

    /** Shape of the real areas 389 and 713 of DS-BER-05: collapsed rings next to polygons. */
    @Test
    void given_a_collapsed_ring_next_to_a_polygon_when_stored_then_only_the_polygon_is_kept() {
        long versionId = store.beginVersion(berlinMetadata(YIELD));

        store.storeAreas(versionId, List.of(yieldArea("389", berlinSquare(), collapsedRing())));

        assertThat(storedShapes()).containsExactly(tuple("389", true, "MULTIPOLYGON", 4326, 1));
    }

    /**
     * Real polygon of area 713 of DS-BER-05, a sliver of 13 m by 0.2 m. It is valid in EPSG:25833, but its ring
     * crosses itself after the transformation, so a repair before the transformation is not enough.
     */
    @Test
    void given_a_sliver_that_becomes_invalid_by_the_transformation_when_stored_then_it_is_a_valid_multipolygon() {
        long versionId = store.beginVersion(berlinMetadata(YIELD));
        Polygon sliver = geometryFactory.createPolygon(new Coordinate[] {
            new Coordinate(410571.41318545, 5805665.43134565),
            new Coordinate(410565.3888998, 5805665.54580021),
            new Coordinate(410558.33069992, 5805665.67990017),
            new Coordinate(410571.41319067, 5805665.43134657),
            new Coordinate(410571.41318545, 5805665.43134565)
        });
        assertThat(sliver.isValid()).as("source geometry is valid").isTrue();

        store.storeAreas(versionId, List.of(yieldArea("713", sliver)));

        assertThat(jdbc.sql("SELECT ST_IsValid(geom), GeometryType(geom), ST_SRID(geom), ST_IsEmpty(geom)"
                                + " FROM building_check_area")
                        .query((rs, rowNum) -> tuple(rs.getBoolean(1), rs.getString(2), rs.getInt(3), rs.getBoolean(4)))
                        .list())
                .containsExactly(tuple(true, "MULTIPOLYGON", 4326, false));
    }

    @Test
    void given_a_yield_class_that_cannot_be_stored_when_stored_then_it_fails_and_no_row_remains() {
        long versionId = store.beginVersion(berlinMetadata(YIELD));
        List<ImportedBuildingCheckArea> areas = List.of(
                yieldArea("5", yieldOf(GroundSourceYieldClass.FROM_30_TO_35)),
                yieldArea("93", yieldOf(GroundSourceYieldClass.UP_TO_25)));
        jdbc.sql("ALTER TABLE ground_source_yield ADD CONSTRAINT reject_value CHECK (yield_class <> 'UP_TO_25')")
                .update();
        try {
            assertThatExceptionOfType(DataAccessException.class)
                    .isThrownBy(() -> store.storeAreas(versionId, areas))
                    .withStackTraceContaining("reject_value");
        } finally {
            jdbc.sql("ALTER TABLE ground_source_yield DROP CONSTRAINT reject_value")
                    .update();
        }

        assertThat(countRows("building_check_area")).isZero();
        assertThat(countRows("ground_source_yield")).isZero();
    }

    // --- storeAreas: heating mix, #110 AC1, AC2 and AC4 ---

    @Test
    void given_areas_with_and_without_shares_when_stored_then_each_share_is_in_its_column_and_missing_is_null() {
        long versionId = store.beginVersion(metadataOf(MIX));

        store.storeAreas(
                versionId,
                List.of(
                        mixArea("BG00001", Optional.of(FIVE_SHARES)),
                        mixArea("BG02923", Optional.empty()),
                        mixArea("BG17503", Optional.of(new HeatingShares(0, 21, 0, 78, 1))),
                        mixArea("BG00004", Optional.of(new HeatingShares(0, 0, 0, 0, 100)))));

        assertThat(storedMixesOf(versionId))
                .containsExactlyInAnyOrder(
                        tuple("HAMBURG", MIX_KIND, "BG00001", 35, 21, 4, 30, 10),
                        tuple("HAMBURG", MIX_KIND, "BG02923", null, null, null, null, null),
                        tuple("HAMBURG", MIX_KIND, "BG17503", 0, 21, 0, 78, 1),
                        tuple("HAMBURG", MIX_KIND, "BG00004", 0, 0, 0, 0, 100));
        assertThat(countRows("building_check_area")).isEqualTo(4);
        assertThat(countRows("heat_pump_potential")).isZero();
    }

    @Test
    void given_a_mix_area_in_epsg_25832_when_stored_then_its_first_vertex_matches_the_proj_reference() {
        long versionId = store.beginVersion(metadataOf(MIX));

        store.storeAreas(versionId, List.of(mixArea("BG00001", Optional.of(FIVE_SHARES))));

        Map<String, Object> stored = jdbc.sql("""
                        SELECT ST_X(ST_PointN(ST_ExteriorRing(ST_GeometryN(geom, 1)), 1)) AS lon,
                               ST_Y(ST_PointN(ST_ExteriorRing(ST_GeometryN(geom, 1)), 1)) AS lat,
                               ST_SRID(geom) AS srid
                        FROM building_check_area
                        """).query().singleRow();
        assertThat(stored).containsEntry("srid", 4326);
        assertThat((Double) stored.get("lon")).isCloseTo(REFERENCE_LONGITUDE, within(TOLERANCE_DEGREES));
        assertThat((Double) stored.get("lat")).isCloseTo(REFERENCE_LATITUDE, within(TOLERANCE_DEGREES));
    }

    @Test
    void given_shares_that_cannot_be_stored_when_stored_then_it_fails_and_no_row_remains() {
        long versionId = store.beginVersion(metadataOf(MIX));
        List<ImportedBuildingCheckArea> areas = List.of(
                mixArea("BG00001", Optional.of(new HeatingShares(0, 21, 0, 78, 1))),
                mixArea("BG00002", Optional.of(FIVE_SHARES)));
        jdbc.sql("ALTER TABLE heating_mix ADD CONSTRAINT reject_value CHECK (biogenic_percent <> 4)")
                .update();
        try {
            assertThatExceptionOfType(DataAccessException.class)
                    .isThrownBy(() -> store.storeAreas(versionId, areas))
                    .withStackTraceContaining("reject_value");
        } finally {
            jdbc.sql("ALTER TABLE heating_mix DROP CONSTRAINT reject_value").update();
        }

        assertThat(countRows("building_check_area")).isZero();
        assertThat(countRows("heating_mix")).isZero();
    }

    // --- activate and markFailed, AC4 ---

    @Test
    void given_an_active_version_when_a_second_one_is_activated_then_only_the_first_of_the_data_set_is_superseded() {
        long otherDataSet = activeVersion(SAME_SOURCE_OTHER_DATA_SET);
        long first = activeVersion(HEAT_PUMP);
        long second = storedVersion(HEAT_PUMP);

        store.activate(second);

        assertThat(statusOf(first)).isEqualTo("SUPERSEDED");
        assertThat(statusOf(second)).isEqualTo("ACTIVE");
        assertThat(statusOf(otherDataSet)).isEqualTo("ACTIVE");
    }

    @Test
    void given_an_unknown_version_when_activated_then_it_fails_and_the_previous_version_stays_active() {
        long active = activeVersion(HEAT_PUMP);

        assertThatExceptionOfType(IllegalStateException.class).isThrownBy(() -> store.activate(UNKNOWN_VERSION_ID));

        assertThat(statusOf(active)).isEqualTo("ACTIVE");
    }

    @Test
    void given_an_importing_version_when_marked_failed_then_it_is_failed_and_the_active_version_stays_active() {
        long active = activeVersion(HEAT_PUMP);
        long importing = storedVersion(HEAT_PUMP);

        store.markFailed(importing);

        assertThat(statusOf(importing)).isEqualTo("FAILED");
        assertThat(statusOf(active)).isEqualTo("ACTIVE");
    }

    // --- tryLock ---

    @Test
    void given_a_locked_data_set_when_another_store_locks_then_only_another_data_set_of_the_source_is_granted() {
        BuildingCheckStore otherProcess = newStore();

        try (SourceLock lock = store.tryLock(HEAT_PUMP).orElseThrow()) {
            assertThat(otherProcess.tryLock(HEAT_PUMP)).isEmpty();
            Optional<SourceLock> otherLock = otherProcess.tryLock(SAME_SOURCE_OTHER_DATA_SET);
            assertThat(otherLock).isPresent();
            otherLock.orElseThrow().close();
        }
        Optional<SourceLock> again = otherProcess.tryLock(HEAT_PUMP);
        assertThat(again).as("lock after the release").isPresent();
        again.orElseThrow().close();
    }

    // --- countActiveAreas, AC4 ---

    @Test
    void given_an_active_version_with_both_kinds_when_counting_active_areas_then_the_areas_of_both_are_counted() {
        long versionId = store.beginVersion(metadataOf(HEAT_PUMP));
        store.storeAreas(
                versionId,
                List.of(
                        groundSource("9818", OptionalInt.of(62)),
                        groundSource("4995", OptionalInt.empty()),
                        airSource("9818", OptionalInt.of(45))));
        store.activate(versionId);

        assertThat(store.countActiveAreas(HEAT_PUMP)).isEqualTo(OptionalInt.of(3));
    }

    @Test
    void
            given_versions_in_other_statuses_sources_and_data_sets_when_counting_active_areas_then_only_the_active_version_of_the_data_set_counts() {
        store.activate(versionWithAreas(HEAT_PUMP, 4));
        store.markFailed(versionWithAreas(HEAT_PUMP, 5));
        store.activate(versionWithAreas(HEAT_PUMP, 3));
        versionWithAreas(HEAT_PUMP, 6); // IMPORTING
        store.activate(versionWithAreas(SAME_SOURCE_OTHER_DATA_SET, 7));
        store.activate(versionWithAreas(OTHER_SOURCE, 8));
        assertThat(versionsOf(HEAT_PUMP))
                .as("versions of the data set before counting")
                .extracting(version -> version.toArray()[1])
                .containsExactly("SUPERSEDED", "FAILED", "ACTIVE", "IMPORTING");

        assertThat(store.countActiveAreas(HEAT_PUMP)).isEqualTo(OptionalInt.of(3));
    }

    @Test
    void given_no_active_version_of_the_data_set_when_counting_active_areas_then_it_is_empty() {
        store.markFailed(versionWithAreas(HEAT_PUMP, 2));
        versionWithAreas(HEAT_PUMP, 2); // IMPORTING
        store.activate(versionWithAreas(SAME_SOURCE_OTHER_DATA_SET, 2));

        assertThat(store.countActiveAreas(HEAT_PUMP)).isEmpty();
    }

    @Test
    void given_an_active_version_without_areas_when_counting_active_areas_then_it_is_zero() {
        store.activate(store.beginVersion(metadataOf(HEAT_PUMP)));

        assertThat(store.countActiveAreas(HEAT_PUMP)).isEqualTo(OptionalInt.of(0));
    }

    // --- deleteOldVersions, AC4 ---

    @Test
    void given_old_versions_when_deleting_them_then_their_areas_and_values_are_gone_and_other_data_sets_are_kept() {
        long otherSuperseded = activeVersion(SAME_SOURCE_OTHER_DATA_SET);
        long otherSupersededNewest = activeVersion(SAME_SOURCE_OTHER_DATA_SET);
        long otherActive = activeVersion(SAME_SOURCE_OTHER_DATA_SET);
        activeVersion(HEAT_PUMP); // older SUPERSEDED
        storedVersion(HEAT_PUMP); // orphan of a crashed run
        long superseded = activeVersion(HEAT_PUMP);
        long active = activeVersion(HEAT_PUMP);

        int deleted = store.deleteOldVersions(HEAT_PUMP);

        assertThat(deleted).as("one older SUPERSEDED and one orphan").isEqualTo(2);
        assertThat(versionsOf(HEAT_PUMP)).containsExactly(tuple(superseded, "SUPERSEDED"), tuple(active, "ACTIVE"));
        assertThat(jdbc.sql("""
                        SELECT a.data_version_id
                        FROM building_check_area a JOIN heat_pump_potential p ON p.area_id = a.id
                        """).query(Long.class).list())
                .containsExactlyInAnyOrder(otherSuperseded, otherSupersededNewest, otherActive, superseded, active);
        assertThat(countRows("building_check_area")).isEqualTo(5);
        assertThat(countRows("heat_pump_potential")).isEqualTo(5);
    }

    // --- helpers ---

    private static BuildingCheckStore newStore() {
        return new JdbcBuildingCheckStore(jdbc, transactionTemplate, dataSource);
    }

    /** A version with one area in status IMPORTING. */
    private long storedVersion(DataSetKey key) {
        return versionWithAreas(key, 1);
    }

    private long activeVersion(DataSetKey key) {
        long versionId = storedVersion(key);
        store.activate(versionId);
        return versionId;
    }

    /** A version in status IMPORTING with the given number of ground source areas with distinct keys. */
    private long versionWithAreas(DataSetKey key, int areaCount) {
        long versionId = store.beginVersion(metadataOf(key));
        store.storeAreas(
                versionId,
                IntStream.range(0, areaCount)
                        .mapToObj(index -> groundSource(String.valueOf(index), OptionalInt.of(50)))
                        .toList());
        return versionId;
    }

    private static DataVersionMetadata metadataOf(DataSetKey key) {
        return new DataVersionMetadata(
                new SourceDescription(key.sourceId(), key.dataSet(), BY_LICENSE, Optional.of(ATTRIBUTION)),
                new DataDate(IMPORT_DATE, DataDateKind.IMPORT_DATE));
    }

    private static DataVersionMetadata buildingsMetadata() {
        return berlinMetadata(BUILDINGS);
    }

    private static DataVersionMetadata berlinMetadata(DataSetKey key) {
        return new DataVersionMetadata(
                new SourceDescription(key.sourceId(), key.dataSet(), ZERO_LICENSE, Optional.empty()),
                new DataDate(IMPORT_DATE, DataDateKind.IMPORT_DATE));
    }

    private static DataVersionMetadata solarMetadata() {
        return new DataVersionMetadata(
                new SourceDescription(SOLAR.sourceId(), SOLAR.dataSet(), ZERO_LICENSE, Optional.empty()),
                new DataDate(IMPORT_DATE, DataDateKind.IMPORT_DATE));
    }

    private ImportedBuildingCheckArea solar(String areaKey, SolarPotential potential) {
        return berlinArea(areaKey, potential);
    }

    private ImportedBuildingCheckArea hamburgBuilding(String areaKey, SolarPotential potential) {
        return new ImportedBuildingCheckArea(
                new BuildingCheckArea(City.HAMBURG, new SourceReference(HAMBURG_SOLAR.sourceId(), areaKey), potential),
                groundSource(areaKey, OptionalInt.empty()).geometry());
    }

    private static SolarPotential hamburgSolar(
            double power, Optional<Double> area, Optional<URI> link, Optional<SolarNote> note) {
        return new SolarPotential(Optional.of(new SolarCapacity(power, area)), Optional.empty(), link, note);
    }

    /** A building with 12.5 kWp and the given roof sides. */
    private static SolarPotential hamburgSolar(RoofSide... sides) {
        return new SolarPotential(
                Optional.of(new SolarCapacity(12.5, Optional.of(80.0))),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                List.of(sides));
    }

    /** Key of the building, position and all values of every roof side of the version, sorted by key and position. */
    private static List<Tuple> storedRoofSidesOf(long versionId) {
        return jdbc.sql("""
                        SELECT a.area_key, r.position, r.peak_power_kw, r.yield_kwh_per_kw, r.slope_degrees,
                               r.direction_degrees
                        FROM building_check_area a JOIN solar_roof_side r ON r.area_id = a.id
                        WHERE a.data_version_id = ?
                        ORDER BY a.area_key, r.position
                        """)
                .param(versionId)
                .query((rs, rowNum) -> tuple(
                        rs.getString(1),
                        rs.getInt(2),
                        rs.getDouble(3),
                        rs.getDouble(4),
                        rs.getDouble(5),
                        rs.getObject(6, Double.class)))
                .list();
    }

    /** City, kind, key and all values of every area of the version that has a row in the detail table. */
    private static List<Tuple> storedSolarPotentialsOf(long versionId) {
        return jdbc.sql("""
                        SELECT a.city, a.kind, a.area_key, s.suitable_area_m2, s.peak_power_kw,
                               s.monument, s.calculator_url, s.note
                        FROM building_check_area a JOIN solar_potential s ON s.area_id = a.id
                        WHERE a.data_version_id = ?
                        """)
                .param(versionId)
                .query((rs, rowNum) -> tuple(
                        rs.getString(1),
                        rs.getString(2),
                        rs.getString(3),
                        rs.getObject(4, Double.class),
                        rs.getObject(5, Double.class),
                        rs.getObject(6, Boolean.class),
                        rs.getString(7),
                        rs.getString(8)))
                .list();
    }

    private ImportedBuildingCheckArea buildingType(String areaKey, Optional<BuildingTypeCategory> category) {
        return berlinArea(areaKey, new BuildingType(category));
    }

    private ImportedBuildingCheckArea buildingAge(String areaKey, Optional<BuildingAgeClass> ageClass) {
        return berlinArea(areaKey, new BuildingAge(ageClass));
    }

    private ImportedBuildingCheckArea geothermal(String areaKey, Optional<GeothermalPermissionType> type) {
        return berlinArea(GEOTHERMAL, areaKey, new GeothermalPermission(type), berlinSquare());
    }

    private static GroundSourceYield yieldOf(GroundSourceYieldClass yieldClass) {
        return new GroundSourceYield(Optional.of(yieldClass), 100, 2400);
    }

    private ImportedBuildingCheckArea yieldArea(String areaKey, GroundSourceYield fact) {
        return berlinArea(YIELD, areaKey, fact, berlinSquare());
    }

    private ImportedBuildingCheckArea yieldArea(String areaKey, Polygon... polygons) {
        return berlinArea(YIELD, areaKey, yieldOf(GroundSourceYieldClass.FROM_30_TO_35), polygons);
    }

    private ImportedBuildingCheckArea berlinArea(String areaKey, BuildingCheckFact fact) {
        return berlinArea(BUILDINGS, areaKey, fact, berlinSquare());
    }

    private ImportedBuildingCheckArea berlinArea(
            DataSetKey key, String areaKey, BuildingCheckFact fact, Polygon... polygons) {
        MultiPolygon geometry = geometryFactory.createMultiPolygon(polygons);
        return new ImportedBuildingCheckArea(
                new BuildingCheckArea(City.BERLIN, new SourceReference(key.sourceId(), areaKey), fact),
                new AreaGeometry(new WKBWriter(2).write(geometry), BERLIN_SOURCE_SRID));
    }

    /** A 100 m square in EPSG:25833 whose first vertex is the Berlin reference point. */
    private Polygon berlinSquare() {
        return geometryFactory.createPolygon(squareRing(BERLIN_REFERENCE_EASTING, BERLIN_REFERENCE_NORTHING, 100));
    }

    /** The only ring of area 375 of DS-BER-05: five points in EPSG:25833, but only two distinct ones. */
    private Polygon collapsedRing() {
        Polygon collapsed = geometryFactory.createPolygon(new Coordinate[] {
            new Coordinate(411406.84707064, 5806206.78187089),
            new Coordinate(411406.84707064, 5806206.78187089),
            new Coordinate(411404.22867829, 5806204.17284174),
            new Coordinate(411404.22867829, 5806204.17284174),
            new Coordinate(411406.84707064, 5806206.78187089)
        });
        assertThat(collapsed.isValid()).as("collapsed ring is invalid").isFalse();
        return collapsed;
    }

    private ImportedBuildingCheckArea mixArea(String areaKey, Optional<HeatingShares> shares) {
        return hamburgArea(MIX, areaKey, new HeatingMix(shares), squareAtReferencePoint());
    }

    private ImportedBuildingCheckArea groundSource(String areaKey, OptionalInt share) {
        return area(HeatPumpType.GROUND_SOURCE, areaKey, share, squareAtReferencePoint());
    }

    private ImportedBuildingCheckArea airSource(String areaKey, OptionalInt share) {
        return area(HeatPumpType.AIR_SOURCE, areaKey, share, squareAtReferencePoint());
    }

    private static ImportedBuildingCheckArea area(
            HeatPumpType type, String areaKey, OptionalInt share, MultiPolygon geometry) {
        return hamburgArea(HEAT_PUMP, areaKey, new HeatPumpPotential(type, share), geometry);
    }

    private static ImportedBuildingCheckArea hamburgArea(
            DataSetKey key, String areaKey, BuildingCheckFact fact, MultiPolygon geometry) {
        return new ImportedBuildingCheckArea(
                new BuildingCheckArea(City.HAMBURG, new SourceReference(key.sourceId(), areaKey), fact),
                new AreaGeometry(new WKBWriter(2).write(geometry), SOURCE_SRID));
    }

    /** City, kind, key and share of every area of the version that has a row with a value or NULL. */
    private static List<Tuple> storedValuesOf(long versionId) {
        return jdbc.sql("""
                        SELECT a.city, a.kind, a.area_key, p.building_share_percent
                        FROM building_check_area a JOIN heat_pump_potential p ON p.area_id = a.id
                        WHERE a.data_version_id = ?
                        """)
                .param(versionId)
                .query((rs, rowNum) ->
                        tuple(rs.getString(1), rs.getString(2), rs.getString(3), rs.getObject(4, Integer.class)))
                .list();
    }

    private static List<Tuple> storedBuildingTypesOf(long versionId) {
        return storedTextValuesOf(versionId, "building_type", "category");
    }

    private static List<Tuple> storedBuildingAgesOf(long versionId) {
        return storedTextValuesOf(versionId, "building_age", "age_class");
    }

    private static List<Tuple> storedPermissionsOf(long versionId) {
        return storedTextValuesOf(versionId, "geothermal_permission", "permission_type");
    }

    /** City, kind, key, class, depth and hours of every area of the version that has a row in the detail table. */
    private static List<Tuple> storedYieldsOf(long versionId) {
        return jdbc.sql("""
                        SELECT a.city, a.kind, a.area_key, y.yield_class, y.borehole_depth_metres,
                               y.operating_hours_per_year
                        FROM building_check_area a JOIN ground_source_yield y ON y.area_id = a.id
                        WHERE a.data_version_id = ?
                        """)
                .param(versionId)
                .query((rs, rowNum) -> tuple(
                        rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getInt(5), rs.getInt(6)))
                .list();
    }

    /** City, kind, key and the five shares of every area of the version that has a row in the detail table. */
    private static List<Tuple> storedMixesOf(long versionId) {
        return jdbc.sql("""
                        SELECT a.city, a.kind, a.area_key, m.heat_network_percent, m.electric_percent,
                               m.biogenic_percent, m.fossil_percent, m.unknown_percent
                        FROM building_check_area a JOIN heating_mix m ON m.area_id = a.id
                        WHERE a.data_version_id = ?
                        """)
                .param(versionId)
                .query((rs, rowNum) -> tuple(
                        rs.getString(1),
                        rs.getString(2),
                        rs.getString(3),
                        rs.getObject(4, Integer.class),
                        rs.getObject(5, Integer.class),
                        rs.getObject(6, Integer.class),
                        rs.getObject(7, Integer.class),
                        rs.getObject(8, Integer.class)))
                .list();
    }

    /** Key, validity, type, SRID and number of polygons of every stored area. */
    private static List<Tuple> storedShapes() {
        return jdbc.sql("""
                        SELECT area_key, ST_IsValid(geom), GeometryType(geom), ST_SRID(geom), ST_NumGeometries(geom)
                        FROM building_check_area
                        """)
                .query((rs, rowNum) ->
                        tuple(rs.getString(1), rs.getBoolean(2), rs.getString(3), rs.getInt(4), rs.getInt(5)))
                .list();
    }

    /** City, kind, key and value of every area of the version that has a row in the detail table. */
    private static List<Tuple> storedTextValuesOf(long versionId, String table, String column) {
        return jdbc.sql("SELECT a.city, a.kind, a.area_key, d." + column + " FROM building_check_area a JOIN " + table
                        + " d ON d.area_id = a.id WHERE a.data_version_id = ?")
                .param(versionId)
                .query((rs, rowNum) -> tuple(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4)))
                .list();
    }

    /** Id and status of every version of the data set, ordered by id. */
    private static List<Tuple> versionsOf(DataSetKey key) {
        return jdbc.sql("SELECT id, status FROM data_version WHERE source_id = ? AND data_set = ? ORDER BY id")
                .param(key.sourceId())
                .param(key.dataSet().name())
                .query((rs, rowNum) -> tuple(rs.getLong(1), rs.getString(2)))
                .list();
    }

    private static String statusOf(long versionId) {
        return jdbc.sql("SELECT status FROM data_version WHERE id = ?")
                .param(versionId)
                .query(String.class)
                .single();
    }

    private static long countRows(String table) {
        return jdbc.sql("SELECT count(*) FROM " + table).query(Long.class).single();
    }

    /** A 100 m square in EPSG:25832 whose first vertex is the reference point. */
    private MultiPolygon squareAtReferencePoint() {
        return geometryFactory.createMultiPolygon(
                new Polygon[] {geometryFactory.createPolygon(squareRing(REFERENCE_EASTING, REFERENCE_NORTHING, 100))});
    }

    /** Two separate squares in EPSG:25832, the first one with a hole. */
    private MultiPolygon twoSquaresOneWithAHole() {
        Polygon withHole = geometryFactory.createPolygon(
                squareRing(REFERENCE_EASTING, REFERENCE_NORTHING, 100),
                new LinearRing[] {squareRing(REFERENCE_EASTING + 40, REFERENCE_NORTHING + 40, 20)});
        Polygon second = geometryFactory.createPolygon(squareRing(REFERENCE_EASTING + 200, REFERENCE_NORTHING, 100));
        MultiPolygon geometry = geometryFactory.createMultiPolygon(new Polygon[] {withHole, second});
        assertThat(geometry.isValid()).as("source geometry is valid").isTrue();
        return geometry;
    }

    private LinearRing squareRing(double x, double y, double size) {
        return geometryFactory.createLinearRing(new Coordinate[] {
            new Coordinate(x, y),
            new Coordinate(x + size, y),
            new Coordinate(x + size, y + size),
            new Coordinate(x, y + size),
            new Coordinate(x, y)
        });
    }

    /** A 10 m bow-tie in EPSG:25832: its exterior ring crosses itself at (566005, 5934005). */
    private MultiPolygon bowTie() {
        Polygon bowTie = geometryFactory.createPolygon(new Coordinate[] {
            new Coordinate(566000, 5934000),
            new Coordinate(566010, 5934010),
            new Coordinate(566010, 5934000),
            new Coordinate(566000, 5934010),
            new Coordinate(566000, 5934000)
        });
        MultiPolygon multiPolygon = geometryFactory.createMultiPolygon(new Polygon[] {bowTie});
        assertThat(multiPolygon.isValid()).as("bow-tie is invalid").isFalse();
        return multiPolygon;
    }
}
