package de.myheatplan.app.api.schema;

import static de.myheatplan.app.api.schema.SchemaInspector.Column.optional;
import static de.myheatplan.app.api.schema.SchemaInspector.Column.required;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.myheatplan.adapters.shared.postgis.PostgisContainers;
import de.myheatplan.app.api.ApiApplication;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import liquibase.Scope;
import liquibase.command.CommandScope;
import liquibase.command.core.RollbackCountCommandStep;
import liquibase.command.core.UpdateCommandStep;
import liquibase.command.core.helpers.DatabaseChangelogCommandStep;
import liquibase.command.core.helpers.DbUrlConnectionArgumentsCommandStep;
import liquibase.database.Database;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import liquibase.resource.ClassLoaderResourceAccessor;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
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
 * Liquibase changeset {@code 0009-building-check-area.sql} of the building check (#102, US-301, ADR-0015, ADR-0010):
 * the data set {@code HEAT_PUMP_POTENTIAL}, the area table with its kinds and unique keys, the detail table with the
 * share of buildings, cascading deletes, and the rollback with updating again.
 */
@Testcontainers
@SpringBootTest(
        classes = ApiApplication.class,
        webEnvironment = WebEnvironment.NONE,
        properties = "myheatplan.public-base-url=https://myheatplan.example")
class BuildingCheckSchemaTest {

    private static final String MASTER_CHANGELOG = "db/changelog/db.changelog-master.yaml";
    private static final String BUILDING_CHECK_CHANGE_SET = "0009-building-check-area";
    private static final String LAST_CHANGE_SET_BEFORE_BUILDING_CHECK = "0008-data-version-data-set";
    private static final List<String> BUILDING_CHECK_TABLES = List.of("building_check_area", "heat_pump_potential");

    private static final String UNIQUE_VIOLATION = "23505";
    private static final String FOREIGN_KEY_VIOLATION = "23503";
    private static final String CHECK_VIOLATION = "23514";
    /** PostGIS reports a geometry type or SRID that does not match the column as invalid_parameter_value. */
    private static final String INVALID_PARAMETER_VALUE = "22023";

    private static final String SOURCE = "DS-HH-03";
    private static final String HEAT_PUMP_POTENTIAL = "HEAT_PUMP_POTENTIAL";
    private static final String HEAT_SUPPLY_AREAS = "HEAT_SUPPLY_AREAS";
    private static final String GROUND_SOURCE = "HEAT_PUMP_GROUND_SOURCE";
    private static final String AIR_SOURCE = "HEAT_PUMP_AIR_SOURCE";
    private static final String HAMBURG = "HAMBURG";
    private static final String AREA_KEY = "9818";
    private static final long UNKNOWN_AREA_ID = 999_999L;
    private static final String MULTI_POLYGON_4326 =
            "MULTIPOLYGON(((9.99 53.55, 10.00 53.55, 10.00 53.56, 9.99 53.55)))";
    private static final int EPSG_4326 = 4326;

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer POSTGIS = PostgisContainers.newPostgisContainer();

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbc;

    private SchemaInspector schema;

    @BeforeEach
    void deleteAllData() {
        schema = new SchemaInspector(jdbc);
        jdbc.execute("TRUNCATE data_version CASCADE");
    }

    // --- columns ---

    @Test
    void givenEmptyDatabase_whenApiStarts_thenTheBuildingCheckChangeSetIsApplied() {
        Integer applied = jdbc.queryForObject(
                "SELECT count(*) FROM " + SchemaInspector.CHANGELOG_TABLE + " WHERE id = ?",
                Integer.class,
                BUILDING_CHECK_CHANGE_SET);

        assertThat(applied).isEqualTo(1);
    }

    @Test
    void givenMigratedSchema_whenInspectingBuildingCheckArea_thenItHasTheAgreedColumns() {
        assertThat(schema.columns("building_check_area"))
                .containsExactlyInAnyOrder(
                        required("id", "bigint"),
                        required("data_version_id", "bigint"),
                        required("city", "text"),
                        required("area_key", "text"),
                        required("kind", "text"),
                        required("geom", "USER-DEFINED"));
    }

    @Test
    void givenMigratedSchema_whenInspectingHeatPumpPotential_thenItHasTheAgreedColumnsAndOnlyTheShareIsOptional() {
        assertThat(schema.columns("heat_pump_potential"))
                .containsExactlyInAnyOrder(
                        required("area_id", "bigint"), optional("building_share_percent", "smallint"));
    }

    @Test
    void givenMigratedSchema_whenInspectingGeometryColumns_thenTheAreaGeometryIsAMultiPolygonInEpsg4326() {
        Map<String, Object> geometryColumn = jdbc.queryForMap("""
                SELECT type, srid FROM geometry_columns
                WHERE f_table_schema = current_schema()
                  AND f_table_name = 'building_check_area' AND f_geometry_column = 'geom'
                """);

        assertThat(geometryColumn).containsEntry("type", "MULTIPOLYGON").containsEntry("srid", EPSG_4326);
    }

    // --- data set ---

    @Test
    void givenAnActiveVersionOfAnotherDataSetOfTheSource_whenInsertingActiveHeatPumpVersions_thenOnlyOneIsAccepted() {
        insertDataVersion(HEAT_SUPPLY_AREAS, "ACTIVE");

        assertThatCode(() -> insertDataVersion(HEAT_PUMP_POTENTIAL, "ACTIVE")).doesNotThrowAnyException();
        assertRejectedWith(UNIQUE_VIOLATION, () -> insertDataVersion(HEAT_PUMP_POTENTIAL, "ACTIVE"));
    }

    // --- constraints of the areas ---

    @ParameterizedTest(name = "city {0}, kind {1}")
    @CsvSource({"HAMBURG, HEAT_PUMP", "BREMEN, HEAT_PUMP_AIR_SOURCE"})
    void givenAnUnknownKindOrCity_whenInsertingAnArea_thenItIsRejected(String city, String kind) {
        long versionId = insertHeatPumpVersion();

        assertRejectedWith(
                CHECK_VIOLATION, () -> insertArea(versionId, city, AREA_KEY, kind, MULTI_POLYGON_4326, EPSG_4326));
    }

    @Test
    void givenAnArea_whenInsertingTheSameKeyOfTheSameKindInTheVersion_thenItIsRejected() {
        long versionId = insertHeatPumpVersion();
        insertArea(versionId, AREA_KEY, GROUND_SOURCE);

        assertRejectedWith(UNIQUE_VIOLATION, () -> insertArea(versionId, AREA_KEY, GROUND_SOURCE));
    }

    @Test
    void givenAnArea_whenInsertingTheSameKeyOfTheOtherKindOrInAnotherVersion_thenItIsAccepted() {
        long versionId = insertHeatPumpVersion();
        insertArea(versionId, AREA_KEY, GROUND_SOURCE);
        long otherVersionId = insertHeatPumpVersion();

        assertThatCode(() -> {
                    insertArea(versionId, AREA_KEY, AIR_SOURCE);
                    insertArea(otherVersionId, AREA_KEY, GROUND_SOURCE);
                })
                .doesNotThrowAnyException();
        assertThat(countRows("building_check_area")).isEqualTo(3);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = ';', textBlock = """
                    point instead of multipolygon;   POINT(9.99 53.55);                                                                   4326
                    multipolygon in EPSG:25832;      MULTIPOLYGON(((566000 5934000, 566100 5934000, 566100 5934100, 566000 5934000)));    25832
                    """)
    void givenGeometryThatIsNoMultiPolygonInEpsg4326_whenInsertingAnArea_thenItIsRejected(
            String description, String wkt, int srid) {
        long versionId = insertHeatPumpVersion();

        assertRejectedWith(
                INVALID_PARAMETER_VALUE, () -> insertArea(versionId, HAMBURG, AREA_KEY, GROUND_SOURCE, wkt, srid));
    }

    // --- constraints of the share, AC2 ---

    @ParameterizedTest(name = "share {0}")
    @NullSource
    @ValueSource(ints = {0, 100})
    void givenAMissingShareOrALimitOfTheRange_whenInsertingAPotential_thenItIsStoredUnchanged(Integer share) {
        long areaId = insertArea(insertHeatPumpVersion(), AREA_KEY, GROUND_SOURCE);

        insertPotential(areaId, share);

        assertThat(jdbc.queryForObject(
                        "SELECT building_share_percent FROM heat_pump_potential WHERE area_id = ?",
                        Integer.class,
                        areaId))
                .isEqualTo(share);
    }

    @ParameterizedTest(name = "share {0}")
    @ValueSource(ints = {-1, 101})
    void givenAShareOutside0To100_whenInsertingAPotential_thenItIsRejected(int share) {
        long areaId = insertArea(insertHeatPumpVersion(), AREA_KEY, GROUND_SOURCE);

        assertRejectedWith(CHECK_VIOLATION, () -> insertPotential(areaId, share));
    }

    @Test
    void givenAPotentialOfAnArea_whenInsertingASecondOneOfTheArea_thenItIsRejected() {
        long areaId = insertArea(insertHeatPumpVersion(), AREA_KEY, GROUND_SOURCE);
        insertPotential(areaId, 62);

        assertRejectedWith(UNIQUE_VIOLATION, () -> insertPotential(areaId, 45));
    }

    @Test
    void givenNoArea_whenInsertingAPotential_thenItIsRejected() {
        assertRejectedWith(FOREIGN_KEY_VIOLATION, () -> insertPotential(UNKNOWN_AREA_ID, 62));
    }

    // --- cascade, AC4 ---

    @Test
    void givenTwoVersionsWithAreasAndPotentials_whenDeletingOne_thenOnlyItsAreasAndPotentialsAreDeleted() {
        long deletedVersionId = insertHeatPumpVersion();
        insertPotential(insertArea(deletedVersionId, AREA_KEY, GROUND_SOURCE), 62);
        insertPotential(insertArea(deletedVersionId, AREA_KEY, AIR_SOURCE), null);
        long keptVersionId = insertHeatPumpVersion();
        long keptAreaId = insertArea(keptVersionId, AREA_KEY, GROUND_SOURCE);
        insertPotential(keptAreaId, 45);

        jdbc.update("DELETE FROM data_version WHERE id = ?", deletedVersionId);

        assertThat(jdbc.queryForList("SELECT id FROM building_check_area", Long.class))
                .containsExactly(keptAreaId);
        assertThat(jdbc.queryForList("SELECT area_id FROM heat_pump_potential", Long.class))
                .containsExactly(keptAreaId);
    }

    // --- rollback and update again, ADR-0010 ---

    @Test
    void givenMigratedDatabase_whenRollingBackTheBuildingCheckChangeSet_thenTablesAndDataSetAreGoneAndUpdatingAddsThem()
            throws Exception {
        int appliedChangeSets = schema.appliedChangeSetCount();
        assertThat(BUILDING_CHECK_TABLES).as("tables before the rollback").allMatch(schema::tableExists);

        rollback(changeSetsAfter(LAST_CHANGE_SET_BEFORE_BUILDING_CHECK));

        assertThat(BUILDING_CHECK_TABLES).as("tables after the rollback").noneMatch(schema::tableExists);
        assertThat(SchemaInspector.HEAT_SUPPLY_TABLES).allMatch(schema::tableExists);
        assertRejectedWith(CHECK_VIOLATION, () -> insertDataVersion(HEAT_PUMP_POTENTIAL, "IMPORTING"));
        assertThatCode(() -> insertDataVersion(HEAT_SUPPLY_AREAS, "IMPORTING"))
                .as("a data set of the old check after the rollback")
                .doesNotThrowAnyException();

        update();

        assertThat(schema.appliedChangeSetCount()).isEqualTo(appliedChangeSets);
        assertThat(BUILDING_CHECK_TABLES).as("tables after the update").allMatch(schema::tableExists);
        assertThatCode(() -> insertDataVersion(HEAT_PUMP_POTENTIAL, "IMPORTING"))
                .as("the new data set after the update")
                .doesNotThrowAnyException();
    }

    @Test
    void givenAHeatPumpVersion_whenRollingBackTheBuildingCheckChangeSet_thenItFailsAndTheDataIsKept() throws Exception {
        insertArea(insertHeatPumpVersion(), AREA_KEY, GROUND_SOURCE);

        assertThatThrownBy(() -> rollback(changeSetsAfter(LAST_CHANGE_SET_BEFORE_BUILDING_CHECK)))
                .hasStackTraceContaining("data_version_data_set_check");

        assertThat(countRows("building_check_area")).isEqualTo(1);
        assertThat(countRows("data_version")).isEqualTo(1);

        // Later changesets are already rolled back when 0009 fails; restore them for the other tests.
        update();
    }

    // --- helpers ---

    private long insertHeatPumpVersion() {
        return insertDataVersion(HEAT_PUMP_POTENTIAL, "IMPORTING");
    }

    private long insertDataVersion(String dataSet, String status) {
        return jdbc.queryForObject("""
                INSERT INTO data_version (source_id, data_set, status, license_id, license_name, license_url,
                                          attribution_text, data_date, data_date_kind)
                VALUES (?, ?, ?, 'dl-de/by-2-0', 'Datenlizenz Deutschland – Namensnennung – Version 2.0',
                        'https://www.govdata.de/dl-de/by-2-0',
                        'Freie und Hansestadt Hamburg, Behörde für Umwelt, Klima, Energie und Agrarwirtschaft',
                        DATE '2026-12-24', 'IMPORT_DATE')
                RETURNING id
                """, Long.class, SOURCE, dataSet, status);
    }

    private long insertArea(long dataVersionId, String areaKey, String kind) {
        return insertArea(dataVersionId, HAMBURG, areaKey, kind, MULTI_POLYGON_4326, EPSG_4326);
    }

    private long insertArea(long dataVersionId, String city, String areaKey, String kind, String wkt, int srid) {
        return jdbc.queryForObject("""
                INSERT INTO building_check_area (data_version_id, city, area_key, kind, geom)
                VALUES (?, ?, ?, ?, ST_GeomFromText(?, ?)) RETURNING id
                """, Long.class, dataVersionId, city, areaKey, kind, wkt, srid);
    }

    private void insertPotential(long areaId, Integer share) {
        jdbc.update("INSERT INTO heat_pump_potential (area_id, building_share_percent) VALUES (?, ?)", areaId, share);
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

    /** Number of changesets applied after the given one, i.e. 0009 and any later changeset. */
    private int changeSetsAfter(String changeSetId) {
        Integer count = jdbc.queryForObject(
                "SELECT count(*) FROM " + SchemaInspector.CHANGELOG_TABLE
                        + " WHERE orderexecuted > (SELECT orderexecuted FROM " + SchemaInspector.CHANGELOG_TABLE
                        + " WHERE id = ?)",
                Integer.class,
                changeSetId);
        assertThat(count).as("changesets after %s", changeSetId).isPositive();
        return count;
    }

    private void rollback(int changeSetCount) throws Exception {
        runLiquibase(new CommandScope(RollbackCountCommandStep.COMMAND_NAME)
                .addArgumentValue(RollbackCountCommandStep.COUNT_ARG, changeSetCount));
    }

    private void update() throws Exception {
        runLiquibase(new CommandScope(UpdateCommandStep.COMMAND_NAME));
    }

    private void runLiquibase(CommandScope command) throws Exception {
        try (Connection connection = dataSource.getConnection();
                Database database = DatabaseFactory.getInstance()
                        .findCorrectDatabaseImplementation(new JdbcConnection(connection))) {
            Scope.child(
                    Map.of(Scope.Attr.resourceAccessor.name(), new ClassLoaderResourceAccessor()),
                    () -> command.addArgumentValue(DbUrlConnectionArgumentsCommandStep.DATABASE_ARG, database)
                            .addArgumentValue(DatabaseChangelogCommandStep.CHANGELOG_FILE_ARG, MASTER_CHANGELOG)
                            .execute());
        }
    }
}
