package de.heatscout.adapters.importing.postgis;

import static de.heatscout.adapters.importing.berlin.WfsFixtures.AA_THREE_AREAS;
import static de.heatscout.adapters.importing.berlin.WfsFixtures.AB_THREE_AREAS;
import static de.heatscout.adapters.importing.berlin.WfsFixtures.AC_THREE_AREAS;
import static de.heatscout.adapters.importing.berlin.WfsFixtures.AD_THREE_AREAS;
import static de.heatscout.adapters.importing.berlin.WfsFixtures.AE_MULTIPART_WITH_HOLES;
import static de.heatscout.adapters.importing.berlin.WfsFixtures.AE_THREE_AREAS;
import static de.heatscout.adapters.importing.berlin.WfsFixtures.KEY_EXISTING_NETWORK;
import static de.heatscout.adapters.importing.berlin.WfsFixtures.KEY_MULTIPART;
import static de.heatscout.adapters.importing.berlin.WfsFixtures.load;
import static de.heatscout.adapters.importing.berlin.WfsFixtures.page;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.tuple;
import static org.assertj.core.api.Assertions.within;

import de.heatscout.adapters.importing.berlin.BerlinHeatSupplyAreaSource;
import de.heatscout.adapters.importing.berlin.BerlinSupplyValueMapper;
import de.heatscout.adapters.importing.berlin.BerlinWfsClient;
import de.heatscout.adapters.importing.berlin.BerlinWfsSettings;
import de.heatscout.adapters.importing.wfs.WfsFeatureParser;
import de.heatscout.adapters.importing.wfs.WfsStubServer;
import de.heatscout.adapters.importing.wfs.WfsStubServer.StubResponse;
import de.heatscout.adapters.shared.postgis.PostgisContainers;
import de.heatscout.adapters.shared.postgis.PostgisSchema;
import de.heatscout.domain.shared.heatsupply.City;
import de.heatscout.domain.shared.heatsupply.ExpectedPeriod;
import de.heatscout.domain.shared.heatsupply.HeatSupplyArea;
import de.heatscout.domain.shared.heatsupply.HeatSupplyCategory;
import de.heatscout.domain.shared.heatsupply.HeatSupplyQualifier;
import de.heatscout.domain.shared.heatsupply.NetworkKind;
import de.heatscout.domain.shared.heatsupply.SourceReference;
import de.heatscout.domain.shared.heatsupply.StatementKind;
import de.heatscout.domain.shared.heatsupply.SupplyStatement;
import de.heatscout.usecases.importing.AreaGeometry;
import de.heatscout.usecases.importing.DataDate;
import de.heatscout.usecases.importing.DataDateKind;
import de.heatscout.usecases.importing.DataVersionMetadata;
import de.heatscout.usecases.importing.HeatSupplyAreaStore;
import de.heatscout.usecases.importing.ImportedArea;
import de.heatscout.usecases.importing.License;
import de.heatscout.usecases.importing.SourceDescription;
import java.net.URI;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.LocalDate;
import java.time.Year;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.sql.DataSource;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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
 * PostGIS integration test of the persistence adapter (#25, #52): data versions with their source
 * metadata (license, attribution, data date), storing areas with their
 * statements, the transformation from EPSG:25833 to EPSG:4326 (ADR-0005) and the version switch
 * (ADR-0008). The schema is applied without Liquibase through {@link PostgisSchema}.
 */
@Testcontainers
class JdbcHeatSupplyAreaStoreTest {

    private static final String BERLIN = "DS-BER-01";
    private static final String HAMBURG = "DS-HH-01";
    private static final int SOURCE_SRID = 25833;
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

    private static final String AE_TYPE_NAME = "waermeplanung:ae_waermeversorgungsgeb_2025";
    private static final String AD_TYPE_NAME = "waermeplanung:ad_waermeversorgungsgeb_2030";
    private static final String AC_TYPE_NAME = "waermeplanung:ac_waermeversorgungsgeb_2035";
    private static final String AB_TYPE_NAME = "waermeplanung:ab_waermeversorgungsgeb_2040";
    private static final String AA_TYPE_NAME = "waermeplanung:aa_waermeversorgungsgeb_2045";
    private static final Pattern NUMBER_MATCHED = Pattern.compile("numberMatched=\"([^\"]*)\"");

    @Container
    private static final PostgreSQLContainer POSTGIS = PostgisContainers.newPostgisContainer();

    private static JdbcClient jdbc;
    private static TransactionTemplate transactionTemplate;

    private final GeometryFactory geometryFactory = new GeometryFactory();
    private HeatSupplyAreaStore store;
    private WfsStubServer stub;

    @BeforeAll
    static void createSchema() {
        PostgisSchema.apply(POSTGIS);
        DataSource dataSource =
                new DriverManagerDataSource(POSTGIS.getJdbcUrl(), POSTGIS.getUsername(), POSTGIS.getPassword());
        jdbc = JdbcClient.create(dataSource);
        transactionTemplate = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
    }

    @BeforeEach
    void cleanTables() {
        jdbc.sql("TRUNCATE data_version RESTART IDENTITY CASCADE").update();
        store = new JdbcHeatSupplyAreaStore(jdbc, transactionTemplate);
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
        assertThatNullPointerException().isThrownBy(() -> new JdbcHeatSupplyAreaStore(null, transactionTemplate));
    }

    @Test
    void given_a_null_transaction_template_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new JdbcHeatSupplyAreaStore(jdbc, null));
    }

    // --- beginVersion ---

    @Test
    void given_a_source_when_beginning_a_version_then_an_importing_row_of_that_source_is_created() {
        long versionId = store.beginVersion(BERLIN_METADATA);

        assertThat(jdbc.sql("SELECT source_id, status, activated_at FROM data_version WHERE id = ?")
                        .param(versionId)
                        .query((rs, rowNum) -> tuple(rs.getString(1), rs.getString(2), rs.getObject(3)))
                        .list())
                .containsExactly(tuple(BERLIN, "IMPORTING", null));
    }

    @Test
    void
            given_metadata_without_attribution_when_beginning_a_version_then_license_data_date_and_kind_are_stored_and_attribution_is_null() {
        long versionId = store.beginVersion(BERLIN_METADATA);

        assertThat(metadataColumnsOf(versionId))
                .containsExactly(tuple(
                        BERLIN,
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
                new SourceDescription("DS-HH-04", BY_LICENSE, Optional.of(HAMBURG_ATTRIBUTION)),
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

    // --- helpers ---

    private long storedVersion(String sourceId) {
        long versionId = store.beginVersion(metadataOf(sourceId));
        store.storeAreas(versionId, List.of(handBuiltArea("0100980021000400")));
        return versionId;
    }

    private static DataVersionMetadata metadataOf(String sourceId) {
        return new DataVersionMetadata(
                new SourceDescription(sourceId, ZERO_LICENSE, Optional.empty()),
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
                new HeatSupplyArea(City.BERLIN, new SourceReference(BERLIN, areaKey), outlook),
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
}
