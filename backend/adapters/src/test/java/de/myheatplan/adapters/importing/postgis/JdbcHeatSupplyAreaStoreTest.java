package de.myheatplan.adapters.importing.postgis;

import static de.myheatplan.adapters.importing.berlin.WfsFixtures.AA_THREE_AREAS;
import static de.myheatplan.adapters.importing.berlin.WfsFixtures.AB_THREE_AREAS;
import static de.myheatplan.adapters.importing.berlin.WfsFixtures.AC_THREE_AREAS;
import static de.myheatplan.adapters.importing.berlin.WfsFixtures.AD_THREE_AREAS;
import static de.myheatplan.adapters.importing.berlin.WfsFixtures.AE_MULTIPART_WITH_HOLES;
import static de.myheatplan.adapters.importing.berlin.WfsFixtures.AE_THREE_AREAS;
import static de.myheatplan.adapters.importing.berlin.WfsFixtures.KEY_EXISTING_NETWORK;
import static de.myheatplan.adapters.importing.berlin.WfsFixtures.KEY_MULTIPART;
import static de.myheatplan.adapters.importing.berlin.WfsFixtures.load;
import static de.myheatplan.adapters.importing.berlin.WfsFixtures.page;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.tuple;
import static org.assertj.core.api.Assertions.within;

