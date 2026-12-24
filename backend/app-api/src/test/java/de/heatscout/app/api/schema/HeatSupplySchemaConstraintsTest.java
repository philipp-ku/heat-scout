package de.heatscout.app.api.schema;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.heatscout.adapters.shared.postgis.PostgisContainers;
import de.heatscout.app.api.ApiApplication;
import java.sql.SQLException;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Constraints of the heat supply schema (#23, #52, ADR-0004, ADR-0005, ADR-0008): data versions with at
 * most one active version per source and data set (#119), allowed enum values (including the data date kind), the expected period, uniqueness, the
 * geometry type and SRID, and cascading deletes.
 */
@Testcontainers
@SpringBootTest(
        classes = ApiApplication.class,
        webEnvironment = WebEnvironment.NONE,
        properties = "heatscout.public-base-url=https://heatscout.example")
class HeatSupplySchemaConstraintsTest {

    private static final String UNIQUE_VIOLATION = "23505";
    private static final String NOT_NULL_VIOLATION = "23502";
    private static final String CHECK_VIOLATION = "23514";
    /** PostGIS reports a geometry type or SRID that does not match the column as invalid_parameter_value. */
    private static final String INVALID_PARAMETER_VALUE = "22023";

    private static final String BERLIN_SOURCE = "DS-BER-01";
    private static final String HAMBURG_SOURCE = "DS-HH-01";
    private static final String HEAT_SUPPLY_AREAS = "HEAT_SUPPLY_AREAS";
    private static final String ADDRESSES = "ADDRESSES";
    private static final String MULTI_POLYGON_4326 =
            "MULTIPOLYGON(((13.30 52.50, 13.31 52.50, 13.31 52.51, 13.30 52.50)))";
    private static final int EPSG_4326 = 4326;

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer POSTGIS = PostgisContainers.newPostgisContainer();

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void deleteAllData() {
        jdbc.execute("TRUNCATE data_version, heat_supply_area, supply_statement, address");
    }

    @Test
    void givenActiveVersionOfASource_whenInsertingASecondActiveVersionOfTheSameSource_thenItIsRejected() {
        insertDataVersion(BERLIN_SOURCE, "ACTIVE");

        assertRejectedWith(UNIQUE_VIOLATION, () -> insertDataVersion(BERLIN_SOURCE, "ACTIVE"));
    }

    @Test
    void givenActiveVersionOfASource_whenInsertingActiveForAnotherSourceAndSupersededVersions_thenTheyAreAccepted() {
        insertDataVersion(BERLIN_SOURCE, "ACTIVE");

        assertThatCode(() -> {
                    insertDataVersion(HAMBURG_SOURCE, "ACTIVE");
                    insertDataVersion(BERLIN_SOURCE, "SUPERSEDED");
                    insertDataVersion(BERLIN_SOURCE, "SUPERSEDED");
                })
                .doesNotThrowAnyException();
        assertThat(countRows("data_version")).isEqualTo(4);
    }

    /** #119 criterion 2. */
    @Test
    void givenActiveVersionOfASource_whenInsertingAnActiveVersionOfAnotherDataSetOfIt_thenItIsAcceptedOnlyOnce() {
        insertDataVersion(BERLIN_SOURCE, HEAT_SUPPLY_AREAS, "ACTIVE");

        assertThatCode(() -> insertDataVersion(BERLIN_SOURCE, ADDRESSES, "ACTIVE"))
                .doesNotThrowAnyException();
        assertThat(countRows("data_version")).isEqualTo(2);
        assertRejectedWith(UNIQUE_VIOLATION, () -> insertDataVersion(BERLIN_SOURCE, ADDRESSES, "ACTIVE"));
    }

    @Test
    void givenUnknownDataSet_whenInsertingADataVersion_thenItIsRejected() {
        assertRejectedWith(CHECK_VIOLATION, () -> insertDataVersion(BERLIN_SOURCE, "HEAT_SUPPLY_AREA", "IMPORTING"));
    }

    @Test
    void givenNoDataSet_whenInsertingADataVersion_thenItIsRejected() {
        assertRejectedWith(NOT_NULL_VIOLATION, () -> insertDataVersion(BERLIN_SOURCE, null, "IMPORTING"));
    }

    @Test
    void givenUnknownStatus_whenInsertingADataVersion_thenItIsRejected() {
        assertRejectedWith(CHECK_VIOLATION, () -> insertDataVersion(BERLIN_SOURCE, "DELETED"));
    }

    @Test
    void givenUnknownDataDateKind_whenInsertingADataVersion_thenItIsRejected() {
        assertRejectedWith(
                CHECK_VIOLATION,
                () -> insertDataVersion(BERLIN_SOURCE, HEAT_SUPPLY_AREAS, "IMPORTING", "PUBLICATION_DATE"));
    }

    @Test
    void givenUnknownCategory_whenInsertingAStatement_thenItIsRejected() {
        long areaId = insertArea(insertDataVersion(BERLIN_SOURCE, "IMPORTING"), "area-1");

        assertRejectedWith(
                CHECK_VIOLATION,
                () -> insertStatement(areaId, StatementRow.valid().withCategory("DISTRICT_HEATING")));
    }

    @Test
    void givenUnknownQualifier_whenInsertingAStatement_thenItIsRejected() {
        long areaId = insertArea(insertDataVersion(BERLIN_SOURCE, "IMPORTING"), "area-1");

        assertRejectedWith(
                CHECK_VIOLATION,
                () -> insertStatement(areaId, StatementRow.valid().withQualifier("VERY_HIGH")));
    }

    @Test
    void givenExpectedFromAfterExpectedUntil_whenInsertingAStatement_thenItIsRejected() {
        long areaId = insertArea(insertDataVersion(BERLIN_SOURCE, "IMPORTING"), "area-1");

        assertRejectedWith(
                CHECK_VIOLATION,
                () -> insertStatement(areaId, StatementRow.valid().withExpectedPeriod(2040, 2035)));
    }

    @Test
    void givenStatementOfAnArea_whenInsertingASecondWithTheSameKindAndReferenceYear_thenItIsRejected() {
        long areaId = insertArea(insertDataVersion(BERLIN_SOURCE, "IMPORTING"), "area-1");
        insertStatement(areaId, StatementRow.valid());

        assertRejectedWith(UNIQUE_VIOLATION, () -> insertStatement(areaId, StatementRow.valid()));
    }

    @Test
    void givenAreaInADataVersion_whenInsertingASecondWithTheSameAreaKey_thenItIsRejected() {
        long dataVersionId = insertDataVersion(BERLIN_SOURCE, "IMPORTING");
        insertArea(dataVersionId, "area-1");

        assertRejectedWith(UNIQUE_VIOLATION, () -> insertArea(dataVersionId, "area-1"));
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = ';', textBlock = """
                    point instead of multipolygon;   POINT(13.30 52.50);                                                                   4326
                    multipolygon in EPSG:25833;      MULTIPOLYGON(((390000 5819000, 390100 5819000, 390100 5819100, 390000 5819000)));    25833
                    """)
    void givenGeometryThatIsNoMultiPolygonInEpsg4326_whenInsertingAnArea_thenItIsRejected(
            String description, String wkt, int srid) {
        long dataVersionId = insertDataVersion(BERLIN_SOURCE, "IMPORTING");

        assertRejectedWith(INVALID_PARAMETER_VALUE, () -> insertArea(dataVersionId, "area-1", wkt, srid));
    }

    @Test
    void givenDataVersionWithAreasAndStatements_whenDeletingIt_thenOnlyItsAreasAndStatementsAreDeleted() {
        long deletedVersionId = insertDataVersion(BERLIN_SOURCE, "FAILED");
        insertStatement(insertArea(deletedVersionId, "area-1"), StatementRow.valid());
        long keptVersionId = insertDataVersion(BERLIN_SOURCE, "ACTIVE");
        insertStatement(insertArea(keptVersionId, "area-1"), StatementRow.valid());

        jdbc.update("DELETE FROM data_version WHERE id = ?", deletedVersionId);

        assertThat(countRows("heat_supply_area")).isOne();
        assertThat(countRows("supply_statement")).isOne();
        assertThat(jdbc.queryForObject("SELECT data_version_id FROM heat_supply_area", Long.class))
                .isEqualTo(keptVersionId);
    }

    private long insertDataVersion(String sourceId, String status) {
        return insertDataVersion(sourceId, HEAT_SUPPLY_AREAS, status);
    }

    private long insertDataVersion(String sourceId, String dataSet, String status) {
        return insertDataVersion(sourceId, dataSet, status, "IMPORT_DATE");
    }

    /** Inserts a data version with valid source metadata (#52) and the given data set and data date kind. */
    private long insertDataVersion(String sourceId, String dataSet, String status, String dataDateKind) {
        return jdbc.queryForObject("""
                INSERT INTO data_version
                    (source_id, data_set, status, license_id, license_name, license_url, data_date, data_date_kind)
                VALUES (?, ?, ?, 'dl-de/zero-2-0', 'Datenlizenz Deutschland – Zero – Version 2.0',
                        'https://www.govdata.de/dl-de/zero-2-0', DATE '2026-12-18', ?)
                RETURNING id
                """, Long.class, sourceId, dataSet, status, dataDateKind);
    }

    private long insertArea(long dataVersionId, String areaKey) {
        return insertArea(dataVersionId, areaKey, MULTI_POLYGON_4326, EPSG_4326);
    }

    private long insertArea(long dataVersionId, String areaKey, String wkt, int srid) {
        return jdbc.queryForObject("""
                INSERT INTO heat_supply_area (data_version_id, city, area_key, geom)
                VALUES (?, 'BERLIN', ?, ST_GeomFromText(?, ?)) RETURNING id
                """, Long.class, dataVersionId, areaKey, wkt, srid);
    }

    private void insertStatement(long areaId, StatementRow statement) {
        jdbc.update(
                """
                INSERT INTO supply_statement
                    (area_id, kind, reference_year, category, qualifier, expected_from, expected_until, network_kind)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """,
                areaId,
                statement.kind(),
                statement.referenceYear(),
                statement.category(),
                statement.qualifier(),
                statement.expectedFrom(),
                statement.expectedUntil(),
                statement.networkKind());
    }

    private int countRows(String table) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class);
    }

    private static void assertRejectedWith(String expectedSqlState, ThrowingCallable insert) {
        assertThatThrownBy(insert)
                .isInstanceOf(DataAccessException.class)
                .satisfies(exception -> assertThat(sqlStateOf(exception))
                        .as("SQL state of: %s", exception.getMessage())
                        .isEqualTo(expectedSqlState));
    }

    private static String sqlStateOf(Throwable exception) {
        Throwable cause = NestedExceptionUtils.getMostSpecificCause(exception);
        return cause instanceof SQLException sqlException ? sqlException.getSQLState() : null;
    }

    /** One row of {@code supply_statement}; values follow the domain enums of #22. */
    private record StatementRow(
            String kind,
            int referenceYear,
            String category,
            String qualifier,
            Integer expectedFrom,
            Integer expectedUntil,
            String networkKind) {

        static StatementRow valid() {
            return new StatementRow(
                    "BASE_YEAR", 2030, "HEAT_NETWORK_PLANNED", "HIGH_SUITABILITY", 2030, 2035, "NEW_HEAT_NETWORK");
        }

        StatementRow withCategory(String newCategory) {
            return new StatementRow(
                    kind, referenceYear, newCategory, qualifier, expectedFrom, expectedUntil, networkKind);
        }

        StatementRow withQualifier(String newQualifier) {
            return new StatementRow(
                    kind, referenceYear, category, newQualifier, expectedFrom, expectedUntil, networkKind);
        }

        StatementRow withExpectedPeriod(Integer from, Integer until) {
            return new StatementRow(kind, referenceYear, category, qualifier, from, until, networkKind);
        }
    }
}