import de.myheatplan.adapters.importing.berlin.BerlinHeatSupplyAreaSource;
import de.myheatplan.adapters.importing.berlin.BerlinSupplyValueMapper;
import de.myheatplan.adapters.importing.berlin.BerlinWfsClient;
import de.myheatplan.adapters.importing.berlin.BerlinWfsSettings;
import de.myheatplan.adapters.importing.hamburg.HamburgHeatSupplyAreaSource;
import de.myheatplan.adapters.importing.hamburg.HamburgTargetScenarioMapper;
import de.myheatplan.adapters.importing.hamburg.HamburgWfsClient;
import de.myheatplan.adapters.importing.hamburg.HamburgWfsFixtures;
import de.myheatplan.adapters.importing.hamburg.HamburgWfsSettings;
import de.myheatplan.adapters.importing.wfs.WfsFeatureParser;
import de.myheatplan.adapters.importing.wfs.WfsStubServer;
import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubResponse;
import de.myheatplan.adapters.importing.wfs.WfsXml;
import de.myheatplan.adapters.shared.postgis.PostgisContainers;
import de.myheatplan.adapters.shared.postgis.PostgisSchema;
import de.myheatplan.domain.shared.DataDate;
import de.myheatplan.domain.shared.DataDateKind;
import de.myheatplan.domain.shared.License;
import de.myheatplan.domain.shared.heatsupply.City;
import de.myheatplan.domain.shared.heatsupply.ExpectedPeriod;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyArea;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyCategory;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyQualifier;
import de.myheatplan.domain.shared.heatsupply.NetworkKind;
import de.myheatplan.domain.shared.heatsupply.SourceReference;
import de.myheatplan.domain.shared.heatsupply.StatementKind;
import de.myheatplan.domain.shared.heatsupply.SupplyStatement;
import de.myheatplan.usecases.importing.AreaGeometry;
import de.myheatplan.usecases.importing.DataSet;
import de.myheatplan.usecases.importing.DataSetKey;
import de.myheatplan.usecases.importing.DataVersionMetadata;
import de.myheatplan.usecases.importing.HeatSupplyAreaStore;
import de.myheatplan.usecases.importing.ImportedArea;
import de.myheatplan.usecases.importing.SourceDescription;
import de.myheatplan.usecases.importing.SourceLock;
import java.net.URI;
import java.nio.file.Path;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.LocalDate;
import java.time.Year;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import javax.sql.DataSource;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.MultiPolygon;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.io.ParseException;
import org.locationtech.jts.io.WKBReader;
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
 * PostGIS integration test of the persistence adapter (#25, #52, #51, #58, #59): data versions with their source
 * metadata (license, attribution, data date), storing areas with their
 * statements, the transformation from EPSG:25833 and EPSG:25832 to EPSG:4326 including the repair of
 * invalid geometries (ADR-0005), the version switch (ADR-0008), the deletion of old data versions, the
 * count of the areas of the active version and the import lock per source. The schema
 * is applied without Liquibase through {@link PostgisSchema}.
 */
@Testcontainers
class JdbcHeatSupplyAreaStoreTest {

    private static final DataSetKey BERLIN = new DataSetKey("DS-BER-01", DataSet.HEAT_SUPPLY_AREAS);
    private static final DataSetKey HAMBURG = new DataSetKey("DS-HH-01", DataSet.HEAT_SUPPLY_AREAS);
    private static final DataSetKey HAMBURG_TARGET = new DataSetKey("DS-HH-04", DataSet.HEAT_SUPPLY_AREAS);
    /** Artificial second data set of the source DS-BER-01 (#119). */
    private static final DataSetKey BERLIN_01_ADDRESSES = new DataSetKey("DS-BER-01", DataSet.ADDRESSES);

    private static final int SOURCE_SRID = 25833;
    private static final int HAMBURG_SRID = 25832;
    private static final long UNKNOWN_VERSION_ID = 999_999L;

    private static final License ZERO_LICENSE = new License(
            "dl-de/zero-2-0",
            "Datenlizenz Deutschland – Zero – Version 2.0",
            URI.create("https://www.govdata.de/dl-de/zero-2-0"));
    private static final License BY_LICENSE = new License(
            "dl-de/by-2-0",
            "Datenlizenz Deutschland – Namensnennung – Version 2.0",
            URI.create("https://www.govdata.de/dl-de/by-2-0"));
    private static final String HAMBURG_ATTRIBUTION =
            "Freie und Hansestadt Hamburg, Behörde für Umwelt, Klima, Energie und Agrarwirtschaft";
    private static final LocalDate IMPORT_DATE = LocalDate.of(2026, 12, 18);
    private static final DataVersionMetadata BERLIN_METADATA = metadataOf(BERLIN);

    /**
     * First vertex of the exterior ring of area {@code 0100980021000400} in {@code ae-three-areas.xml}:
     * EPSG:25833 (389842.35159995, 5821905.77169966). Reference values computed independently with PROJ:
     *
     * <pre>
     * pyproj: Transformer.from_crs(25833, 4326, always_xy=True).transform(389842.35159995, 5821905.77169966)
     * </pre>
     */
    private static final double REFERENCE_LONGITUDE = 13.375857568;

    private static final double REFERENCE_LATITUDE = 52.536089759;
    /** Tolerance of #25 criterion 5 in degrees (about 0.1 m). */
    private static final double TOLERANCE_DEGREES = 0.000001;

    /**
     * Hamburg reference point of #51 criterion 4 and US-104 criterion 2 and 3: EPSG:25832 (566000, 5934000),
     * reference values computed independently with PROJ (same values as in
     * PostgisCoordinateTransformationTest):
     *
     * <pre>
     * pyproj 3.8.0, PROJ 9.8.1
     * Transformer.from_crs(25832, 4326, always_xy=True).transform(566000.0, 5934000.0)
     * </pre>
     */
    private static final double HAMBURG_REFERENCE_EASTING = 566000.0;

    private static final double HAMBURG_REFERENCE_NORTHING = 5934000.0;
    private static final double HAMBURG_REFERENCE_LONGITUDE = 9.996191674290971;
    private static final double HAMBURG_REFERENCE_LATITUDE = 53.55073812999071;
    /** Tolerance of #51 criterion 4 in degrees (about 1 cm). */
    private static final double HAMBURG_TOLERANCE_DEGREES = 1e-7;

    /**
     * The two triangles {@code ST_MakeValid} makes of {@link #bowTieInHamburg()}: the ring crosses itself at
     * (566005, 5934005).
     */
    private static final String BOW_TIE_REPAIRED_WKT = "MULTIPOLYGON(((566000 5934000, 566005 5934005, 566000 5934010,"
            + " 566000 5934000)), ((566005 5934005, 566010 5934010, 566010 5934000, 566005 5934005)))";

    private static final String AE_TYPE_NAME = "waermeplanung:ae_waermeversorgungsgeb_2025";
    private static final String AD_TYPE_NAME = "waermeplanung:ad_waermeversorgungsgeb_2030";
    private static final String AC_TYPE_NAME = "waermeplanung:ac_waermeversorgungsgeb_2035";
    private static final String AB_TYPE_NAME = "waermeplanung:ab_waermeversorgungsgeb_2040";
    private static final String AA_TYPE_NAME = "waermeplanung:aa_waermeversorgungsgeb_2045";
    private static final Pattern NUMBER_MATCHED = Pattern.compile("numberMatched=\"([^\"]*)\"");

    @Container
    private static final PostgreSQLContainer POSTGIS = PostgisContainers.newPostgisContainer();

    private static DataSource dataSource;
    private static JdbcClient jdbc;
    private static TransactionTemplate transactionTemplate;

    private final GeometryFactory geometryFactory = new GeometryFactory();
    private HeatSupplyAreaStore store;
    private WfsStubServer stub;

    @TempDir
    private Path downloadDirectory;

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

    @AfterEach
    void stopStub() {
        if (stub != null) {
            stub.close();
        }
    }

    // --- constructor ---

    @Test
    void given_a_null_jdbc_client_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new JdbcHeatSupplyAreaStore(null, transactionTemplate, dataSource));
    }

    @Test
    void given_a_null_transaction_template_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new JdbcHeatSupplyAreaStore(jdbc, null, dataSource));
    }

    @Test
    void given_a_null_data_source_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new JdbcHeatSupplyAreaStore(jdbc, transactionTemplate, null));
    }

    // --- beginVersion ---

    @Test
    void given_a_source_when_beginning_a_version_then_an_importing_row_of_that_source_is_created() {
        long versionId = store.beginVersion(BERLIN_METADATA);

        assertThat(jdbc.sql("SELECT source_id, status, activated_at FROM data_version WHERE id = ?")
                        .param(versionId)
                        .query((rs, rowNum) -> tuple(rs.getString(1), rs.getString(2), rs.getObject(3)))
                        .list())
                .containsExactly(tuple(BERLIN.sourceId(), "IMPORTING", null));
    }

    @Test
    void
            given_metadata_without_attribution_when_beginning_a_version_then_license_data_date_and_kind_are_stored_and_attribution_is_null() {
        long versionId = store.beginVersion(BERLIN_METADATA);

        assertThat(metadataColumnsOf(versionId))
                .containsExactly(tuple(
                        BERLIN.sourceId(),
                        "dl-de/zero-2-0",
                        "Datenlizenz Deutschland – Zero – Version 2.0",
                        "https://www.govdata.de/dl-de/zero-2-0",
                        null,
                        IMPORT_DATE,
                        "IMPORT_DATE"));
    }

    @Test
    void given_metadata_with_a_required_attribution_when_beginning_a_version_then_the_attribution_text_is_stored() {
        DataVersionMetadata hamburg = new DataVersionMetadata(
                new SourceDescription(
                        "DS-HH-04", DataSet.HEAT_SUPPLY_AREAS, BY_LICENSE, Optional.of(HAMBURG_ATTRIBUTION)),
                new DataDate(LocalDate.of(2027, 1, 1), DataDateKind.REVISION_DATE));

        long versionId = store.beginVersion(hamburg);

        assertThat(metadataColumnsOf(versionId))
                .containsExactly(tuple(
                        "DS-HH-04",
                        "dl-de/by-2-0",
                        "Datenlizenz Deutschland – Namensnennung – Version 2.0",
                        "https://www.govdata.de/dl-de/by-2-0",
                        HAMBURG_ATTRIBUTION,
                        LocalDate.of(2027, 1, 1),
                        "REVISION_DATE"));
    }

    @Test
    void given_two_versions_begun_when_comparing_their_ids_then_they_differ() {
        long first = store.beginVersion(BERLIN_METADATA);
        long second = store.beginVersion(BERLIN_METADATA);

        assertThat(second).isNotEqualTo(first);
        assertThat(countRows("data_version")).isEqualTo(2);
    }

    // --- storeAreas: #25 criterion 1 ---

    @Test
    void given_an_area_when_stored_then_city_and_area_key_are_stored_in_the_version() {
        long versionId = store.beginVersion(BERLIN_METADATA);

        store.storeAreas(versionId, List.of(handBuiltArea("0100980021000400")));

        assertThat(jdbc.sql("SELECT data_version_id, city, area_key FROM heat_supply_area")
                        .query((rs, rowNum) -> tuple(rs.getLong(1), rs.getString(2), rs.getString(3)))
                        .list())
                .containsExactly(tuple(versionId, "BERLIN", "0100980021000400"));
    }

    @Test
    void given_no_areas_when_stored_then_nothing_is_stored_and_the_version_stays_importing() {
        long versionId = store.beginVersion(BERLIN_METADATA);

        store.storeAreas(versionId, List.of());

        assertThat(countRows("heat_supply_area")).isZero();
        assertThat(jdbc.sql("SELECT status FROM data_version WHERE id = ?")
                        .param(versionId)
                        .query(String.class)
                        .single())
                .isEqualTo("IMPORTING");
    }

    @Test
    void given_an_area_with_five_statements_when_stored_then_all_statement_fields_are_stored_and_empty_ones_are_null() {
        long versionId = store.beginVersion(BERLIN_METADATA);

        store.storeAreas(versionId, List.of(handBuiltArea("0100980021000400")));

        assertThat(jdbc.sql("""
                        SELECT s.kind, s.reference_year, s.category, s.qualifier,
                               s.expected_from, s.expected_until, s.network_kind
                        FROM supply_statement s JOIN heat_supply_area a ON a.id = s.area_id
                        WHERE a.area_key = ?
                        ORDER BY s.reference_year
                        """)
                        .param("0100980021000400")
                        .query((rs, rowNum) -> tuple(
                                rs.getString(1),
                                integerOrNull(rs, 2),
                                rs.getString(3),
                                rs.getString(4),
                                integerOrNull(rs, 5),
                                integerOrNull(rs, 6),
                                rs.getString(7)))
                        .list())
                .containsExactly(
                        tuple("BASE_YEAR", 2025, "HEAT_NETWORK_EXISTING", null, null, null, null),
                        tuple("BASE_YEAR", 2030, "HEAT_NETWORK_POSSIBLE", "HIGH_SUITABILITY", null, null, null),
                        tuple("BASE_YEAR", 2035, "HEAT_NETWORK_PLANNED", null, 2030, 2035, null),
                        tuple("BASE_YEAR", 2040, "HEAT_NETWORK_PLANNED", null, null, 2040, null),
                        tuple("BASE_YEAR", 2045, "HEAT_NETWORK_EXISTING", null, null, null, "NEW_HEAT_NETWORK"));
    }

    @Test
    void given_the_berlin_source_with_three_areas_when_stored_then_three_areas_with_five_statements_each_are_stored() {
        List<ImportedArea> areas = readBerlin(load(AE_THREE_AREAS));
        long versionId = store.beginVersion(BERLIN_METADATA);

        store.storeAreas(versionId, areas);

        assertThat(countRows("heat_supply_area")).isEqualTo(3);
        assertThat(jdbc.sql("SELECT count(*) FROM supply_statement GROUP BY area_id")
                        .query(Long.class)
                        .list())
                .containsExactly(5L, 5L, 5L);
    }

    // --- geometry: ADR-0005, #25 criterion 1 and 5 ---

    @Test
    void given_berlin_areas_when_stored_then_their_geometries_are_valid_multipolygons_in_epsg_4326() {
        long versionId = store.beginVersion(BERLIN_METADATA);

        store.storeAreas(versionId, readBerlin(load(AE_THREE_AREAS)));

        assertThat(jdbc.sql("SELECT ST_SRID(geom), GeometryType(geom), ST_IsValid(geom) FROM heat_supply_area")
                        .query((rs, rowNum) -> tuple(rs.getInt(1), rs.getString(2), rs.getBoolean(3)))
                        .list())
                .containsOnly(tuple(4326, "MULTIPOLYGON", true))
                .hasSize(3);
    }

    @Test
    void given_the_multipart_area_with_holes_when_stored_then_its_polygons_and_holes_are_kept() throws ParseException {
        List<ImportedArea> areas = readBerlin(load(AE_MULTIPART_WITH_HOLES));
        MultiPolygon source = sourceGeometryOf(areas, KEY_MULTIPART);
        long versionId = store.beginVersion(BERLIN_METADATA);

        store.storeAreas(versionId, areas);

        assertThat(source.getNumGeometries()).isGreaterThan(1);
        assertThat(interiorRingsOf(source)).isPositive();
        assertThat(jdbc.sql("""
                        SELECT ST_NumGeometries(geom), ST_IsValid(geom), GeometryType(geom), ST_SRID(geom),
                               (SELECT sum(ST_NumInteriorRings(ST_GeometryN(geom, n)))
                                FROM generate_series(1, ST_NumGeometries(geom)) AS n)
                        FROM heat_supply_area WHERE area_key = ?
                        """)
                        .param(KEY_MULTIPART)
                        .query((rs, rowNum) ->
                                tuple(rs.getInt(1), rs.getBoolean(2), rs.getString(3), rs.getInt(4), rs.getInt(5)))
                        .list())
                .containsExactly(tuple(source.getNumGeometries(), true, "MULTIPOLYGON", 4326, interiorRingsOf(source)));
    }

    @Test
    void given_the_berlin_reference_area_when_read_back_then_its_first_vertex_matches_the_proj_reference() {
        long versionId = store.beginVersion(BERLIN_METADATA);

        store.storeAreas(versionId, readBerlin(load(AE_THREE_AREAS)));

        Map<String, Object> vertex =
                jdbc.sql("""
                        SELECT ST_X(p) AS lon, ST_Y(p) AS lat
                        FROM (SELECT ST_PointN(ST_ExteriorRing(ST_GeometryN(geom, 1)), 1) AS p
                              FROM heat_supply_area WHERE area_key = ?) AS first_vertex
                        """).param(KEY_EXISTING_NETWORK).query().singleRow();
        assertThat((Double) vertex.get("lon")).isCloseTo(REFERENCE_LONGITUDE, within(TOLERANCE_DEGREES));
        assertThat((Double) vertex.get("lat")).isCloseTo(REFERENCE_LATITUDE, within(TOLERANCE_DEGREES));
    }

    // --- geometry: Hamburg in EPSG:25832, #51 criterion 1 and 4, US-104 criterion 2 and 3 ---

    @Test
    void given_a_hamburg_area_when_read_back_then_its_first_vertex_matches_the_proj_reference_within_1e_7_degrees() {
        long versionId = store.beginVersion(metadataOf(HAMBURG_TARGET));

        store.storeAreas(versionId, List.of(hamburgArea("BG00001", squareAtHamburgReferencePoint())));

        Map<String, Object> vertex = jdbc.sql("""
                        SELECT ST_X(p) AS lon, ST_Y(p) AS lat, ST_SRID(p) AS srid
                        FROM (SELECT ST_PointN(ST_ExteriorRing(ST_GeometryN(geom, 1)), 1) AS p
                              FROM heat_supply_area WHERE area_key = ?) AS first_vertex
                        """).param("BG00001").query().singleRow();
        assertThat((Integer) vertex.get("srid")).isEqualTo(4326);
        assertThat((Double) vertex.get("lon"))
                .isCloseTo(HAMBURG_REFERENCE_LONGITUDE, within(HAMBURG_TOLERANCE_DEGREES));
        assertThat((Double) vertex.get("lat")).isCloseTo(HAMBURG_REFERENCE_LATITUDE, within(HAMBURG_TOLERANCE_DEGREES));
    }

    // --- geometry: repair of invalid geometries, #51 ---

    @Test
    void given_a_self_intersecting_bow_tie_in_epsg_25832_when_stored_then_it_is_a_valid_multipolygon_in_epsg_4326() {
        long versionId = store.beginVersion(metadataOf(HAMBURG_TARGET));

        store.storeAreas(versionId, List.of(hamburgArea("BG00002", bowTieInHamburg())));

        assertThat(jdbc.sql("""
                        SELECT ST_IsValid(geom), GeometryType(geom), ST_SRID(geom), ST_NumGeometries(geom)
                        FROM heat_supply_area WHERE area_key = ?
                        """)
                        .param("BG00002")
                        .query((rs, rowNum) -> tuple(rs.getBoolean(1), rs.getString(2), rs.getInt(3), rs.getInt(4)))
                        .list())
                .containsExactly(tuple(true, "MULTIPOLYGON", 4326, 2));
    }

    @Test
    void given_a_self_intersecting_bow_tie_when_stored_then_both_triangles_are_kept_and_transformed() {
        long versionId = store.beginVersion(metadataOf(HAMBURG_TARGET));

        store.storeAreas(versionId, List.of(hamburgArea("BG00002", bowTieInHamburg())));

        assertThat(jdbc.sql("""
                        SELECT ST_Equals(geom, ST_Transform(ST_GeomFromText(?, ?), 4326))
                        FROM heat_supply_area WHERE area_key = ?
                        """)
                        .param(BOW_TIE_REPAIRED_WKT)
                        .param(HAMBURG_SRID)
                        .param("BG00002")
                        .query(Boolean.class)
                        .single())
                .isTrue();
    }

    @Test
    void given_the_recorded_hamburg_area_with_a_ring_self_intersection_when_stored_then_it_is_valid_in_epsg_4326() {
        List<ImportedArea> areas = readHamburg(HamburgWfsFixtures.load(HamburgWfsFixtures.TARGET_INVALID_RING));
        long versionId = store.beginVersion(metadataOf(HAMBURG_TARGET));

        store.storeAreas(versionId, areas);

        assertThat(jdbc.sql(
                                "SELECT area_key, ST_IsValid(geom), GeometryType(geom), ST_SRID(geom) FROM heat_supply_area")
                        .query((rs, rowNum) -> tuple(rs.getString(1), rs.getBoolean(2), rs.getString(3), rs.getInt(4)))
                        .list())
                .containsExactly(tuple(HamburgWfsFixtures.KEY_INVALID_RING, true, "MULTIPOLYGON", 4326));
    }

    @Test
    void given_valid_geometries_when_stored_then_they_are_stored_exactly_as_the_plain_transform_without_repair() {
        List<ImportedArea> areas = readBerlin(load(AE_MULTIPART_WITH_HOLES));
        long versionId = store.beginVersion(BERLIN_METADATA);

        store.storeAreas(versionId, areas);

        assertThat(areas).isNotEmpty();
        for (ImportedArea imported : areas) {
            assertThat(jdbc.sql("""
                            SELECT ST_AsBinary(geom) = ST_AsBinary(ST_Multi(ST_Transform(ST_GeomFromWKB(?, ?), 4326)))
                            FROM heat_supply_area WHERE area_key = ?
                            """)
                            .param(imported.geometry().wkb())
                            .param(imported.geometry().srid())
                            .param(imported.area().sourceRef().areaKey())
                            .query(Boolean.class)
                            .single())
                    .as(
                            "geometry of %s equals the plain transform",
                            imported.area().sourceRef().areaKey())
                    .isTrue();
        }
    }

    // --- tryLock: one import per source at a time, #51 ---

    @Test
    void given_a_source_locked_by_one_store_when_another_store_tries_to_lock_it_then_the_lock_is_not_granted() {
        HeatSupplyAreaStore otherProcess = newStore();

        try (SourceLock lock = store.tryLock(HAMBURG_TARGET).orElseThrow()) {
            assertThat(otherProcess.tryLock(HAMBURG_TARGET)).isEmpty();
        }
    }

    @Test
    void given_a_locked_source_when_another_source_is_locked_at_the_same_time_then_the_lock_is_granted() {
        HeatSupplyAreaStore otherProcess = newStore();

        try (SourceLock hamburgLock = store.tryLock(HAMBURG_TARGET).orElseThrow()) {
            Optional<SourceLock> berlinLock = otherProcess.tryLock(BERLIN);

            assertThat(berlinLock).isPresent();
            berlinLock.orElseThrow().close();
        }
    }

    @Test
    void given_a_released_lock_when_the_source_is_locked_again_then_the_lock_is_granted() {
        HeatSupplyAreaStore otherProcess = newStore();
        store.tryLock(HAMBURG_TARGET).orElseThrow().close();

        Optional<SourceLock> again = otherProcess.tryLock(HAMBURG_TARGET);

        assertThat(again).isPresent();
        again.orElseThrow().close();
    }

    @Test
    void given_a_lock_when_held_and_when_released_then_postgresql_holds_one_advisory_lock_and_afterwards_none() {
        SourceLock lock = store.tryLock(HAMBURG_TARGET).orElseThrow();

        assertThat(grantedAdvisoryLocks()).as("advisory locks while held").isEqualTo(1);
        lock.close();
        assertThat(grantedAdvisoryLocks()).as("advisory locks after release").isZero();
    }

    @Test
    void given_a_locked_source_when_a_whole_version_is_stored_and_activated_then_the_lock_is_still_held() {
        HeatSupplyAreaStore otherProcess = newStore();

        try (SourceLock lock = store.tryLock(BERLIN).orElseThrow()) {
            long versionId = storedVersion(BERLIN);
            store.activate(versionId);
            long failedVersionId = store.beginVersion(BERLIN_METADATA);
            store.markFailed(failedVersionId);

            assertThat(otherProcess.tryLock(BERLIN)).isEmpty();
        }
    }

    @Test
    void
            given_a_lock_whose_connection_was_lost_when_released_then_it_does_not_fail_and_the_source_can_be_locked_again() {
        SourceLock lock = store.tryLock(HAMBURG_TARGET).orElseThrow();
        terminateBackendsHoldingAdvisoryLocks();

        assertThatCode(lock::close)
                .as("releasing a lock whose connection is gone")
                .doesNotThrowAnyException();
        assertThat(grantedAdvisoryLocks()).as("advisory locks after release").isZero();
        Optional<SourceLock> again = newStore().tryLock(HAMBURG_TARGET);
        assertThat(again).isPresent();
        again.orElseThrow().close();
    }

    // --- storeAreas: all or nothing, #25 criterion 3 ---

    @Test
    void
            given_a_duplicate_area_key_in_the_middle_of_a_batch_when_stored_then_it_fails_and_no_row_of_the_call_remains() {
        long versionId = store.beginVersion(BERLIN_METADATA);
        List<ImportedArea> areas = List.of(
                handBuiltArea("0100980021000400"),
                handBuiltArea("0100988021000000"),
                handBuiltArea("0100980021000400"));

        assertThatExceptionOfType(DataAccessException.class).isThrownBy(() -> store.storeAreas(versionId, areas));

        assertThat(countRows("heat_supply_area")).isZero();
        assertThat(countRows("supply_statement")).isZero();
    }

    // --- activate: #25 criterion 2 ---

    @Test
    void given_a_first_stored_version_when_activated_then_it_is_active_with_an_activation_time() {
        long versionId = storedVersion(BERLIN);

        store.activate(versionId);

        assertThat(statusOf(versionId)).isEqualTo("ACTIVE");
        assertThat(jdbc.sql("SELECT activated_at IS NOT NULL FROM data_version WHERE id = ?")
                        .param(versionId)
                        .query(Boolean.class)
                        .single())
                .isTrue();
    }

    @Test
    void given_an_active_version_when_a_second_version_of_the_same_source_is_activated_then_the_first_is_superseded() {
        long first = storedVersion(BERLIN);
        store.activate(first);
        long second = storedVersion(BERLIN);

        store.activate(second);

        assertThat(statusOf(first)).isEqualTo("SUPERSEDED");
        assertThat(statusOf(second)).isEqualTo("ACTIVE");
    }

    @Test
    void given_an_active_version_of_another_source_when_activating_then_it_stays_active() {
        long hamburg = storedVersion(HAMBURG);
        store.activate(hamburg);
        long berlinFirst = storedVersion(BERLIN);
        store.activate(berlinFirst);
        long berlinSecond = storedVersion(BERLIN);

        store.activate(berlinSecond);

        assertThat(statusOf(hamburg)).isEqualTo("ACTIVE");
        assertThat(statusOf(berlinFirst)).isEqualTo("SUPERSEDED");
        assertThat(statusOf(berlinSecond)).isEqualTo("ACTIVE");
    }

    @Test
    void given_a_failed_version_when_activated_then_it_fails_and_the_previous_version_stays_active() {
        long active = storedVersion(BERLIN);
        store.activate(active);
        long failed = storedVersion(BERLIN);
        store.markFailed(failed);

        assertThatExceptionOfType(IllegalStateException.class).isThrownBy(() -> store.activate(failed));

        assertThat(statusOf(active)).isEqualTo("ACTIVE");
        assertThat(statusOf(failed)).isEqualTo("FAILED");
    }

    @Test
    void given_an_unknown_version_id_when_activated_then_it_fails_and_the_previous_version_stays_active() {
        long active = storedVersion(BERLIN);
        store.activate(active);

        assertThatExceptionOfType(IllegalStateException.class).isThrownBy(() -> store.activate(UNKNOWN_VERSION_ID));

        assertThat(statusOf(active)).isEqualTo("ACTIVE");
    }

    // --- markFailed: #25 criterion 3 ---

    @Test
    void given_an_importing_version_when_marked_failed_then_it_is_failed_and_the_active_version_stays_active() {
        long active = storedVersion(BERLIN);
        store.activate(active);
        long importing = store.beginVersion(BERLIN_METADATA);

        store.markFailed(importing);

        assertThat(statusOf(importing)).isEqualTo("FAILED");
        assertThat(statusOf(active)).isEqualTo("ACTIVE");
    }

    // --- deleteOldVersions: #58 criterion 1, 2 and 4 ---

    @Test
    void
            given_active_superseded_failed_and_orphaned_versions_when_deleting_old_versions_then_active_newest_superseded_and_newest_failed_remain() {
        BerlinHistory berlin = berlinHistory();

        store.deleteOldVersions(BERLIN);

        assertThat(versionsOf(BERLIN))
                .containsExactlyInAnyOrder(
                        tuple(berlin.newestSuperseded(), "SUPERSEDED"),
                        tuple(berlin.newestFailed(), "FAILED"),
                        tuple(berlin.active(), "ACTIVE"));
    }

    @Test
    void
            given_active_superseded_failed_and_orphaned_versions_when_deleting_old_versions_then_the_number_of_deleted_versions_is_returned() {
        berlinHistory();

        int deleted = store.deleteOldVersions(BERLIN);

        assertThat(deleted)
                .as("two older SUPERSEDED, one older FAILED, one orphaned IMPORTING")
                .isEqualTo(4);
    }

    @Test
    void
            given_active_superseded_failed_and_orphaned_versions_when_deleting_old_versions_then_the_areas_and_statements_of_deleted_versions_are_gone() {
        BerlinHistory berlin = berlinHistory();

        store.deleteOldVersions(BERLIN);

        assertThat(jdbc.sql("SELECT data_version_id FROM heat_supply_area")
                        .query(Long.class)
                        .list())
                .containsExactlyInAnyOrder(berlin.active(), berlin.newestSuperseded(), berlin.newestFailed());
        assertThat(countRows("supply_statement"))
                .as("five statements for each of the three remaining areas")
                .isEqualTo(15);
    }

    @Test
    void
            given_versions_of_another_source_when_deleting_old_versions_of_one_source_then_the_other_source_is_unchanged() {
        long hamburgFirst = storedVersion(HAMBURG_TARGET);
        store.activate(hamburgFirst);
        long hamburgSecond = storedVersion(HAMBURG_TARGET);
        store.activate(hamburgSecond);
        long hamburgThird = storedVersion(HAMBURG_TARGET);
        store.activate(hamburgThird);
        long hamburgFailedFirst = storedVersion(HAMBURG_TARGET);
        store.markFailed(hamburgFailedFirst);
        long hamburgFailedSecond = storedVersion(HAMBURG_TARGET);
        store.markFailed(hamburgFailedSecond);
        long hamburgImporting = storedVersion(HAMBURG_TARGET);
        berlinHistory();

        store.deleteOldVersions(BERLIN);

        assertThat(versionsOf(HAMBURG_TARGET))
                .containsExactlyInAnyOrder(
                        tuple(hamburgFirst, "SUPERSEDED"),
                        tuple(hamburgSecond, "SUPERSEDED"),
                        tuple(hamburgThird, "ACTIVE"),
                        tuple(hamburgFailedFirst, "FAILED"),
                        tuple(hamburgFailedSecond, "FAILED"),
                        tuple(hamburgImporting, "IMPORTING"));
        assertThat(areaCountOf(HAMBURG_TARGET)).isEqualTo(6);
    }

    @Test
    void given_an_importing_version_of_another_source_when_deleting_old_versions_then_it_is_kept() {
        long hamburgImporting = storedVersion(HAMBURG_TARGET);
        long berlinActive = storedVersion(BERLIN);
        store.activate(berlinActive);
        storedVersion(BERLIN); // orphan of a crashed Berlin run

        int deleted = store.deleteOldVersions(BERLIN);

        assertThat(deleted).isEqualTo(1);
        assertThat(versionsOf(HAMBURG_TARGET)).containsExactly(tuple(hamburgImporting, "IMPORTING"));
        assertThat(versionsOf(BERLIN)).containsExactly(tuple(berlinActive, "ACTIVE"));
    }

    @Test
    void given_only_an_active_version_when_deleting_old_versions_then_nothing_is_deleted_and_zero_is_returned() {
        long active = storedVersion(BERLIN);
        store.activate(active);

        int deleted = store.deleteOldVersions(BERLIN);

        assertThat(deleted).isZero();
        assertThat(versionsOf(BERLIN)).containsExactly(tuple(active, "ACTIVE"));
        assertThat(areaCountOf(BERLIN)).isEqualTo(1);
    }

    @Test
    void given_exactly_one_superseded_and_one_failed_version_when_deleting_old_versions_then_both_stay() {
        long superseded = storedVersion(BERLIN);
        store.activate(superseded);
        long failed = storedVersion(BERLIN);
        store.markFailed(failed);
        long active = storedVersion(BERLIN);
        store.activate(active);

        int deleted = store.deleteOldVersions(BERLIN);

        assertThat(deleted).isZero();
        assertThat(versionsOf(BERLIN))
                .containsExactlyInAnyOrder(
                        tuple(superseded, "SUPERSEDED"), tuple(failed, "FAILED"), tuple(active, "ACTIVE"));
        assertThat(areaCountOf(BERLIN)).isEqualTo(3);
    }

    // --- countActiveAreas: #59 ---

    @Test
    void given_no_version_of_the_source_when_counting_active_areas_then_it_is_empty() {
        assertThat(store.countActiveAreas(BERLIN)).isEmpty();
    }

    @Test
    void given_an_active_version_with_three_areas_when_counting_active_areas_then_it_is_three() {
        store.activate(versionWithAreas(BERLIN, 3));

        assertThat(store.countActiveAreas(BERLIN)).isEqualTo(OptionalInt.of(3));
    }

    @Test
    void
            given_superseded_failed_and_importing_versions_and_another_active_source_when_counting_active_areas_then_only_the_active_version_of_the_source_counts() {
        store.activate(versionWithAreas(BERLIN, 4));
        store.markFailed(versionWithAreas(BERLIN, 5));
        store.activate(versionWithAreas(BERLIN, 3));
        versionWithAreas(BERLIN, 6); // IMPORTING
        store.activate(versionWithAreas(HAMBURG_TARGET, 7));
        assertThat(versionsOf(BERLIN))
                .as("Berlin versions before counting")
                .extracting(version -> version.toArray()[1])
                .containsExactly("SUPERSEDED", "FAILED", "ACTIVE", "IMPORTING");

        assertThat(store.countActiveAreas(BERLIN)).isEqualTo(OptionalInt.of(3));
    }

    @Test
    void given_only_versions_that_are_not_active_when_counting_active_areas_then_it_is_empty() {
        store.markFailed(versionWithAreas(BERLIN, 2));
        versionWithAreas(BERLIN, 2); // IMPORTING
        store.activate(versionWithAreas(HAMBURG_TARGET, 2));

        assertThat(store.countActiveAreas(BERLIN)).isEmpty();
    }

    @Test
    void given_an_active_version_without_areas_when_counting_active_areas_then_it_is_zero() {
        long versionId = store.beginVersion(BERLIN_METADATA);
        store.storeAreas(versionId, List.of());
        store.activate(versionId);

        assertThat(store.countActiveAreas(BERLIN)).isEqualTo(OptionalInt.of(0));
    }

    // --- countActiveAreas with several data sets of one source: #119 criterion 5 ---

    @Test
    void given_active_versions_of_two_data_sets_of_a_source_when_counting_one_then_only_its_areas_are_counted() {
        store.activate(versionWithAreas(BERLIN, 3));
        store.activate(versionWithAreas(BERLIN_01_ADDRESSES, 1));

        assertThat(store.countActiveAreas(BERLIN)).isEqualTo(OptionalInt.of(3));
    }

    @Test
    void given_only_another_data_set_of_the_source_is_active_when_counting_active_areas_then_it_is_empty() {
        store.activate(versionWithAreas(BERLIN_01_ADDRESSES, 3));

        assertThat(store.countActiveAreas(BERLIN)).isEmpty();
    }

    // --- helpers ---

    /**
     * Ids of the Berlin versions created by {@link #berlinHistory()} that must survive the cleanup; the
     * deleted ones are only counted.
     */
    private record BerlinHistory(long newestSuperseded, long newestFailed, long active) {}

    /**
     * Creates seven Berlin versions, each with one area of five statements, in this id order: SUPERSEDED,
     * FAILED, IMPORTING (orphan of a crashed run), SUPERSEDED, SUPERSEDED, FAILED, ACTIVE.
     */
    private BerlinHistory berlinHistory() {
        long supersededFirst = storedVersion(BERLIN);
        store.activate(supersededFirst);
        long failedFirst = storedVersion(BERLIN);
        store.markFailed(failedFirst);
        storedVersion(BERLIN);
        store.activate(storedVersion(BERLIN));
        long supersededNewest = storedVersion(BERLIN);
        store.activate(supersededNewest);
        long failedNewest = storedVersion(BERLIN);
        store.markFailed(failedNewest);
        long active = storedVersion(BERLIN);
        store.activate(active);
        assertThat(versionsOf(BERLIN))
                .as("Berlin versions before the cleanup")
                .extracting(version -> version.toArray()[1])
                .containsExactly("SUPERSEDED", "FAILED", "IMPORTING", "SUPERSEDED", "SUPERSEDED", "FAILED", "ACTIVE");
        return new BerlinHistory(supersededNewest, failedNewest, active);
    }

    /** Id and status of every version of the source, ordered by id. */
    private static List<Tuple> versionsOf(DataSetKey key) {
        return jdbc.sql("SELECT id, status FROM data_version WHERE source_id = ? ORDER BY id")
                .param(key.sourceId())
                .query((rs, rowNum) -> tuple(rs.getLong(1), rs.getString(2)))
                .list();
    }

    private static long areaCountOf(DataSetKey key) {
        return jdbc.sql("""
                        SELECT count(*) FROM heat_supply_area a JOIN data_version v ON v.id = a.data_version_id
                        WHERE v.source_id = ?
                        """).param(key.sourceId()).query(Long.class).single();
    }

    private static HeatSupplyAreaStore newStore() {
        return new JdbcHeatSupplyAreaStore(jdbc, transactionTemplate, dataSource);
    }

    private static long grantedAdvisoryLocks() {
        return jdbc.sql("SELECT count(*) FROM pg_locks WHERE locktype = 'advisory' AND granted")
                .query(Long.class)
                .single();
    }

    private long storedVersion(DataSetKey key) {
        long versionId = store.beginVersion(metadataOf(key));
        store.storeAreas(versionId, List.of(handBuiltArea("0100980021000400")));
        return versionId;
    }

    /** A version of the source in status IMPORTING with the given number of areas with distinct keys. */
    private long versionWithAreas(DataSetKey key, int areaCount) {
        long versionId = store.beginVersion(metadataOf(key));
        List<ImportedArea> areas = IntStream.range(0, areaCount)
                .mapToObj(index -> handBuiltArea(String.format("01009800210%05d", index)))
                .toList();
        store.storeAreas(versionId, areas);
        return versionId;
    }

    private static DataVersionMetadata metadataOf(DataSetKey key) {
        return new DataVersionMetadata(
                new SourceDescription(key.sourceId(), key.dataSet(), ZERO_LICENSE, Optional.empty()),
                new DataDate(IMPORT_DATE, DataDateKind.IMPORT_DATE));
    }

    private static List<Tuple> metadataColumnsOf(long versionId) {
        return jdbc.sql("""
                        SELECT source_id, license_id, license_name, license_url, attribution_text,
                               data_date, data_date_kind
                        FROM data_version WHERE id = ?
                        """)
                .param(versionId)
                .query((rs, rowNum) -> tuple(
                        rs.getString(1),
                        rs.getString(2),
                        rs.getString(3),
                        rs.getString(4),
                        rs.getString(5),
                        rs.getObject(6, LocalDate.class),
                        rs.getString(7)))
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

    private static Integer integerOrNull(ResultSet rs, int column) throws SQLException {
        return rs.getObject(column, Integer.class);
    }

    /**
     * An area with five base-year statements: one with a qualifier, two with an expected period (one with
     * only an upper bound), one with a network kind, the others with all optional fields empty.
     */
    private ImportedArea handBuiltArea(String areaKey) {
        List<SupplyStatement> outlook = List.of(
                statement(2025, HeatSupplyCategory.HEAT_NETWORK_EXISTING, null, null, null, null),
                statement(
                        2030,
                        HeatSupplyCategory.HEAT_NETWORK_POSSIBLE,
                        HeatSupplyQualifier.HIGH_SUITABILITY,
                        null,
                        null,
                        null),
                statement(2035, HeatSupplyCategory.HEAT_NETWORK_PLANNED, null, 2030, 2035, null),
                statement(2040, HeatSupplyCategory.HEAT_NETWORK_PLANNED, null, null, 2040, null),
                statement(
                        2045,
                        HeatSupplyCategory.HEAT_NETWORK_EXISTING,
                        null,
                        null,
                        null,
                        NetworkKind.NEW_HEAT_NETWORK));
        return new ImportedArea(
                new HeatSupplyArea(City.BERLIN, new SourceReference(BERLIN.sourceId(), areaKey), outlook),
                new AreaGeometry(new WKBWriter(2).write(squareInBerlin()), SOURCE_SRID));
    }

    private static SupplyStatement statement(
            int year,
            HeatSupplyCategory category,
            HeatSupplyQualifier qualifier,
            Integer expectedFrom,
            Integer expectedUntil,
            NetworkKind networkKind) {
        Optional<ExpectedPeriod> period = expectedFrom == null && expectedUntil == null
                ? Optional.empty()
                : Optional.of(new ExpectedPeriod(
                        Optional.ofNullable(expectedFrom).map(Year::of),
                        Optional.ofNullable(expectedUntil).map(Year::of)));
        return new SupplyStatement(
                StatementKind.BASE_YEAR,
                Year.of(year),
                category,
                Optional.ofNullable(qualifier),
                period,
                Optional.ofNullable(networkKind));
    }

    /** A 100 m square in EPSG:25833 near Berlin Mitte. */
    private MultiPolygon squareInBerlin() {
        Polygon square = geometryFactory.createPolygon(new Coordinate[] {
            new Coordinate(390000, 5819000),
            new Coordinate(390100, 5819000),
            new Coordinate(390100, 5819100),
            new Coordinate(390000, 5819100),
            new Coordinate(390000, 5819000)
        });
        return geometryFactory.createMultiPolygon(new Polygon[] {square});
    }

    /** A Hamburg area of DS-HH-04 with one target statement and the given geometry in EPSG:25832. */
    private static ImportedArea hamburgArea(String areaKey, MultiPolygon geometry) {
        SupplyStatement target = new SupplyStatement(
                StatementKind.TARGET,
                Year.of(2040),
                HeatSupplyCategory.DECENTRALISED,
                Optional.empty(),
                Optional.empty(),
                Optional.empty());
        return new ImportedArea(
                new HeatSupplyArea(
                        City.HAMBURG, new SourceReference(HAMBURG_TARGET.sourceId(), areaKey), List.of(target)),
                new AreaGeometry(new WKBWriter(2).write(geometry), HAMBURG_SRID));
    }

    /** A 100 m square in EPSG:25832 whose first vertex is the Hamburg reference point. */
    private MultiPolygon squareAtHamburgReferencePoint() {
        double x = HAMBURG_REFERENCE_EASTING;
        double y = HAMBURG_REFERENCE_NORTHING;
        Polygon square = geometryFactory.createPolygon(new Coordinate[] {
            new Coordinate(x, y),
            new Coordinate(x + 100, y),
            new Coordinate(x + 100, y + 100),
            new Coordinate(x, y + 100),
            new Coordinate(x, y)
        });
        return geometryFactory.createMultiPolygon(new Polygon[] {square});
    }

    /** A 10 m bow-tie in EPSG:25832: its exterior ring crosses itself at (566005, 5934005). */
    private MultiPolygon bowTieInHamburg() {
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

    /** Reads the areas with the real Hamburg source from a stub that serves the given GetFeature body. */
    private List<ImportedArea> readHamburg(String featureBody) {
        String hitsBody = HamburgWfsFixtures.hits(
                String.valueOf(WfsXml.members(featureBody).size()));
        stub = WfsStubServer.start(request -> "hits".equals(request.parameter("RESULTTYPE"))
                ? StubResponse.ok(hitsBody)
                : StubResponse.ok(featureBody));
        HamburgWfsClient client = new HamburgWfsClient(
                new HamburgWfsSettings(stub.baseUrl(), Duration.ofSeconds(5), downloadDirectory),
                WfsStubServer.httpClient());
        return new HamburgHeatSupplyAreaSource(
                        client,
                        new WfsFeatureParser(
                                HamburgHeatSupplyAreaSource.SOURCE_NAMESPACE,
                                HamburgHeatSupplyAreaSource.AREA_KEY,
                                HamburgHeatSupplyAreaSource.GEOMETRY,
                                HamburgHeatSupplyAreaSource.SOURCE_SRID),
                        new HamburgTargetScenarioMapper())
                .read()
                .areas();
    }

    /** Reads the areas with the real Berlin source from a stub that serves the given layer ae. */
    private List<ImportedArea> readBerlin(String aeBody) {
        Map<String, String> bodies = Map.of(
                AE_TYPE_NAME, aeBody,
                AD_TYPE_NAME, load(AD_THREE_AREAS),
                AC_TYPE_NAME, load(AC_THREE_AREAS),
                AB_TYPE_NAME, load(AB_THREE_AREAS),
                AA_TYPE_NAME, load(AA_THREE_AREAS));
        stub = WfsStubServer.start(request -> {
            String body = bodies.get(request.parameter("TYPENAMES"));
            return request.startIndex() == 0 ? StubResponse.ok(body) : StubResponse.ok(emptyPageLike(body));
        });
        BerlinWfsClient client = new BerlinWfsClient(
                new BerlinWfsSettings(stub.baseUrl(), 5_000, Duration.ofSeconds(5)), WfsStubServer.httpClient());
        return new BerlinHeatSupplyAreaSource(
                        client,
                        new WfsFeatureParser("waermeplanung", "schl5", "geom", 25833),
                        new BerlinSupplyValueMapper())
                .read()
                .areas();
    }

    private static String emptyPageLike(String body) {
        Matcher matcher = NUMBER_MATCHED.matcher(body);
        String numberMatched = matcher.find() ? matcher.group(1) : "0";
        return page(body, numberMatched, List.of());
    }

    private static MultiPolygon sourceGeometryOf(List<ImportedArea> areas, String areaKey) throws ParseException {
        ImportedArea area = areas.stream()
                .filter(imported -> imported.area().sourceRef().areaKey().equals(areaKey))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no area with key " + areaKey));
        return (MultiPolygon) new WKBReader().read(area.geometry().wkb());
    }

    private static int interiorRingsOf(MultiPolygon multiPolygon) {
        int rings = 0;
        for (int i = 0; i < multiPolygon.getNumGeometries(); i++) {
            Geometry part = multiPolygon.getGeometryN(i);
            rings += ((Polygon) part).getNumInteriorRing();
        }
        return rings;
    }

    /** Simulates a lost lock connection: ends every PostgreSQL session that holds an advisory lock (#51 review). */
    private static void terminateBackendsHoldingAdvisoryLocks() {
        jdbc.sql("SELECT pg_terminate_backend(pid) FROM pg_locks WHERE locktype = 'advisory' AND granted")
                .query(Boolean.class)
                .list();
    }
}
